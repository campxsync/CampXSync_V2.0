/**
 * Wave-2 demo persona headed denials (1440x900).
 * Extends CADM-05-US-025 / CADM-06-US-012 / CADM-04 R28+R38 denial proofs
 * without re-running the full positive packs.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const OUT = path.join(ROOT, 'docs/reports/evidence/demo_personas_denial');
fs.mkdirSync(OUT, { recursive: true });

function loadEnvFile(filePath) {
  if (!fs.existsSync(filePath)) return;
  for (const line of fs.readFileSync(filePath, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)\s*$/);
    if (!m) continue;
    let val = m[2].trim();
    if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
      val = val.slice(1, -1);
    }
    if (!process.env[m[1]]) process.env[m[1]] = val;
  }
}
loadEnvFile(path.join(ROOT, '.env.audit'));
loadEnvFile(path.join(ROOT, 'frontend/.env.local'));

const results = [];
function record(story, step, ok, detail = '') {
  results.push({ story, step, ok: !!ok, detail: String(detail).slice(0, 240) });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${story} | ${step} | ${String(detail).slice(0, 140)}`);
}

const ROLES = {
  system_admin: { email: process.env.SYSTEM_ADMIN_EMAIL, plain: 'System Admin (R02)' },
  dean: { email: process.env.DEAN_EMAIL, plain: 'Dean (R07)' },
  facility_manager: { email: process.env.FACILITY_MANAGER_EMAIL, plain: 'Facility Manager (R24)' },
  auditor: { email: process.env.AUDITOR_EMAIL, plain: 'Auditor (R28)' },
  department_staff: { email: process.env.DEPARTMENT_STAFF_EMAIL, plain: 'Department Staff (R34)' },
  academic_records: { email: process.env.ACADEMIC_RECORDS_OFFICER_EMAIL, plain: 'Academic Records Officer (R35)' },
  iam_operator: { email: process.env.IAM_OPERATOR_EMAIL, plain: 'Provisioning Operator (R38)' },
  faculty_advisor: { email: process.env.FACULTY_ADVISOR_EMAIL, plain: 'Faculty Advisor (R39)' },
};

async function loginAs(page, email, returnTo) {
  const supabaseUrl = (process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL || '').replace(/\/+$/, '');
  const serviceKey = process.env.CAMPX_SUPABASE_SERVICE_ROLE_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY;
  const anonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY || process.env.CAMPX_SUPABASE_ANON_KEY;
  const linkRes = await fetch(`${supabaseUrl}/auth/v1/admin/generate_link`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${serviceKey}`, apikey: serviceKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ type: 'magiclink', email }),
  });
  const linkBody = await linkRes.json();
  const emailOtp = linkBody?.email_otp || linkBody?.properties?.email_otp;
  if (!linkRes.ok || !emailOtp) throw new Error(`generate_link failed for ${email}`);
  const verifyRes = await fetch(`${supabaseUrl}/auth/v1/verify`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${anonKey}`, apikey: anonKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ type: 'email', email, token: emailOtp }),
  });
  const session = await verifyRes.json();
  if (!verifyRes.ok || !session?.access_token) throw new Error(`verify failed for ${email}`);
  const projectRef = new URL(supabaseUrl).hostname.split('.')[0];
  const storageKey = `sb-${projectRef}-auth-token`;
  const sessionJson = JSON.stringify({
    access_token: session.access_token,
    refresh_token: session.refresh_token,
    expires_at: session.expires_at,
    expires_in: session.expires_in,
    token_type: session.token_type || 'bearer',
    user: session.user,
  });
  const cookieVal = `base64-${Buffer.from(sessionJson).toString('base64url')}`;
  await page.context().clearCookies();
  await page.context().addCookies([
    { name: storageKey, value: cookieVal, domain: new URL(BASE).hostname, path: '/', httpOnly: false },
  ]);
  await page.goto(`${BASE}${returnTo}`, { waitUntil: 'domcontentloaded', timeout: 60000 });
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(500);
}

function denied(page) {
  return page.url().includes('/access-denied');
}

async function main() {
  const browser = await chromium.launch({ headless: false });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1440, height: 900 } },
  });
  const page = await context.newPage();

  try {
    // CADM-05-US-025 — Campus Resources denials
    for (const key of [
      'dean',
      'facility_manager',
      'auditor',
      'department_staff',
      'academic_records',
      'iam_operator',
      'faculty_advisor',
    ]) {
      const r = ROLES[key];
      await loginAs(page, r.email, '/college/resources');
      await page.screenshot({ path: path.join(OUT, `cadm05_${key}_denied.png`) });
      record('CADM-05-US-025', `${r.plain} denied on Campus Resources`, denied(page), page.url());
    }

    // CADM-06-US-012 — Reporting denials (+ System Admin R02)
    for (const key of [
      'system_admin',
      'dean',
      'facility_manager',
      'auditor',
      'department_staff',
      'academic_records',
      'iam_operator',
      'faculty_advisor',
    ]) {
      const r = ROLES[key];
      await loginAs(page, r.email, '/college/reports');
      await page.screenshot({ path: path.join(OUT, `cadm06_${key}_denied.png`) });
      record('CADM-06-US-012', `${r.plain} denied on Reporting`, denied(page), page.url());
    }

    // CADM-04 — Auditor (R28) and Provisioning Operator (R38) directory denials
    for (const key of ['auditor', 'iam_operator']) {
      const r = ROLES[key];
      await loginAs(page, r.email, '/college/directory');
      await page.screenshot({ path: path.join(OUT, `cadm04_${key}_denied.png`) });
      record('CADM-04-US-028/049', `${r.plain} denied on Directory`, denied(page), page.url());
    }

    // CADM-04-US-009 rate-limit remains service/API proven; headed burst kept Partial if CADM-04 not up.
    record(
      'CADM-04-US-009',
      'Request-rate limits against scraping',
      false,
      'Carry-over Partial: prior headed 429 step requires CADM-04 live + allowlisted actor; persona seed alone does not close Academic assigned-classes gap'
    );
    record(
      'CADM-04-US-049',
      'Synthetic demo data pack',
      false,
      'Partial: no CADM-02 operator link-request queue; R38 denial above is only allowlist proof'
    );
  } catch (err) {
    record('demo-exception', String(err && err.message ? err.message : err), false);
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(path.join(OUT, 'RESULTS.json'), JSON.stringify({ at: new Date().toISOString(), results }, null, 2));
  const md = [
    '# Demo personas denial headed proof',
    '',
    `Date: ${new Date().toISOString()}`,
    `Viewport: 1440x900`,
    `Result: ${pass} PASS / ${fail} FAIL (intentional Partial rows counted as FAIL)`,
    '',
    '| Story | Step | Result | Detail |',
    '|---|---|---|---|',
    ...results.map(
      (r) =>
        `| ${r.story} | ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/').slice(0, 160)} |`
    ),
    '',
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  console.log(`\nWrote ${OUT} (${pass} pass / ${fail} fail)`);
  // Fail only if a denial that should pass failed
  const hardFail = results.filter(
    (r) => !r.ok && !/Carry-over Partial|Partial:/.test(String(r.detail || ''))
  );
  process.exitCode = hardFail.length ? 1 : 0;
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
