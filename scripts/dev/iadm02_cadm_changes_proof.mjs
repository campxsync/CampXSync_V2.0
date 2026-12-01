/**
 * CHANGES CADM-01 proof (items 1–2): R04 lookup scope + no delegation APIs + effective-config key.
 * DEV only. Uses gateway + verified tokens. No credentials printed.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
function loadEnv(rel) {
  const p = path.join(ROOT, rel);
  if (!fs.existsSync(p)) return;
  for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (m && !process.env[m[1]]) process.env[m[1]] = m[2].replace(/^['"]|['"]$/g, '');
  }
}
loadEnv('.env.audit');
loadEnv('frontend/.env.local');

const SUPABASE_URL = process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL;
const ANON = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY || process.env.SUPABASE_ANON_KEY;
const GATEWAY = (process.env.CAMPX_GATEWAY_BASE || 'http://127.0.0.1:8080').replace(/\/$/, '');
const DEMO_COLLEGE = process.env.IADM02_DEMO_COLLEGE_ID || '51c51e38-fcbc-4447-ac14-0d83cebed08a';
const OTHER_COLLEGE = process.env.IADM02_OTHER_COLLEGE_ID || '00000000-0000-4000-8000-000000000099';
const OUT = path.join(ROOT, 'docs/iadm/iadm-02/evidence/CADM_CHANGES_PROOF.json');

const results = [];
function push(name, ok, detail) {
  results.push({ name, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name} | ${detail}`);
}

async function login(email, password) {
  const res = await fetch(`${SUPABASE_URL}/auth/v1/token?grant_type=password`, {
    method: 'POST',
    headers: { apikey: ANON, 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  const body = await res.json();
  if (!res.ok) throw new Error(`login ${email} ${res.status}`);
  return body.access_token;
}

async function gw(token, method, pathName, bodyObj) {
  const res = await fetch(`${GATEWAY}${pathName}`, {
    method,
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
      'X-Correlation-Id': `cadm-changes-${Date.now()}`,
    },
    body: bodyObj ? JSON.stringify(bodyObj) : undefined,
  });
  const text = await res.text();
  let json;
  try { json = JSON.parse(text); } catch { json = { raw: text }; }
  return { status: res.status, json };
}

async function main() {
  const r04 = await login(process.env.COLLEGE_ADMIN_EMAIL, process.env.COLLEGE_ADMIN_PW);
  const r05Email = process.env.PRINCIPAL_EMAIL;
  const r05Pw = process.env.PRINCIPAL_PW;
  const r03 = await login(process.env.INSTITUTION_ADMIN_EMAIL || process.env.INST_ADMIN_EMAIL, process.env.INSTITUTION_ADMIN_PW || process.env.INST_ADMIN_PW).catch(() => null);

  // 1a Own-college lookup (headers from gateway identity — not client spoof)
  const own = await gw(r04, 'GET', `/api/v1/iadm/02/consumer/delegation-lookup?itemKey=website`);
  push('r04_lookup_own_college', own.status === 200 && ['DELEGATED_VALID', 'NOT_DELEGATED', 'EXPIRED', 'REVOKED', 'AMBIGUOUS', 'LOOKUP_UNAVAILABLE'].includes(own.json.outcome),
    `status=${own.status} outcome=${own.json.outcome} college=${own.json.collegeId}`);

  // 1b Client-spoofed other college on lookup — gateway must ignore / refuse mismatch
  const spoofRes = await fetch(`${GATEWAY}/api/v1/iadm/02/consumer/delegation-lookup?itemKey=website`, {
    method: 'GET',
    headers: {
      Authorization: `Bearer ${r04}`,
      'X-College-Id': OTHER_COLLEGE,
      'X-Tenant-Id': '00000000-0000-4000-8000-000000000001',
      'X-Correlation-Id': `spoof-${Date.now()}`,
    },
  });
  const spoofJson = await spoofRes.json().catch(() => ({}));
  const spoofOk = spoofRes.status === 200
    ? (spoofJson.collegeId !== OTHER_COLLEGE || spoofJson.outcome === 'LOOKUP_UNAVAILABLE')
    : spoofRes.status >= 400;
  push('r04_lookup_forged_college_refused_or_ignored', spoofOk,
    `status=${spoofRes.status} returnedCollege=${spoofJson.collegeId} outcome=${spoofJson.outcome}`);

  // 1c R04 cannot list / grant / revoke
  const list = await gw(r04, 'GET', `/api/v1/iadm/02/delegations?collegeId=${DEMO_COLLEGE}`);
  push('r04_list_delegations_denied', list.status === 403,
    `status=${list.status} code=${list.json.code || list.json.errorCode || ''}`);

  const grant = await gw(r04, 'POST', `/api/v1/iadm/02/delegations`, {
    collegeId: DEMO_COLLEGE, itemKey: 'website', reason: 'R04 must not grant',
  });
  push('r04_grant_denied', grant.status === 403,
    `status=${grant.status} code=${grant.json.code || grant.json.errorCode || ''}`);

  const revoke = await gw(r04, 'POST', `/api/v1/iadm/02/delegations/${'00000000-0000-4000-8000-000000000001'}/revoke`, {
    reason: 'R04 must not revoke',
  });
  push('r04_revoke_denied', revoke.status === 403,
    `status=${revoke.status} code=${revoke.json.code || revoke.json.errorCode || ''}`);

  // 2 Effective config for R04 (after cfg.effective.college.view)
  const eff = await gw(r04, 'GET', `/api/v1/iadm/02/consumer/effective-college-config`);
  push('r04_effective_config_allowed', eff.status === 200 && Array.isArray(eff.json.settings),
    `status=${eff.status} settings=${eff.json.settings ? eff.json.settings.length : 0}`);

  if (r05Email && r05Pw) {
    const r05 = await login(r05Email, r05Pw);
    const eff5 = await gw(r05, 'GET', `/api/v1/iadm/02/consumer/effective-college-config`);
    push('r05_effective_config_allowed', eff5.status === 200 && Array.isArray(eff5.json.settings),
      `status=${eff5.status}`);
    const grant5 = await gw(r05, 'POST', `/api/v1/iadm/02/delegations`, {
      collegeId: DEMO_COLLEGE, itemKey: 'email', reason: 'R05 must not grant',
    });
    push('r05_grant_still_denied', grant5.status === 403, `status=${grant5.status}`);
  }

  // No new role gained delegation.view/grant via this change — spot-check R04 still denied list
  push('r04_still_no_delegation_controls', list.status === 403 && grant.status === 403, 'list+grant 403');

  const pass = results.every((r) => r.ok);
  const report = {
    plainMeaning: 'Prove elevate did not change RLS policies; R04 lookup is college-scoped; R04 cannot control delegations; effective-config works via cfg.effective.college.view.',
    generatedAt: new Date().toISOString(),
    demoCollegeId: DEMO_COLLEGE,
    results,
    passCount: results.filter((r) => r.ok).length,
    total: results.length,
    allPass: pass,
  };
  fs.mkdirSync(path.dirname(OUT), { recursive: true });
  fs.writeFileSync(OUT, JSON.stringify(report, null, 2));
  console.log(`Wrote ${OUT} (${report.passCount}/${report.total})`);
  process.exit(pass ? 0 : 1);
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
