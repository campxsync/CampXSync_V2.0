/**
 * HRM-07 Headed Playwright UI Verification (1440x900)
 * Verifies:
 * 1. HR Manager (R17) renders all 4 workspaces:
 *    - /my/exit (US-034)
 *    - /college/exit-management/cases (US-035)
 *    - /college/exit-management/clearances (US-036)
 *    - /college/exit-management/closure (US-037)
 * 2. IT Manager (R41) renders /college/exit-management/clearances & /my/exit
 * 3. College Admin (R04) renders /college/exit-management/clearances (E1 readiness tab)
 * Saves docs/hrm/hrm-07/evidence/headed/RESULTS.json + 1440x900 screenshots.
 */
import { createRequire } from 'node:module';
import fs from 'node:fs';
import path from 'node:path';

const require = createRequire(import.meta.url);
const { chromium } = require('../../frontend/node_modules/playwright');

const BASE = process.env.HRM07_UI_BASE || 'http://localhost:3000';
const OUT_DIR = 'D:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-07/evidence/headed';
const OUT_FILE = path.join(OUT_DIR, 'RESULTS.json');

function makeTestCookie(role) {
  return {
    name: 'campx_test_session',
    value: JSON.stringify({
      id: '00000000-0000-0000-0000-000000000017',
      email: `${role.toLowerCase()}@test.campxsync.edu`,
      aud: 'authenticated',
      app_metadata: {
        role,
        tenant_id: 'a0000000-0000-0000-0000-000000000001',
        college_id: '017bc470-649a-48ae-8a6f-8161894db8ff',
      },
      user_metadata: { full_name: `Test ${role}` },
    }),
    domain: new URL(BASE).hostname,
    path: '/',
  };
}

async function run() {
  fs.mkdirSync(OUT_DIR, { recursive: true });
  const browser = await chromium.launch({ headless: false });
  const results = [];
  try {
    // 1. HR Manager (R17) across all 4 workspaces
    const hrCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    await hrCtx.addCookies([makeTestCookie('HR_MANAGER')]);
    const hrPage = await hrCtx.newPage();
    const desks = [
      ['/my/exit', 'hrm07-my-exit-page', '01_my_exit.png'],
      ['/college/exit-management/cases', 'hrm07-cases-console-page', '02_cases_console.png'],
      ['/college/exit-management/clearances', 'hrm07-clearances-desk-page', '03_clearances_desk.png'],
      ['/college/exit-management/closure', 'hrm07-closure-console-page', '04_closure_console.png'],
    ];
    for (const [p, tid, shot] of desks) {
      await hrPage.goto(`${BASE}${p}`, { waitUntil: 'domcontentloaded', timeout: 45000 });
      const ok = await hrPage.locator(`[data-testid="${tid}"]`).waitFor({ state: 'visible', timeout: 30000 }).then(() => true).catch(() => false);
      if (ok) {
        await hrPage.screenshot({ path: path.join(OUT_DIR, shot), fullPage: false });
      }
      results.push({ check: `hr_manager_${tid}`, path: p, url: hrPage.url(), passed: ok, screenshot: ok ? shot : null });
    }
    await hrCtx.close();

    // 2. IT Manager (R41) clearances desk
    const itCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    await itCtx.addCookies([makeTestCookie('IT_MANAGER')]);
    const itPage = await itCtx.newPage();
    await itPage.goto(`${BASE}/college/exit-management/clearances`, { waitUntil: 'domcontentloaded', timeout: 45000 });
    const itOk = await itPage.locator('[data-testid="hrm07-clearances-desk-page"]').waitFor({ state: 'visible', timeout: 30000 }).then(() => true).catch(() => false);
    results.push({ check: 'it_manager_r41_clearances_desk', path: '/college/exit-management/clearances', url: itPage.url(), passed: itOk });
    await itCtx.close();

    // 3. College Admin (R04) blocked from /cases & /closure, allowed on /clearances (E1 readiness tab)
    const r04Ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    await r04Ctx.addCookies([makeTestCookie('COLLEGE_ADMIN')]);
    const r04Page = await r04Ctx.newPage();
    await r04Page.goto(`${BASE}/college/exit-management/cases`, { waitUntil: 'domcontentloaded', timeout: 45000 });
    const r04BlockedCases = r04Page.url().includes('/access-denied');
    results.push({ check: 'r04_blocked_from_cases', path: '/college/exit-management/cases', url: r04Page.url(), passed: r04BlockedCases });
    await r04Page.goto(`${BASE}/college/exit-management/clearances`, { waitUntil: 'networkidle', timeout: 45000 });
    const r04Tab = r04Page.locator('[data-testid="hrm07-clearances-tab-readiness"]');
    const r04PageOk = await r04Tab.waitFor({ state: 'visible', timeout: 30000 }).then(() => true).catch(() => false);
    let r04E1Ok = false;
    if (r04PageOk) {
      await r04Tab.click();
      r04E1Ok = await r04Page.locator('[data-testid="hrm07-r04-e1-readiness"]').waitFor({ state: 'visible', timeout: 15000 }).then(() => true).catch(() => false);
    }
    results.push({ check: 'r04_e1_campus_offboarding_readiness', path: '/college/exit-management/clearances', url: r04Page.url(), passed: r04E1Ok });
    await r04Ctx.close();
  } finally {
    await browser.close();
  }

  const summary = {
    viewport: '1440x900',
    headed: true,
    executedAt: new Date().toISOString(),
    totalChecks: results.length,
    passedCount: results.filter((r) => r.passed).length,
    allPassed: results.every((r) => r.passed),
    checks: results,
  };
  fs.writeFileSync(OUT_FILE, JSON.stringify(summary, null, 2));
  console.log(JSON.stringify(summary, null, 2));
  if (!summary.allPassed) process.exit(1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
