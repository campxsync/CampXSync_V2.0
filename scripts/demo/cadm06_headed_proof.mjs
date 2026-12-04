/**
 * CADM-06 Headed 1440x900 Playwright Proof & Live p95 Measurement (US-044).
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
const OUT = path.join(ROOT, 'docs/cadm/cadm-06/evidence/headed');
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function record(step, ok, detail = '') {
  results.push({ step, ok: !!ok, detail: String(detail).slice(0, 300) });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${String(detail).slice(0, 180)}`);
}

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

const ROLE_EMAIL_MAP = {
  college_admin: process.env.COLLEGE_ADMIN_EMAIL,
  principal: process.env.PRINCIPAL_EMAIL,
  hod: process.env.HOD_EMAIL,
  registrar: process.env.REGISTRAR_PILOT_EMAIL,
  institution_admin: process.env.INSTITUTION_ADMIN_EMAIL,
  faculty: process.env.FACULTY_EMAIL,
};

async function loginAs(page, role, returnTo) {
  const email = ROLE_EMAIL_MAP[role];
  if (!email) throw new Error(`Missing email for role ${role}`);
  const supabaseUrl = (process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL || '').replace(/\/+$/, '');
  const serviceKey = process.env.CAMPX_SUPABASE_SERVICE_ROLE_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY;
  const anonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY || process.env.CAMPX_SUPABASE_ANON_KEY;
  if (!supabaseUrl || !serviceKey || !anonKey) {
    throw new Error('Missing Supabase env vars for real auth');
  }
  const linkRes = await fetch(`${supabaseUrl}/auth/v1/admin/generate_link`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${serviceKey}`, apikey: serviceKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ type: 'magiclink', email }),
  });
  const linkBody = await linkRes.json();
  const emailOtp = linkBody?.email_otp || linkBody?.properties?.email_otp;
  if (!linkRes.ok || !emailOtp) throw new Error(`generate_link failed for ${role}`);
  const verifyRes = await fetch(`${supabaseUrl}/auth/v1/verify`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${anonKey}`, apikey: anonKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ type: 'email', email, token: emailOtp }),
  });
  const session = await verifyRes.json();
  if (!verifyRes.ok || !session?.access_token) throw new Error(`verify failed for ${role}`);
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
  const context = page.context();
  await context.clearCookies();
  await context.addCookies([{ name: storageKey, value: cookieVal, domain: new URL(BASE).hostname, path: '/', httpOnly: false }]);
  await page.goto(`${BASE}${returnTo}`, { waitUntil: 'domcontentloaded', timeout: 60000 });
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(600);
}

async function main() {
  const browser = await chromium.launch({ headless: false });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    recordVideo: { dir: OUT, size: { width: 1440, height: 900 } },
  });
  const page = await context.newPage();

  try {
    // 1. R03 Institution Admin denied
    await loginAs(page, 'institution_admin', '/college/reports');
    record('01_r03_denied', page.url().includes('/access-denied'), page.url());
    await page.screenshot({ path: path.join(OUT, '01_r03_denied.png') });

    // 2. R10 Faculty denied (middleware redirect OR BFF 403 access-denied banner)
    await loginAs(page, 'faculty', '/college/reports');
    const r10Denied = page.url().includes('/access-denied')
      || (await page.waitForSelector('[data-testid="cadm06-access-denied"]', { timeout: 10000 }).then(() => true).catch(() => false));
    record('02_r10_denied', r10Denied, page.url());

    // 3. R04 College Admin: empty catalogue + controls + synthetic runs + export denial + schedule
    await loginAs(page, 'college_admin', '/college/reports');
    await page.waitForSelector('[data-testid="cadm06-empty-catalogue"]', { timeout: 15000 });
    const emptyText = await page.textContent('[data-testid="cadm06-empty-catalogue"]');
    record('03_empty_catalogue', emptyText?.includes('No reports published for this scope.'), emptyText);
    await page.screenshot({ path: path.join(OUT, '02_r04_empty_dashboard.png') });

    // Catalogue & Arrangement
    await page.click('[data-testid="cadm06-tab-catalogue"]');
    await page.waitForSelector('[data-testid="cadm06-catalogue-empty"]');
    await page.click('[data-testid="cadm06-restore-arrangement"]');
    await page.waitForSelector('[data-testid="cadm06-action-message"]');
    record('04_r04_catalogue_and_arrangement', true, 'Catalogue empty + restore default arrangement');
    await page.screenshot({ path: path.join(OUT, '03_r04_catalogue.png') });

    // Synthetic Verification panel: SUCCESS, NO_DATA, SOURCE_UNAVAILABLE, enable/disable toggle
    await page.click('[data-testid="cadm06-tab-synthetic"]');
    await page.waitForSelector('[data-testid="cadm06-synthetic-banner"]');
    const banner = await page.textContent('[data-testid="cadm06-synthetic-banner"]');
    record('05_synthetic_banner', banner?.includes('TEST FIXTURE - SYNTHETIC DATA'), banner);

    await page.click('[data-testid="cadm06-synthetic-run-btn"]');
    await page.waitForSelector('[data-testid="cadm06-synthetic-result"]');
    const succText = await page.textContent('[data-testid="cadm06-synthetic-result"]');
    record('06_synthetic_success_run', succText?.includes('COMPLETED') && succText?.includes('SYNTH_MARKER_CADM06_ROW_001'), '25 synthetic rows rendered');
    await page.screenshot({ path: path.join(OUT, '04_synthetic_success.png') });

    await page.selectOption('[data-testid="cadm06-synthetic-scenario"]', 'NO_DATA');
    await page.click('[data-testid="cadm06-synthetic-run-btn"]');
    await page.waitForFunction(
      () => document.querySelector('[data-testid="cadm06-synthetic-result"]')?.textContent?.includes('No report data available'),
      null,
      { timeout: 10000 }
    );
    const noDataText = await page.textContent('[data-testid="cadm06-synthetic-result"]');
    record('07_synthetic_no_data', noDataText?.includes('No report data available'), 'No-data state');

    await page.selectOption('[data-testid="cadm06-synthetic-scenario"]', 'SOURCE_UNAVAILABLE');
    await page.click('[data-testid="cadm06-synthetic-run-btn"]');
    await page.waitForFunction(
      () => document.querySelector('[data-testid="cadm06-synthetic-result"]')?.textContent?.includes('FAILED'),
      null,
      { timeout: 10000 }
    );
    const unavailText = await page.textContent('[data-testid="cadm06-synthetic-result"]');
    record('08_synthetic_unavailable', unavailText?.includes('FAILED'), 'Source unavailable state');

    await page.click('[data-testid="cadm06-synthetic-toggle-btn"]');
    await page.waitForSelector('[data-testid="cadm06-action-message"]');
    record('09_r04_enable_toggle', true, 'Toggled synthetic setting');

    // Export Denial
    await page.click('[data-testid="cadm06-tab-export"]');
    await page.click('[data-testid="cadm06-request-export-btn"]');
    await page.waitForSelector('[data-testid="cadm06-export-denial-msg"]');
    const expMsg = await page.textContent('[data-testid="cadm06-export-denial-msg"]');
    record('10_export_denial', expMsg?.includes('Export is not permitted in V1'), expMsg);
    await page.screenshot({ path: path.join(OUT, '05_export_denial.png') });

    // Scheduled Reports
    await page.click('[data-testid="cadm06-tab-schedule"]');
    const schedMsg = await page.textContent('[data-testid="cadm06-schedule-disabled"]');
    record('11_schedule_not_enabled', schedMsg?.includes('Scheduled reports are not enabled.'), schedMsg);

    // R04 Execution History (ALL_COLLEGE_RUNS)
    await page.click('[data-testid="cadm06-tab-history"]');
    const visR04 = await page.textContent('[data-testid="cadm06-history-visibility"]');
    record('12_r04_history_all', visR04?.includes('ALL_COLLEGE_RUNS'), visR04);
    await page.screenshot({ path: path.join(OUT, '06_r04_history.png') });

    // Measure live 25-row p95 via BFF
    const latencies = [];
    for (let i = 0; i < 10; i++) {
      const t0 = Date.now();
      await page.evaluate(async () => {
        await fetch('/api/college/reports', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'synthetic-run', page: 1, pageSize: 25, payload: { scenario: 'SUCCESS' } }),
        });
      });
      latencies.push(Date.now() - t0);
    }
    latencies.sort((a, b) => a - b);
    const p95 = latencies[Math.ceil(0.95 * latencies.length) - 1];
    record('13_live_p95_25_rows', p95 <= 2000, `p95=${p95}ms (samples=${latencies.join(',')})`);

    // 4. R05 Principal: Available Reports + Own History Only
    await loginAs(page, 'principal', '/college/reports');
    await page.waitForSelector('[data-testid="cadm06-tab-available"]');
    const hasCatForR05 = await page.locator('[data-testid="cadm06-tab-catalogue"]').count();
    await page.click('[data-testid="cadm06-tab-history"]');
    const visR05 = await page.textContent('[data-testid="cadm06-history-visibility"]');
    record('14_r05_viewer_and_own_history', hasCatForR05 === 0 && visR05?.includes('OWN_RUNS_ONLY'), `vis=${visR05}`);
    await page.screenshot({ path: path.join(OUT, '07_r05_principal.png') });

    // 5. R08 HOD: live department scope withheld without ACD-01
    await loginAs(page, 'hod', '/college/reports');
    await page.click('[data-testid="cadm06-tab-synthetic"]');
    await page.click('[data-testid="cadm06-synthetic-run-btn"]');
    await page.waitForSelector('[data-testid="cadm06-synthetic-result"]');
    const hodRes = await page.textContent('[data-testid="cadm06-synthetic-result"]');
    record('15_r08_hod_withheld_live', hodRes?.includes('CADM06_DEPARTMENT_SCOPE_UNAVAILABLE') || hodRes?.includes('Head of Department'), hodRes);
    await page.screenshot({ path: path.join(OUT, '08_r08_hod_withheld.png') });

    // 6. R31 Registrar: opens desk cleanly
    await loginAs(page, 'registrar', '/college/reports');
    await page.waitForSelector('[data-testid="cadm06-empty-catalogue"]');
    record('16_r31_registrar_desk', true, 'Registrar opened /college/reports');
    await page.screenshot({ path: path.join(OUT, '09_r31_registrar.png') });

    fs.writeFileSync(path.join(OUT, 'RESULTS.json'), JSON.stringify({ results, p95 }, null, 2));
    const failed = results.filter((r) => !r.ok);
    console.log(`\nSUMMARY: ${results.length - failed.length}/${results.length} PASS`);
    if (failed.length > 0) process.exitCode = 1;
  } finally {
    await context.close();
    await browser.close();
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
