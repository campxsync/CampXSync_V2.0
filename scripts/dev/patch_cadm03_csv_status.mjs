import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const p = path.join(root, 'docs/user-stories/CampXSync_CADM-03_User_Stories.csv');

const status = {
  'CADM-03-US-001': 'completed',
  'CADM-03-US-002': 'completed',
  'CADM-03-US-003': 'completed',
  'CADM-03-US-004': 'completed',
  'CADM-03-US-005': 'completed',
  'CADM-03-US-006': 'completed',
  'CADM-03-US-007': 'completed',
  'CADM-03-US-008': 'partially completed',
  'CADM-03-US-009': 'partially completed',
  'CADM-03-US-010': 'completed',
  'CADM-03-US-011': 'completed',
  'CADM-03-US-012': 'completed',
  'CADM-03-US-013': 'partially completed',
  'CADM-03-US-014': 'completed',
  'CADM-03-US-015': 'completed',
  'CADM-03-US-016': 'completed',
  'CADM-03-US-017': 'completed',
  'CADM-03-US-018': 'completed',
  'CADM-03-US-019': 'completed',
  'CADM-03-US-020': 'completed',
  'CADM-03-US-021': 'completed',
  'CADM-03-US-022': 'completed',
  'CADM-03-US-023': 'partially completed',
  'CADM-03-US-024': 'completed',
  'CADM-03-US-025': 'completed',
  'CADM-03-US-026': 'completed',
  'CADM-03-US-027': 'completed',
  'CADM-03-US-028': 'partially completed',
  'CADM-03-US-029': 'partially completed',
  'CADM-03-US-030': 'partially completed',
  'CADM-03-US-031': 'completed',
  'CADM-03-US-032': 'completed',
  'CADM-03-US-033': 'partially completed',
  'CADM-03-US-034': 'HOLD',
  'CADM-03-US-035': 'HOLD',
  'CADM-03-US-036': 'HOLD',
  'CADM-03-US-037': 'HOLD',
  'CADM-03-US-038': 'HOLD',
  'CADM-03-US-039': 'completed',
  'CADM-03-US-040': 'completed',
  'CADM-03-US-041': 'partially completed',
  'CADM-03-US-042': 'completed',
};

const evidence = {
  'CADM-03-US-008': 'docs/cadm/cadm-03/evidence/S4_CLOSEOUT.md',
  'CADM-03-US-010': 'docs/cadm/cadm-03/PERSONA_MATRIX.md',
  'CADM-03-US-016': 'docs/cadm/cadm-03/evidence/s2/r28_forbidden.png',
  'CADM-03-US-027': 'docs/cadm/cadm-03/evidence/US027_SHARED_IAM.md',
  'CADM-03-US-039': 'docs/cadm/cadm-03/evidence/s4/DEMO.md',
  'CADM-03-US-041': 'docs/cadm/cadm-03/evidence/S4_CLOSEOUT.md',
  'CADM-03-US-042': 'docs/cadm/cadm-03/CARRY_OVER_REGISTER.md',
};

function splitCsv(line) {
  const parts = [];
  let cur = '';
  let inq = false;
  for (const ch of line) {
    if (ch === '"') {
      inq = !inq;
      cur += ch;
    } else if (ch === ',' && !inq) {
      parts.push(cur);
      cur = '';
    } else cur += ch;
  }
  parts.push(cur);
  return parts;
}

const lines = fs.readFileSync(p, 'utf8').split(/\r?\n/);
const out = lines.map((line, i) => {
  if (i === 0 || !line.trim()) return line;
  const id = line.match(/^([^,]+)/)?.[1];
  if (!id || !status[id]) return line;
  const parts = splitCsv(line);
  while (parts.length < 18) parts.push('');
  parts[16] = status[id];
  if (evidence[id]) parts[17] = evidence[id];
  return parts.join(',');
});
fs.writeFileSync(p, out.join('\n'));
console.log('patched', Object.keys(status).length, 'stories');