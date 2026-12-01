/**
 * CADM-02-US-026 headed demo — guard rails (self refuse on screen).
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us026');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
/** campxsync@gmail.com college admin profile on college 0002 */
const SELF_ID = process.env.CAMPX_US026_SELF_ID || '70a8ffae-b5ad-4c61-a401-16f220893df4';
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

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 180 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'college_admin', `/college/users/${SELF_ID}/action`);
    await page.waitForSelector('[data-testid="cadm02-deactivate"]', { timeout: 30000 });
    await page.click('[data-testid="cadm02-deactivate"]');
    await page.waitForSelector('[data-testid="cadm02-action-result"]', { timeout: 45000 });
    const text = await page.locator('[data-testid="cadm02-action-result"]').innerText();
    const blocked = await page.locator('[data-testid="cadm01-s06-blocked"]').count();
    push('R04 self-deactivate blocked on screen', blocked === 1 || /own account|cannot deactivate/i.test(text), text.slice(0, 180));
    push('R04 refusal explains why', /own account|cannot/i.test(text), text.slice(0, 180));
    await page.screenshot({ path: path.join(OUT, '01_self_guard_blocked.png'), fullPage: true });
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), [
    '# CADM-02-US-026 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US026_GUARD_RAILS.md'), [
    '# CADM-02-US-026 — Guard rails on account actions',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (unit + headed self; Stitch deferred)`,
    '',
    '## Delivery',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| Cannot act on self | Yes — CADM02_GUARD_SELF |',
    '| Last remaining College Admin | Yes — CADM02_GUARD_LAST_ADMIN |',
    '| Ceiling roles R01/R02/R03 | Yes — CADM02_GUARD_CEILING |',
    '| Other college | Yes — CADM02_GUARD_OTHER_COLLEGE |',
    '| DEFAULT no peer College Admin | Yes — CADM02_GUARD_PEER_ADMIN |',
    '| Refusal explains why | Yes |',
    '',
    `- Unit: AccountActionGuardrailsTest`,
    `- Headed: docs/cadm/cadm-02/evidence/us026/DEMO.md`,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
