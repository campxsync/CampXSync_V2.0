import { createRequire } from 'node:module';
import fs from 'node:fs';
import path from 'node:path';

const require = createRequire(import.meta.url);
const { chromium } = require('../../frontend/node_modules/playwright');

const MODE = process.env.HRM06_AUDIT_MODE || 'prod';
const BASE = process.env.HRM06_UI_BASE || 'http://127.0.0.1:3006';
const OUT_DIR = 'D:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-06/evidence/headed';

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

async function runProd(browser) {
  const checks = [];
  const c1 = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const p1 = await c1.newPage();
  await p1.goto(`${BASE}/careers/demo-campus`, { waitUntil: 'domcontentloaded', timeout: 25000 });
  const vis = await p1.locator('[data-testid="hrm06-public-careers-page"]').waitFor({ state: 'visible', timeout: 15000 }).then(() => true).catch(() => false);
  await p1.screenshot({ path: path.join(OUT_DIR, 'prod_public_careers.png') });
  checks.push({ check: 'prod_public_careers_1440x900', passed: vis, url: p1.url(), authMode: 'public_anonymous' });

  await p1.goto(`${BASE}/college/recruitment/requisitions`, { waitUntil: 'domcontentloaded', timeout: 25000 });
  checks.push({ check: 'prod_unauth_requisitions_fail_closed', passed: p1.url().includes('/login'), url: p1.url(), authMode: 'unauthenticated' });
  await c1.close();

  const c2 = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  await c2.addCookies([makeTestCookie('HR_MANAGER')]);
  const p2 = await c2.newPage();
  await p2.goto(`${BASE}/college/recruitment/requisitions`, { waitUntil: 'domcontentloaded', timeout: 25000 });
  checks.push({ check: 'prod_rejects_test_session_cookie', passed: p2.url().includes('/login'), url: p2.url(), authMode: 'production_security_gate' });
  await c2.close();

  const out = {
    mode: 'next_start_production',
    viewport: '1440x900',
    headed: true,
    executedAt: new Date().toISOString(),
    totalChecks: checks.length,
    passedCount: checks.filter((c) => c.passed).length,
    allPassed: checks.every((c) => c.passed),
    checks,
  };
  fs.writeFileSync(path.join(OUT_DIR, 'PROD_RESULTS.json'), JSON.stringify(out, null, 2));
  console.log(JSON.stringify(out, null, 2));
  if (!out.allPassed) process.exit(1);
}

async function runEmptyAllowlist(browser) {
  const checks = [];
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  await ctx.addCookies([makeTestCookie('HR_MANAGER')]);
  const page = await ctx.newPage();
  await page.goto(`${BASE}/college/recruitment/requisitions`, { waitUntil: 'domcontentloaded', timeout: 25000 });
  checks.push({
    check: 'empty_allowlist_denies_hr_manager_requisitions',
    passed: page.url().includes('/access-denied'),
    url: page.url(),
    authMode: 'test_session_dev',
  });
  await page.goto(`${BASE}/my/careers`, { waitUntil: 'domcontentloaded', timeout: 25000 });
  checks.push({
    check: 'empty_allowlist_denies_my_careers',
    passed: page.url().includes('/access-denied'),
    url: page.url(),
    authMode: 'test_session_dev',
  });
  await ctx.close();

  const out = {
    mode: 'next_dev_empty_allowlist',
    viewport: '1440x900',
    headed: true,
    executedAt: new Date().toISOString(),
    totalChecks: checks.length,
    passedCount: checks.filter((c) => c.passed).length,
    allPassed: checks.every((c) => c.passed),
    checks,
  };
  fs.writeFileSync(path.join(OUT_DIR, 'EMPTY_ALLOWLIST_RESULTS.json'), JSON.stringify(out, null, 2));
  console.log(JSON.stringify(out, null, 2));
  if (!out.allPassed) process.exit(1);
}

async function runDevPersonas(browser) {
  const checks = [];

  // 1. Public Careers Board
  const pubCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const pubPage = await pubCtx.newPage();
  await pubPage.goto(`${BASE}/careers/demo-campus`, { waitUntil: 'domcontentloaded', timeout: 30000 });
  const pubOk = await pubPage.locator('[data-testid="hrm06-public-careers-page"]').waitFor({ state: 'visible', timeout: 25000 }).then(() => true).catch(() => false);
  checks.push({ check: 'public_careers_board_no_auth', path: '/careers/demo-campus', url: pubPage.url(), passed: pubOk, authMode: 'public_anonymous' });
  await pubCtx.close();

  // 2. R04 College Admin: blocked from /requisitions & /offers, allowed on /onboarding (R2)
  const r04Ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  await r04Ctx.addCookies([makeTestCookie('COLLEGE_ADMIN')]);
  const r04Page = await r04Ctx.newPage();
  await r04Page.goto(`${BASE}/college/recruitment/requisitions`, { waitUntil: 'domcontentloaded', timeout: 30000 });
  checks.push({ check: 'r04_blocked_from_requisitions', path: '/college/recruitment/requisitions', url: r04Page.url(), passed: r04Page.url().includes('/access-denied'), authMode: 'test_session_dev' });

  await r04Page.goto(`${BASE}/college/recruitment/offers`, { waitUntil: 'domcontentloaded', timeout: 30000 });
  checks.push({ check: 'r04_blocked_from_offers', path: '/college/recruitment/offers', url: r04Page.url(), passed: r04Page.url().includes('/access-denied'), authMode: 'test_session_dev' });

  await r04Page.goto(`${BASE}/college/recruitment/onboarding`, { waitUntil: 'domcontentloaded', timeout: 30000 });
  const r04OnbOk = await r04Page.locator('[data-testid="hrm06-onboarding-page"]').waitFor({ state: 'visible', timeout: 25000 }).then(() => true).catch(() => false);
  await r04Page.screenshot({ path: path.join(OUT_DIR, 'r04_onboarding_readiness.png') });
  checks.push({ check: 'r04_onboarding_r2_readiness', path: '/college/recruitment/onboarding', url: r04Page.url(), passed: r04OnbOk, authMode: 'test_session_dev' });
  await r04Ctx.close();

  // 3. HR Manager (R17) all desks + /my/careers
  const hrCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  await hrCtx.addCookies([makeTestCookie('HR_MANAGER')]);
  const hrPage = await hrCtx.newPage();
  const desks = [
    ['/college/recruitment/requisitions', 'hrm06-requisitions-page', 'hr_requisitions.png'],
    ['/college/recruitment/pipeline', 'hrm06-pipeline-page', 'hr_pipeline.png'],
    ['/college/recruitment/interviews', 'hrm06-interviews-page', 'hr_interviews.png'],
    ['/college/recruitment/offers', 'hrm06-offers-page', 'hr_offers.png'],
    ['/college/recruitment/onboarding', 'hrm06-onboarding-page', null],
    ['/my/careers', 'hrm06-internal-careers-page', 'hr_my_careers.png'],
  ];
  for (const [p, tid, shot] of desks) {
    await hrPage.goto(`${BASE}${p}`, { waitUntil: 'domcontentloaded', timeout: 30000 });
    const ok = await hrPage.locator(`[data-testid="${tid}"]`).waitFor({ state: 'visible', timeout: 25000 }).then(() => true).catch(() => false);
    if (ok && shot) {
      await hrPage.screenshot({ path: path.join(OUT_DIR, shot) });
    }
    checks.push({ check: `hr_manager_${tid}`, path: p, url: hrPage.url(), passed: ok, authMode: 'test_session_dev' });
  }
  await hrCtx.close();

  // 4. Candidate (R40/R30) portal
  const cCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  await cCtx.addCookies([makeTestCookie('CANDIDATE')]);
  const cPage = await cCtx.newPage();
  await cPage.goto(`${BASE}/careers/my-applications`, { waitUntil: 'domcontentloaded', timeout: 30000 });
  const candOk = await cPage.locator('[data-testid="hrm06-candidate-my-apps-page"]').waitFor({ state: 'visible', timeout: 25000 }).then(() => true).catch(() => false);
  await cPage.screenshot({ path: path.join(OUT_DIR, 'candidate_my_applications.png') });
  checks.push({ check: 'candidate_my_applications', path: '/careers/my-applications', url: cPage.url(), passed: candOk, authMode: 'test_session_dev' });
  await cCtx.close();

  const out = {
    mode: 'next_dev_test_session',
    note: 'Authenticated checks use dev campx_test_session (not real Supabase GoTrue JWTs); see PROD_RESULTS.json for production server verification.',
    viewport: '1440x900',
    headed: true,
    executedAt: new Date().toISOString(),
    totalChecks: checks.length,
    passedCount: checks.filter((c) => c.passed).length,
    allPassed: checks.every((c) => c.passed),
    checks,
  };
  fs.writeFileSync(path.join(OUT_DIR, 'RESULTS.json'), JSON.stringify(out, null, 2));
  console.log(JSON.stringify(out, null, 2));
  if (!out.allPassed) process.exit(1);
}

async function main() {
  fs.mkdirSync(OUT_DIR, { recursive: true });
  const browser = await chromium.launch({ headless: false });
  try {
    if (MODE === 'prod') await runProd(browser);
    else if (MODE === 'empty_allowlist') await runEmptyAllowlist(browser);
    else await runDevPersonas(browser);
  } finally {
    await browser.close();
  }
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
