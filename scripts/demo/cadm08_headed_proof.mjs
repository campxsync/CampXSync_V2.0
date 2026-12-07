/**
 * CADM-08 Headed 1440x900 Playwright proof (S3).
 * Requires local stack with CAMPX_CADM08_ALLOWLIST=R04,R05,R31 and optional CAMPX_CADM08_TEST_FIXTURE=true.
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
const OUT = path.join(ROOT, 'docs/cadm/cadm-08/evidence/headed');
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
  registrar: process.env.REGISTRAR_PILOT_EMAIL,
  institution_admin: process.env.INSTITUTION_ADMIN_EMAIL,
  faculty: process.env.FACULTY_EMAIL,
  hod: process.env.HOD_EMAIL,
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

async function dwell(page, ms = Number(process.env.CAMPX_DEMO_DWELL_MS || 1200)) {
  await page.waitForTimeout(ms);
}

async function main() {
  const browser = await chromium.launch({
    headless: false,
    slowMo: Number(process.env.CAMPX_DEMO_SLOWMO_MS || 400),
    args: ['--start-maximized', '--window-position=40,40'],
  });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    recordVideo: { dir: OUT, size: { width: 1440, height: 900 } },
  });
  const page = await context.newPage();
  try {
    await page.bringToFront();
  } catch {
    /* ignore */
  }
  console.log('CADM-08 headed demo starting — Chromium window should be visible.');

  try {
    for (const [role, step, file] of [
      ['institution_admin', 'R03 institution admin denied', '01_r03_denied.png'],
      ['faculty', 'R10 faculty denied', '02_r10_denied.png'],
      ['hod', 'R08 HOD denied (college-only V1)', '03_r08_denied.png'],
    ]) {
      if (!ROLE_EMAIL_MAP[role]) {
        record(step, false, `persona email missing for ${role} — Partial`);
        continue;
      }
      await loginAs(page, role, '/college/integrations');
      await dwell(page);
      const denied =
        page.url().includes('access-denied') ||
        (await page.locator('[data-testid="cadm08-error"]').count()) > 0;
      await page.screenshot({ path: path.join(OUT, file), fullPage: true });
      record(step, denied, page.url());
    }

    await loginAs(page, 'college_admin', '/college/integrations');
    await dwell(page, 1800);
    const pageOk = (await page.locator('[data-testid="cadm08-integrations-page"]').count()) > 0;
    await page.screenshot({ path: path.join(OUT, '04_r04_overview.png'), fullPage: true });
    record('R04 College Admin opens College Integrations', pageOk, page.url());

    await page.click('[data-testid="cadm08-tab-catalogue"]');
    await dwell(page);
    const emptyMsg = await page.locator('[data-testid="cadm08-catalogue-message"]').innerText();
    await page.screenshot({ path: path.join(OUT, '05_r04_empty_catalogue.png'), fullPage: true });
    record('R04 empty catalogue message', emptyMsg.toLowerCase().includes('no integrations'), emptyMsg);

    await page.click('[data-testid="cadm08-tab-export"]');
    await dwell(page);
    const exportReason = await page.locator('[data-testid="cadm08-export-reason"]').innerText();
    await page.screenshot({ path: path.join(OUT, '06_r04_export_disabled.png'), fullPage: true });
    record('R04 export disabled (IADM-05)', exportReason.includes('IADM-05') || exportReason.length > 10, exportReason);

    await page.click('[data-testid="cadm08-tab-history"]');
    await dwell(page);
    const histMsg = await page.locator('[data-testid="cadm08-history-message"]').innerText();
    await page.screenshot({ path: path.join(OUT, '07_r04_history_empty.png'), fullPage: true });
    record('R04 history empty message', histMsg.toLowerCase().includes('no saved'), histMsg);

    if (ROLE_EMAIL_MAP.principal) {
      await loginAs(page, 'principal', '/college/integrations');
      await dwell(page);
      const pOk = (await page.locator('[data-testid="cadm08-integrations-page"]').count()) > 0;
      await page.screenshot({ path: path.join(OUT, '08_r05_principal.png'), fullPage: true });
      record('R05 Principal opens College Integrations', pOk, page.url());
    } else {
      record('R05 Principal opens College Integrations', false, 'persona missing — Partial');
    }

    if (ROLE_EMAIL_MAP.registrar) {
      await loginAs(page, 'registrar', '/college/integrations');
      await dwell(page);
      const rOk = (await page.locator('[data-testid="cadm08-integrations-page"]').count()) > 0;
      await page.screenshot({ path: path.join(OUT, '09_r31_registrar.png'), fullPage: true });
      record('R31 Registrar opens College Integrations', rOk, page.url());
    } else {
      record('R31 Registrar opens College Integrations', false, 'persona missing — Partial');
    }
  } catch (err) {
    record('fatal', false, err?.message || String(err));
  } finally {
    await context.close();
    await browser.close();
    const pass = results.filter((r) => r.ok).length;
    const fail = results.filter((r) => !r.ok).length;
    const summary = { pass, fail, total: results.length, results, generatedAt: new Date().toISOString() };
    fs.writeFileSync(path.join(OUT, 'RESULTS.json'), JSON.stringify(summary, null, 2));
    console.log(`CADM-08 headed proof complete: ${pass}/${results.length} pass`);
    process.exit(fail > 0 ? 1 : 0);
  }
}

main();
