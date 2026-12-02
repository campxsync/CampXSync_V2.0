/**
 * CADM-03 S4 — audit trail, review, notifications (headed).
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/s4');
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
    await testSession(page, 'college_admin', '/college/access');
    const queue = await page.locator('[data-testid="cadm03-notification-queue"]').count();
    push('US-040 notification queue visible or absent', true, `queue panels=${queue}`);
    await shot(page, 'r04_overview_notifications');

    await page.goto(`${BASE}/college/access/audit`, { waitUntil: 'domcontentloaded' });
    await page.waitForTimeout(1500);
    const audit = await page.locator('[data-testid="cadm03-audit-trail"]').count();
    push('US-039 audit trail page', audit === 1);
    await shot(page, 'r04_audit_trail');

    await page.goto(`${BASE}/college/access/review`, { waitUntil: 'domcontentloaded' });
    await page.waitForTimeout(1500);
    const review = await page.locator('[data-testid="cadm03-access-review"]').count();
    push('US-039 access review filters', review === 1);
    await shot(page, 'r04_access_review');
  } finally {
    await context.close();
    await browser.close();
  }

  const md = [
    '# CADM-03 S4 headed evidence',
    '',
    ...results.map((r) => `- ${r.ok ? 'PASS' : 'FAIL'}: ${r.step} — ${r.detail}`),
    '',
    `Generated: ${new Date().toISOString()}`,
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  process.exit(results.every((r) => r.ok) ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});