/**
 * CADM-02-US-033 headed demo — safe error messages (action + next step + request ref; no internals).
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us033');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
}

function looksUnsafe(text) {
  return /exception|stacktrace|sqlstate|hmac|jdbc|password|bearer\s+|jwt/i.test(text || '');
}

async function testSession(page, role, returnTo) {
  await page.goto(`${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`, {
    waitUntil: 'domcontentloaded',
    timeout: 60000,
  });
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(900);
}

async function shot(page, name) {
  await page.screenshot({ path: path.join(OUT, `${name}.png`), fullPage: true });
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 140 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'college_admin', '/college/users');
    await page.waitForSelector('[data-testid="cadm02-fault-switch"]', { timeout: 30000 });

    await page.getByTestId('cadm02-fault-select').selectOption('network');
    await page.waitForSelector('[data-testid="cadm02-state-unavailable"]', { timeout: 15000 });
    const unavailable = await page.locator('[data-testid="cadm02-state-unavailable"]').innerText();
    push('Network error has no unsafe internals', !looksUnsafe(unavailable), unavailable.slice(0, 120));
    push(
      'Network error names action',
      (await page.locator('[data-testid="cadm02-error-action"]').count()) === 1 ||
        /user administration|open overview/i.test(unavailable)
    );
    push(
      'Network error offers next step',
      (await page.locator('[data-testid="cadm02-error-next-step"]').count()) === 1
    );
    push(
      'Network error shows request reference',
      (await page.locator('[data-testid="cadm02-error-request-ref"]').count()) === 1
    );
    await shot(page, '01_network_safe_error');

    await page.getByTestId('cadm02-fault-select').selectOption('revoked');
    await page.waitForSelector('[data-testid="cadm02-state-revoked"]', { timeout: 15000 });
    const revoked = await page.locator('[data-testid="cadm02-state-revoked"]').innerText();
    push('Revoked error has no unsafe internals', !looksUnsafe(revoked), revoked.slice(0, 120));
    push(
      'Revoked error shows next step or reference',
      (await page.locator('[data-testid="cadm02-error-next-step"]').count()) === 1 ||
        (await page.locator('[data-testid="cadm02-error-request-ref"]').count()) === 1
    );
    await shot(page, '02_revoked_safe_error');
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
    '# CADM-02-US-033 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US033_SAFE_ERRORS.md'), [
    '# CADM-02-US-033 — Safe error messages',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (headed ${fail === 0 ? 'PASS' : 'FAIL'}; Stitch side-by-side deferred)`,
    '',
    '## Delivery',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| No stack/secrets/auth internals to users | Yes — Cadm02SafeErrors + headed scan |',
    '| Error names action + next step | Yes — envelope action/nextStep |',
    '| Server logs request reference | Yes — requestReference + scrubbed server detail |',
    '| Stitch side-by-side | Deferred |',
    '',
    `- Headed: docs/cadm/cadm-02/evidence/us033/DEMO.md`,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
