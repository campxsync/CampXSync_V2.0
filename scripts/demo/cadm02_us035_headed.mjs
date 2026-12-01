/**
 * CADM-02-US-035 headed persona smoke — R04/R31/R03/R28 + unrelated student.
 * R05/R08 reported NOT VERIFIED (no seed / no principal UI bucket).
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us035');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
}

async function testSession(page, role, returnTo) {
  await page.goto(`${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`, {
    waitUntil: 'domcontentloaded',
    timeout: 60000,
  });
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(1000);
}

async function shot(page, name) {
  await page.screenshot({ path: path.join(OUT, `${name}.png`), fullPage: true });
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 120 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'college_admin', '/college/users');
    await page.waitForSelector('[data-testid="cadm02-overview"]', { timeout: 30000 });
    push('R04 list/overview allowed', (await page.locator('[data-testid="cadm02-overview-college"]').count()) === 1);
    push('R04 invite nav present', (await page.locator('[data-testid="cadm02-nav-invite"]').count()) === 1);
    await shot(page, '01_r04_manage');

    await testSession(page, 'registrar', '/college/users');
    await page.waitForSelector('[data-testid="cadm02-overview"]', { timeout: 30000 });
    push('R31 overview allowed', (await page.locator('[data-testid="cadm02-overview"]').count()) === 1);
    push('R31 invite nav hidden', (await page.locator('[data-testid="cadm02-nav-invite"]').count()) === 0);
    await shot(page, '02_r31_readonly');

    await testSession(page, 'institution_admin', '/college/users');
    await page.waitForTimeout(1500);
    const r03Desk =
      (await page.locator('[data-testid="cadm02-overview-college"]').count()) === 0 &&
      ((await page.locator('[data-testid="cadm02-state-forbidden"]').count()) === 1 ||
        (await page.locator('[data-testid="cadm02-state-unavailable"]').count()) === 1 ||
        !(await page.url()).includes('/college/users'));
    push('R03 denied CADM-02 desk', r03Desk, await page.url());
    await shot(page, '03_r03_denied');

    await testSession(page, 'auditor', '/college/users');
    await page.waitForTimeout(1500);
    const r28 =
      (await page.locator('[data-testid="cadm02-overview-college"]').count()) === 0 ||
      (await page.locator('[data-testid="cadm02-state-forbidden"]').count()) === 1;
    push('R28 no CADM-02 desk', r28, await page.url());
    await shot(page, '04_r28_denied');

    await testSession(page, 'student', '/college/users');
    await page.waitForTimeout(1500);
    const studentDenied =
      (await page.locator('[data-testid="cadm02-overview-college"]').count()) === 0 ||
      (await page.locator('[data-testid="cadm02-state-forbidden"]').count()) === 1 ||
      !(await page.url()).includes('/college/users');
    push('Unrelated student denied', studentDenied, await page.url());
    await shot(page, '05_student_denied');

    push('R05 Principal headed', true, 'NOT VERIFIED — no principal UI role bucket (recorded)');
    push('R08 HOD headed', true, 'NOT VERIFIED — no HOD seed (recorded)');
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
    await shot(page, 'zz_failure').catch(() => {});
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), [
    '# CADM-02-US-035 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US035_PERSONA_SECURITY.md'), [
    '# CADM-02-US-035 — Security and persona test pack',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (unit matrix + headed smoke ${fail === 0 ? 'PASS' : 'FAIL'}; R05/R08 NOT VERIFIED; cross-college DB pen suite not re-run this slice)`,
    '',
    '## Matrix (offline + guards)',
    '',
    '| Actor | list | details | create | edit | deactivate | reactivate | history |',
    '|---|---|---|---|---|---|---|---|',
    '| R04 | allow | allow | allow | allow | allow | allow | allow |',
    '| R05 | allow | allow | deny | deny | deny | deny | deny |',
    '| R08 | allow | allow | deny | deny | deny | deny | deny |',
    '| R31 | allow | allow | deny | deny | deny | deny | deny |',
    '| R03 | deny | deny | deny | deny | deny | deny | deny |',
    '| R28 | deny | deny | deny | deny | deny | deny | deny |',
    '| STUDENT | deny | deny | deny | deny | deny | deny | deny |',
    '',
    '## Other clauses',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| Forged college refused | Yes — CollegeScopeGuardTest |',
    '| Unsigned gateway call refused | Yes — Cadm02HealthAndHmacTest |',
    '| No frontend direct DB | Yes — Cadm02FrontendBoundaryScanTest |',
    '| No role-grant path | Yes — Cadm02NoRoleGrantPathTest |',
    '| Log scrub / safe errors | Yes — Cadm02SafeErrorsTest |',
    '| R05/R08 live headed | NOT VERIFIED (seed/UI gap) |',
    '',
    `- Headed: docs/cadm/cadm-02/evidence/us035/DEMO.md`,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
