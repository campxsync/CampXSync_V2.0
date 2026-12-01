/**
 * CADM-02-US-025 — prove no resend control (Not applicable).
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us025');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const TARGET_ID = '2e897b80-b275-48c6-9061-0ba86ea7d154';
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
  const browser = await chromium.launch({ headless: false, slowMo: 120 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'college_admin', `/college/users/${TARGET_ID}/action`);
    await page.waitForSelector('[data-testid="cadm02-account-action"]', { timeout: 30000 });
    const resendBtns = await page.locator('button:has-text("Resend"), [data-testid*="resend"]').count();
    push('R04 action desk has no resend control', resendBtns === 0, `count=${resendBtns}`);
    await page.screenshot({ path: path.join(OUT, '01_no_resend_control.png'), fullPage: true });

    await testSession(page, 'college_admin', '/college/users/invite');
    await page.waitForSelector('[data-testid="cadm02-invite-form"]', { timeout: 30000 });
    const inviteResend = await page.locator('button:has-text("Resend"), [data-testid*="resend"]').count();
    push('R04 invite desk has no resend control', inviteResend === 0);
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), [
    '# CADM-02-US-025 headed demo (Not applicable)',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
