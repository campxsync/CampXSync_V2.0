import fs from 'fs';

const p = 'docs/user-stories/CampXSync_CADM-02_User_Stories.csv';
let t = fs.readFileSync(p, 'utf8');
const updates = {
  'CADM-02-US-006':
    'completed — Wave A Stitch runtime screenshots evidence/wave_a/stitch; tsc clean',
  'CADM-02-US-016':
    'completed — Wave A R05 headed + Stitch S02; prior R04/R31 headed',
  'CADM-02-US-017':
    'completed — Wave A R05 headed + Stitch S03; prior R04 headed',
  'CADM-02-US-020': 'completed — prior headed + Wave A Stitch S04',
  'CADM-02-US-021': 'completed — prior headed + Wave A Stitch S04 journey',
  'CADM-02-US-022': 'completed — prior headed + Wave A Stitch S03',
  'CADM-02-US-023':
    'partially completed — Auth ban_duration implemented; capture headed PASS; session revoke NOT_SUPPORTED; live Auth opt-in open',
  'CADM-02-US-024':
    'partially completed — Auth unban implemented; capture headed PASS; session revoke NOT_SUPPORTED; live Auth opt-in open',
  'CADM-02-US-026':
    'partially completed — units + self + Wave A R31/R03 films; last-admin/peer/other-college action films still thin',
  'CADM-02-US-027': 'completed — prior headed + Wave A Stitch S07',
  'CADM-02-US-028':
    'partially completed — Wave A Auth/profile partial faults filmed; reconciliation OWNER-OPEN',
  'CADM-02-US-029': 'completed — prior headed + Wave A Stitch coverage',
  'CADM-02-US-030':
    'completed — prior headed + Wave A Stitch S08; R05 history hidden',
  'CADM-02-US-032':
    'partially completed — DEV fault film; live key revoke STOPPED pending owner (US032_LIVE_REVOKE_WAVE_A.md)',
  'CADM-02-US-033': 'completed — prior headed + Wave A Stitch coverage',
  'CADM-02-US-034': 'completed — prior headed + Wave A Stitch S06',
  'CADM-02-US-015':
    'partially completed — R04/R31/R03 + Wave A R05 headed; R08 still NOT VERIFIED; Stitch S01 in wave_a/stitch',
  'CADM-02-US-018':
    'partially completed — prior denials + Wave A R05 view; R08 still NOT VERIFIED',
  'CADM-02-US-019':
    'partially completed — Academic Modules NOT FOUND; interim dept_id; R08 not seeded (Wave A stop)',
};

for (const [id, status] of Object.entries(updates)) {
  const re = new RegExp('("' + id + '"(?:,"[^"]*"){10},)"[^"]*"');
  if (!re.test(t)) {
    console.log('MISS', id);
    continue;
  }
  t = t.replace(re, '$1"' + status + '"');
  console.log('OK', id);
}
fs.writeFileSync(p, t);
console.log('CSV updated');
