/**
 * DEV-only HOD (R08) seed driver — idempotent upsert or --rollback.
 * Applies scripts/dev/cadm_hod_r08_seed.sql (or _rollback.sql) via CAMPX_JDBC_URL / DATABASE_URL.
 * Never creates Auth users; never prints passwords; DEV ref only.
 *
 *   node scripts/dev/cadm_hod_r08_seed.mjs
 *   node scripts/dev/cadm_hod_r08_seed.mjs --rollback
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const require = createRequire(path.join(root, 'frontend/package.json'));
function loadEnv(rel) {
  const p = path.join(root, rel);
  if (!fs.existsSync(p)) return;
  for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (m && !process.env[m[1]]) process.env[m[1]] = m[2].replace(/^['"]|['"]$/g, '');
  }
}
loadEnv('.env.audit');
loadEnv('.env.local');
loadEnv('frontend/.env.local');

const rollback = process.argv.includes('--rollback');
const sqlFile = path.join(
  root,
  'scripts/dev',
  rollback ? 'cadm_hod_r08_seed_rollback.sql' : 'cadm_hod_r08_seed.sql'
);
const ledgerPath = path.join(root, 'docs/reports/HOD_R08_SEED_LEDGER.json');
const URL = process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL || '';
const jdbc =
  process.env.CAMPX_JDBC_URL ||
  process.env.DATABASE_URL ||
  process.env.SUPABASE_DB_URL ||
  '';

if (!String(URL).includes('azulbaxszsqxymqmlwfe') && !String(jdbc).includes('azulbaxszsqxymqmlwfe')) {
  console.error('STOP: DEV supabase target missing (azulbaxszsqxymqmlwfe)');
  process.exit(2);
}
if (!jdbc) {
  console.error('STOP: Set CAMPX_JDBC_URL or DATABASE_URL to run SQL seed (service role JDBC).');
  console.error('SQL files ready:', path.relative(root, sqlFile));
  process.exit(2);
}

function jdbcToPg(url) {
  // jdbc:postgresql://host:5432/db?user=...&password=...
  if (url.startsWith('postgres://') || url.startsWith('postgresql://')) return url;
  const m = url.match(/^jdbc:postgresql:\/\/([^?]+)(?:\?(.*))?$/);
  if (!m) return url;
  const hostPath = m[1];
  const qs = new URLSearchParams(m[2] || '');
  const user = qs.get('user') || qs.get('username');
  const password = qs.get('password');
  qs.delete('user');
  qs.delete('username');
  qs.delete('password');
  const auth = user ? `${encodeURIComponent(user)}:${encodeURIComponent(password || '')}@` : '';
  const rest = qs.toString();
  return `postgresql://${auth}${hostPath}${rest ? '?' + rest : ''}`;
}

let pg;
try {
  pg = require('pg');
} catch {
  console.error('STOP: pg package not found (expected via frontend/node_modules)');
  process.exit(2);
}

const sql = fs.readFileSync(sqlFile, 'utf8');
const client = new pg.Client({ connectionString: jdbcToPg(jdbc), ssl: { rejectUnauthorized: false } });
await client.connect();
try {
  await client.query(sql);
  const verify = await client.query(
    `SELECT d.id::text AS dept_id, d.code, d.head_employee_id::text, up.id::text AS profile_id, up.preferences
     FROM core.departments d
     JOIN hrm.employees e ON e.id = d.head_employee_id AND e.deleted_at IS NULL
     JOIN iam.user_profiles up ON up.person_id = e.person_id AND up.deleted_at IS NULL
     WHERE d.id = 'c08a0000-0000-4000-8000-0000000000d1' AND d.deleted_at IS NULL`
  );
  const ledger = {
    at: new Date().toISOString(),
    mode: rollback ? 'rollback' : 'upsert',
    sqlFile: path.relative(root, sqlFile),
    verifyRows: verify.rows,
    syntheticMarker: { campx_synthetic: true, seed: 'cadm_hod_r08' },
  };
  fs.mkdirSync(path.dirname(ledgerPath), { recursive: true });
  fs.writeFileSync(ledgerPath, JSON.stringify(ledger, null, 2) + '\n');
  console.log(rollback ? 'HOD R08 rollback applied' : 'HOD R08 seed upsert applied');
  console.log('  verifyRows:', verify.rows.length);
  console.log('  ledger:', path.relative(root, ledgerPath));
} finally {
  await client.end();
}
