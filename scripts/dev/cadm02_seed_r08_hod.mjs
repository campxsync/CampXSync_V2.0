/**
 * DEV-only D-04 synthetic Head of Department (HOD / R08) Auth seed + .env.audit keys.
 * SQL graph (persons/employees/departments/profiles/role) is applied via Supabase MCP/SQL
 * before this script; this script creates/updates Auth and writes HOD_EMAIL / HOD_PW.
 * Never prints the password.
 *
 * Carry-over (not fixed): college-admin writer field named headUserId actually stores employee id.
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
loadEnv('.env.local');
loadEnv('frontend/.env.local');

const URL = process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL;
const KEY = process.env.CAMPX_SUPABASE_SERVICE_ROLE_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY;
const TENANT = 'a0000000-0000-0000-0000-000000000001';
const COLLEGE = 'a0000000-0000-0000-0000-000000000002';
const EMAIL = process.env.HOD_EMAIL || 'hod.campx@gmail.com';
const PROFILE_ID = 'c08a0000-0000-4000-8000-000000000008';
const DEPT_OWN = 'c08a0000-0000-4000-8000-0000000000d1';
const DEPT_OTHER = 'c08a0000-0000-4000-8000-0000000000d2';
const OTHER_USER = 'c08a0000-0000-4000-8000-0000000000e2';
const PERSON_ID = 'c08a0000-0000-4000-8000-000000000081';
const EMPLOYEE_ID = 'c08a0000-0000-4000-8000-000000000082';
const auditPath = path.join(root, '.env.audit');
const localSeed = path.join(root, 'docs/iadm/iadm-02/evidence/.local/seed_accounts.json');

if (!URL || !KEY || !String(URL).includes('azulbaxszsqxymqmlwfe')) {
  console.error('STOP: DEV supabase env missing or non-DEV URL');
  process.exit(2);
}

let seed = {};
if (fs.existsSync(localSeed)) seed = JSON.parse(fs.readFileSync(localSeed, 'utf8'));
const password =
  process.env.HOD_PW ||
  seed.r08demo?.password ||
  ('CadmR08!' + crypto.randomBytes(4).toString('hex'));

function upsertAudit(email, pw) {
  let raw = fs.existsSync(auditPath) ? fs.readFileSync(auditPath, 'utf8') : '';
  const lines = raw ? raw.split(/\r?\n/) : [];
  const out = [];
  let seenEmail = false;
  let seenPw = false;
  for (const line of lines) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (!m) {
      out.push(line);
      continue;
    }
    if (m[1] === 'HOD_EMAIL') {
      out.push(`HOD_EMAIL=${email}`);
      seenEmail = true;
      continue;
    }
    if (m[1] === 'HOD_PW') {
      out.push(`HOD_PW=${pw}`);
      seenPw = true;
      continue;
    }
    out.push(line);
  }
  if (!seenEmail) out.push(`HOD_EMAIL=${email}`);
  if (!seenPw) out.push(`HOD_PW=${pw}`);
  fs.writeFileSync(auditPath, out.filter((l, i, arr) => !(l === '' && arr[i - 1] === '')).join('\n') + '\n');
}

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
  const create = await admin('/auth/v1/admin/users', {
    method: 'POST',
    body: JSON.stringify({
      id: PROFILE_ID,
      email: EMAIL,
      password,
      email_confirm: true,
      app_metadata: {
        role: 'HOD',
        tenant_id: TENANT,
        college_id: COLLEGE,
      },
      user_metadata: {
        full_name: 'Dr. Dev HOD (R08)',
        cadm02_seed: true,
      },
    }),
  });
  if (create.res.ok) {
    return { id: create.body.id || create.body.user?.id || PROFILE_ID, created: true };
  }

  const getById = await admin(`/auth/v1/admin/users/${PROFILE_ID}`);
  let user = getById.res.ok ? getById.body : null;
  if (!user) {
    const list = await admin('/auth/v1/admin/users?page=1&per_page=200');
    user = (list.body.users || []).find((u) => u.email === EMAIL || u.id === PROFILE_ID) || null;
  }
  if (!user) {
    const create2 = await admin('/auth/v1/admin/users', {
      method: 'POST',
      body: JSON.stringify({
        email: EMAIL,
        password,
        email_confirm: true,
        app_metadata: { role: 'HOD', tenant_id: TENANT, college_id: COLLEGE },
        user_metadata: { full_name: 'Dr. Dev HOD (R08)', cadm02_seed: true },
      }),
    });
    if (!create2.res.ok) {
      throw new Error('Auth create failed: ' + create.res.status + ' / ' + create2.res.status + ' ' + JSON.stringify(create2.body));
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
        role: 'HOD',
        tenant_id: TENANT,
        college_id: COLLEGE,
      },
      user_metadata: {
        ...(user.user_metadata || {}),
        full_name: user.user_metadata?.full_name || 'Dr. Dev HOD (R08)',
        cadm02_seed: true,
      },
    }),
  });
  if (!put.res.ok) throw new Error('Auth update failed: ' + put.res.status + ' ' + JSON.stringify(put.body));
  return { id: user.id, created: false };
}

const auth = await createOrUpdateAuthUser();
upsertAudit(EMAIL, password);
seed.r08demo = {
  email: EMAIL,
  password,
  profileId: auth.id,
  personId: PERSON_ID,
  employeeId: EMPLOYEE_ID,
  departmentId: DEPT_OWN,
  otherDepartmentId: DEPT_OTHER,
  otherUserId: OTHER_USER,
  role: 'HOD',
  rbac: 'R08',
  sqlGraph: 'applied via DEV SQL / MCP (persons, employees, departments.head_employee_id, profiles, HOD role)',
};
fs.mkdirSync(path.dirname(localSeed), { recursive: true });
fs.writeFileSync(localSeed, JSON.stringify(seed, null, 2) + '\n');

console.log('D-04 synthetic HOD (R08) Auth seed complete');
console.log('  email key: HOD_EMAIL');
console.log('  profileId:', auth.id);
console.log('  ownDepartmentId:', DEPT_OWN);
console.log('  otherDepartmentId:', DEPT_OTHER);
console.log('  otherUserId:', OTHER_USER);
console.log('  authCreated:', !!auth.created);
console.log('  note: SQL graph must already exist (MCP/SQL applied in IMPLEMENT run)');
