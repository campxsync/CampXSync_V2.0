/**
 * CADM-08 course catalogue import headed proof (1440x900) — Principal (R05) + College Admin (R04).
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
const OUT = path.join(ROOT, 'docs/cadm/cadm-08/evidence/course-import/headed');
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function record(step, ok, detail = '') {
  results.push({ step, ok: !!ok, detail: String(detail).slice(0, 500) });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${String(detail).slice(0, 220)}`);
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
};

async function loginAs(page, role, returnTo) {
  const email = ROLE_EMAIL_MAP[role];
  if (!email) throw new Error(`Missing email for role ${role}`);
  const supabaseUrl = (process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL || '').replace(/\/+$/, '');
  const serviceKey = process.env.CAMPX_SUPABASE_SERVICE_ROLE_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY;
  const anonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY || process.env.CAMPX_SUPABASE_ANON_KEY;
  if (!supabaseUrl || !serviceKey || !anonKey) throw new Error('Missing Supabase env vars');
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
  await page.waitForTimeout(800);
}

async function dwell(page, ms = Number(process.env.CAMPX_DEMO_DWELL_MS || 1200)) {
  await page.waitForTimeout(ms);
}

async function main() {
  const browser = await chromium.launch({
    headless: false,
    slowMo: Number(process.env.CAMPX_DEMO_SLOWMO_MS || 250),
  });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    recordVideo: { dir: OUT, size: { width: 1440, height: 900 } },
  });
  const page = await context.newPage();
  const DEPT = process.env.ACD01_PROOF_DEPT || '92816069-ec39-45d1-8288-483b3a5a43c0';
  const stamp = Date.now().toString(36).toUpperCase();
  const csv = [
    'courseCode,courseName,departmentId,totalCredits',
    `HD${stamp}A,Headed Ok,${DEPT},3`,
    `HD${stamp}A,Headed Dup,${DEPT},3`,
    `HD${stamp}B,Bad Dept,00000000-0000-0000-0000-000000000099,2`,
  ].join('\n');

  try {
    // --- College Admin (R04): sees entry, plain denial, no start actions ---
    await loginAs(page, 'college_admin', '/college/integrations');
    await dwell(page);
    await page.screenshot({ path: path.join(OUT, '01_r04_overview.png'), fullPage: true });
    await page.click('[data-testid="cadm08-tab-catalogue"]');
    await dwell(page);
    const denied = page.locator('[data-testid="cadm08-course-import-denied-reason"]');
    const actionsR04 = page.locator('[data-testid="cadm08-course-import-actions"]');
    const deniedVisible = (await denied.count()) > 0;
    const actionsHidden = (await actionsR04.count()) === 0;
    const deniedText = deniedVisible ? await denied.innerText() : '';
    record(
      'r04_plain_denial_no_action',
      deniedVisible && actionsHidden && deniedText.includes('course-write'),
      deniedText.slice(0, 200)
    );
    await page.screenshot({ path: path.join(OUT, '02_r04_catalogue_denied.png'), fullPage: true });

    // --- Principal (R05): start, validate, commit ---
    await loginAs(page, 'principal', '/college/integrations');
    await dwell(page, 2000);
    await page.waitForSelector('[data-testid="cadm08-integrations-page"]', { timeout: 60000 });
    const err = page.locator('[data-testid="cadm08-error"]');
    if ((await err.count()) > 0) {
      record('r05_page_error', false, (await err.innerText()).slice(0, 200));
      await page.screenshot({ path: path.join(OUT, '03_r05_error.png'), fullPage: true });
    }
    await page.waitForSelector('[data-testid="cadm08-tab-catalogue"]', { timeout: 60000 });
    await page.click('[data-testid="cadm08-tab-catalogue"]');
    await dwell(page);
    const actions = page.locator('[data-testid="cadm08-course-import-actions"]');
    record('r05_actions_visible', (await actions.count()) > 0, 'course import actions');
    await page.fill('[data-testid="cadm08-course-import-csv"]', csv);
    await dwell(page, 600);
    await page.click('[data-testid="cadm08-course-import-intake"]');
    await dwell(page, 1500);
    await page.screenshot({ path: path.join(OUT, '03_r05_intake.png'), fullPage: true });
    await page.click('[data-testid="cadm08-course-import-validate"]');
    await dwell(page, 4000);
    const validateBox = page.locator('[data-testid="cadm08-course-import-validate-result"]');
    const validateText = (await validateBox.count()) > 0 ? await validateBox.innerText() : '';
    record(
      'r05_validate_results',
      validateText.includes('VALID') || validateText.includes('INVALID'),
      validateText.slice(0, 220)
    );
    await page.screenshot({ path: path.join(OUT, '04_r05_validate.png'), fullPage: true });
    await page.click('[data-testid="cadm08-course-import-commit"]');
    await dwell(page, 5000);
    const commitBox = page.locator('[data-testid="cadm08-course-import-commit-result"]');
    const commitText = (await commitBox.count()) > 0 ? await commitBox.innerText() : '';
    const actionMsg = page.locator('[data-testid="cadm08-action-msg"]');
    const actionText = (await actionMsg.count()) > 0 ? await actionMsg.innerText() : '';
    record(
      'r05_commit_partial_draft_note',
      commitText.includes('CREATED') ||
        commitText.includes('REJECTED') ||
        commitText.includes('DUPLICATE') ||
        /draft/i.test(actionText),
      `${actionText.slice(0, 120)} | ${commitText.slice(0, 160)}`
    );
    await page.screenshot({ path: path.join(OUT, '05_r05_commit.png'), fullPage: true });
    await page.click('[data-testid="cadm08-tab-history"]');
    await dwell(page);
    await page.screenshot({ path: path.join(OUT, '06_r05_history.png'), fullPage: true });
    record('r05_history_tab', true, 'history tab captured');
  } catch (e) {
    record('headed_fatal', false, String(e.message || e).slice(0, 400));
    await page.screenshot({ path: path.join(OUT, '99_fatal.png'), fullPage: true }).catch(() => {});
  } finally {
    await context.close();
    await browser.close();
    fs.writeFileSync(
      path.join(OUT, 'RESULTS.json'),
      JSON.stringify(
        {
          generatedAt: new Date().toISOString(),
          viewport: '1440x900',
          results,
          passCount: results.filter((r) => r.ok).length,
          failCount: results.filter((r) => !r.ok).length,
        },
        null,
        2
      )
    );
  }
}

main().catch((e) => {
  console.error(e);
  process.exit(2);
});
