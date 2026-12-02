/**
 * CADM-03 S1 read desks — headed browser evidence.
 * Actors: R04, R05, R31 (allowed); R08 HOD + R03 (forbidden at BFF).
 * Credentials via test-session / .env.audit var names only — never print passwords.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/s1');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
}

async function testSession(page, role, returnTo) {
  await page.goto(
    `${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`,
    { waitUntil: 'domcontentloaded', timeout: 90000 }
  );
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(2000);
}

async function shot(page, name) {
  const file = path.join(OUT, `${name}.png`);
  await page.screenshot({ path: file, fullPage: true });
  return file;
}

async function expectForbiddenApi(page) {
  const api = await page.evaluate(async () => {
    const res = await fetch('/api/college/access?view=overview', { credentials: 'include' });
    const body = await res.json().catch(() => ({}));
    return { status: res.status, errorCode: body.errorCode };
  });
  return api.status === 403 && api.errorCode === 'FORBIDDEN';
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 200 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();

  try {
    for (const [role, label, prefix] of [
      ['college_admin', 'R04', 'r04'],
      ['principal', 'R05', 'r05'],
      ['registrar', 'R31', 'r31'],
    ]) {
      await testSession(page, role, '/college/access');
      const overview = await page.locator('[data-testid="cadm03-overview"]').count();
      const note = await page.locator('[data-testid="cadm03-takes-effect-note"]').count();
      push(`${label} overview`, overview === 1, `overview=${overview} note=${note}`);
      await shot(page, `${prefix}_01_overview`);

      await page.goto(`${BASE}/college/access/catalogue`, { waitUntil: 'domcontentloaded' });
      await page.waitForTimeout(1500);
      const cat = await page.locator('[data-testid="cadm03-catalogue"]').count();
      push(`${label} catalogue`, cat === 1);
      await shot(page, `${prefix}_02_catalogue`);

      await page.goto(`${BASE}/college/access/assignments`, { waitUntil: 'domcontentloaded' });
      await page.waitForTimeout(1500);
      const asn = await page.locator('[data-testid="cadm03-assignments"]').count();
      push(`${label} assignments`, asn === 1);
      await shot(page, `${prefix}_03_assignments`);

      await page.goto(`${BASE}/college/access/effective`, { waitUntil: 'domcontentloaded' });
      await page.waitForTimeout(1500);
      const eff = await page.locator('[data-testid="cadm03-effective-access"]').count();
      push(`${label} effective`, eff === 1);
      await shot(page, `${prefix}_04_effective`);
    }

    await testSession(page, 'hod', '/college/access');
    const r08ForbiddenUi = await page.locator('[data-testid="cadm03-forbidden"]').count();
    const r08Api = await expectForbiddenApi(page);
    push('R08 HOD UI forbidden or empty', r08ForbiddenUi >= 1 || r08Api, `ui=${r08ForbiddenUi} api403=${r08Api}`);
    await shot(page, 'r08_forbidden');

    await testSession(page, 'institution_admin', '/college/access');
    const r03ForbiddenUi = await page.locator('[data-testid="cadm03-forbidden"]').count();
    const r03Api = await expectForbiddenApi(page);
    push('R03 no CADM-03 access', r03ForbiddenUi >= 1 || r03Api, `ui=${r03ForbiddenUi} api403=${r03Api}`);
    await shot(page, 'r03_forbidden');
  } catch (err) {
    push('demo-exception', false, String(err?.message || err));
    await shot(page, 'zz_failure').catch(() => {});
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  const md = [
    '# CADM-03 S1 read desks — headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass} pass / ${fail} fail)`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
    '## Personas',
    '',
    '- R04 `COLLEGE_ADMIN_EMAIL`',
    '- R05 `PRINCIPAL_EMAIL`',
    '- R31 `REGISTRAR_PILOT_EMAIL`',
    '- R08 `HOD_EMAIL` — expect BFF 403',
    '- R03 `INSTITUTION_ADMIN_EMAIL` — expect BFF 403',
    '',
    `Screenshots: \`${path.relative(ROOT, OUT).replace(/\\\\/g, '/')}\``,
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});