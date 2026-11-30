/**
 * Remove DEMO college-setting delegations created by iadm02_delegation_demo_seed.mjs
 * Uses revoke API (keeps history rows) — not DELETE. Credentials from .env.audit names only.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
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
const DEMO_COLLEGE_ID = process.env.IADM02_DEMO_COLLEGE_ID || '51c51e38-fcbc-4447-ac14-0d83cebed08a';

async function login(email, password) {
  const res = await fetch(`${SUPABASE_URL}/auth/v1/token?grant_type=password`, {
    method: 'POST',
    headers: { apikey: ANON, 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  const body = await res.json();
  if (!res.ok) throw new Error(`login failed ${res.status}`);
  return body.access_token;
}

const token = await login(process.env.PLATFORM_ADMIN_EMAIL, process.env.PLATFORM_ADMIN_PW);
const listRes = await fetch(
  `${GATEWAY}/api/v1/iadm/02/delegations?collegeId=${encodeURIComponent(DEMO_COLLEGE_ID)}&status=ACTIVE`,
  { headers: { Authorization: `Bearer ${token}` } }
);
const list = await listRes.json();
const items = Array.isArray(list.items) ? list.items : [];
const revoked = [];
for (const row of items) {
  if (!(row.reason || '').includes('DEMO')) continue;
  const res = await fetch(`${GATEWAY}/api/v1/iadm/02/delegations/${row.delegationId}/revoke`, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({ reason: 'DEMO cleanup — remove DEMO college-setting delegation' }),
  });
  revoked.push({ id: row.delegationId, status: res.status });
}
console.log(JSON.stringify({ listed: items.length, revoked }, null, 2));
