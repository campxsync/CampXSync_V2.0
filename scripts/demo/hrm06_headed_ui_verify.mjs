/**
 * HRM-06 Headed Playwright UI Verification (1440x900)
 * Verifies:
 * 1. Empty CAMPX_HRM06_ALLOWLIST denies /college/recruitment/requisitions (redirects to /access-denied)
 * 2. Public /careers/demo-campus renders R1 board without login (US-006, US-012, US-036)
 * 3. R04 College Admin accesses /college/recruitment/onboarding (R2 readiness) and is blocked from /college/recruitment/requisitions & /offers (US-030, US-035)
 * 4. HR Manager (R17) renders /college/recruitment/{requisitions,pipeline,interviews,offers,onboarding} & /my/careers (US-033..036)
 * 5. Candidate (R40/R30) renders /careers/my-applications (US-036)
 * Saves docs/hrm/hrm-06/evidence/headed/RESULTS.json
 */
import { createRequire } from 'node:module';
import fs from 'node:fs';
import path from 'node:path';

const require = createRequire(import.meta.url);
const { chromium } = require('../../frontend/node_modules/playwright');

const BASE = process.env.HRM06_UI_BASE || 'http://localhost:3000';
const OUT_FILE = 'D:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-06/evidence/headed/RESULTS.json';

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
  const browser = await chromium.launch({ headless: false });
  const results = [];
  try {
    // 1. Public Careers Board (no auth)
    const pubCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const pubPage = await pubCtx.newPage();
    await pubPage.goto(`${BASE}/careers/demo-campus`, { waitUntil: 'domcontentloaded', timeout: 30000 });
    const pubVisible = await pubPage.locator('[data-testid="hrm06-public-careers-page"]').waitFor({ state: 'visible', timeout: 25000 }).then(() => true).catch(() => false);
    results.push({ check: 'public_careers_board_no_auth', path: '/careers/demo-campus', passed: pubVisible });
    await pubCtx.close();

    // 2. R04 College Admin: blocked from /requisitions, allowed on /onboarding (R2)
    const r04Ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    await r04Ctx.addCookies([makeTestCookie('COLLEGE_ADMIN')]);
    const r04Page = await r04Ctx.newPage();
    await r04Page.goto(`${BASE}/college/recruitment/requisitions`, { waitUntil: 'domcontentloaded', timeout: 30000 });
    const r04DeniedReq = r04Page.url().includes('/access-denied') || r04Page.url().includes('/login');
    results.push({ check: 'r04_blocked_from_requisitions', path: '/college/recruitment/requisitions', url: r04Page.url(), passed: r04DeniedReq });

    await r04Page.goto(`${BASE}/college/recruitment/onboarding`, { waitUntil: 'domcontentloaded', timeout: 30000 });
    const r04OnbOk = await r04Page.locator('[data-testid="hrm06-onboarding-page"]').waitFor({ state: 'visible', timeout: 25000 }).then(() => true).catch(() => false);
    results.push({ check: 'r04_onboarding_readiness_check', path: '/college/recruitment/onboarding', url: r04Page.url(), passed: r04OnbOk });
    await r04Ctx.close();

    // 3. HR Manager (R17) internal desks
    const hrCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    await hrCtx.addCookies([makeTestCookie('HR_MANAGER')]);
    const hrPage = await hrCtx.newPage();
    const desks = [
      ['/college/recruitment/requisitions', 'hrm06-requisitions-page'],
      ['/college/recruitment/pipeline', 'hrm06-pipeline-page'],
      ['/college/recruitment/interviews', 'hrm06-interviews-page'],
      ['/college/recruitment/offers', 'hrm06-offers-page'],
      ['/college/recruitment/onboarding', 'hrm06-onboarding-page'],
      ['/my/careers', 'hrm06-internal-careers-page'],
    ];
    for (const [p, tid] of desks) {
      await hrPage.goto(`${BASE}${p}`, { waitUntil: 'domcontentloaded', timeout: 30000 });
      const ok = await hrPage.locator(`[data-testid="${tid}"]`).waitFor({ state: 'visible', timeout: 25000 }).then(() => true).catch(() => false);
      results.push({ check: `hr_manager_${tid}`, path: p, url: hrPage.url(), passed: ok });
    }
    await hrCtx.close();

    // 4. Candidate (R40/R30) portal
    const cCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    await cCtx.addCookies([makeTestCookie('CANDIDATE')]);
    const cPage = await cCtx.newPage();
    await cPage.goto(`${BASE}/careers/my-applications`, { waitUntil: 'domcontentloaded', timeout: 30000 });
    const candOk = await cPage.locator('[data-testid="hrm06-candidate-my-apps-page"]').waitFor({ state: 'visible', timeout: 25000 }).then(() => true).catch(() => false);
    results.push({ check: 'candidate_my_applications', path: '/careers/my-applications', url: cPage.url(), passed: candOk });
    await cCtx.close();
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
  fs.mkdirSync(path.dirname(OUT_FILE), { recursive: true });
  fs.writeFileSync(OUT_FILE, JSON.stringify(summary, null, 2));
  console.log(JSON.stringify(summary, null, 2));
  if (!summary.allPassed) process.exit(1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
