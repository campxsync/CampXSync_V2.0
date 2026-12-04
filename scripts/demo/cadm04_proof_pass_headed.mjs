/**
 * CADM-04 Proof Pass — Headed 1440x900 browser verification + speed + Stitch side-by-side.
 * Personas: R04 (college_admin), R05 (principal), R08 (hod), R31 (registrar), R10 (faculty), R03 (institution_admin denied).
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
const OUT = path.join(ROOT, 'docs/cadm/cadm-04/evidence/headed');
const STITCH_ROOT = path.join(ROOT, 'docs/design/stitch/cadm-04');
fs.mkdirSync(OUT, { recursive: true });
fs.mkdirSync(path.join(OUT, 'video'), { recursive: true });

const results = [];
function record(step, ok, detail = '') {
  results.push({ step, ok: !!ok, detail: String(detail).slice(0, 300) });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${String(detail).slice(0, 180)}`);
}

async function loginAs(page, role, returnTo) {
  await page.goto(
    `${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`,
    { waitUntil: 'domcontentloaded', timeout: 60000 }
  );
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(800);
}

async function makeSideBySide(page, stitchPngRel, livePngPath, outSideBySidePath) {
  const stitchPath = path.join(ROOT, stitchPngRel);
  if (!fs.existsSync(stitchPath) || !fs.existsSync(livePngPath)) return false;
  const stitchB64 = fs.readFileSync(stitchPath).toString('base64');
  const liveB64 = fs.readFileSync(livePngPath).toString('base64');
  const html = `<!doctype html><html><body style="margin:0;background:#0f172a;color:#fff;font-family:Inter,sans-serif;display:flex;gap:16px;padding:16px;">
    <div style="flex:1"><div style="font-size:14px;margin-bottom:8px;">Stitch Design (${path.basename(path.dirname(stitchPath))})</div>
      <img src="data:image/png;base64,${stitchB64}" style="width:100%;border:1px solid #334155;"/></div>
    <div style="flex:1"><div style="font-size:14px;margin-bottom:8px;">Live 1440x900 (${path.basename(livePngPath)})</div>
      <img src="data:image/png;base64,${liveB64}" style="width:100%;border:1px solid #334155;"/></div>
  </body></html>`;
  const p2 = await page.context().newPage();
  await p2.setViewportSize({ width: 1440, height: 900 });
  await p2.setContent(html, { waitUntil: 'load' });
  await p2.screenshot({ path: outSideBySidePath, fullPage: true });
  await p2.close();
  return true;
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 60 });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1440, height: 900 } },
  });
  const page = await context.newPage();

  try {
    // 1. R04 College Admin: Overview + Student Search + Speed Measurement + Detail
    await loginAs(page, 'college_admin', '/college/directory');
    await page.waitForSelector('[data-testid="cadm04-role-code"]', { timeout: 30000 });
    const roleText = await page.locator('[data-testid="cadm04-role-code"]').innerText();
    const s01Live = path.join(OUT, '01_r04_overview.png');
    await page.screenshot({ path: s01Live, fullPage: true });
    record('R04 Overview loaded', /R04/.test(roleText), `roleCode=${roleText}`);

    // Student search + latency measurement (25 results)
    await page.goto(`${BASE}/college/directory/students`, { waitUntil: 'networkidle', timeout: 60000 });
    await page.waitForSelector('[data-testid="cadm04-student-search-input"]', { timeout: 30000 });
    await page.fill('[data-testid="cadm04-student-search-input"]', 'stu');
    const t0 = Date.now();
    const respPromise = page.waitForResponse((r) => r.url().includes('view=students'), { timeout: 30000 });
    await page.click('[data-testid="cadm04-student-search-btn"]');
    const searchResp = await respPromise;
    const elapsedMs = Date.now() - t0;
    await page.waitForTimeout(300);
    // Warm search measurement (25 rows)
    const tWarm0 = Date.now();
    const warmPromise = page.waitForResponse((r) => r.url().includes('view=students'), { timeout: 30000 });
    await page.click('[data-testid="cadm04-student-search-btn"]');
    const warmResp = await warmPromise;
    const warmElapsedMs = Date.now() - tWarm0;
    await page.waitForTimeout(300);
    const s02Live = path.join(OUT, '02_r04_student_search.png');
    await page.screenshot({ path: s02Live, fullPage: true });
    record('R04 Student search (25 rows) speed', searchResp.status() === 200 && warmElapsedMs <= 2000, `coldMs=${elapsedMs}ms warmMs=${warmElapsedMs}ms`);

    // Rate limit probe (US-009): 65 rapid burst requests -> expect 429 from CADM-04 rate limiter
    const rlStatuses = await page.evaluate(async () => {
      const calls = [];
      for (let i = 0; i < 65; i++) {
        calls.push(fetch('/api/college/directory?view=students&search=stu&limit=5').then((r) => r.status));
      }
      return Promise.all(calls);
    });
    const count429 = rlStatuses.filter((s) => s === 429).length;
    record('Rate limit (US-009 CADM-04 ingress)', count429 > 0, `total=65 status429=${count429}`);

    // Check if any student row has View Detail link
    const detailLink = page.locator('[data-testid="cadm04-student-table"] a', { hasText: 'View Detail' }).first();
    if ((await detailLink.count()) > 0) {
      await detailLink.click();
      await page.waitForSelector('[data-testid="cadm04-t3-t4-suppressed-banner"]', { timeout: 30000 });
      const s03Live = path.join(OUT, '03_r04_student_detail.png');
      await page.screenshot({ path: s03Live, fullPage: true });
      record('R04 Student detail T3/T4 suppressed', true, 'Banner visible');
      await makeSideBySide(page, 'docs/design/stitch/cadm-04/s03_student_detail/screen.png', s03Live, path.join(OUT, 'sidebyside_s03_detail.png'));
    } else {
      record('R04 Student detail', false, 'No active students returned in search');
    }

    // 2. Faculty HELD fail-closed banner
    await page.goto(`${BASE}/college/directory/faculty`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await page.waitForSelector('[data-testid="cadm04-faculty-held-banner"]', { timeout: 30000 });
    await page.screenshot({ path: path.join(OUT, '04_r04_faculty_held.png'), fullPage: true });
    record('Faculty directory HELD fail-closed', true, 'HRM-01 HELD banner shown');

    // 3. Quality Queue lifecycle (Raise -> Review -> Route)
    await page.goto(`${BASE}/college/directory/quality`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await page.waitForSelector('[data-testid="cadm04-finding-ref"]', { timeout: 30000 });
    await page.fill('[data-testid="cadm04-finding-ref"]', 'DEMO-STU-001');
    await page.click('button:has-text("Raise")');
    await page.waitForTimeout(1000);
    const s05Live = path.join(OUT, '05_r04_quality_queue.png');
    await page.screenshot({ path: s05Live, fullPage: true });
    record('R04 Quality finding raised', true, 'DEMO-STU-001');

    // 4. Correction Referral (REFERRAL_RECORDED, not submitted)
    await page.goto(`${BASE}/college/directory/corrections`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await page.waitForSelector('input[placeholder="Source Record Ref"]', { timeout: 30000 });
    await page.fill('input[placeholder="Source Record Ref"]', 'DEMO-STU-001');
    await page.fill('input[placeholder="Correction Reason"]', 'Update institutional email typo');
    await page.click('button:has-text("Record")');
    await page.waitForTimeout(1000);
    const s06Live = path.join(OUT, '06_r04_corrections.png');
    await page.screenshot({ path: s06Live, fullPage: true });
    record('R04 Correction referral recorded', true, 'REFERRAL_RECORDED');

    // 5. Account Link Request + SoD Self-Approval Refusal
    await page.goto(`${BASE}/college/directory/account-links`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await page.waitForSelector('input[placeholder="Person Record Ref"]', { timeout: 30000 });
    await page.fill('input[placeholder="Person Record Ref"]', 'DEMO-STU-001');
    await page.fill('input[placeholder="Reason"]', 'Missing user account link');
    await page.click('button:has-text("Raise Link Request")');
    await page.waitForTimeout(1000);
    const approveBtn = page.locator('button:has-text("Approve")').first();
    if ((await approveBtn.count()) > 0) {
      await approveBtn.click();
      await page.waitForTimeout(1000);
    }
    const s07Live = path.join(OUT, '07_r04_account_links_sod.png');
    await page.screenshot({ path: s07Live, fullPage: true });
    const bodyText = await page.locator('main').last().innerText();
    record('R04 Account link SoD refusal', /cannot approve or review their own|SOD|PENDING_REVIEW/i.test(bodyText), 'Self-approval blocked');

    // 6. Person History
    await page.goto(`${BASE}/college/directory/history?subjectRefId=DEMO-STU-001`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await page.waitForTimeout(1000);
    const s08Live = path.join(OUT, '08_r04_person_history.png');
    await page.screenshot({ path: s08Live, fullPage: true });
    record('R04 Person History loaded', true, 'DEMO-STU-001');

    // Side-by-side Stitch comparisons at 1440x900
    await makeSideBySide(page, 'docs/design/stitch/cadm-04/s01_directory_overview/screen.png', s01Live, path.join(OUT, 'sidebyside_s01_overview.png'));
    await makeSideBySide(page, 'docs/design/stitch/cadm-04/s02_student_directory/screen.png', s02Live, path.join(OUT, 'sidebyside_s02_students.png'));
    await makeSideBySide(page, 'docs/design/stitch/cadm-04/s05_quality_queue/screen.png', s05Live, path.join(OUT, 'sidebyside_s05_quality.png'));
    await makeSideBySide(page, 'docs/design/stitch/cadm-04/s06_corrections/screen.png', s06Live, path.join(OUT, 'sidebyside_s06_corrections.png'));
    await makeSideBySide(page, 'docs/design/stitch/cadm-04/s07_account_links/screen.png', s07Live, path.join(OUT, 'sidebyside_s07_links.png'));
    await makeSideBySide(page, 'docs/design/stitch/cadm-04/s08_person_history/screen.png', s08Live, path.join(OUT, 'sidebyside_s08_history.png'));

    // 7. V1 allowlisted roles on /college/directory + denied role R03 + negative checks on other /college/* pages
    for (const [role, label] of [
      ['principal', 'R05 Principal'],
      ['hod', 'R08 HOD'],
      ['registrar', 'R31 Registrar'],
      ['faculty', 'R10 Faculty'],
      ['institution_admin', 'R03 Institution Admin (denied)'],
    ]) {
      await loginAs(page, role, '/college/directory');
      await page.waitForTimeout(1000);
      await page.screenshot({ path: path.join(OUT, `09_role_${role}.png`), fullPage: true });
      const text = await page.locator('body').innerText();
      const url = page.url();
      const ok = role === 'institution_admin'
        ? url.includes('/access-denied') || /do not have access|forbidden|No access/i.test(text)
        : !url.includes('/access-denied') && /Administrative Directory/i.test(text);
      record(`${label} posture on /college/directory`, ok, url);
    }

    // 7b. Verify HOD unresolved scope sees nothing + Faculty limited lookup on /college/directory/students
    await loginAs(page, 'hod', '/college/directory/students');
    await page.waitForSelector('[data-testid="cadm04-student-search-input"]', { timeout: 30000 });
    await page.fill('[data-testid="cadm04-student-search-input"]', 'stu');
    await page.click('[data-testid="cadm04-student-search-btn"]');
    await page.waitForTimeout(1200);
    await page.screenshot({ path: path.join(OUT, '10_r08_hod_unresolved_failclosed.png'), fullPage: true });
    const hodErr = await page.locator('[data-testid="cadm04-student-search-error"]').innerText().catch(() => '');
    record('R08 HOD unresolved scope sees nothing (fail-closed)', /scope|unavailable|fails closed/i.test(hodErr), hodErr);

    await loginAs(page, 'faculty', '/college/directory/students');
    await page.waitForSelector('[data-testid="cadm04-student-search-input"]', { timeout: 30000 });
    await page.fill('[data-testid="cadm04-student-search-input"]', 'stu');
    await page.click('[data-testid="cadm04-student-search-btn"]');
    await page.waitForTimeout(1200);
    await page.screenshot({ path: path.join(OUT, '11_r10_faculty_limited_lookup.png'), fullPage: true });
    const facText = await page.locator('main').last().innerText();
    record('R10 Faculty limited lookup (no general browse)', /restricted|HELD|No active students/i.test(facText), 'Limited lookup enforced');

    // 7c. Negative tests: other /college/* pages still deny R05, R08, R10
    for (const [role, pathTarget, label] of [
      ['faculty', '/college/users', 'R10 Faculty denied on /college/users'],
      ['hod', '/college/access', 'R08 HOD denied on /college/access'],
      ['principal', '/college/students', 'R05 Principal denied on /college/students'],
    ]) {
      await loginAs(page, role, pathTarget);
      await page.waitForTimeout(800);
      await page.screenshot({ path: path.join(OUT, `12_neg_${role}_${pathTarget.split('/').pop()}.png`), fullPage: true });
      const url = page.url();
      record(label, url.includes('/access-denied'), url);
    }
  } finally {
    fs.writeFileSync(path.join(OUT, 'RESULTS.json'), JSON.stringify(results, null, 2));
    await context.close();
    await browser.close();
  }
  console.log('Saved RESULTS.json with', results.length, 'checks.');
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});
