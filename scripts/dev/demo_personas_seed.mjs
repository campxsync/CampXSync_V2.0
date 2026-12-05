/**
 * DEV-only: create eight temporary demo personas (@campx-demo.test).
 * Auth via Supabase Auth Admin create-user (never SQL into auth.users).
 * Profile + role links via follow-up SQL (MCP / psql). Refuse non-DEV.
 * Passwords written only to gitignored .env.audit — never printed.
 *
 * Usage:
 *   node scripts/dev/demo_personas_seed.mjs
 *   node scripts/dev/demo_personas_seed.mjs --verify-signin
 */
import fs from 'fs';
import path from 'path';
import crypto from 'crypto';
import { fileURLToPath } from 'url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const DEV_REF = 'azulbaxszsqxymqmlwfe';
const TENANT = 'a0000000-0000-0000-0000-000000000001';
const COLLEGE = 'a0000000-0000-0000-0000-000000000002';
const auditPath = path.join(root, '.env.audit');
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
const ANON = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY || process.env.CAMPX_SUPABASE_ANON_KEY;

if (!URL || !KEY || !String(URL).includes(DEV_REF)) {
  console.error('STOP: DEV guard failed — URL must be CampXSync Architecture Dev (azulbaxszsqxymqmlwfe)');
  process.exit(2);
}

/** Stable demo persona definitions (R-codes = product labels). */
const PERSONAS = [
  {
    rCode: 'R02',
    plain: 'System Admin',
    email: 'system.admin@campx-demo.test',
    emailKey: 'SYSTEM_ADMIN_EMAIL',
    pwKey: 'SYSTEM_ADMIN_PW',
    roleCode: 'SYSTEM_ADMIN',
    roleId: '9a73f7c4-8c8a-4f19-a502-0c7d817ceea5',
    profileId: 'd02a0000-0000-4000-8000-000000000002',
    scope: 'platform',
    fullName: '[DEMO] System Admin (R02)',
  },
  {
    rCode: 'R07',
    plain: 'Dean',
    email: 'dean@campx-demo.test',
    emailKey: 'DEAN_EMAIL',
    pwKey: 'DEAN_PW',
    roleCode: 'DEAN',
    roleId: 'dfdf96a6-1dd0-40ca-b56a-744f7ee1dafa',
    profileId: 'd07a0000-0000-4000-8000-000000000007',
    scope: 'college',
    fullName: '[DEMO] Dean (R07)',
  },
  {
    rCode: 'R09',
    plain: 'Program Coordinator',
    email: 'program.coordinator@campx-demo.test',
    emailKey: 'COORDINATOR_EMAIL',
    pwKey: 'COORDINATOR_PW',
    roleCode: 'PROGRAM_COORDINATOR',
    roleId: '2d4f6213-6fdd-46b0-837f-64bf31b9ff72',
    profileId: 'd09a0000-0000-4000-8000-000000000009',
    scope: 'college',
    fullName: '[DEMO] Program Coordinator (R09)',
  },
  {
    rCode: 'R24',
    plain: 'Facility Manager',
    email: 'facility.manager@campx-demo.test',
    emailKey: 'FACILITY_MANAGER_EMAIL',
    pwKey: 'FACILITY_MANAGER_PW',
    roleCode: 'FACILITY_MANAGER',
    roleId: 'a63be054-7977-459d-b523-f28d1729dfd1',
    profileId: 'd24a0000-0000-4000-8000-000000000024',
    scope: 'college',
    fullName: '[DEMO] Facility Manager (R24)',
  },
  {
    rCode: 'R28',
    plain: 'Auditor',
    email: 'auditor@campx-demo.test',
    emailKey: 'AUDITOR_EMAIL',
    pwKey: 'AUDITOR_PW',
    roleCode: 'AUDITOR',
    roleId: '0b179665-ad1d-4a99-8384-9d8c6138334b',
    profileId: 'd28a0000-0000-4000-8000-000000000028',
    scope: 'college',
    fullName: '[DEMO] Auditor (R28)',
  },
  {
    rCode: 'R34',
    plain: 'Department Staff',
    email: 'department.staff@campx-demo.test',
    emailKey: 'DEPARTMENT_STAFF_EMAIL',
    pwKey: 'DEPARTMENT_STAFF_PW',
    roleCode: 'DEPARTMENT_STAFF',
    roleId: '1371e389-997e-441c-9aaf-a676efa81484',
    profileId: 'd34a0000-0000-4000-8000-000000000034',
    scope: 'college',
    fullName: '[DEMO] Department Staff (R34)',
  },
  {
    rCode: 'R35',
    plain: 'Academic Records Officer',
    email: 'academic.records@campx-demo.test',
    emailKey: 'ACADEMIC_RECORDS_OFFICER_EMAIL',
    pwKey: 'ACADEMIC_RECORDS_OFFICER_PW',
    roleCode: 'ACADEMIC_RECORDS_OFFICER',
    roleId: '73c8d434-12d4-4da3-b46a-950aaeb18384',
    profileId: 'd35a0000-0000-4000-8000-000000000035',
    scope: 'college',
    fullName: '[DEMO] Academic Records Officer (R35)',
  },
  {
    rCode: 'R38',
    plain: 'Provisioning / IAM Operator',
    email: 'iam.operator@campx-demo.test',
    emailKey: 'IAM_OPERATOR_EMAIL',
    pwKey: 'IAM_OPERATOR_PW',
    roleCode: 'IAM_OPERATOR',
    roleId: '8daef316-993d-4db9-8b4e-6ab20dcfb315',
    profileId: 'd38a0000-0000-4000-8000-000000000038',
    scope: 'college',
    fullName: '[DEMO] Provisioning / IAM Operator (R38)',
  },
  {
    rCode: 'R39',
    plain: 'Faculty Advisor',
    email: 'faculty.advisor@campx-demo.test',
    emailKey: 'FACULTY_ADVISOR_EMAIL',
    pwKey: 'FACULTY_ADVISOR_PW',
    roleCode: 'FACULTY_ADVISOR',
    roleId: 'ebd689e7-eb13-474a-b682-17c576228b7b',
    profileId: 'd39a0000-0000-4000-8000-000000000039',
    scope: 'college',
    fullName: '[DEMO] Faculty Advisor (R39)',
  },
];

function strongPassword() {
  return 'CxDemo!' + crypto.randomBytes(12).toString('base64url');
}

function upsertAuditKeys(pairs) {
  let raw = fs.existsSync(auditPath) ? fs.readFileSync(auditPath, 'utf8') : '';
  const lines = raw ? raw.split(/\r?\n/) : [];
  const map = new Map();
  for (const line of lines) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (m) map.set(m[1], m[2]);
  }
  for (const [k, v] of Object.entries(pairs)) map.set(k, v);
  const out = [];
  const written = new Set();
  for (const line of lines) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (!m) {
      out.push(line);
      continue;
    }
    if (Object.prototype.hasOwnProperty.call(pairs, m[1])) continue;
    out.push(line);
    written.add(m[1]);
  }
  for (const [k, v] of Object.entries(pairs)) {
    out.push(`${k}=${v}`);
  }
  fs.writeFileSync(auditPath, out.filter((l, i, a) => !(l === '' && a[i - 1] === '')).join('\n') + '\n');
}

async function admin(pathname, init = {}) {
  const res = await fetch(`${URL}${pathname}`, {
    ...init,
    headers: {
      apikey: KEY,
      Authorization: `Bearer ${KEY}`,
      'Content-Type': 'application/json',
      Prefer: 'return=representation',
      ...(init.headers || {}),
    },
  });
  const body = await res.json().catch(() => ({}));
  return { res, body };
}

async function findUserByEmail(email) {
  const list = await admin('/auth/v1/admin/users?page=1&per_page=200');
  const users = list.body.users || [];
  return users.find((u) => String(u.email || '').toLowerCase() === email.toLowerCase()) || null;
}

async function createOrUpdateAuth(p, password) {
  const meta = {
    demo: true,
    campx_demo: true,
    seed: 'demo_personas_2026_12_05',
    r_code: p.rCode,
    role_code: p.roleCode,
  };
  const appMeta = {
    demo: true,
    role: p.roleCode,
    tenant_id: TENANT,
    ...(p.scope === 'college' ? { college_id: COLLEGE } : {}),
  };

  const create = await admin('/auth/v1/admin/users', {
    method: 'POST',
    body: JSON.stringify({
      id: p.profileId,
      email: p.email,
      password,
      email_confirm: true,
      app_metadata: appMeta,
      user_metadata: { ...meta, full_name: p.fullName },
    }),
  });
  if (create.res.ok) {
    return { id: create.body.id || create.body.user?.id || p.profileId, created: true };
  }

  let user = await findUserByEmail(p.email);
  if (!user) {
    const byId = await admin(`/auth/v1/admin/users/${p.profileId}`);
    if (byId.res.ok) user = byId.body;
  }
  if (!user) {
    const create2 = await admin('/auth/v1/admin/users', {
      method: 'POST',
      body: JSON.stringify({
        email: p.email,
        password,
        email_confirm: true,
        app_metadata: appMeta,
        user_metadata: { ...meta, full_name: p.fullName },
      }),
    });
    if (!create2.res.ok) {
      throw new Error(`Auth create failed for ${p.rCode}: ${create.res.status}/${create2.res.status}`);
    }
    return { id: create2.body.id || create2.body.user?.id, created: true, remapped: true };
  }

  const put = await admin(`/auth/v1/admin/users/${user.id}`, {
    method: 'PUT',
    body: JSON.stringify({
      email: p.email,
      password,
      email_confirm: true,
      app_metadata: { ...(user.app_metadata || {}), ...appMeta },
      user_metadata: { ...(user.user_metadata || {}), ...meta, full_name: p.fullName },
    }),
  });
  if (!put.res.ok) throw new Error(`Auth update failed for ${p.rCode}: ${put.res.status}`);
  return { id: user.id, created: false };
}

async function verifySignIn(email, password) {
  if (!ANON) return { ok: false, reason: 'anon key missing' };
  const res = await fetch(`${URL}/auth/v1/token?grant_type=password`, {
    method: 'POST',
    headers: { apikey: ANON, Authorization: `Bearer ${ANON}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  const body = await res.json().catch(() => ({}));
  return { ok: res.ok && !!body.access_token, status: res.status };
}

function profileSql(rows) {
  const stmts = [];
  for (const row of rows) {
    const collegeSql = row.scope === 'college' ? `'${COLLEGE}'::uuid` : 'NULL';
    stmts.push(`
INSERT INTO iam.user_profiles (
  id, tenant_id, college_id, email, full_name, username, status, preferences, created_at, updated_at, row_version
) VALUES (
  '${row.userId}'::uuid,
  '${TENANT}'::uuid,
  ${collegeSql},
  '${row.email}',
  '${row.fullName.replace(/'/g, "''")}',
  '${row.email}',
  'ACTIVE',
  '{"campx_synthetic":true,"demo":true,"seed":"demo_personas_2026_12_05","r_code":"${row.rCode}"}'::jsonb,
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  email = EXCLUDED.email,
  full_name = EXCLUDED.full_name,
  college_id = COALESCE(EXCLUDED.college_id, iam.user_profiles.college_id),
  preferences = COALESCE(iam.user_profiles.preferences, '{}'::jsonb) || EXCLUDED.preferences,
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();
`);
    if (row.scope === 'platform') {
      stmts.push(`
INSERT INTO plat.platform_admins (
  id, user_id, full_name, role_code, status, created_at, updated_at, row_version
) VALUES (
  '${row.platformAdminId}'::uuid,
  '${row.userId}'::uuid,
  '${row.fullName.replace(/'/g, "''")}',
  'SYSTEM_ADMIN',
  'ACTIVE',
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  user_id = EXCLUDED.user_id,
  full_name = EXCLUDED.full_name,
  role_code = 'SYSTEM_ADMIN',
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();
`);
    } else {
      stmts.push(`
INSERT INTO iam.role_assignments (
  id, tenant_id, user_id, role_id, college_id, valid_from, created_at, updated_at, row_version
)
SELECT
  '${row.assignmentId}'::uuid,
  '${TENANT}'::uuid,
  '${row.userId}'::uuid,
  '${row.roleId}'::uuid,
  '${COLLEGE}'::uuid,
  CURRENT_DATE,
  now(), now(), 1
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_assignments ra
  WHERE ra.user_id = '${row.userId}'::uuid
    AND ra.role_id = '${row.roleId}'::uuid
    AND ra.deleted_at IS NULL
);
`);
    }
  }
  return stmts.join('\n');
}

const verifyOnly = process.argv.includes('--verify-signin');
const ledger = fs.existsSync(ledgerPath) ? JSON.parse(fs.readFileSync(ledgerPath, 'utf8')) : { personas: [] };
const results = [];
const auditPairs = {};
const sqlRows = [];

for (const p of PERSONAS) {
  // Prefer existing .env.audit password for idempotent re-runs; else generate once.
  let pw = process.env[p.pwKey];
  if (!pw) pw = strongPassword();

  const auth = await createOrUpdateAuth(p, pw);
  auditPairs[p.emailKey] = p.email;
  auditPairs[p.pwKey] = pw;

  // Deterministic UUIDs for idempotent links (version-4 shape).
  const assignmentId = String(p.profileId).replace(/0000000000(\d{2})$/, '00000000a0$1');
  const platformAdminId = String(p.profileId).replace(/0000000000(\d{2})$/, '00000000b0$1');

  sqlRows.push({
    ...p,
    userId: auth.id,
    assignmentId,
    platformAdminId,
  });

  let signin = { ok: null };
  if (verifyOnly || true) {
    signin = await verifySignIn(p.email, pw);
  }

  results.push({
    rCode: p.rCode,
    plain: p.plain,
    email: p.email,
    userId: auth.id,
    created: auth.created,
    remapped: !!auth.remapped,
    scope: p.scope,
    roleCode: p.roleCode,
    signInOk: signin.ok,
    emailKey: p.emailKey,
    pwKey: p.pwKey,
  });
}

upsertAuditKeys(auditPairs);

const sqlPath = path.join(root, 'scripts/dev/demo_personas_link.sql');
fs.writeFileSync(sqlPath, `-- DEV-only (${DEV_REF}) demo persona profile/role links\n` + profileSql(sqlRows) + '\n');

const publicLedger = {
  at: new Date().toISOString(),
  project: { name: 'CampXSync-Architecture-Dev', ref: DEV_REF },
  guard: 'Refuses non-DEV URL',
  authRoute: 'POST /auth/v1/admin/users (email_confirm=true); no SQL into auth.users',
  sqlLinkFile: 'scripts/dev/demo_personas_link.sql',
  teardown: 'scripts/dev/demo_personas_teardown.mjs',
  personas: results.map((r) => ({
    rCode: r.rCode,
    plain: r.plain,
    email: r.email,
    userId: r.userId,
    created: r.created,
    remapped: r.remapped,
    scope: r.scope,
    roleCode: r.roleCode,
    signInOk: r.signInOk,
    emailKey: r.emailKey,
    pwKey: r.pwKey,
    passwordPresent: true,
  })),
};
fs.writeFileSync(ledgerPath, JSON.stringify(publicLedger, null, 2) + '\n');

console.log(
  JSON.stringify(
    {
      ok: true,
      project: 'CampXSync-Architecture-Dev',
      ref: DEV_REF,
      count: results.length,
      personas: results.map((r) => ({
        rCode: r.rCode,
        plain: r.plain,
        email: r.email,
        userId: r.userId,
        created: r.created,
        signInOk: r.signInOk,
        envKeys: [r.emailKey, r.pwKey],
      })),
      sqlLinkFile: 'scripts/dev/demo_personas_link.sql',
      note: 'Passwords in .env.audit only; apply SQL link file next via Supabase MCP',
    },
    null,
    2
  )
);
