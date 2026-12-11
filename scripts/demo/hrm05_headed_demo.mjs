import fs from 'fs';
import path from 'path';
import { spawn } from 'child_process';
import { createRequire } from 'module';

const require = createRequire(import.meta.url);
const { chromium } = require(path.join(process.cwd(), 'frontend', 'node_modules', 'playwright'));

const REPO_ROOT = process.cwd();
const FRONTEND_DIR = path.join(REPO_ROOT, 'frontend');
const OUT_DIR = path.join(REPO_ROOT, 'docs', 'hrm', 'hrm-05', 'evidence', 'headed');
const PORT = 3095;
const BASE_URL = `http://localhost:${PORT}`;
const TENANT_ID = 'a0000000-0000-0000-0000-000000000001';

function sleep(ms) { return new Promise((r) => setTimeout(r, ms)); }

function startNext(allowlist) {
  const env = {
    ...process.env,
    PORT: String(PORT),
    CAMPX_ALLOW_TEST_SESSION: 'true',
    CAMPX_HRM05_ALLOWLIST: allowlist,
  };
  return spawn('cmd.exe', ['/c', 'npx', 'next', 'dev', '-p', String(PORT)], {
    cwd: FRONTEND_DIR,
    env,
    stdio: 'ignore',
  });
}

async function waitReady(timeoutMs = 60000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    try {
      const r = await fetch(`${BASE_URL}/login`);
      if (r.status === 200) return;
    } catch {}
    await sleep(600);
  }
  throw new Error(`Next.js did not become ready on :${PORT}`);
}

function killTree(proc) {
  if (!proc || !proc.pid) return;
  try {
    spawn('taskkill', ['/PID', String(proc.pid), '/T', '/F'], { stdio: 'ignore' });
  } catch {}
}

async function setTestRole(context, role, email) {
  const sessionObj = {
    id: '11111111-1111-1111-1111-111111111111',
    email,
    aud: 'authenticated',
    app_metadata: { role, tenant_id: TENANT_ID },
    user_metadata: { full_name: `Test ${role}` },
  };
  await context.addCookies([{
    name: 'campx_test_session',
    value: JSON.stringify(sessionObj),
    domain: 'localhost',
    path: '/',
  }]);
}

async function main() {
  fs.mkdirSync(OUT_DIR, { recursive: true });
  const results = [];
  const browser = await chromium.launch({ headless: false });

  try {
    // Pass 1: Empty allowlist (deny-all default per US-006)
    let nextProc = startNext('');
    try {
      await waitReady();
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      await setTestRole(ctx, 'HR_MANAGER', 'hr.manager@test.local');
      const page = await ctx.newPage();
      await page.goto(`${BASE_URL}/college/payroll-fixation/catalog`, { waitUntil: 'domcontentloaded', timeout: 60000 });
      await sleep(1200);
      const u1 = page.url();
      await page.screenshot({ path: path.join(OUT_DIR, '01_empty_allowlist_denied.png') });
      results.push({ step: '01_empty_allowlist_denied', ok: u1.includes('/access-denied'), detail: u1 });
      await ctx.close();
    } finally {
      killTree(nextProc);
      await sleep(2500);
    }

    // Pass 2: DEV allowlist active
    const devAllowlist = 'R17,R18,R05,R04,R08,R10,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,COLLEGE_ADMIN,HOD,FACULTY,AUDITOR';
    nextProc = startNext(devAllowlist);
    try {
      await waitReady();
      const checks = [
        { step: '02_r04_admin_denied', role: 'COLLEGE_ADMIN', email: 'r04@test.local', path: '/college/payroll-fixation/catalog', expectDenied: true },
        { step: '03_r04_self_compensation_allowed', role: 'COLLEGE_ADMIN', email: 'r04@test.local', path: '/my/compensation', expectTestId: 'hrm05-my-compensation-page' },
        { step: '04_r08_hod_admin_denied', role: 'HOD', email: 'r08@test.local', path: '/college/payroll-fixation/catalog', expectDenied: true },
        { step: '05_r08_hod_self_compensation_allowed', role: 'HOD', email: 'r08@test.local', path: '/my/compensation', expectTestId: 'hrm05-my-compensation-page' },
        { step: '06_r17_catalog_desk', role: 'HR_MANAGER', email: 'r17@test.local', path: '/college/payroll-fixation/catalog', expectTestId: 'hrm05-catalog-page' },
        { step: '07_r18_fixations_desk', role: 'HR_OFFICER', email: 'r18@test.local', path: '/college/payroll-fixation/fixations', expectTestId: 'hrm05-fixations-page' },
        { step: '08_r05_approvals_desk', role: 'PRINCIPAL', email: 'r05@test.local', path: '/college/payroll-fixation/approvals', expectTestId: 'hrm05-approvals-page' },
        { step: '09_r17_batches_desk', role: 'HR_MANAGER', email: 'r17@test.local', path: '/college/payroll-fixation/batches', expectTestId: 'hrm05-batches-page' },
        { step: '10_r10_faculty_my_compensation', role: 'FACULTY', email: 'r10@test.local', path: '/my/compensation', expectTestId: 'hrm05-my-compensation-page' },
      ];

      for (const c of checks) {
        const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
        await setTestRole(ctx, c.role, c.email);
        const page = await ctx.newPage();
        await page.goto(`${BASE_URL}${c.path}`, { waitUntil: 'domcontentloaded', timeout: 90000 });
        if (c.expectTestId) {
          await page.waitForSelector(`[data-testid="${c.expectTestId}"]`, { timeout: 30000 }).catch(() => {});
        } else {
          await sleep(1000);
        }
        const finalUrl = page.url();
        const hasTestId = c.expectTestId ? (await page.locator(`[data-testid="${c.expectTestId}"]`).count()) > 0 : false;
        const ok = c.expectDenied ? finalUrl.includes('/access-denied') : hasTestId;
        await page.screenshot({ path: path.join(OUT_DIR, `${c.step}.png`) });
        results.push({ step: c.step, ok, detail: `url=${finalUrl} testId=${hasTestId}` });
        await ctx.close();
      }
    } finally {
      killTree(nextProc);
    }
  } finally {
    await browser.close();
  }

  const report = {
    project: 'azulbaxszsqxymqmlwfe',
    viewport: '1440x900',
    timestamp: new Date().toISOString(),
    passed: results.filter((r) => r.ok).length,
    total: results.length,
    results,
  };
  fs.writeFileSync(path.join(OUT_DIR, 'RESULTS.json'), JSON.stringify(report, null, 2));
  console.log(JSON.stringify(report, null, 2));
  if (report.passed !== report.total) process.exit(1);
}

main().catch((err) => { console.error(err); process.exit(1); });
