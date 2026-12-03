/**
 * CADM-03 Partial Stories Headed Proof (US-008, US-013, US-033).
 * Saves screenshots, video, and DEMO.md under docs/cadm/cadm-03/evidence/final_partial/.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/final_partial');
const BASE = process.env.CAMPX_UI_BASE || 'http://127.0.0.1:3000';
fs.mkdirSync(OUT, { recursive: true });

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

const R01 = {
  email: process.env.PLATFORM_ADMIN_EMAIL || 'platformadmin.campx@gmail.com',
  password: process.env.PLATFORM_ADMIN_PW || '',
};
const R04 = {
  email: process.env.COLLEGE_ADMIN_EMAIL || 'campxsync@gmail.com',
  password: process.env.COLLEGE_ADMIN_PW || '',
};

const results = [];
const push = (step, ok, detail = '', shotName = '') => {
  results.push({ step, ok, detail, shotName });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
};

async function safeGoto(page, url) {
  try {
    await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 60000 });
  } catch (e) {
    if (!/ERR_ABORTED|interrupted/i.test(String(e?.message || e))) throw e;
  }
  await page.waitForTimeout(800);
}

async function loginUi(page, email, password, returnTo) {
  await page.context().clearCookies();
  await safeGoto(page, `${BASE}/login?returnTo=${encodeURIComponent(returnTo)}`);
  await page.fill('input[type="email"], input[name="email"]', email);
  await page.fill('input[type="password"], input[name="password"]', password);
  await Promise.all([
    page.waitForNavigation({ waitUntil: 'domcontentloaded', timeout: 10000 }).catch(() => {}),
    page.click('button[type="submit"]'),
  ]);
  await page.waitForTimeout(2500);
}

async function shot(page, name) {
  await page.screenshot({ path: path.join(OUT, name), fullPage: true });
  return name;
}

async function main() {
  if (!R01.password || !R04.password) {
    throw new Error('Missing R01 or R04 password in .env.audit');
  }

  const browser = await chromium.launch({ headless: false });
  const context = await browser.newContext({
    viewport: { width: 1366, height: 900 },
    recordVideo: { dir: OUT },
  });
  const page = await context.newPage();

  try {
    // --- US-008 (1/2): IADM-08 Platform Operations Audit Desk (R01) ---
    await loginUi(page, R01.email, R01.password, '/platform/operations');
    await safeGoto(page, `${BASE}/platform/operations`);
    await page.getByTestId('iadm08-platform-desk').waitFor({ timeout: 20000 });
    await page.waitForFunction(() => !document.querySelector('[data-testid="iadm08-loading"]'), null, { timeout: 45000 }).catch(() => {});
    await page.getByTestId('iadm08-tab-audit').click();
    await page.getByTestId('iadm08-audit-action').waitFor({ timeout: 15000 });
    await page.getByTestId('iadm08-audit-action').fill('CADM03_');
    await page.getByTestId('iadm08-audit-search').click();
    await page.waitForFunction(() => {
      const rows = document.querySelectorAll('[data-testid^="iadm08-audit-row-"]');
      const err = document.querySelector('[data-testid="iadm08-error"]');
      return rows.length > 0 || !!err;
    }, null, { timeout: 25000 }).catch(() => {});
    const iadm08Rows = await page.locator('[data-testid^="iadm08-audit-row-"]').count();
    const iadm08Text = await page.getByTestId('iadm08-audit-panel').textContent().catch(() => '');
    const hasCadm03InIadm08 = iadm08Rows > 0 && /CADM03_/i.test(iadm08Text || '');
    push('US-008 IADM-08 platform audit shows CADM03_*', hasCadm03InIadm08, `rows=${iadm08Rows}`,
      await shot(page, 'us008_iadm08_platform_audit.png'));

    // --- US-008 (2/2): College Access Audit UI (R04) ---
    await loginUi(page, R04.email, R04.password, '/college/access/audit');
    await safeGoto(page, `${BASE}/college/access/audit`);
    await page.getByTestId('cadm03-audit-trail').waitFor({ timeout: 20000 });
    await page.waitForTimeout(1500);
    const collegeAuditText = await page.getByTestId('cadm03-audit-trail').textContent().catch(() => '');
    const hasCadm03InCollege = /CADM03_/i.test(collegeAuditText || '');
    push('US-008 College audit UI shows CADM03_*', hasCadm03InCollege, '',
      await shot(page, 'us008_college_audit.png'));

    // --- US-013: Assignment Detail History Timeline (R04) ---
    await safeGoto(page, `${BASE}/college/access/assignments`);
    await page.getByTestId('cadm03-assignments').waitFor({ timeout: 20000 });
    await page.waitForFunction(() => {
      const link = document.querySelector('[data-testid^="cadm03-assignment-link-"]');
      const empty = document.querySelector('[data-testid="cadm03-state-unavailable"]');
      return !!link || !!empty;
    }, null, { timeout: 15000 }).catch(() => {});
    const firstLink = page.locator('[data-testid^="cadm03-assignment-link-"]').first();
    let us013Ok = false;
    let us013Detail = 'no assignments found';
    if ((await firstLink.count()) > 0) {
      await firstLink.click();
      await page.getByTestId('cadm03-assignment-detail').waitFor({ timeout: 20000 });
      await page.getByTestId('cadm03-assignment-detail').getByText('Assignment ID').waitFor({ timeout: 20000 });
      await page.waitForTimeout(400);
      const stepCount = await page.locator('[data-testid^="cadm03-history-step-"]').count();
      const histText = await page.getByTestId('cadm03-assignment-history').textContent().catch(() => '');
      const hasPlaceholder = /not available in Release 1/i.test(histText || '');
      us013Ok = stepCount > 0 && !hasPlaceholder;
      us013Detail = `steps=${stepCount}, placeholder=${hasPlaceholder}`;
    }
    push('US-013 Assignment detail renders status history timeline', us013Ok, us013Detail,
      await shot(page, 'us013_history_timeline.png'));

    // --- US-033: Validity window (past validTo shows Expired & grants no access) ---
    // Find a subject in college scope from assignments list
    await safeGoto(page, `${BASE}/college/access/assignments`);
    await page.getByTestId('cadm03-assignments').waitFor({ timeout: 20000 });
    await page.waitForTimeout(1500);

    // Pick a subject user ID from an existing row or fallback to R31/faculty test user
    const bodyJson = await page.evaluate(async () => {
      const r = await fetch('/api/college/access?view=assignments', { cache: 'no-store' });
      return r.json().catch(() => ({}));
    });
    const existingItems = Array.isArray(bodyJson.items) ? bodyJson.items : [];
    const targetSubject = existingItems.find((x) => x.subjectUserId)?.subjectUserId || '619b460b-d7f9-46b6-b11a-56045a130a52';

    // Submit a temporary request for R33 (if not open) or R10 with past validity window (2026-11-01 to 2026-11-30)
    await safeGoto(page, `${BASE}/college/access/request`);
    await page.getByTestId('cadm03-new-request').waitFor({ timeout: 15000 });
    await page.getByTestId('cadm03-request-subject').fill(targetSubject);
    await page.getByTestId('cadm03-request-role').selectOption('R33').catch(async () => {
      await page.getByTestId('cadm03-request-role').selectOption('R10');
    });
    await page.getByTestId('cadm03-request-valid-from').fill('2026-11-01');
    await page.getByTestId('cadm03-request-valid-to').fill('2026-11-30');
    await page.getByTestId('cadm03-request-reason').fill('US-033 validity window expired test');
    await page.getByTestId('cadm03-request-submit').click();
    await page.waitForTimeout(2000);

    // Check /college/access/review?expiredOnly=true
    await safeGoto(page, `${BASE}/college/access/review`);
    await page.getByTestId('cadm03-access-review').waitFor({ timeout: 15000 });
    await page.getByTestId('cadm03-review-filter-expired').check();
    await page.waitForTimeout(1500);
    const reviewText = await page.getByTestId('cadm03-access-review').textContent().catch(() => '');
    const showsExpired = /Expired/i.test(reviewText || '');
    push('US-033 Expired assignment shows as Expired in review', showsExpired, '',
      await shot(page, 'us033_expired_review.png'));

    // Check /college/access/effective for targetSubject -> expired role is NOT in activeAssignments
    await safeGoto(page, `${BASE}/college/access/effective?subjectUserId=${encodeURIComponent(targetSubject)}`);
    await page.getByTestId('cadm03-effective-access').waitFor({ timeout: 15000 });
    await page.waitForTimeout(1500);
    const effJson = await page.evaluate(async (subj) => {
      const r = await fetch(`/api/college/access?view=effective&subjectUserId=${encodeURIComponent(subj)}`, { cache: 'no-store' });
      return r.json().catch(() => ({}));
    }, targetSubject);
    const activeList = Array.isArray(effJson.activeAssignments) ? effJson.activeAssignments : [];
    const expiredInActive = activeList.some((a) => a.validTo && String(a.validTo).slice(0, 10) < '2026-12-03');
    push('US-033 Expired assignment grants no access in effective view', !expiredInActive, `activeCount=${activeList.length}`,
      await shot(page, 'us033_effective_no_access.png'));

  } finally {
    await context.close();
    await browser.close();
  }

  const lines = [
    '# CADM-03 Partial Stories Headed Proof (US-008, US-013, US-033)',
    '',
    `Generated: ${new Date().toISOString()}`,
    '',
    '| Step | Result | Detail | Screenshot |',
    '|---|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${r.detail || '—'} | ${r.shotName || '—'} |`),
    '',
  ];
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), lines.join('\n'));
  const failed = results.filter((r) => !r.ok).length;
  console.log(`\nSummary: ${results.length - failed}/${results.length} PASS`);
  process.exit(failed > 0 ? 1 : 0);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
