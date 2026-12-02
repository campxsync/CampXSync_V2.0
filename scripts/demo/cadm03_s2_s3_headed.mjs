/**
 * CADM-03 S2/S3 — request path + forbidden personas (headed).
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/s2');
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
  await page.waitForTimeout(2000);
}

async function shot(page, name) {
  const file = path.join(OUT, `${name}.png`);
  await page.screenshot({ path: file, fullPage: true });
  return file;
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 150 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'college_admin', '/college/access/request');
    const form = await page.locator('[data-testid="cadm03-new-request"]').count();
    const note = await page.locator('[data-testid="cadm03-takes-effect-note"]').count();
    push('R04 new request screen', form === 1 && note === 1, `form=${form} note=${note}`);
    await shot(page, 'r04_new_request');

    await page.goto(`${BASE}/college/access/approvals`, { waitUntil: 'domcontentloaded' });
    await page.waitForTimeout(1000);
    const approvals = await page.locator('[data-testid="cadm03-approvals"]').count();
    push('R04 approvals nav', approvals === 1);
    await shot(page, 'r04_approvals');

    await testSession(page, 'hod', '/college/access');
    const forbidden = await page.evaluate(async () => {
      const res = await fetch('/api/college/access?view=overview', { credentials: 'include' });
      return res.status;
    });
    push('R08 BFF forbidden', forbidden === 403, `status=${forbidden}`);
    await shot(page, 'r08_forbidden');

    await testSession(page, 'auditor', '/college/access');
    const r28 = await page.evaluate(async () => {
      const res = await fetch('/api/college/access?view=overview', { credentials: 'include' });
      return res.status;
    });
    push('R28 BFF forbidden', r28 === 403, `status=${r28}`);
    await shot(page, 'r28_forbidden');
  } finally {
    await context.close();
    await browser.close();
  }

  const md = [
    '# CADM-03 S2/S3 headed evidence',
    '',
    `| Step | OK | Detail |`,
    `| --- | --- | --- |`,
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${r.detail} |`),
    '',
    `Generated: ${new Date().toISOString()}`,
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  const failed = results.filter((r) => !r.ok).length;
  process.exit(failed ? 1 : 0);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});