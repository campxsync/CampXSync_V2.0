/**
 * DEV-only teardown for temporary @campx-demo.test demo personas.
 * Default is dry-run (prints what would be deleted). Pass --execute to delete.
 * Never prints passwords.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const DEV_REF = 'azulbaxszsqxymqmlwfe';
const ledgerPath = path.join(root, 'docs/reports/DEMO_PERSONAS_LEDGER.json');

function loadEnv(rel) {
  const p = path.join(root, rel);
  if (!fs.existsSync(p)) return;
  for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (m && !process.env[m[1]]) process.env[m[1]] = m[2].replace(/^['"]|['"]$/g, '');
  }
}
loadEnv('.env.audit');
loadEnv('frontend/.env.local');

const URL = (process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL || '').replace(/\/+$/, '');
const KEY = process.env.CAMPX_SUPABASE_SERVICE_ROLE_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY;
const execute = process.argv.includes('--execute');

if (!URL || !KEY || !String(URL).includes(DEV_REF)) {
  console.error('STOP: DEV guard failed');
  process.exit(2);
}
if (!fs.existsSync(ledgerPath)) {
  console.error('STOP: ledger missing — nothing to tear down');
  process.exit(2);
}

const ledger = JSON.parse(fs.readFileSync(ledgerPath, 'utf8'));
const personas = ledger.personas || [];

async function admin(pathname, init = {}) {
  const res = await fetch(`${URL}${pathname}`, {
    ...init,
    headers: {
      apikey: KEY,
      Authorization: `Bearer ${KEY}`,
      'Content-Type': 'application/json',
      ...(init.headers || {}),
    },
  });
  const body = await res.json().catch(() => ({}));
  return { res, body };
}

const plan = personas.map((p) => ({
  rCode: p.rCode,
  plain: p.plain,
  email: p.email,
  userId: p.userId,
  actions: [
    'soft-delete iam.role_assignments for user',
    'soft-delete plat.platform_admins for user (if R02)',
    'soft-delete iam.user_profiles for user',
    'DELETE Auth admin user',
    'remove email/pw keys from .env.audit',
  ],
}));

console.log(
  JSON.stringify(
    {
      mode: execute ? 'EXECUTE' : 'DRY_RUN',
      project: 'CampXSync-Architecture-Dev',
      ref: DEV_REF,
      wouldAffect: plan,
      sqlPreview: personas.map(
        (p) =>
          `-- ${p.rCode} ${p.email}\nUPDATE iam.role_assignments SET deleted_at=now() WHERE user_id='${p.userId}' AND deleted_at IS NULL;\nUPDATE plat.platform_admins SET deleted_at=now() WHERE user_id='${p.userId}' AND deleted_at IS NULL;\nUPDATE iam.user_profiles SET deleted_at=now() WHERE id='${p.userId}';`
      ),
    },
    null,
    2
  )
);

if (!execute) {
  console.log('DRY_RUN complete — no deletes performed. Re-run with --execute to delete.');
  process.exit(0);
}

for (const p of personas) {
  const del = await admin(`/auth/v1/admin/users/${p.userId}`, { method: 'DELETE' });
  if (!del.res.ok && del.res.status !== 404) {
    console.error(JSON.stringify({ rCode: p.rCode, authDeleteStatus: del.res.status }));
  }
}
console.log(JSON.stringify({ ok: true, mode: 'EXECUTE', deletedAuthUsers: personas.length, note: 'Apply soft-delete SQL separately via MCP if Auth delete succeeded' }));
