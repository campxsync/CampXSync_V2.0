/**
 * IADM-02-US-046 — DEMO delegations via the real grant path (no direct INSERT).
 * Labels DEMO; removable via scripts/dev/iadm02_delegation_demo_cleanup.mjs
 * Credentials: .env.audit variable names only — never printed.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const evidence = path.join(root, 'docs/iadm/iadm-02/evidence');
const require = createRequire(path.join(root, 'frontend/package.json'));

function loadEnv(rel) {
  const p = path.join(root, rel);
  if (!fs.existsSync(p)) return;
  for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (m && !process.env[m[1]]) process.env[m[1]] = m[2].replace(/^["']|["']$/g, '');
  }
}
loadEnv('.env.audit');
loadEnv('frontend/.env.local');

const GATEWAY = (process.env.CAMPX_GATEWAY_BASE || 'http://127.0.0.1:8080').replace(/\/$/, '');
const SUPABASE_URL = process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL;
const ANON = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY || process.env.SUPABASE_ANON_KEY;

/** IADM-01 Demo College (COL-DEMO-001) — FOUND in Step 0 */
const DEMO_COLLEGE_ID = process.env.IADM02_DEMO_COLLEGE_ID || '51c51e38-fcbc-4447-ac14-0d83cebed08a';
const DEMO_TENANT_ID = process.env.IADM02_DEMO_TENANT_ID || 'c3b5362f-da10-43fe-b465-25ad19725fbd';

async function login(email, password) {
  const res = await fetch(`${SUPABASE_URL}/auth/v1/token?grant_type=password`, {
    method: 'POST',
    headers: {
      apikey: ANON,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({ email, password }),
  });
  const body = await res.json();
  if (!res.ok) throw new Error(`login failed ${res.status}`);
  return body.access_token;
}

async function gw(token, method, path, bodyObj) {
  const res = await fetch(`${GATEWAY}${path}`, {
    method,
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
      'X-Correlation-Id': `iadm02-demo-seed-${Date.now()}`,
    },
    body: bodyObj ? JSON.stringify(bodyObj) : undefined,
  });
  const text = await res.text();
  let json;
  try {
    json = JSON.parse(text);
  } catch {
    json = { raw: text };
  }
  return { status: res.status, json };
}

const email = process.env.PLATFORM_ADMIN_EMAIL;
const pw = process.env.PLATFORM_ADMIN_PW;
if (!email || !pw || !SUPABASE_URL || !ANON) {
  console.error('Missing PLATFORM_ADMIN_EMAIL/PW or Supabase env — abort');
  process.exit(1);
}

const token = await login(email, pw);

// Grant only website; leave email/phone undelegated for CADM states.
const grant = await gw(token, 'POST', '/api/v1/iadm/02/delegations', {
  collegeId: DEMO_COLLEGE_ID,
  itemKey: 'website',
  reason: 'DEMO IADM-02-US-046 website delegation for CADM-01 desk states',
});

const out = {
  story: 'IADM-02-US-046',
  demoCollegeId: DEMO_COLLEGE_ID,
  demoTenantId: DEMO_TENANT_ID,
  grantedItem: 'website',
  undelegatedCatalogueItems: ['email', 'phone'],
  lockedSettingExample: 'security.session_timeout_min',
  inheritedSettingExample: 'attendance.min_pct',
  grantStatus: grant.status,
  grantBody: grant.json,
  removableBy: 'scripts/dev/iadm02_delegation_demo_cleanup.mjs',
};
fs.mkdirSync(evidence, { recursive: true });
fs.writeFileSync(path.join(evidence, 'US046_DEMO_SEED.json'), JSON.stringify(out, null, 2));
console.log(JSON.stringify({ ok: grant.status === 201 || grant.status === 409, status: grant.status, delegationId: grant.json.delegationId || null }, null, 2));
if (grant.status !== 201 && grant.status !== 409) process.exit(1);
