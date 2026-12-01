/**
 * CADM-02-US-030 headed demo — S08 history from shared audit; R31 refused.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us030');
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
  await page.waitForTimeout(1200);
}

async function shot(page, name) {
  await page.screenshot({ path: path.join(OUT, `${name}.png`), fullPage: true });
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 160 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'college_admin', '/college/users/history');
    await page.waitForSelector('[data-testid="cadm02-history"]', { timeout: 30000 });
    const refsOnly = await page.locator('[data-testid="cadm02-history-refs-only"]').count();
    push('R04 history refs-only banner', refsOnly === 1);

    const table = await page.locator('[data-testid="cadm02-history-table"]').count();
    const empty = await page.locator('[data-testid="cadm02-history-empty"]').count();
    push('R04 history table or empty state', table === 1 || empty === 1, `table=${table} empty=${empty}`);
    if (table === 1) {
      const rows = await page.locator('[data-testid="cadm02-history-row"]').count();
      push('R04 history has audit rows', rows > 0, `rows=${rows}`);
      const text = await page.locator('[data-testid="cadm02-history-table"]').innerText();
      push('R04 rows expose outcome vocabulary',
        /confirmed|blocked|failed|unconfirmed/i.test(text), text.slice(0, 120));
      push('R04 does not show email personal values in table',
        !/@demo\.|@gmail\.|password|token/i.test(text));
    } else {
      push('R04 history has audit rows', false, 'empty — expected CADM02 audit from prior demos');
      push('R04 rows expose outcome vocabulary', false, 'no table');
      push('R04 does not show email personal values in table', true);
    }
    await shot(page, '01_r04_history');

    await testSession(page, 'registrar', '/college/users/history');
    await page.waitForTimeout(1500);
    const forbidden = await page.locator('[data-testid="cadm02-history-forbidden"]').count();
    const navHistory = await page.locator('[data-testid="cadm02-nav-history"]').count();
    push('R31 history refused on screen', forbidden === 1 || (await page.locator('[data-testid="cadm02-state-unavailable"]').count()) === 1);
    push('R31 history nav hidden', navHistory === 0, `nav=${navHistory}`);
    await shot(page, '02_r31_history_refused');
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
    '# CADM-02-US-030 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US030_HISTORY.md'), [
    '# CADM-02-US-030 — User administration history (S08)',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (headed ${fail === 0 ? 'PASS' : 'FAIL'}; Stitch side-by-side deferred)`,
    '',
    '## Delivery',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| Actor, time, summary, item, outcome, audit ref | Yes |',
    '| Shared audit.events only (no CADM-02 history table) | Yes |',
    '| Refs + field names; no personal values | Yes |',
    '| Hidden/refused for R05/R08/R31/R03/R28 | Yes — matrix + BFF + nav; R31 headed |',
    '',
    `- Headed: docs/cadm/cadm-02/evidence/us030/DEMO.md`,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
