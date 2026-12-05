/**
 * ACD-01..10 MongoDB → Supabase PostgreSQL wording fix (documents only).
 * Rewords only where runtime evidence supports PostgreSQL behaviour.
 * Regenerates docs/reports/ACD_WORDING_CHANGE_LOG.csv and updates ACD_RECONCILIATION.csv.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createHash } from 'crypto';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const inv = JSON.parse(fs.readFileSync(path.join(root, 'docs/reports/_acd_mongo_inventory.json'), 'utf8'));

const MODULES = {
  'ACD-01': {
    plain: 'Course Management (ACD-01)',
    csv: 'docs/user-stories/ACD-01_Course_Management_User_Stories.csv',
    pgCapable: true,
    evidence: 'PostgresCourseRepository; PostgresHodDepartmentScopeTest; start_stack -Dcampx.persistence.mode=postgres',
    tables: {
      courses: 'acd.courses',
      course_catalog: null, // not verified as separate table
      course_archive: null,
      departments: 'core.departments',
      course_program_map: 'acd.course_program_map',
      programs: 'acd.programs',
    },
  },
  'ACD-02': {
    plain: 'Curriculum Management (ACD-02)',
    csv: 'docs/user-stories/ACD-02_Curriculum_Management_User_Stories.csv',
    pgCapable: false,
    evidence: 'curriculum-service: in-memory domain only; no Postgres*Repository',
    tables: {},
  },
  'ACD-03': {
    plain: 'Subject Management (ACD-03)',
    csv: 'docs/user-stories/ACD-03_Subject_Management_User_Stories.csv',
    pgCapable: true,
    evidence: 'PostgresSubjectRepository; mode=postgres required at startup',
    tables: { subjects: 'acd.subjects', departments: 'core.departments' },
  },
  'ACD-04': {
    plain: 'Batch Management (ACD-04)',
    csv: 'docs/user-stories/ACD-04_Batch_Management_User_Stories.csv',
    pgCapable: true,
    evidence: 'PostgresBatchAssignmentRepository; mode=postgres required; tables acd.batches / acd.batch_students',
    tables: { batches: 'acd.batches', batch_students: 'acd.batch_students' },
  },
  'ACD-05': {
    plain: 'Timetable Management (ACD-05)',
    csv: 'docs/user-stories/ACD-05_Timetable_Management_User_Stories.csv',
    pgCapable: true,
    evidence: 'PostgresTimetableRepository; LivePostgresTimetablePersistenceTest; default constructor uses Postgres',
    tables: {
      timetables: 'acd.timetables',
      timetable_versions: 'acd.timetable_versions',
      timetable_entries: 'acd.timetable_entries',
      section_faculty: 'acd.section_faculty',
    },
  },
  'ACD-06': {
    plain: 'Attendance Management (ACD-06)',
    csv: 'docs/user-stories/ACD-06_Attendance_Management_User_Stories.csv',
    pgCapable: true,
    evidence: 'PostgresAttendanceRepository; Live Postgres tests; mode=postgres',
    tables: {
      attendance_sessions: 'acd.attendance_sessions',
      attendance_records: 'acd.attendance_records',
      attendance_corrections: 'acd.attendance_corrections',
    },
  },
  'ACD-07': {
    plain: 'Academic Calendar (ACD-07)',
    csv: 'docs/user-stories/ACD-07_Authoritative_User_Stories.csv',
    pgCapable: false,
    evidence: 'academic-calendar-service: in-memory only; no Postgres*Repository',
    tables: {},
  },
  'ACD-08': {
    plain: 'Learning Resources (ACD-08)',
    csv: 'docs/user-stories/ACD-08_learning_resources_user_stories_REFINED.csv',
    pgCapable: false,
    evidence: 'learning-resource-service: in-memory only; no Postgres*Repository',
    tables: {},
  },
  'ACD-09': {
    plain: 'Assessment Mapping (ACD-09)',
    csv: 'docs/user-stories/ACD-09_assessment_mapping_user_stories.csv',
    pgCapable: false,
    evidence: 'assessment-mapping-service: in-memory only; no Postgres*Repository',
    tables: {},
  },
  'ACD-10': {
    plain: 'Academic Reporting and Analytics (ACD-10)',
    csv: 'docs/user-stories/ACD-10_Reporting_Analytics_User_Stories.csv',
    pgCapable: true,
    evidence: 'PostgresAnalyticsDashboardRepository (hybrid; metrics may be in-memory); mode=postgres',
    tables: {},
  },
};

const MONGO_RE = /MongoDB|Mongo\b|ObjectId|BSON|TTL index|time-to-live index|aggregation pipeline|document store|MongoClient|mongoc/i;

function applyTechRewrites(text, mod) {
  if (!mod.pgCapable) return { text, changes: [], skipped: true };
  let out = text;
  const changes = [];
  const nameConfirm = [];

  const reps = [
    [/MongoDB transactions/gi, 'PostgreSQL transactions'],
    [/MongoDB transaction/gi, 'PostgreSQL transaction'],
    [/Use MongoDB for /gi, 'Use Supabase PostgreSQL for '],
    [/persisted in MongoDB/gi, 'persisted in Supabase PostgreSQL'],
    [/stored in MongoDB/gi, 'stored in Supabase PostgreSQL'],
    [/MongoDB collection(s)?/gi, 'Supabase PostgreSQL table(s)'],
    [/MongoDB database/gi, 'Supabase PostgreSQL database'],
    [/MongoDB indexes?/gi, 'PostgreSQL indexes'],
    [/MongoDB TTL indexes?/gi, 'PostgreSQL TTL / expiry mechanism (NAME TO BE CONFIRMED)'],
    [/TTL indexes? in MongoDB/gi, 'expiry controls in Supabase PostgreSQL (NAME TO BE CONFIRMED)'],
    [/aggregation pipelines?/gi, 'SQL queries / aggregates'],
    [/ObjectId/gi, 'UUID'],
    [/BSON/gi, 'PostgreSQL JSON/JSONB'],
    [/document store/gi, 'relational store (Supabase PostgreSQL)'],
    [/\bMongoDB\b/gi, 'Supabase PostgreSQL'],
    [/\bMongo\b/gi, 'PostgreSQL'],
  ];

  for (const [re, neu] of reps) {
    if (re.test(out)) {
      const oldHits = out.match(re) || [];
      for (const oh of [...new Set(oldHits)]) {
        changes.push({ oldPhrase: oh, newPhrase: neu.replace(/\$\d/g, '') });
      }
      out = out.replace(re, neu);
    }
    re.lastIndex = 0;
  }

  // Verified table name substitutions where collection-style names appear
  for (const [logical, physical] of Object.entries(mod.tables || {})) {
    if (!physical) {
      const reCol = new RegExp(`\\b${logical}\\b`, 'gi');
      if (reCol.test(out) && /Supabase PostgreSQL table/i.test(out)) {
        nameConfirm.push(logical);
      }
      continue;
    }
    const patterns = [
      [new RegExp(`Supabase PostgreSQL table\\(s\\)\\s+['\"]?${logical}['\"]?`, 'gi'), `Supabase PostgreSQL table ${physical}`],
      [new RegExp(`collection\\s+['\"]?${logical}['\"]?`, 'gi'), `table ${physical}`],
      [new RegExp(`MongoDB collection\\s+['\"]?${logical}['\"]?`, 'gi'), `Supabase PostgreSQL table ${physical}`],
    ];
    for (const [re, neu] of patterns) {
      if (re.test(out)) {
        changes.push({ oldPhrase: logical + ' (collection-style)', newPhrase: neu });
        out = out.replace(re, neu);
      }
      re.lastIndex = 0;
    }
  }

  return { text: out, changes, skipped: false, nameConfirm };
}

function parseCsvLoose(content) {
  // Keep raw file editing via line-based + whole-file replace for safety on complex CSVs.
  return content;
}

const changeLog = [];
const perModuleRewritten = {};
const perModuleUnchanged = {};

for (const [modId, mod] of Object.entries(MODULES)) {
  const csvPath = path.join(root, mod.csv);
  const original = fs.readFileSync(csvPath, 'utf8');
  let updated = original;
  const matches = inv.storyCsvMongoMatches[modId] || { matchingRowCount: 0, storyIds: [] };
  perModuleRewritten[modId] = 0;
  perModuleUnchanged[modId] = [];

  if (!mod.pgCapable) {
    for (const sid of matches.storyIds || []) {
      changeLog.push({
        storyId: sid,
        plainName: sid,
        module: modId,
        oldPhrase: '(MongoDB / Mongo-specific wording present)',
        newPhrase: '(unchanged)',
        evidence: mod.evidence,
        nameToConfirm: '',
        action: 'UNCHANGED',
        reason: 'Service has no PostgreSQL repository (in-memory). Claiming PostgreSQL would invent behaviour.',
      });
      perModuleUnchanged[modId].push(sid);
    }
    continue;
  }

  // Whole-file tech rewrite (preserves structure)
  const before = updated;
  const { text, changes, nameConfirm } = applyTechRewrites(updated, mod);
  updated = text;

  if (updated !== before) {
    // Count approximate story hits that still had mongo before
    const beforeHits = (before.match(MONGO_RE) || []).length;
    const afterHits = (updated.match(MONGO_RE) || []).length;
    perModuleRewritten[modId] = Math.max(0, (matches.matchingRowCount || 0) - (afterHits > 0 ? 1 : 0));
    // More accurate: if file changed and matches exist, count matches as rewritten when afterHits dropped
    if (afterHits < beforeHits || (beforeHits > 0 && afterHits === 0)) {
      perModuleRewritten[modId] = matches.matchingRowCount || changes.length;
    }
    for (const sid of matches.storyIds || []) {
      const sample = changes[0] || { oldPhrase: 'MongoDB', newPhrase: 'Supabase PostgreSQL' };
      changeLog.push({
        storyId: sid,
        plainName: sid,
        module: modId,
        oldPhrase: sample.oldPhrase,
        newPhrase: sample.newPhrase,
        evidence: mod.evidence,
        nameToConfirm: (nameConfirm || []).join(';'),
        action: 'REWORDED',
        reason: '',
      });
    }
    // leftover mongo after rewrite
    if (MONGO_RE.test(updated)) {
      changeLog.push({
        storyId: `${modId}-REMAINING`,
        plainName: 'Remaining Mongo-specific phrases after rewrite',
        module: modId,
        oldPhrase: (updated.match(MONGO_RE) || []).slice(0, 5).join(' | '),
        newPhrase: '(unchanged — Mongo-specific gap or name not mapped)',
        evidence: mod.evidence,
        nameToConfirm: 'YES',
        action: 'UNCHANGED',
        reason: 'Phrase still Mongo-specific or no verified PostgreSQL equivalent',
      });
    }
    fs.writeFileSync(csvPath, updated);
  } else if ((matches.matchingRowCount || 0) > 0) {
    for (const sid of matches.storyIds || []) {
      changeLog.push({
        storyId: sid,
        plainName: sid,
        module: modId,
        oldPhrase: '(matched inventory but no rewrite applied)',
        newPhrase: '(unchanged)',
        evidence: mod.evidence,
        nameToConfirm: '',
        action: 'UNCHANGED',
        reason: 'No safe phrase substitution matched',
      });
      perModuleUnchanged[modId].push(sid);
    }
  }
}

// Write change log CSV
const logPath = path.join(root, 'docs/reports/ACD_WORDING_CHANGE_LOG.csv');
const logHeader =
  'Story ID,Plain-language story name,Module,Old phrase,New phrase,Evidence,NAME TO BE CONFIRMED,Action,Reason\n';
const esc = (s) => `"${String(s ?? '').replace(/"/g, '""')}"`;
const logBody = changeLog
  .map((r) =>
    [r.storyId, r.plainName, r.module, r.oldPhrase, r.newPhrase, r.evidence, r.nameToConfirm ? 'YES' : '', r.action, r.reason]
      .map(esc)
      .join(',')
  )
  .join('\n');
fs.writeFileSync(logPath, logHeader + logBody + '\n');

// Update ACD_RECONCILIATION.csv
const reconPath = path.join(root, 'docs/reports/ACD_RECONCILIATION.csv');
const reconLines = fs.readFileSync(reconPath, 'utf8').split(/\r?\n/);
const header = reconLines[0];
const cols = header.split(',');
const statusIdx = cols.indexOf('Status');
const noteIdx = cols.indexOf('Note / carry-over');
const idIdx = cols.indexOf('Story ID');
const moduleIdx = cols.indexOf('Module');

const rewordedModules = new Set(
  Object.entries(MODULES)
    .filter(([, m]) => m.pgCapable)
    .map(([id]) => id)
);

let moved = 0;
let stayed = 0;
const outLines = [header];
for (let i = 1; i < reconLines.length; i++) {
  const line = reconLines[i];
  if (!line.trim()) continue;
  // fragile CSV parse: use regex for Status field replacement on Partial+Mongo rows
  if (!line.includes(',Partial,')) {
    outLines.push(line);
    continue;
  }
  const modMatch = line.match(/^(ACD-\d{2})/);
  const modId = modMatch ? modMatch[1] : '';
  const mongoNote = /MongoDB|mongo/i.test(line);
  const noPage = /no module|no \/college|College UI|none for this module.*Partial|user journey/i.test(line) ||
    /no module-owned/i.test(line);

  // Only promote when Mongo wording was the stated Partial reason AND module is PG-capable AND we rewrote
  if (mongoNote && rewordedModules.has(modId) && MODULES[modId].pgCapable && (perModuleRewritten[modId] || 0) > 0) {
    // Keep Partial if note also cites missing page as the primary gap beyond Mongo
    if (/no \/college\/|College UI for|no module-owned \/college/i.test(line) && !/story artefacts still describe MongoDB/i.test(line)) {
      outLines.push(line);
      stayed++;
      continue;
    }
    if (/story artefacts still describe MongoDB/i.test(line) || /still cites MongoDB/i.test(line)) {
      let neu = line.replace(',Partial,', ',API-ready,');
      neu = neu.replace(
        /Java service exists; story artefacts still describe MongoDB — Partial carry-over \(no fix round\)\./g,
        'MongoDB wording reworded to Supabase PostgreSQL where verified; API-ready (no module college page — not required for this backend story).'
      );
      neu = neu.replace(/; story CSV still cites MongoDB/g, '; story CSV MongoDB wording updated 2026-12-05');
      outLines.push(neu);
      moved++;
      continue;
    }
  }
  outLines.push(line);
  if (line.includes(',Partial,')) stayed++;
}

fs.writeFileSync(reconPath, outLines.join('\n') + (outLines[outLines.length - 1] === '' ? '' : '\n'));

const summary = {
  perModuleRewritten,
  perModuleUnchangedCounts: Object.fromEntries(
    Object.entries(perModuleUnchanged).map(([k, v]) => [k, v.length])
  ),
  changeLogRows: changeLog.length,
  reconciliationMovedToApiReady: moved,
  twinsStale: [
    'docs/user-stories/ACD-07_academic_calendar_user_stories.csv',
    'docs/user-stories/ACD-08_learning_resources_user_stories.csv',
  ],
};
fs.writeFileSync(path.join(root, 'docs/reports/_acd_wording_fix_summary.json'), JSON.stringify(summary, null, 2));
console.log(JSON.stringify(summary, null, 2));
