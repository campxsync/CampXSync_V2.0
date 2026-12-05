/**
 * Task 6: pick 5 stories per ACD module (deterministic seeded sample) and
 * check whether named evidence in ACD_RECONCILIATION covers the acceptance intent.
 * Documents-only; writes docs/reports/_acd_spot_check.json
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import crypto from 'crypto';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');

function parseCsv(text) {
  const rows = [];
  let i = 0;
  const len = text.length;
  let row = [];
  let cur = '';
  let inQ = false;
  while (i < len) {
    const c = text[i];
    if (inQ) {
      if (c === '"') {
        if (text[i + 1] === '"') {
          cur += '"';
          i += 2;
          continue;
        }
        inQ = false;
        i++;
        continue;
      }
      cur += c;
      i++;
      continue;
    }
    if (c === '"') {
      inQ = true;
      i++;
      continue;
    }
    if (c === ',') {
      row.push(cur);
      cur = '';
      i++;
      continue;
    }
    if (c === '\n' || c === '\r') {
      if (c === '\r' && text[i + 1] === '\n') i++;
      row.push(cur);
      rows.push(row);
      row = [];
      cur = '';
      i++;
      continue;
    }
    cur += c;
    i++;
  }
  if (cur.length || row.length) {
    row.push(cur);
    rows.push(row);
  }
  const header = rows[0];
  return rows.slice(1).filter((r) => r.some((x) => x && x.trim())).map((r) => {
    const o = {};
    header.forEach((h, idx) => {
      o[h] = r[idx] ?? '';
    });
    return o;
  });
}

function mulberry32(a) {
  return function () {
    let t = (a += 0x6d2b79f5);
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function sampleFive(arr, seedStr) {
  const seed = crypto.createHash('sha256').update(seedStr).digest().readUInt32BE(0);
  const rnd = mulberry32(seed);
  const copy = [...arr].sort((a, b) => a['Story ID'].localeCompare(b['Story ID']));
  const picked = [];
  const used = new Set();
  while (picked.length < Math.min(5, copy.length)) {
    const idx = Math.floor(rnd() * copy.length);
    if (used.has(idx)) continue;
    used.add(idx);
    picked.push(copy[idx]);
  }
  return picked;
}

const MODULE_CSV = {
  'ACD-01': 'docs/user-stories/ACD-01_Course_Management_User_Stories.csv',
  'ACD-02': 'docs/user-stories/ACD-02_Curriculum_Management_User_Stories.csv',
  'ACD-03': 'docs/user-stories/ACD-03_Subject_Management_User_Stories.csv',
  'ACD-04': 'docs/user-stories/ACD-04_Batch_Management_User_Stories.csv',
  'ACD-05': 'docs/user-stories/ACD-05_Timetable_Management_User_Stories.csv',
  'ACD-06': 'docs/user-stories/ACD-06_Attendance_Management_User_Stories.csv',
  'ACD-07': 'docs/user-stories/ACD-07_Authoritative_User_Stories.csv',
  'ACD-08': 'docs/user-stories/ACD-08_learning_resources_user_stories_REFINED.csv',
  'ACD-09': 'docs/user-stories/ACD-09_assessment_mapping_user_stories.csv',
  'ACD-10': 'docs/user-stories/ACD-10_Reporting_Analytics_User_Stories.csv',
};

const PAGE_HINTS = {
  'ACD-04': ['/college/batches', 'batches'],
  'ACD-05': ['/college/timetable', 'timetable'],
  'ACD-06': ['/college/attendance', 'attendance'],
};

const recon = parseCsv(fs.readFileSync(path.join(root, 'docs/reports/ACD_RECONCILIATION.csv'), 'utf8'));
const results = {
  method:
    'Deterministic sample: sort Story IDs ascending; Mulberry32 PRNG seeded by SHA-256("ACD-spot-2026-12-05|"+module) first 4 bytes; draw 5 unique indices.',
  modules: {},
};

for (const [mod, csvRel] of Object.entries(MODULE_CSV)) {
  const rows = recon.filter((r) => r.Module === mod);
  const sample = sampleFive(rows, `ACD-spot-2026-12-05|${mod}`);
  const checks = [];
  for (const s of sample) {
    const status = s.Status;
    const evidence = s.Evidence || '';
    const page = s['College page'] || '';
    const name = s['Plain-language story name'] || '';
    const note = s['Note / carry-over'] || '';
    let holds = false;
    let detail = '';

    if (status === 'Partial' || status === 'HELD' || status === 'Not built') {
      // Partial is honest if note names a real gap
      holds = /Partial|Mongo|in-memory|no module-owned|no \/college|behaviour gap|College UI|ConcurrentHashMap|not verified|carry-over/i.test(
        note + ' ' + evidence
      );
      detail = holds
        ? 'Partial/HELD label matches a named gap in note/evidence'
        : 'Partial/HELD without clear gap naming';
    } else if (status === 'Screen-ready') {
      const hints = PAGE_HINTS[mod] || [];
      const pageOk = hints.some((h) => page.includes(h) || evidence.toLowerCase().includes(h.replace(/^\//, '')));
      // Non-UI technical concerns are an upper-bound signal if labeled Screen-ready
      const nonUi =
        /encrypt|disaster recovery|distributed tracing|SLO|TTL|idempoten|HMAC|gateway isolation|exactly-once|ObjectId|MongoDB/i.test(
          name + ' ' + note
        );
      holds = pageOk && !nonUi && !/MongoDB wording left|behaviour gap/i.test(note);
      detail = holds
        ? `Screen-ready: college page listed (${page || 'in evidence'})`
        : `Screen-ready weak: page='${page}' may not cover AC for "${name}"${nonUi ? ' (technical/non-UI concern)' : ''}`;
    } else if (status === 'API-ready') {
      holds = /Test|Repository|Gateway|\/api\/|Postgres|Controller|service/i.test(evidence);
      detail = holds
        ? 'API-ready: evidence names test/repo/gateway/API'
        : `API-ready weak: evidence '${evidence.slice(0, 80)}' may not cover "${name}"`;
    } else if (status === 'Test-verified (technical story)') {
      holds = /Test/i.test(evidence);
      detail = holds ? 'Test-verified: named test present' : 'Test-verified but no Test in evidence';
    } else if (status === 'Demo-verified') {
      holds = /demo|headed|DEMO\.md|webm/i.test(evidence + note);
      detail = holds ? 'Demo evidence named' : 'Demo-verified without demo artefact';
    } else {
      detail = `Unknown status ${status}`;
    }

    checks.push({
      storyId: s['Story ID'],
      name,
      status,
      holds,
      detail,
      evidence: evidence.slice(0, 160),
    });
  }
  const hits = checks.filter((c) => c.holds).length;
  results.modules[mod] = {
    hitRate: `${hits}/5`,
    hits,
    upperBound: hits < 4,
    sample: checks,
  };
}

fs.writeFileSync(path.join(root, 'docs/reports/_acd_spot_check.json'), JSON.stringify(results, null, 2));
console.log(JSON.stringify({ method: results.method, hitRates: Object.fromEntries(Object.entries(results.modules).map(([k, v]) => [k, { hitRate: v.hitRate, upperBound: v.upperBound }])) }, null, 2));
