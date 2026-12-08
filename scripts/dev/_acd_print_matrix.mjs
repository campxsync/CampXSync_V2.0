import fs from 'fs';

const r = JSON.parse(fs.readFileSync('docs/reports/_acd_spot_check.json', 'utf8'));
for (const m of ['ACD-07', 'ACD-08', 'ACD-10']) {
  console.log('==' + m + '==');
  for (const s of r.modules[m].sample) {
    console.log((s.holds ? 'OK' : 'FAIL'), s.storyId, s.status, '|', s.detail);
  }
}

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
  return rows.slice(1).filter((r) => r.some((x) => x && String(x).trim())).map((r) => {
    const o = {};
    header.forEach((h, idx) => {
      o[h] = r[idx] ?? '';
    });
    return o;
  });
}

const data = parseCsv(fs.readFileSync('docs/reports/ACD_RECONCILIATION.csv', 'utf8'));
const overall = {};
for (const x of data) overall[x.Status] = (overall[x.Status] || 0) + 1;
console.log('OVERALL', overall);
const mods = [...new Set(data.map((r) => r.Module))].sort();
for (const mod of mods) {
  const g = data.filter((r) => r.Module === mod);
  const c = {};
  for (const x of g) c[x.Status] = (c[x.Status] || 0) + 1;
  console.log(mod, JSON.stringify(c), 'total', g.length);
}
