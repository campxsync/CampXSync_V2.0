/**
 * CADM-03 B1 Registrar delegation (US-034..038) — headed evidence.
 * R04 issue form visible; R31 own-delegation view.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/b1');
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
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(2000);
}

async function shot(page, name) {
  const file = path.join(OUT, `${name}.png`);
  await page.screenshot({ path: file, fullPage: true });
  return file;
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 200 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();

  try {
    await testSession(page, 'college_admin', '/college/access/delegations');
    const issueForm = await page.locator('[data-testid="cadm03-delegation-issue-form"]').count();
    const list = await page.locator('[data-testid="cadm03-delegations"]').count();
    push('R04 delegations desk', issueForm === 1 && list === 1, `form=${issueForm} section=${list}`);
    await shot(page, 'r04_delegations_issue');

    await testSession(page, 'registrar', '/college/access/delegations');
    const ownSection = await page.locator('[data-testid="cadm03-delegations"]').count();
    const noIssue = await page.locator('[data-testid="cadm03-delegation-issue-form"]').count();
    push('R31 delegation view (no issue)', ownSection === 1 && noIssue === 0, `section=${ownSection} issue=${noIssue}`);
    await shot(page, 'r31_delegations_view');
  } catch (err) {
    push('demo-exception', false, String(err?.message || err));
    await shot(page, 'zz_failure').catch(() => {});
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  const md = [
    '# CADM-03 B1 Registrar delegation — headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass} pass / ${fail} fail)`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
    '## Screenshots',
    '',
    '- `r04_delegations_issue.png` — College Admin issue/revoke desk',
    '- `r31_delegations_view.png` — Registrar own-delegation view',
    '',
    '## Stories',
    '',
    'US-034..038 Option A (fixed 90-day subset, no re-delegation).',
    '',
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  process.exit(fail === 0 ? 0 : 1);
}

run();