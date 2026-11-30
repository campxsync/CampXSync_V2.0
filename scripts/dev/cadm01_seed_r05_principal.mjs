/**
 * DEV-only: create Supabase Auth user for CADM-01 Principal (R05) and bind to
 * the existing DEV_TEST_TENANT Principal profile/assignment when possible.
 * Never prints the password.
 */
import fs from 'fs';
import path from 'path';
import crypto from 'crypto';
import { fileURLToPath } from 'url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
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

const URL = process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL;
const KEY = process.env.CAMPX_SUPABASE_SERVICE_ROLE_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY;
const TENANT = 'a0000000-0000-0000-0000-000000000001';
const COLLEGE = 'a0000000-0000-0000-0000-000000000002';
const PROFILE_ID = 'c05a0000-0000-4000-8000-000000000005';
const ROLE_ID = 'c1bf4d0f-0e9e-4450-8045-b533f484d21d';
const EMAIL = process.env.PRINCIPAL_EMAIL || 'principal.campx@gmail.com';
const localSeed = path.join(root, 'docs/iadm/iadm-02/evidence/.local/seed_accounts.json');
const auditPath = path.join(root, '.env.audit');

if (!URL || !KEY || !String(URL).includes('azulbaxszsqxymqmlwfe')) {
  console.error('STOP: DEV supabase env missing or non-DEV URL');
  process.exit(2);
}

function readAudit() {
  if (!fs.existsSync(auditPath)) return '';
  return fs.readFileSync(auditPath, 'utf8');
}

function upsertAudit(email, password) {
  let raw = readAudit();
  const lines = raw ? raw.split(/\r?\n/) : [];
  const map = new Map();
  for (const line of lines) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (m) map.set(m[1], m[2]);
  }
  map.set('PRINCIPAL_EMAIL', email);
  map.set('PRINCIPAL_PW', password);
  const keys = [
    'PLATFORM_ADMIN_EMAIL',
    'PLATFORM_ADMIN_PW',
    'COLLEGE_ADMIN_EMAIL',
    'COLLEGE_ADMIN_PW',
    'INSTITUTION_ADMIN_EMAIL',
    'INSTITUTION_ADMIN_PW',
    'REGISTRAR_PILOT_EMAIL',
    'REGISTRAR_PILOT_PW',
    'PRINCIPAL_EMAIL',
    'PRINCIPAL_PW',
    'FACULTY_EMAIL',
    'FACULTY_PW',
    'STUDENT1_EMAIL',
    'STUDENT1_PW',
  ];
  const out = [];
  const seen = new Set();
  for (const line of lines) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (!m) {
      out.push(line);
      continue;
    }
    if (m[1] === 'PRINCIPAL_EMAIL' || m[1] === 'PRINCIPAL_PW') continue;
    out.push(line);
    seen.add(m[1]);
  }
  if (!seen.has('PRINCIPAL_EMAIL')) {
    out.push(`PRINCIPAL_EMAIL=${email}`);
    out.push(`PRINCIPAL_PW=${password}`);
  } else {
    // re-append after filtering
    out.push(`PRINCIPAL_EMAIL=${email}`);
    out.push(`PRINCIPAL_PW=${password}`);
  }
  fs.writeFileSync(auditPath, out.filter((l, i, arr) => !(l === '' && arr[i - 1] === '')).join('\n') + '\n');
}

let seed = {};
if (fs.existsSync(localSeed)) seed = JSON.parse(fs.readFileSync(localSeed, 'utf8'));
const password =
  process.env.PRINCIPAL_PW ||
  seed.r05demo?.password ||
  ('CadmR05!' + crypto.randomBytes(4).toString('hex'));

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

async function createOrUpdateAuthUser() {
  // Prefer the existing profile UUID so role_assignments stay linked.
  const create = await admin('/auth/v1/admin/users', {
    method: 'POST',
    body: JSON.stringify({
      id: PROFILE_ID,
      email: EMAIL,
      password,
      email_confirm: true,
      app_metadata: {
        role: 'PRINCIPAL',
        tenant_id: TENANT,
        college_id: COLLEGE,
      },
      user_metadata: {
        full_name: 'Dr. Dev Principal (R05)',
        cadm01_seed: true,
      },
    }),
  });
  if (create.res.ok) {
    return { id: create.body.id || create.body.user?.id || PROFILE_ID, created: true };
  }

  // Fallback: find by email or by known id, then update.
  const getById = await admin(`/auth/v1/admin/users/${PROFILE_ID}`);
  let user = getById.res.ok ? getById.body : null;
  if (!user) {
    const list = await admin('/auth/v1/admin/users?page=1&per_page=200');
    user = (list.body.users || []).find((u) => u.email === EMAIL || u.id === PROFILE_ID) || null;
  }
  if (!user) {
    // Create without forced id
    const create2 = await admin('/auth/v1/admin/users', {
      method: 'POST',
      body: JSON.stringify({
        email: EMAIL,
        password,
        email_confirm: true,
        app_metadata: {
          role: 'PRINCIPAL',
          tenant_id: TENANT,
          college_id: COLLEGE,
        },
        user_metadata: {
          full_name: 'Dr. Dev Principal (R05)',
          cadm01_seed: true,
        },
      }),
    });
    if (!create2.res.ok) {
      throw new Error('Auth create failed: ' + create.res.status + ' / ' + create2.res.status);
    }
    return { id: create2.body.id || create2.body.user?.id, created: true, remapped: true };
  }

  const put = await admin(`/auth/v1/admin/users/${user.id}`, {
    method: 'PUT',
    body: JSON.stringify({
      email: EMAIL,
      password,
      email_confirm: true,
      app_metadata: {
        ...(user.app_metadata || {}),
        role: 'PRINCIPAL',
        tenant_id: TENANT,
        college_id: COLLEGE,
      },
      user_metadata: {
        ...(user.user_metadata || {}),
        full_name: user.user_metadata?.full_name || 'Dr. Dev Principal (R05)',
        cadm01_seed: true,
      },
    }),
  });
  if (!put.res.ok) throw new Error('Auth update failed: ' + put.res.status);
  return { id: user.id, created: false };
}

const auth = await createOrUpdateAuthUser();

// Ensure profile + PRINCIPAL assignment exist for the auth user id.
const ensureSql = {
  // executed via Management SQL MCP separately if needed; keep auth seed self-contained for Admin API.
};

seed.r05demo = {
  email: EMAIL,
  userId: auth.id,
  tenantId: TENANT,
  collegeId: COLLEGE,
  role: 'PRINCIPAL',
  created: auth.created,
  remapped: !!auth.remapped,
  password,
};
fs.mkdirSync(path.dirname(localSeed), { recursive: true });
fs.writeFileSync(localSeed, JSON.stringify(seed, null, 2));
upsertAudit(EMAIL, password);

console.log(
  JSON.stringify({
    ok: true,
    email: EMAIL,
    userId: auth.id,
    tenantId: TENANT,
    collegeId: COLLEGE,
    created: auth.created,
    remapped: !!auth.remapped,
    envKeys: ['PRINCIPAL_EMAIL', 'PRINCIPAL_PW'],
    note: 'password written to .env.audit and local seed only — never printed',
  })
);
void ensureSql;
