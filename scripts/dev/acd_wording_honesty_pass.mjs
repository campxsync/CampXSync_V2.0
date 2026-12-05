/**
 * Honesty pass after bulk Mongo→PG reword:
 * - Demote ACD-01 stories whose domain data is still ConcurrentHashMap / missing tables
 * - Restore Mongo wording on those rows
 * - Fix verified department association wording
 * - Refresh change log rows for demotions
 * - Does not re-touch in-memory modules (02/07/08/09)
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');

/** ACD-01 stories that must stay Partial: satellite data is in-memory or table absent */
const ACD01_DEMOTE = {
  'ACD-01-US-012': 'course_catalog projection is ConcurrentHashMap in CourseDomainService; no acd.course_catalog table',
  'ACD-01-US-028': 'accreditation records are ConcurrentHashMap in CourseDomainService; not PostgresCourseRepository',
  'ACD-01-US-032': 'course–subject mapping not verified in PostgresCourseRepository (subject_course_map unused by ACD-01 service)',
  'ACD-01-US-034': 'batch offerings are ConcurrentHashMap in CourseDomainService; acd.course_offerings not used by this service path',
  'ACD-01-US-037': 'attendance policies are ConcurrentHashMap in CourseDomainService',
  'ACD-01-US-038': 'evaluation policies are ConcurrentHashMap in CourseDomainService',
  'ACD-01-US-040': 'course documents are ConcurrentHashMap in CourseDomainService',
  'ACD-01-US-045': 'no acd.course_archive table; archive-as-separate-collection not implemented',
  'ACD-01-US-054': 'idempotency records are ConcurrentHashMap in CourseDomainService',
  'ACD-01-US-058': 'append-only course_history not verified as a PostgreSQL table in ACD-01 repository',
};

/** Keep API-ready after wording (verified PG behaviour) */
const ACD01_KEEP = new Set(['ACD-01-US-025', 'ACD-01-US-043', 'ACD-01-US-064']);

const titleToId = {
  'Maintain the course_catalog projection on publish/update': 'ACD-01-US-012',
  'Associate a course with its owning department': 'ACD-01-US-025',
  'Record accreditation details for a course': 'ACD-01-US-028',
  'Map subjects to a course': 'ACD-01-US-032',
  'Record a course-batch offering': 'ACD-01-US-034',
  'Define an attendance policy for a course': 'ACD-01-US-037',
  'Define an evaluation/credit policy for a course': 'ACD-01-US-038',
  'Attach a document to a course': 'ACD-01-US-040',
  'Add tags/keywords to a course': 'ACD-01-US-043',
  'Archive a retired course into course_archive': 'ACD-01-US-045',
  'Guarantee exactly-once processing of retried academic commands': 'ACD-01-US-054',
  'Record an immutable, append-only history entry for every material change': 'ACD-01-US-058',
  'E2E: Create → Validate → Persist → Notify (full sequence)': 'ACD-01-US-064',
};

// --- 1) Restore Mongo wording on demoted ACD-01 story lines in CSV ---
const csvPath = path.join(root, 'docs/user-stories/ACD-01_Course_Management_User_Stories.csv');
let csv = fs.readFileSync(csvPath, 'utf8');

const demoteTitles = new Set(
  Object.entries(titleToId)
    .filter(([, id]) => ACD01_DEMOTE[id])
    .map(([t]) => t)
);

// Line-based: if a Story row title is demoted, restore Supabase PostgreSQL table(s) → MongoDB Collections
const lines = csv.split(/\n/);
const outLines = lines.map((line) => {
  if (!line.startsWith('"Story"')) return line;
  let hit = null;
  for (const t of demoteTitles) {
    if (line.includes(`"${t}"`) || line.includes(`,${t},`) || line.includes(`"${t}",`)) {
      hit = t;
      break;
    }
  }
  // CSV format: "Story","","Title",...
  if (!hit) {
    for (const t of demoteTitles) {
      if (line.includes(t)) {
        hit = t;
        break;
      }
    }
  }
  if (!hit) return line;
  return line
    .replace(/Supabase PostgreSQL table\(s\)/g, 'MongoDB Collections')
    .replace(/Supabase PostgreSQL/g, 'MongoDB')
    .replace(/embedded in Supabase PostgreSQL/g, 'embedded in MongoDB');
});

// Verified department association: replace bare "association collection" with column wording
let joined = outLines.join('\n');
joined = joined.replace(
  /dedicated association collection/gi,
  'department_id column on Supabase PostgreSQL table acd.courses'
);
joined = joined.replace(
  /dedicated course-to-department association collection/gi,
  'department_id column on Supabase PostgreSQL table acd.courses'
);
// Tags: verified in metadata JSONB
joined = joined.replace(
  /dedicated tags\/keywords collection per course/gi,
  'tags array in metadata JSONB on Supabase PostgreSQL table acd.courses'
);

fs.writeFileSync(csvPath, joined);

// --- 2) Demote reconciliation rows ---
const reconPath = path.join(root, 'docs/reports/ACD_RECONCILIATION.csv');
const recon = fs.readFileSync(reconPath, 'utf8').split(/\r?\n/);
const reconOut = [];
let demoted = 0;
for (const line of recon) {
  if (!line.trim()) {
    reconOut.push(line);
    continue;
  }
  let handled = false;
  for (const [sid, reason] of Object.entries(ACD01_DEMOTE)) {
    if (line.startsWith(sid + ',')) {
      let neu = line.replace(',API-ready,', ',Partial,');
      neu = neu.replace(
        /MongoDB wording reworded to Supabase PostgreSQL where verified; API-ready \(no module college page — not required for this backend story\)\./g,
        `Partial: MongoDB wording left (behaviour gap — ${reason}).`
      );
      // If already Partial somehow
      if (!neu.includes(',Partial,')) {
        neu = neu.replace(/,(Demo-verified|Screen-ready|API-ready|Test-verified \(technical story\)|HELD|Not built),/, ',Partial,');
      }
      reconOut.push(neu);
      demoted++;
      handled = true;
      break;
    }
  }
  if (!handled) reconOut.push(line);
}
fs.writeFileSync(reconPath, reconOut.join('\n') + (reconOut[reconOut.length - 1] === '' ? '' : '\n'));

// --- 3) Patch change log ---
const logPath = path.join(root, 'docs/reports/ACD_WORDING_CHANGE_LOG.csv');
const logLines = fs.readFileSync(logPath, 'utf8').split(/\r?\n/);
const header = logLines[0];
const body = [];
const demoteTitleSet = new Set(Object.keys(titleToId).filter((t) => ACD01_DEMOTE[titleToId[t]]));

for (let i = 1; i < logLines.length; i++) {
  const line = logLines[i];
  if (!line.trim()) continue;
  // Match by story title in first field
  let demotedRow = null;
  for (const t of demoteTitleSet) {
    if (line.includes(`"${t}"`) || line.startsWith(`"${t}"`)) {
      demotedRow = t;
      break;
    }
  }
  if (demotedRow) {
    const id = titleToId[demotedRow];
    const reason = ACD01_DEMOTE[id];
    const esc = (s) => `"${String(s).replace(/"/g, '""')}"`;
    body.push(
      [
        id,
        demotedRow,
        'ACD-01',
        'MongoDB Collections (restored)',
        '(unchanged)',
        'CourseDomainService ConcurrentHashMap / missing table',
        '',
        'UNCHANGED',
        reason,
      ]
        .map(esc)
        .join(',')
    );
  } else {
    // Upgrade ACD-01 keep rows with real IDs and better phrases
    let upgraded = false;
    for (const [t, id] of Object.entries(titleToId)) {
      if (!ACD01_KEEP.has(id)) continue;
      if (line.includes(`"${t}"`)) {
        const esc = (s) => `"${String(s).replace(/"/g, '""')}"`;
        let oldP = 'MongoDB Collections';
        let newP = 'Supabase PostgreSQL';
        let evid = 'PostgresCourseRepository; acd.courses';
        let confirm = '';
        if (id === 'ACD-01-US-025') {
          oldP = 'dedicated association collection';
          newP = 'department_id column on Supabase PostgreSQL table acd.courses';
        } else if (id === 'ACD-01-US-043') {
          oldP = 'MongoDB Collections / tags collection';
          newP = 'tags in metadata JSONB on acd.courses';
        } else if (id === 'ACD-01-US-064') {
          oldP = 'MongoDB';
          newP = 'Supabase PostgreSQL';
        }
        body.push(
          [id, t, 'ACD-01', oldP, newP, evid, confirm, 'REWORDED', '']
            .map(esc)
            .join(',')
        );
        upgraded = true;
        break;
      }
    }
    if (!upgraded) body.push(line);
  }
}

// Append honesty note rows for demotions already counted
fs.writeFileSync(logPath, header + '\n' + body.join('\n') + '\n');

const summary = {
  demotedCount: demoted,
  demotedIds: Object.keys(ACD01_DEMOTE),
  keptIds: [...ACD01_KEEP],
};
fs.writeFileSync(path.join(root, 'docs/reports/_acd_honesty_summary.json'), JSON.stringify(summary, null, 2));
console.log(JSON.stringify(summary, null, 2));
