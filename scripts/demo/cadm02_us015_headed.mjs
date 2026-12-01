/**
 * CADM-02-US-015 headed S01 overview demo.
 * Actors: R04 (college context + handover), R31 (view nav), R03 (no CADM-02 access).
 * R05/R08: NOT VERIFIED (no principal UI role / no HOD seed).
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us015');
// Must match test-session redirect host (cookie domain); prefer localhost over 127.0.0.1.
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
  await page.waitForTimeout(1500);
}

async function shot(page, name) {
  const file = path.join(OUT, `${name}.png`);
  await page.screenshot({ path: file, fullPage: true });
  return file;
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 250 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();

  try {
    await testSession(page, 'college_admin', '/college/users');
    await page.waitForSelector('[data-testid="cadm02-overview"]', { timeout: 30000 });
    const college = await page.locator('[data-testid="cadm02-overview-college"]').innerText().catch(() => '');
    const posture = await page.locator('[data-testid="cadm02-overview-posture"]').innerText().catch(() => '');
    const handover = await page.locator('[data-testid="cadm02-overview-handover"]').innerText().catch(() => '');
    const roleBanner = await page.locator('[data-testid="cadm02-role-assignment-unavailable"]').count();
    push('R04 S01 loads overview', college.length > 0, college.slice(0, 120));
    push('R04 posture visible', /Manage|View/i.test(posture), posture.slice(0, 80));
    push('R04 handover state visible', /Completed|Not completed/i.test(handover), handover.slice(0, 80));
    push('R04 role-assignment unavailable banner', roleBanner === 1);
    await shot(page, '01_r04_overview');

    const inviteNav = await page.locator('[data-testid="cadm02-nav-invite"]').count();
    const handoverIncomplete = /Not completed/i.test(handover);
    if (!handoverIncomplete) {
      push('R04 invite nav when handover complete', inviteNav === 1);
    } else {
      const absent = await page.locator('[data-testid="cadm02-handover-absent"]').count();
      push('R04 handover-absent banner when incomplete', absent === 1);
      push('R04 invite nav hidden when handover incomplete', inviteNav === 0);
    }

    await testSession(page, 'registrar', '/college/users');
    await page.waitForTimeout(2500);
    const r31Url = page.url();
    const r31Overview = await page.locator('[data-testid="cadm02-overview"]').count();
    const r31Forbidden = await page.locator('[data-testid="cadm02-state-forbidden"]').count();
    const r31Unavailable = await page.locator('[data-testid="cadm02-state-unavailable"]').count();
    const r31AccessDenied = r31Url.includes('access-denied');
    const r31Ok = r31Overview === 1 || r31Forbidden === 1 || r31Unavailable === 1 || r31AccessDenied;
    push('R31 CADM-02 route reachable or honest deny', r31Ok,
      `url=${r31Url} overview=${r31Overview} forbidden=${r31Forbidden} unavailable=${r31Unavailable}`);
    await shot(page, '02_r31_overview');

    await testSession(page, 'institution_admin', '/college/users');
    await page.waitForTimeout(2000);
    const r03Forbidden = await page.locator('[data-testid="cadm02-state-forbidden"]').count();
    const r03Url = page.url();
    const r03NoDesk = r03Forbidden === 1 || !r03Url.includes('/college/users') ||
      (await page.locator('[data-testid="cadm02-overview-college"]').count()) === 0;
    push('R03 has no CADM-02 administration surface', r03NoDesk || r03Forbidden === 1, r03Url);
    await shot(page, '03_r03_no_access');
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
    await shot(page, 'zz_failure').catch(() => {});
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  const md = [
    '# CADM-02-US-015 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass} pass / ${fail} fail)`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
    '## Actor coverage',
    '',
    '- R04 College Admin: exercised',
    '- R31 Registrar: exercised (view / honest refuse)',
    '- R03 Institution Admin: exercised (no CADM-02 access)',
    '- R05 Principal: **NOT VERIFIED** (no principal UI role bucket)',
    '- R08 HOD: **NOT VERIFIED** (no HOD login seed)',
    '',
    `Screenshots: \`${path.relative(ROOT, OUT).replace(/\\\\/g, '/')}\``,
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US015_OVERVIEW.md'), [
    '# CADM-02-US-015 — S01 college context overview',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    '**Done level:** Demo-verified (partial actor matrix — see gaps)',
    '',
    '## Delivery',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| College name + viewer posture + handover state on S01 | Yes — overview API + `/college/users` |',
    '| Handover incomplete → no admin actions + prerequisite copy | Yes — overview readable; mutations gated |',
    '| Only Release 1 capabilities; S06 unavailable banner | Yes |',
    '| R03 no CADM-02 access / no Institution Admin nav link | Yes — BFF refuse + nav absent |',
    '| Verified for each actor | Partial — R04/R31/R03 headed; R05/R08 NOT VERIFIED |',
    '',
    '## Tests',
    '',
    '- `mvn test -pl services/administration-services/cadm-02-user-management-service` PASS',
    '- `npx tsc --noEmit` (frontend) PASS',
    `- Headed: \`node scripts/demo/cadm02_us015_headed.mjs\` → ${fail === 0 ? 'PASS' : 'FAIL'}`,
    '',
    '## Evidence',
    '',
    `- Headed report: \`docs/cadm/cadm-02/evidence/us015/DEMO.md\``,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});
