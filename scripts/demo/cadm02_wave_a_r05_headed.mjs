/**
 * CADM-02 Closure Wave A — R05 Principal view verification (US-015/016/018 cells).
 * Permitted: overview + list. Refused: invite manage / history.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/wave_a/r05');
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
    { waitUntil: 'domcontentloaded', timeout: 60000 }
  );
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(1500);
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
    await testSession(page, 'principal', '/college/users');
    await page.waitForTimeout(2500);
    const url = page.url();
    const denied = url.includes('access-denied');
    const overview = await page.locator('[data-testid="cadm02-overview"]').count();
    push('R05 reaches CADM-02 overview (not middleware-denied)', !denied && overview === 1, url);
    await shot(page, '01_r05_overview');

    const inviteNav = await page.locator('[data-testid="cadm02-nav-invite"]').count();
    const historyNav = await page.locator('[data-testid="cadm02-nav-history"]').count();
    push('R05 invite nav hidden (view-only)', inviteNav === 0);
    push('R05 history nav hidden (view-only)', historyNav === 0);

    await page.goto(`${BASE}/college/users/list`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await page.waitForTimeout(2000);
    const list = await page.locator('[data-testid="cadm02-user-list"]').count();
    const listAlt = await page.locator('[data-testid="cadm02-list"]').count();
    push('R05 list view reachable', list + listAlt >= 1 || page.url().includes('/college/users/list'), page.url());
    await shot(page, '02_r05_list');

    // Manage refuse: invite route should stay unavailable / read-only.
    await page.goto(`${BASE}/college/users/invite`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await page.waitForTimeout(2000);
    const inviteForm = await page.locator('[data-testid="cadm02-invite-form"]').count();
    const readonly = await page.locator('[data-testid="cadm02-readonly-banner"]').count();
    const inviteDenied = page.url().includes('access-denied') || inviteForm === 0 || readonly >= 1;
    push('R05 manage invite refused or unavailable', inviteDenied, page.url());
    await shot(page, '03_r05_invite_refused');

    // Other college desks remain closed (CADM-01 posture preserved).
    await page.goto(`${BASE}/college/departments`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await page.waitForTimeout(1500);
    push(
      'R05 other college desks still forbidden',
      page.url().includes('access-denied') || !page.url().includes('/college/departments'),
      page.url()
    );
    await shot(page, '04_r05_departments_forbidden');
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
    await shot(page, 'zz_failure').catch(() => {});
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(
    path.join(OUT, 'DEMO.md'),
    [
      '# CADM-02 Wave A — R05 Principal headed',
      '',
      `**Date:** ${new Date().toISOString()}`,
      `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
      '',
      '| Step | Result | Detail |',
      '|---|---|---|',
      ...results.map(
        (r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`
      ),
      '',
    ].join('\n')
  );
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
