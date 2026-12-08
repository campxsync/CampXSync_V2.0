import fs from 'fs';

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
  return rows.slice(1).map((r) => {
    const o = {};
    h.forEach((x, idx) => {
      o[x] = r[idx] || '';
    });
    return o;
  });
}

const data = parseCsv(fs.readFileSync('docs/reports/ACD_RECONCILIATION.csv', 'utf8'));
const ids = [
  'ACD07-US-028',
  'ACD07-US-047',
  'ACD07-US-018',
  'ACD08-US-017',
  'ACD08-US-051',
  'ACD08-US-038',
  'ACD08-US-016',
  'ACD08-US-046',
  'ACD10-US-036',
  'ACD10-US-057',
];
for (const id of ids) {
  const r = data.find((x) => x['Story ID'] === id);
  console.log(id, '|', (r?.['Note / carry-over'] || '').slice(0, 220));
}
