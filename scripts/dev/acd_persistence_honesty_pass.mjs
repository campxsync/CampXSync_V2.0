/**
 * Persistence honesty pass (docs/reports only).
 * Relabels in-memory create/update/read stories; fixes Screen-ready technical mislabels.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const reconPath = path.join(root, 'docs/reports/ACD_RECONCILIATION.csv');

function parseCsv(text) {
  const rows = [];
  let i = 0;
  let row = [];
  let cur = '';
  let q = false;
  while (i < text.length) {
    const c = text[i];
    if (q) {
      if (c === '"') {
        if (text[i + 1] === '"') {
          cur += '"';
          i += 2;
          continue;
        }
        q = false;
        i++;
        continue;
      }
      cur += c;
      i++;
      continue;
    }
    if (c === '"') {
      q = true;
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
  const h = rows[0];
  return {
    header: h,
    rows: rows.slice(1).filter((r) => r.some((x) => x && String(x).trim())).map((r) => {
      const o = {};
      h.forEach((x, idx) => {
        o[x] = r[idx] || '';
      });
      return o;
    }),
  };
}

function esc(s) {
  const t = String(s ?? '');
  if (/[",\n\r]/.test(t)) return `"${t.replace(/"/g, '""')}"`;
  return t;
}

function rowLine(header, row) {
  return header.map((h) => esc(row[h])).join(',');
}

/** ACD-01 stories proven by PostgresCourseRepository / PostgresCourseRepositoryTest */
const ACD01_PG_PROVEN = new Set([
  'ACD-01-US-001', // create
  'ACD-01-US-004', // update
  'ACD-01-US-005', // department validate
  'ACD-01-US-006', // credits > 0 (column on acd.courses)
  'ACD-01-US-007', // view detail
  'ACD-01-US-008', // credit info from course row
  'ACD-01-US-010', // search/list
  'ACD-01-US-025', // department_id
  'ACD-01-US-026', // reassign department
  'ACD-01-US-027', // list by department
  'ACD-01-US-043', // tags in metadata JSONB
  'ACD-01-US-044', // search by tag (list+filter)
  'ACD-01-US-047', // lifecycle status updateStatus
  'ACD-01-US-048', // invalid transitions (domain + status)
  'ACD-01-US-064', // E2E persist path
]);

const INMEM_MODULES = new Set(['ACD-02', 'ACD-07', 'ACD-08', 'ACD-09']);

function isStoredDataStory(name, id) {
  const n = name || '';
  // Technical / platform concerns — not durable domain CRUD
  if (
    /encrypt|disaster recovery|restore test|SLO-breaching|distributed tracing|operational metrics|bounded retry|exponential backoff|performance target|rate limit|circuit|OpenAPI|Definition of Done|scale stateless|correlated logs|structured logs|observab|health check|HMAC|gateway isolation|exactly-once processing of retried|poison events|dead-letter|MongoDB JSON Schema|fail closed where policy|retention policies applied to business and technical/i.test(
      n
    )
  ) {
    // still stored-data if clearly CRUD of domain entities
    if (!/create|update|retrieve|view|list|search|add |remove |delete|publish|archive|register|schedule|map |record |attach|assign|import|export|clone|submit|approve|reject|deactivate|activate|restore an|link |declare|query |browse|download|grant|version of|prerequisite|curriculum|course |subject|calendar|term|event|resource|assessment|component|outcome|holiday|syllabus|document|policy|offering|accreditation|tag|keyword|catalog|history for|history entry/i.test(n)) {
      return false;
    }
  }
  return /create|update|view |retrieve|get |list |search|add |remove |delete|publish|archive|register|schedule|map |record |attach|assign|import|export|clone|submit|approve|reject|deactivate|activate|restore|link |declare|query |browse|download|grant|fetch|edit |modify|persist|store |save |draft|version|prerequisite|curriculum|catalog|document|policy|offering|accreditation|tag|keyword|history|syllabus|term|event|holiday|resource|assessment|component|outcome|mapping|batch offering|attendance policy|evaluation/i.test(
    n
  );
}

function isTechnicalScreenReadyMislabel(name) {
  return /encrypt|disaster|post-restore|SLO-breaching|service-level|distributed tracing|operational metrics|bounded retry|exponential backoff|performance target|idempotent create|Classify,? encrypt|Classify and protect|Emit structured logs|Alert on reliability|Alert on SLO|Meet indexed read|Validate disaster|Recover from disaster|at rest and in transit|Expose operational metrics|Expose summary freshness/i.test(
    name || ''
  );
}

const { header, rows } = parseCsv(fs.readFileSync(reconPath, 'utf8'));
const before = {};
for (const r of rows) before[r.Status] = (before[r.Status] || 0) + 1;

const changed = [];
const techFixed = [];

for (const r of rows) {
  const mod = r.Module;
  const id = r['Story ID'];
  const name = r['Plain-language story name'] || '';
  const status = r.Status;
  const note = r['Note / carry-over'] || '';

  // Task 3: Screen-ready technical mislabels on ACD-04 / ACD-06
  if ((mod === 'ACD-04' || mod === 'ACD-06') && status === 'Screen-ready' && isTechnicalScreenReadyMislabel(name)) {
    // Prefer Partial — no encrypt/DR/SLO named tests found that prove the AC
    const evid = r.Evidence || '';
    const hasNamedTechTest =
      /Encrypt|Disaster|Slo|Retry|Idempotenc|Metrics|Tracing/i.test(evid) &&
      /Test\.java|Test\b/.test(evid);
    const newStatus = hasNamedTechTest ? 'Test-verified (technical story)' : 'Partial';
    const reason = hasNamedTechTest
      ? 'Technical story; named module test present.'
      : 'Partial: technical story (SLO/encrypt/DR/observability/idempotency/retry) wrongly Screen-ready; college page does not prove this acceptance criterion.';
    techFixed.push({ id, mod, name, from: status, to: newStatus });
    r.Status = newStatus;
    r['Note / carry-over'] = reason;
    changed.push({ id, mod, from: status, to: newStatus, reason: 'tech-screen-ready-fix' });
    continue;
  }

  // Task 2: in-memory modules — demote API-ready stored-data stories
  if (INMEM_MODULES.has(mod) && status === 'API-ready' && isStoredDataStory(name, id)) {
    r.Status = 'Partial';
    r['Note / carry-over'] =
      'in-memory only, not persisted; ' + (note.includes('in-memory') ? '' : note).trim();
    if (!r['Note / carry-over'].endsWith('.')) r['Note / carry-over'] += '.';
    changed.push({ id, mod, from: 'API-ready', to: 'Partial', reason: 'in-memory only, not persisted' });
    continue;
  }

  // Append in-memory reason to existing Partial create/update/read on in-memory modules
  if (INMEM_MODULES.has(mod) && status === 'Partial' && isStoredDataStory(name, id)) {
    if (!/in-memory only, not persisted/i.test(note)) {
      r['Note / carry-over'] = ('in-memory only, not persisted; ' + note).trim();
      changed.push({ id, mod, from: 'Partial', to: 'Partial', reason: 'note-append-in-memory' });
    }
    continue;
  }

  // ACD-01 hybrid: demote API-ready stored-data not proven by PostgresCourseRepositoryTest
  if (mod === 'ACD-01' && status === 'API-ready' && isStoredDataStory(name, id) && !ACD01_PG_PROVEN.has(id)) {
    r.Status = 'Partial';
    r['Note / carry-over'] =
      'in-memory only, not persisted (CourseDomainService ConcurrentHashMap / not in PostgresCourseRepository); prior note: ' +
      note;
    changed.push({ id, mod, from: 'API-ready', to: 'Partial', reason: 'in-memory only, not persisted' });
    continue;
  }

  // Strengthen ACD-01 PG-proven notes
  if (mod === 'ACD-01' && ACD01_PG_PROVEN.has(id) && status === 'API-ready') {
    if (!/PostgresCourseRepositoryTest/i.test(r.Evidence || '')) {
      r.Evidence = (r.Evidence || '') + '; PostgresCourseRepositoryTest (create/retrieve/list/update)';
    }
  }
}

const after = {};
for (const r of rows) after[r.Status] = (after[r.Status] || 0) + 1;

const perModule = {};
for (const r of rows) {
  if (!perModule[r.Module]) perModule[r.Module] = {};
  perModule[r.Module][r.Status] = (perModule[r.Module][r.Status] || 0) + 1;
}

const out = [header.join(',')].concat(rows.map((r) => rowLine(header, r))).join('\n') + '\n';
fs.writeFileSync(reconPath, out);

const summary = {
  before,
  after,
  perModule,
  demotedToPartial: changed.filter((c) => c.to === 'Partial' && c.from === 'API-ready').length,
  noteAppends: changed.filter((c) => c.reason === 'note-append-in-memory').length,
  techFixed,
  changedSample: changed.filter((c) => c.from !== c.to).slice(0, 40),
  acd01KeptPg: [...ACD01_PG_PROVEN],
};
fs.writeFileSync(path.join(root, 'docs/reports/_acd_persistence_honesty_summary.json'), JSON.stringify(summary, null, 2));
console.log(JSON.stringify(summary, null, 2));
