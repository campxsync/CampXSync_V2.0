/**
 * DEV-only: ensure Supabase Auth users exist for HRM-05 R17 (HR_MANAGER) and R18 (HR_OFFICER)
 * bound to their existing iam.user_profiles UUIDs, and store credentials in gitignored .env.audit.
 * Never prints passwords.
 */
import fs from 'fs';
import path from 'path';
import crypto from 'crypto';

const root = process.cwd();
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

if (!URL || !KEY || !String(URL).includes('azulbaxszsqxymqmlwfe')) {
  console.error('STOP: DEV supabase env missing or non-DEV URL');
  process.exit(2);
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

async function ensureUser(id, email, role, fullName, password) {
  const create = await admin('/auth/v1/admin/users', {
    method: 'POST',
    body: JSON.stringify({
      id,
      email,
      password,
      email_confirm: true,
      app_metadata: { role, tenant_id: TENANT, college_id: COLLEGE },
      user_metadata: { full_name: fullName, hrm05_seed: true },
    }),
  });
  if (create.res.ok) return { id: create.body.id || id, email, created: true };

  // Find by email or id across pages
  let existing = null;
  for (let p = 1; p <= 5 && !existing; p++) {
    const list = await admin(`/auth/v1/admin/users?page=${p}&per_page=200`);
    const users = list.body.users || [];
    existing = users.find((u) => u.email === email || u.id === id) || null;
    if (users.length < 200) break;
  }
  const targetId = existing ? existing.id : id;
  if (existing) {
    const put = await admin(`/auth/v1/admin/users/${targetId}`, {
      method: 'PUT',
      body: JSON.stringify({
        email,
        password,
        email_confirm: true,
        app_metadata: { ...(existing.app_metadata || {}), role, tenant_id: TENANT, college_id: COLLEGE },
        user_metadata: { ...(existing.user_metadata || {}), full_name: fullName, hrm05_seed: true },
      }),
    });
    if (!put.res.ok) throw new Error(`Auth update failed for ${role}: ${put.res.status} ${JSON.stringify(put.body)}`);
    return { id: targetId, email, created: false };
  }
  throw new Error(`Auth create failed for ${role}: ${create.res.status} ${JSON.stringify(create.body)}`);
}

function upsertAudit(updates) {
  const auditPath = path.join(root, '.env.audit');
  const raw = fs.existsSync(auditPath) ? fs.readFileSync(auditPath, 'utf8') : '';
  const lines = raw ? raw.split(/\r?\n/) : [];
  const map = new Map();
  const order = [];
  for (const line of lines) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (m) {
      if (!map.has(m[1])) order.push(m[1]);
      map.set(m[1], m[2]);
    }
  }
  for (const [k, v] of Object.entries(updates)) {
    if (!map.has(k)) order.push(k);
    map.set(k, v);
  }
  fs.writeFileSync(auditPath, order.map((k) => `${k}=${map.get(k)}`).join('\n') + '\n', 'utf8');
}

async function main() {
  const r17Email = process.env.HR_MANAGER_EMAIL || 'hrm05.r17@demo.campxsync.test';
  const r18Email = process.env.HR_OFFICER_EMAIL || 'hrm05.r18@demo.campxsync.test';
  const r17Pw = process.env.HR_MANAGER_PW || `Hrm05R17!${crypto.randomBytes(6).toString('hex')}`;
  const r18Pw = process.env.HR_OFFICER_PW || `Hrm05R18!${crypto.randomBytes(6).toString('hex')}`;

  const u17 = await ensureUser('22222222-2222-4222-8222-000000000117', r17Email, 'HR_MANAGER', 'HR Manager (R17)', r17Pw);
  const u18 = await ensureUser('22222222-2222-4222-8222-000000000118', r18Email, 'HR_OFFICER', 'HR Officer (R18)', r18Pw);

  upsertAudit({
    HR_MANAGER_EMAIL: r17Email,
    HR_MANAGER_PW: r17Pw,
    HR_OFFICER_EMAIL: r18Email,
    HR_OFFICER_PW: r18Pw,
  });

  console.log(JSON.stringify({
    r17: { id: u17.id, email: u17.email, created: u17.created },
    r18: { id: u18.id, email: u18.email, created: u18.created },
    envAuditUpdated: true,
  }, null, 2));
}

main().catch((err) => { console.error(err); process.exit(1); });
