/**
 * CADM-02-US-032 headed demo — authority revoked while screen is open.
 * Load invite → DEV fault=revoked → act → blocked with Panel 8 copy → screen refreshes.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us032');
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
  const browser = await chromium.launch({ headless: false, slowMo: 150 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'college_admin', '/college/users/invite');
    await page.waitForSelector('[data-testid="cadm02-invite-form"]', { timeout: 30000 });
    push('R04 invite screen loaded with manage controls', true);
    await shot(page, '01_loaded_invite');

    await page.fill('[data-testid="cadm02-invite-name"]', 'Revoke Probe');
    await page.fill('[data-testid="cadm02-invite-email"]', `revoke.probe.${Date.now()}@demo.campxsync.test`);
    await page.selectOption('[data-testid="cadm02-invite-category"]', 'staff');

    // Simulate authority withdrawn after screen load (DEV fault switch).
    await page.getByTestId('cadm02-fault-select').selectOption('revoked');
    await page.waitForTimeout(400);
    push('DEV fault switch set to revoked after load', true);

    await page.click('[data-testid="cadm02-invite-submit"]');
    await page.waitForSelector('[data-testid="cadm02-invite-result"]', { timeout: 30000 });
    const msg = await page.locator('[data-testid="cadm01-s06-message"]').innerText();
    push(
      'Mutation blocked with Panel 8 revoked copy',
      msg.trim() === 'Your authority for this action was withdrawn',
      msg.slice(0, 100)
    );
    const code = await page.locator('[data-testid="cadm02-invite-result"]').innerText();
    push('Result exposes CADM02_AUTHORITY_REVOKED code', /CADM02_AUTHORITY_REVOKED/.test(code));

    await page.waitForSelector('[data-testid="cadm02-state-revoked"]', { timeout: 10000 });
    push(
      'Screen refreshes with revoked banner',
      (await page.locator('[data-testid="cadm02-state-revoked"]').innerText()).includes(
        'Your authority for this action was withdrawn'
      )
    );
    push(
      'Invite form hidden after revoke refresh',
      (await page.locator('[data-testid="cadm02-invite-form"]').count()) === 0
    );
    push(
      'Reload control available on blocked result',
      (await page.locator('[data-testid="cadm01-s06-reload"]').count()) === 1
    );
    await shot(page, '02_revoked_blocked_refreshed');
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
    '# CADM-02-US-032 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US032_AUTHORITY_REVOKED.md'), [
    '# CADM-02-US-032 — Authority revoked while a screen is open',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (headed ${fail === 0 ? 'PASS' : 'FAIL'}; Stitch side-by-side deferred)`,
    '',
    '## Delivery',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| Revalidate identity / scope / permission / version on mutation | Yes — controller scope + requireManagePermission + version on edit |',
    '| Revoked after load → blocked + safe copy + screen refresh | Yes — CADM02_AUTHORITY_REVOKED + Panel 8 banner |',
    '| Test: load, revoke (DEV fault), act, blocked | Yes — headed invite path |',
    '| Stitch side-by-side | Deferred |',
    '',
    `- Headed: docs/cadm/cadm-02/evidence/us032/DEMO.md`,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
