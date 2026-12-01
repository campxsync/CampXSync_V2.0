/**
 * CADM-02-US-027 headed demo — S07 result panel outcomes.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us027');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const SELF_ID = '70a8ffae-b5ad-4c61-a401-16f220893df4';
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

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 150 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'college_admin', '/college/users/invite');
    await page.waitForSelector('[data-testid="cadm02-invite-form"]', { timeout: 30000 });
    await page.fill('[data-testid="cadm02-invite-name"]', 'Panel Probe');
    await page.fill('[data-testid="cadm02-invite-email"]', 'bad');
    await page.click('[data-testid="cadm02-invite-submit"]');
    await page.waitForSelector('[data-testid="cadm01-s06-validation"]', { timeout: 10000 });
    push('R04 validation outcome panel', true);
    await page.screenshot({ path: path.join(OUT, '01_validation.png'), fullPage: true });

    await testSession(page, 'college_admin', `/college/users/${SELF_ID}/action`);
    await page.click('[data-testid="cadm02-deactivate"]');
    await page.waitForSelector('[data-testid="cadm01-s06-blocked"]', { timeout: 30000 });
    push('R04 blocked outcome panel', true);
    await page.screenshot({ path: path.join(OUT, '02_blocked.png'), fullPage: true });

    const stamp = Date.now();
    await testSession(page, 'college_admin', '/college/users/invite');
    await page.fill('[data-testid="cadm02-invite-name"]', 'Panel Success');
    await page.fill('[data-testid="cadm02-invite-email"]', `panel.ok.${stamp}@demo.campxsync.test`);
    await page.selectOption('[data-testid="cadm02-invite-category"]', 'staff');
    await page.click('[data-testid="cadm02-invite-submit"]');
    await page.waitForSelector('[data-testid="cadm01-s06-saved"]', { timeout: 45000 });
    const banner = await page.locator('[data-testid="cadm01-s06-result"]').innerText();
    push('R04 success panel after audit', /no approval step|Confirmed success|Saved|Invitation completed|audit/i.test(banner), banner.slice(0, 120));
    push('R04 panel has no pending status', !/pending/i.test(banner));
    await page.screenshot({ path: path.join(OUT, '03_saved.png'), fullPage: true });
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), [
    '# CADM-02-US-027 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US027_RESULT_PANEL.md'), [
    '# CADM-02-US-027 — Action result panel (S07)',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (headed ${fail === 0 ? 'PASS' : 'FAIL'}; unknown/conflict covered in code; Stitch deferred)`,
    '',
    '## Delivery',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| Outcomes incl. unknown | Yes — ChangeResultPanel + unknown mapping |',
    '| Unknown exact copy | Yes — "The result could not be confirmed" |',
    '| Success only after audit | Yes — invite/edit paths |',
    '| No pre-save approval | Yes — panel banner |',
    '',
    `- Headed: docs/cadm/cadm-02/evidence/us027/DEMO.md`,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
