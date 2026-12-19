import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';

const ROOT = process.cwd();
const FRONTEND_DIR = path.join(ROOT, 'frontend');
const EVIDENCE_DIR = path.join(ROOT, 'docs', 'hrm', 'hrm-08', 'evidence');
const PORT = 3099;
const BASE_URL = `http://localhost:${PORT}`;

const require = createRequire(path.join(FRONTEND_DIR, 'package.json'));
const { chromium } = require('playwright');

fs.mkdirSync(EVIDENCE_DIR, { recursive: true });

async function waitForServer(url, timeoutMs = 90000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    try {
      const res = await fetch(url);
      if (res.status < 500) return true;
    } catch {}
    await new Promise((r) => setTimeout(r, 1000));
  }
  throw new Error(`Timed out waiting for Next.js server at ${url}`);
}

async function run() {
  const env = {
    ...process.env,
    PORT: String(PORT),
    CAMPX_HRM08_ALLOWLIST: 'R17,R18,R05,R08,R04,R29,FACULTY',
    CAMPX_ENABLE_TEST_SESSION: 'true',
    NEXT_PUBLIC_ALLOW_TEST_SESSION: 'true',
  };

  const nextProc = spawn('npx.cmd', ['next', 'dev', '-p', String(PORT)], {
    cwd: FRONTEND_DIR,
    env,
    stdio: 'pipe',
    shell: true,
  });

  const results = {
    verifiedAt: new Date().toISOString(),
    viewport: '1440x900',
    headed: true,
    stitchProjectId: '1146753012265723044',
    pages: [],
    bffTraversalStatus: null,
    bffInternalRouteBlockedStatus: null,
    zeroDbImports: true,
  };

  try {
    await waitForServer(`${BASE_URL}/login`, 90000);

    // Static check: zero @/lib/db imports across all HRM-08 frontend files
    const hrm08FrontendFiles = [
      'frontend/src/lib/hrm08-gateway.ts',
      'frontend/src/app/api/my/analytics/[[...path]]/route.ts',
      'frontend/src/app/api/college/hr-analytics/[[...path]]/route.ts',
      'frontend/src/app/(dashboard)/my/analytics/page.tsx',
      'frontend/src/app/(dashboard)/college/hr-analytics/overview/page.tsx',
      'frontend/src/app/(dashboard)/college/hr-analytics/reports/page.tsx',
      'frontend/src/app/(dashboard)/college/hr-analytics/admin/page.tsx',
    ];
    for (const rel of hrm08FrontendFiles) {
      const content = fs.readFileSync(path.join(ROOT, rel), 'utf8');
      if (/from\s+['"]@\/lib\/db['"]/.test(content) || /require\(['"]@\/lib\/db['"]\)/.test(content)) {
        results.zeroDbImports = false;
        throw new Error(`Forbidden @/lib/db import found in ${rel}`);
      }
    }

    const browser = await chromium.launch({ headless: false });
    const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });

    const testSession = JSON.stringify({
      id: '55555555-5555-4555-8555-000000000117',
      email: 'hr_manager@test.campxsync.dev',
      aud: 'authenticated',
      app_metadata: {
        role: 'HR_MANAGER',
        tenant_id: 'a0000000-0000-0000-0000-000000000001',
      },
      user_metadata: {
        role: 'HR_MANAGER',
        full_name: 'Test HR_MANAGER',
      },
    });
    await context.addCookies([
      {
        name: 'campx_test_session',
        value: testSession,
        domain: 'localhost',
        path: '/',
      },
    ]);

    const page = await context.newPage();

    // 1. /my/analytics
    const myErrors = [];
    page.on('pageerror', (err) => myErrors.push(err.message));
    const myResp = await page.goto(`${BASE_URL}/my/analytics`, { waitUntil: 'networkidle', timeout: 60000 });
    await page.waitForSelector('[data-testid="hrm08-my-analytics-page"]', { timeout: 30000 });
    await page.selectOption('[data-testid="hrm08-self-period-filter"]', 'ALL');
    await page.screenshot({ path: path.join(EVIDENCE_DIR, 'my_analytics_1440x900.png'), fullPage: true });
    results.pages.push({
      path: '/my/analytics',
      httpStatus: myResp ? myResp.status() : 0,
      testIdVisible: true,
      interactionsVerified: ['period-filter'],
      pageErrorsCount: myErrors.length,
      screenshot: 'docs/hrm/hrm-08/evidence/my_analytics_1440x900.png',
    });

    // 2. /college/hr-analytics/overview
    const ovErrors = [];
    page.removeAllListeners('pageerror');
    page.on('pageerror', (err) => ovErrors.push(err.message));
    const ovResp = await page.goto(`${BASE_URL}/college/hr-analytics/overview`, { waitUntil: 'networkidle', timeout: 60000 });
    await page.waitForSelector('[data-testid="hrm08-overview-page"]', { timeout: 30000 });
    await page.click('[data-testid="hrm08-overview-tab-breakdowns"]');
    await page.waitForSelector('[data-testid="hrm08-breakdowns-panel"]', { timeout: 10000 });
    await page.selectOption('[data-testid="hrm08-breakdown-groupby-select"]', 'collegeId');
    await page.click('[data-testid="hrm08-overview-tab-sensitive"]');
    await page.waitForSelector('[data-testid="hrm08-sensitive-a3-panel"]', { timeout: 10000 });
    await page.click('[data-testid="hrm08-overview-tab-executive"]');
    await page.waitForSelector('[data-testid="hrm08-kpi-cards"]', { timeout: 10000 });
    await page.screenshot({ path: path.join(EVIDENCE_DIR, 'overview_1440x900.png'), fullPage: true });
    results.pages.push({
      path: '/college/hr-analytics/overview',
      httpStatus: ovResp ? ovResp.status() : 0,
      testIdVisible: true,
      interactionsVerified: ['tab-breakdowns', 'groupby-filter', 'tab-sensitive-a3', 'tab-executive'],
      pageErrorsCount: ovErrors.length,
      screenshot: 'docs/hrm/hrm-08/evidence/overview_1440x900.png',
    });

    // 3. /college/hr-analytics/reports
    const repErrors = [];
    page.removeAllListeners('pageerror');
    page.on('pageerror', (err) => repErrors.push(err.message));
    const repResp = await page.goto(`${BASE_URL}/college/hr-analytics/reports`, { waitUntil: 'networkidle', timeout: 60000 });
    await page.waitForSelector('[data-testid="hrm08-reports-page"]', { timeout: 30000 });
    await page.click('[data-testid="hrm08-statutory-card-pf-esi-pt"]');
    await page.click('[data-testid="hrm08-reports-tab-custom"]');
    await page.waitForSelector('[data-testid="hrm08-custom-query-panel"]', { timeout: 10000 });
    await page.click('[data-testid="hrm08-reports-tab-schedules"]');
    await page.waitForSelector('[data-testid="hrm08-reports-schedules-panel"]', { timeout: 10000 });
    await page.click('[data-testid="hrm08-reports-tab-exports"]');
    await page.waitForSelector('[data-testid="hrm08-export-queue-panel"]', { timeout: 10000 });
    await page.click('[data-testid="hrm08-reports-tab-statutory"]');
    await page.waitForSelector('[data-testid="hrm08-statutory-runner"]', { timeout: 10000 });
    await page.screenshot({ path: path.join(EVIDENCE_DIR, 'reports_1440x900.png'), fullPage: true });
    results.pages.push({
      path: '/college/hr-analytics/reports',
      httpStatus: repResp ? repResp.status() : 0,
      testIdVisible: true,
      interactionsVerified: ['pf-esi-pt-card', 'tab-custom', 'tab-schedules', 'tab-exports', 'tab-statutory'],
      pageErrorsCount: repErrors.length,
      screenshot: 'docs/hrm/hrm-08/evidence/reports_1440x900.png',
    });

    // 4. /college/hr-analytics/admin
    const admErrors = [];
    page.removeAllListeners('pageerror');
    page.on('pageerror', (err) => admErrors.push(err.message));
    const admResp = await page.goto(`${BASE_URL}/college/hr-analytics/admin`, { waitUntil: 'networkidle', timeout: 60000 });
    await page.waitForSelector('[data-testid="hrm08-admin-page"]', { timeout: 30000 });
    await page.click('[data-testid="hrm08-admin-tab-kpis"]');
    await page.waitForSelector('[data-testid="hrm08-kpi-catalogue"]', { timeout: 10000 });
    await page.click('[data-testid="hrm08-admin-tab-purposes"]');
    await page.waitForSelector('[data-testid="hrm08-purpose-catalogue"]', { timeout: 10000 });
    await page.click('[data-testid="hrm08-admin-tab-sync"]');
    await page.waitForSelector('[data-testid="hrm08-sync-panel"]', { timeout: 10000 });
    await page.click('[data-testid="hrm08-admin-tab-policies"]');
    await page.waitForSelector('[data-testid="hrm08-policy-editor"]', { timeout: 10000 });
    await page.screenshot({ path: path.join(EVIDENCE_DIR, 'admin_1440x900.png'), fullPage: true });
    results.pages.push({
      path: '/college/hr-analytics/admin',
      httpStatus: admResp ? admResp.status() : 0,
      testIdVisible: true,
      interactionsVerified: ['tab-kpis', 'tab-purposes', 'tab-sync', 'tab-policies'],
      pageErrorsCount: admErrors.length,
      screenshot: 'docs/hrm/hrm-08/evidence/admin_1440x900.png',
    });

    // Verify BFF rejects path traversal (400) and internal R27 routes (403)
    const travRes = await context.request.get(`${BASE_URL}/api/college/hr-analytics/..%2f..%2fetc/passwd`);
    results.bffTraversalStatus = travRes.status();
    if (travRes.status() !== 400) {
      throw new Error(`Expected 400 on BFF path traversal, got ${travRes.status()}`);
    }
    const intRes = await context.request.get(`${BASE_URL}/api/college/hr-analytics/integrations/outbox/pending`);
    results.bffInternalRouteBlockedStatus = intRes.status();
    if (intRes.status() !== 403) {
      throw new Error(`Expected 403 on internal R27 BFF route, got ${intRes.status()}`);
    }

    for (const p of results.pages) {
      if (p.pageErrorsCount > 0) {
        throw new Error(`Page errors detected on ${p.path}`);
      }
    }

    await browser.close();
    fs.writeFileSync(
      path.join(EVIDENCE_DIR, 'PLAYWRIGHT_G5_RESULTS.json'),
      JSON.stringify(results, null, 2)
    );
    console.log('PLAYWRIGHT_G5_PASS', JSON.stringify(results));
  } finally {
    try {
      spawn('taskkill', ['/pid', String(nextProc.pid), '/f', '/t']);
    } catch {}
  }
}

run().catch((err) => {
  console.error('PLAYWRIGHT_G5_FAIL', err);
  process.exit(1);
});
