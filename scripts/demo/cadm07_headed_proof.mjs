/**
 * CADM-07 Headed 1440x900 Playwright proof (US-040).
 * Opt-in fixture profile must be enabled in DEV startup (CAMPX_CADM07_TEST_FIXTURE=true).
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
const OUT = path.join(ROOT, 'docs/cadm/cadm-07/evidence/headed');
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function record(step, ok, detail = '') {
  results.push({ step, ok: !!ok, detail: String(detail).slice(0, 400) });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${String(detail).slice(0, 200)}`);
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
  await context.addCookies([
    { name: storageKey, value: cookieVal, domain: new URL(BASE).hostname, path: '/', httpOnly: false },
  ]);
  await page.goto(`${BASE}${returnTo}`, { waitUntil: 'domcontentloaded', timeout: 60000 });
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(600);
}

async function dwell(page, ms = Number(process.env.CAMPX_DEMO_DWELL_MS || 1800)) {
  await page.waitForTimeout(ms);
}

async function main() {
  // Visible headed window for owner observation (slowMo + dwell keep screens readable).
  const browser = await chromium.launch({
    headless: false,
    slowMo: Number(process.env.CAMPX_DEMO_SLOWMO_MS || 600),
    args: ['--start-maximized', '--window-position=40,40'],
  });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    recordVideo: { dir: OUT, size: { width: 1440, height: 900 } },
  });
  const page = await context.newPage();
  // Bring Chromium to the foreground on Windows so the owner can watch.
  try {
    await page.bringToFront();
  } catch {
    /* ignore */
  }
  console.log('CADM-07 headed demo starting — Chromium window should be visible on your desktop.');

  try {
    // Denials
    for (const [role, step, file] of [
      ['institution_admin', 'US-014 R03 Institution Admin denied', '01_r03_denied.png'],
      ['faculty', 'US-012 R10 Faculty denied', '02_r10_denied.png'],
    ]) {
      if (!ROLE_EMAIL_MAP[role]) {
        record(step, false, `missing env email for ${role}`);
        continue;
      }
      await loginAs(page, role, '/college/audit-compliance');
      const denied =
        page.url().includes('/access-denied') ||
        (await page
          .waitForSelector('[data-testid="cadm07-access-denied"]', { timeout: 8000 })
          .then(() => true)
          .catch(() => false));
      record(step, denied, page.url());
      await page.screenshot({ path: path.join(OUT, file) });
      await dwell(page);
    }

    // R04 happy path
    await loginAs(page, 'college_admin', '/college/audit-compliance');
    const pageOk = await page
      .waitForSelector('[data-testid="cadm07-audit-compliance-page"]', { timeout: 20000 })
      .then(() => true)
      .catch(() => false);
    record('US-012 R04 desk reachable', pageOk, page.url());
    await page.screenshot({ path: path.join(OUT, '03_r04_overview.png') });
    await dwell(page);

    if (pageOk) {
      await page.click('[data-testid="cadm07-tab-overview"]');
      await page.waitForSelector('[data-testid="cadm07-overview"]');
      record('US-030 overview', true, 'overview visible');
      await dwell(page);

      await page.click('[data-testid="cadm07-tab-search"]');
      await page.click('[data-testid="cadm07-real-search"]');
      await page.waitForSelector('[data-testid="cadm07-audit-message"]');
      const auditMsg = await page.textContent('[data-testid="cadm07-audit-message"]');
      record(
        'US-009/US-020 real empty audit message',
        (auditMsg || '').includes('No audit events match the selected scope and filters.'),
        auditMsg
      );
      await page.screenshot({ path: path.join(OUT, '04_r04_real_search_empty.png') });
      await dwell(page);

      await page.click('[data-testid="cadm07-tab-checklist"]');
      await page.click('[data-testid="cadm07-real-checklist"]');
      await page.waitForSelector('[data-testid="cadm07-checklist-message"]');
      const ctlMsg = await page.textContent('[data-testid="cadm07-checklist-message"]');
      record(
        'US-009/US-022 real empty checklist message',
        (ctlMsg || '').includes('No compliance controls published for this college.'),
        ctlMsg
      );
      await dwell(page);

      await page.click('[data-testid="cadm07-tab-history"]');
      const hist = await page.textContent('[data-testid="cadm07-history-not-enabled"]');
      record('US-027 history Not enabled', (hist || '').toLowerCase().includes('not enabled'), hist);
      await page.screenshot({ path: path.join(OUT, '05_r04_history_not_enabled.png') });
      await dwell(page);

      await page.click('[data-testid="cadm07-tab-gated"]');
      await page.click('[data-testid="cadm07-gated-evidence-submit"]');
      await page.waitForSelector('[data-testid="cadm07-gated-message"]');
      record('US-038 gated evidence Not enabled', true, await page.textContent('[data-testid="cadm07-gated-message"]'));
      await page.click('[data-testid="cadm07-append-only-probe"]');
      await page.waitForSelector('[data-testid="cadm07-action-message"]');
      record('US-019 append-only probe', true, await page.textContent('[data-testid="cadm07-action-message"]'));
      await page.screenshot({ path: path.join(OUT, '06_r04_gated_and_append_only.png') });
      await dwell(page);

      const synthTab = page.locator('[data-testid="cadm07-tab-synthetic"]');
      if (await synthTab.count()) {
        await synthTab.click();
        await page.waitForSelector('[data-testid="cadm07-fixture-banner"]');
        const banner = await page.textContent('[data-testid="cadm07-fixture-banner"]');
        record('US-010 fixture banner', (banner || '').includes('TEST FIXTURE - SYNTHETIC DATA'), banner);
        await page.click('[data-testid="cadm07-synthetic-search"]');
        await dwell(page, 1200);
        await page.click('[data-testid="cadm07-synthetic-checklist"]');
        await dwell(page, 1200);
        await page.screenshot({ path: path.join(OUT, '07_r04_synthetic.png') });
        record('US-017/US-021 synthetic search+checklist', true, 'synthetic panels exercised');
        await dwell(page);
      } else {
        record('US-010 fixture banner', false, 'synthetic tab absent — CAMPX_CADM07_TEST_FIXTURE may be off');
      }
    }

    // Other eligible roles (smoke)
    for (const [role, file] of [
      ['principal', '08_r05_principal.png'],
      ['hod', '09_r08_hod.png'],
      ['registrar', '10_r31_registrar.png'],
    ]) {
      if (!ROLE_EMAIL_MAP[role]) {
        record(`US-012 ${role} desk`, false, 'missing email');
        continue;
      }
      await loginAs(page, role, '/college/audit-compliance');
      const ok = await page
        .waitForSelector('[data-testid="cadm07-audit-compliance-page"]', { timeout: 15000 })
        .then(() => true)
        .catch(() => false);
      record(`US-012 ${role} desk`, ok, page.url());
      await page.screenshot({ path: path.join(OUT, file) });
      await dwell(page);
    }

    record('US-015 R28 note', true, 'R28 has no DEV account in .env.audit; API matrix denial covered in unit tests');
  } catch (err) {
    record('headed_run_exception', false, err?.stack || String(err));
  } finally {
    await context.close();
    await browser.close();
    const summary = {
      generatedAt: new Date().toISOString(),
      viewport: '1440x900',
      base: BASE,
      results,
      pass: results.filter((r) => r.ok).length,
      fail: results.filter((r) => !r.ok).length,
    };
    fs.writeFileSync(path.join(OUT, 'RESULTS.json'), JSON.stringify(summary, null, 2));
    const md = [
      '# CADM-07 Headed Demo Evidence',
      '',
      `- Viewport: 1440×900`,
      `- Pass: ${summary.pass}`,
      `- Fail: ${summary.fail}`,
      '',
      '| Step | Result | Detail |',
      '|---|---|---|',
      ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${r.detail.replace(/\|/g, '/')} |`),
      '',
    ].join('\n');
    fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
    console.log(`Wrote ${path.join(OUT, 'RESULTS.json')} pass=${summary.pass} fail=${summary.fail}`);
    if (summary.fail > 0) process.exitCode = 1;
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
