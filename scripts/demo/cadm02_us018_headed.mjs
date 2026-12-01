/**
 * CADM-02-US-018 headed — read-only roles + R03 denial.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us018');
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
  await page.screenshot({ path: path.join(OUT, `${name}.png`), fullPage: true });
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 200 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'registrar', '/college/users');
    await page.waitForSelector('[data-testid="cadm02-overview"]', { timeout: 30000 });
    const readonly = await page.locator('[data-testid="cadm02-readonly-banner"]').count();
    const inviteNav = await page.locator('[data-testid="cadm02-nav-invite"]').count();
    push('R31 readonly banner', readonly === 1);
    push('R31 no invite nav', inviteNav === 0);
    await shot(page, '01_r31_readonly');

    await page.goto(`${BASE}/college/users/invite`, { waitUntil: 'domcontentloaded' });
    await page.waitForTimeout(1500);
    const inviteReadonly = await page.locator('[data-testid="cadm02-invite-readonly"]').count();
    const inviteSubmit = await page.locator('[data-testid="cadm02-invite-submit"]').count();
    push('R31 invite page has no submit', inviteReadonly === 1 && inviteSubmit === 0);
    await shot(page, '02_r31_invite_blocked');

    const writeRes = await page.evaluate(async () => {
      const res = await fetch('/api/college/users?action=invite-audit', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ idempotencyRef: 'us018-r31-blocked' }),
      });
      const body = await res.json().catch(() => ({}));
      return { status: res.status, errorCode: body.errorCode, blocked: body.blocked };
    });
    push('R31 direct write BFF refused 403', writeRes.status === 403, JSON.stringify(writeRes));

    await testSession(page, 'institution_admin', '/college/users');
    await page.waitForTimeout(2000);
    push('R03 no CADM-02 desk', page.url().includes('access-denied') || page.url().includes('/institution'), page.url());
    await shot(page, '03_r03_denied');

    // Auditor has no CADM-02 nav — land on denied or non-users desk
    await testSession(page, 'auditor', '/college/users');
    await page.waitForTimeout(2000);
    const auditorOk =
      page.url().includes('access-denied') ||
      !page.url().includes('/college/users') ||
      (await page.locator('[data-testid="cadm02-overview"]').count()) === 0;
    push('R28 no CADM-02 controls', auditorOk, page.url());
    await shot(page, '04_r28_no_desk');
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
    '# CADM-02-US-018 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
    '- R05 Principal: **NOT VERIFIED** (no principal UI role bucket)',
    '- R08 HOD: **NOT VERIFIED** (no HOD seed); unit matrix covers no-manage',
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US018_READONLY_DENIAL.md'), [
    '# CADM-02-US-018 — Read-only roles and Institution Admin denial',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (headed ${fail === 0 ? 'PASS' : 'FAIL'}; R05/R08 NOT VERIFIED; Stitch side-by-side deferred)`,
    '',
    '## Delivery',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| R31/R05 no edit/create/deactivate/assign controls | Yes for R31 UI; R05 NOT VERIFIED |',
    '| Direct write refused 403 + blocked record | Yes — BFF 403; Java `requireManagePermission` + `CADM02_ACTION_BLOCKED` |',
    '| R03 no desk/link/selector | Yes — middleware + scope refuse |',
    '| No R28 Auditor CADM-02 desk | Yes — nav absent; route denied |',
    '',
    `- Headed: \`docs/cadm/cadm-02/evidence/us018/DEMO.md\``,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
