/**
 * CADM-04 Route Guard Fix — Headed 1440x900 verification for R05, R08, R31, R10, R03, and negative /college/* routes.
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
fs.mkdirSync(OUT, { recursive: true });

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
  await page.waitForTimeout(700);
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 50 });
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const page = await context.newPage();

  try {
    // 1. V1 allowlisted roles on /college/directory + denied R03
    for (const [role, label] of [
      ['principal', 'R05 Principal'],
      ['hod', 'R08 HOD'],
      ['registrar', 'R31 Registrar'],
      ['faculty', 'R10 Faculty'],
      ['institution_admin', 'R03 Institution Admin (denied)'],
    ]) {
      await loginAs(page, role, '/college/directory');
      await page.waitForTimeout(800);
      await page.screenshot({ path: path.join(OUT, `09_role_${role}.png`), fullPage: true });
      const text = await page.locator('body').innerText();
      const url = page.url();
      const ok = role === 'institution_admin'
        ? url.includes('/access-denied') || /do not have access|forbidden|No access/i.test(text)
        : !url.includes('/access-denied') && /Administrative Directory/i.test(text);
      record(`${label} on /college/directory`, ok, url);
    }

    // 2. R05 Principal & R31 Registrar student search (view-only, T3/T4 hidden)
    for (const [role, label] of [
      ['principal', 'R05 Principal student search'],
      ['registrar', 'R31 Registrar student search'],
    ]) {
      await loginAs(page, role, '/college/directory/students');
      await page.waitForSelector('[data-testid="cadm04-student-search-input"]', { timeout: 30000 });
      await page.fill('[data-testid="cadm04-student-search-input"]', 'stu');
      await page.click('[data-testid="cadm04-student-search-btn"]');
      await page.waitForTimeout(1000);
      await page.screenshot({ path: path.join(OUT, `10_${role}_students.png`), fullPage: true });
      const txt = await page.locator('main').last().innerText();
      record(label, /Student Directory/i.test(txt) && !/Edit/i.test(txt), 'View-only T1/T2');
    }

    // 3. R08 HOD unresolved scope sees nothing (fail-closed)
    await loginAs(page, 'hod', '/college/directory/students');
    await page.waitForSelector('[data-testid="cadm04-student-search-input"]', { timeout: 30000 });
    await page.fill('[data-testid="cadm04-student-search-input"]', 'stu');
    await page.click('[data-testid="cadm04-student-search-btn"]');
    await page.waitForTimeout(1000);
    await page.screenshot({ path: path.join(OUT, '10_r08_hod_unresolved_failclosed.png'), fullPage: true });
    const hodErr = await page.locator('[data-testid="cadm04-student-search-error"]').innerText().catch(() => '');
    record('R08 HOD unresolved scope sees nothing (fail-closed)', /scope|unavailable|fails closed/i.test(hodErr), hodErr);

    // 4. R10 Faculty limited lookup (no general student browse)
    await loginAs(page, 'faculty', '/college/directory/students');
    await page.waitForSelector('[data-testid="cadm04-student-search-input"]', { timeout: 30000 });
    await page.fill('[data-testid="cadm04-student-search-input"]', 'stu');
    await page.click('[data-testid="cadm04-student-search-btn"]');
    await page.waitForTimeout(1000);
    await page.screenshot({ path: path.join(OUT, '11_r10_faculty_limited_lookup.png'), fullPage: true });
    const facText = await page.locator('main').last().innerText();
    record('R10 Faculty limited lookup (no general browse)', /restricted|HELD|No active students/i.test(facText), 'Limited lookup enforced');

    // 5. Negative tests: other /college/* pages still deny R05, R08, R10
    for (const [role, pathTarget, label] of [
      ['faculty', '/college/users', 'R10 Faculty denied on /college/users'],
      ['hod', '/college/access', 'R08 HOD denied on /college/access'],
      ['principal', '/college/students', 'R05 Principal denied on /college/students'],
    ]) {
      await loginAs(page, role, pathTarget);
      await page.waitForTimeout(600);
      await page.screenshot({ path: path.join(OUT, `12_neg_${role}_${pathTarget.split('/').pop()}.png`), fullPage: true });
      const url = page.url();
      record(label, url.includes('/access-denied'), url);
    }
  } finally {
    fs.writeFileSync(path.join(OUT, 'ROLES_GUARD_RESULTS.json'), JSON.stringify(results, null, 2));
    await context.close();
    await browser.close();
  }
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});
