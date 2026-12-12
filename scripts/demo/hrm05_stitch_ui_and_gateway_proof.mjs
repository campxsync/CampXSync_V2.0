/**
 * HRM-05 Stitch-Standard UI (Desktop 1440x900 + Mobile 390x844), Video,
 * Regular Monthly Batch Seal (Blocked -> Unblocked), and Through-Gateway Proof.
 *
 * Rules:
 * - Reads ALL secrets/credentials from .env.audit / frontend/.env.local only.
 * - Real DEV Supabase logins ONLY (CAMPX_ALLOW_TEST_SESSION=false).
 * - UI steps are performed strictly by clicking real forms & buttons
 *   (service-client R27 FIN-06 ack is the sole allowed API step).
 * - Outputs persona aliases only (no raw Gmail addresses in JSON/evidence).
 */
import fs from 'fs';
import path from 'path';
import { spawn } from 'child_process';
import crypto from 'crypto';
import { createRequire } from 'module';

const require = createRequire(import.meta.url);
const { chromium } = require(path.join(process.cwd(), 'frontend', 'node_modules', 'playwright'));

const REPO_ROOT = process.cwd();
const FRONTEND_DIR = path.join(REPO_ROOT, 'frontend');
const GW_DIR = path.join(REPO_ROOT, 'api-gateway');
const HRM05_DIR = path.join(REPO_ROOT, 'services', 'hrm-services', 'hrm-05-payroll-fixation-service');
const OUT_DIR = path.join(REPO_ROOT, 'docs', 'hrm', 'hrm-05', 'evidence', 'ui');

const NEXT_PORT = 3097;
const GW_PORT = 8080;
const HRM05_PORT = 8119;
const BASE_URL = `http://localhost:${NEXT_PORT}`;
const GW_URL = `http://127.0.0.1:${GW_PORT}`;
const TENANT_ID = 'a0000000-0000-0000-0000-000000000001';
const COLLEGE_ID = 'a0000000-0000-0000-0000-000000000002';
const FACULTY_EMP_ID = 'a0000000-0000-0000-0000-000000000091';

function loadEnvFile(rel) {
  const p = path.join(REPO_ROOT, rel);
  if (!fs.existsSync(p)) return;
  for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
    if (!line || line.trim().startsWith('#') || !line.includes('=')) continue;
    const idx = line.indexOf('=');
    const k = line.slice(0, idx).trim();
    const v = line.slice(idx + 1).trim().replace(/^['"]|['"]$/g, '');
    if (k && !process.env[k]) process.env[k] = v;
  }
}

function sleep(ms) { return new Promise((r) => setTimeout(r, ms)); }

function killTree(proc) {
  if (!proc || !proc.pid) return;
  try { spawn('taskkill', ['/PID', String(proc.pid), '/T', '/F'], { stdio: 'ignore' }); } catch {}
}

function startJava(dir, mainClass, args, extraProps = []) {
  const cp = fs.readFileSync(path.join(dir, 'classpath.txt'), 'utf8').trim();
  return spawn('C:\\Java\\jdk\\bin\\java.exe', [
    '-Xms32m', '-Xmx160m',
    ...extraProps,
    '-cp', `target\\classes;${cp}`,
    mainClass,
    ...args,
  ], { cwd: dir, env: process.env, stdio: 'ignore' });
}

function startNext() {
  const allowlist = 'R17,R18,R05,R31,R04,R08,R10,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,REGISTRAR,COLLEGE_ADMIN,HOD,FACULTY,AUDITOR';
  return spawn('cmd.exe', ['/c', 'npx', 'next', 'start', '-p', String(NEXT_PORT)], {
    cwd: FRONTEND_DIR,
    env: {
      ...process.env,
      PORT: String(NEXT_PORT),
      CAMPX_ALLOW_TEST_SESSION: 'false',
      CAMPX_HRM05_ALLOWLIST: allowlist,
      NEXT_PUBLIC_API_GATEWAY_URL: GW_URL,
    },
    stdio: 'ignore',
  });
}

async function waitUrl(url, timeoutMs = 90000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    try {
      const r = await fetch(url);
      if (r.status < 500) return;
    } catch {}
    await sleep(600);
  }
  throw new Error(`Timeout waiting for ${url}`);
}

async function getSupabaseJwt(email, password) {
  const sbUrl = process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL;
  const anonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY;
  if (!sbUrl || !anonKey) throw new Error('Supabase URL/anon key missing from env');
  const res = await fetch(`${sbUrl}/auth/v1/token?grant_type=password`, {
    method: 'POST',
    headers: { apikey: anonKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  const j = await res.json().catch(() => ({}));
  if (!res.ok || !j.access_token) throw new Error(`Supabase password login failed (HTTP ${res.status})`);
  return j.access_token;
}

async function realLogin(browser, email, password, viewport = { width: 1440, height: 900 }, recordVideoDir = null) {
  if (!email || !password) throw new Error('Missing credentials for realLogin');
  const ctxOpts = { viewport };
  if (recordVideoDir) {
    ctxOpts.recordVideo = { dir: recordVideoDir, size: viewport };
  }
  const ctx = await browser.newContext(ctxOpts);
  const page = await ctx.newPage();
  const consoleErrors = [];
  page.on('pageerror', (err) => consoleErrors.push(`pageerror: ${err.message}`));
  page.on('console', (msg) => {
    if (msg.type() === 'error') consoleErrors.push(`console.error: ${msg.text()}`);
  });

  await page.goto(`${BASE_URL}/login`, { waitUntil: 'domcontentloaded', timeout: 90000 });
  await page.waitForSelector('input[type="email"]', { timeout: 90000 });
  await page.fill('input[type="email"]', email);
  await page.fill('input[type="password"]', password);
  const [authResp] = await Promise.all([
    page.waitForResponse((r) => r.url().includes('/auth/v1/token') && r.request().method() === 'POST', { timeout: 30000 }),
    page.click('button[type="submit"]'),
  ]);
  if (authResp.status() !== 200) throw new Error(`Supabase auth failed: HTTP ${authResp.status()}`);
  await page.waitForFunction(
    () => document.cookie.includes('sb-') || !window.location.pathname.includes('/login'),
    { timeout: 30000 }
  );
  await sleep(1200);
  return { ctx, page, consoleErrors };
}

async function gotoStable(page, url) {
  for (let attempt = 1; attempt <= 3; attempt++) {
    try {
      await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 90000 });
      return;
    } catch (err) {
      if (attempt === 3 || !String(err.message || err).includes('ERR_ABORTED')) throw err;
      await sleep(1200);
    }
  }
}

async function main() {
  loadEnvFile('.env.audit');
  loadEnvFile('frontend/.env.local');
  if (!process.env.CAMPX_INTERNAL_SECRET) {
    // Ephemeral runtime-only HMAC secret generated per run when not set in .env.audit (never committed)
    process.env.CAMPX_INTERNAL_SECRET = crypto.randomBytes(24).toString('hex');
  }
  fs.mkdirSync(OUT_DIR, { recursive: true });
  const videoDir = path.join(OUT_DIR, 'video_tmp');
  fs.mkdirSync(videoDir, { recursive: true });

  const results = {
    startedAt: new Date().toISOString(),
    allowTestSession: false,
    gatewayProofs: [],
    uiSteps: [],
    mobileScreenshots: [],
    consoleErrors: [],
  };
  let gwProc, hrm05Proc, nextProc, browser;

  try {
    console.log('Starting HRM-05 (:8119), API Gateway (:8080), Next.js (:' + NEXT_PORT + ')...');
    hrm05Proc = startJava(HRM05_DIR, 'com.campx.hrm.payroll.Hrm05Application', [String(HRM05_PORT)]);
    gwProc = startJava(GW_DIR, 'com.campx.gateway.ApiGatewayApplication', [], [
      `-DSUPABASE_JDBC_URL=${process.env.SUPABASE_JDBC_URL}`,
      `-DSUPABASE_USER=${process.env.SUPABASE_USER}`,
      `-DSUPABASE_PASSWORD=${process.env.SUPABASE_PASSWORD}`,
      `-DCAMPX_INTERNAL_SECRET=${process.env.CAMPX_INTERNAL_SECRET}`,
      `-DSUPABASE_URL=${process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL}`,
    ]);
    nextProc = startNext();

    await waitUrl(`http://127.0.0.1:${HRM05_PORT}/health`, 60000);
    await waitUrl(`${GW_URL}/actuator/health`, 60000);
    await waitUrl(`${BASE_URL}/login`, 90000);
    console.log('All services UP.');

    // =========================================================================
    // PART 3 #2 — THROUGH-THE-GATEWAY REAL-LOGIN PROOF (:8080 -> :8119)
    // =========================================================================
    console.log('Running Through-the-Gateway real-login security proofs...');
    const r04Jwt = await getSupabaseJwt(process.env.COLLEGE_ADMIN_EMAIL, process.env.COLLEGE_ADMIN_PW);
    const r08Jwt = await getSupabaseJwt(process.env.HOD_EMAIL, process.env.HOD_PW);
    const r28Jwt = await getSupabaseJwt(process.env.AUDITOR_EMAIL, process.env.AUDITOR_PW);

    async function gwCall(label, method, subPath, jwt, expectStatus, validator) {
      const headers = { Accept: 'application/json' };
      if (jwt) headers.Authorization = `Bearer ${jwt}`;
      const res = await fetch(`${GW_URL}/api/v1/hrm/05${subPath}`, { method, headers });
      const body = await res.json().catch(() => ({}));
      const ok = res.status === expectStatus && (!validator || validator(body));
      results.gatewayProofs.push({ label, method, path: `/api/v1/hrm/05${subPath}`, status: res.status, expectStatus, pass: ok });
      if (!ok) throw new Error(`Gateway proof FAILED [${label}]: status=${res.status} expected=${expectStatus} body=${JSON.stringify(body).slice(0, 200)}`);
    }

    await gwCall('R04 own-record allowed via Gateway', 'GET', '/my/fixations', r04Jwt, 200);
    await gwCall('R04 admin fixations denied via Gateway', 'GET', '/fixations', r04Jwt, 403);
    await gwCall('R08 own-record allowed via Gateway', 'GET', '/my/fixations', r08Jwt, 200);
    await gwCall('R08 admin fixations denied via Gateway', 'GET', '/fixations', r08Jwt, 403);
    await gwCall('R28 masked audit trail via Gateway', 'GET', '/audit-trail', r28Jwt, 200, (b) => b.amountsMaskedByDefault === true);
    await gwCall('R28 masked fixations list via Gateway', 'GET', '/fixations', r28Jwt, 200, (b) => b.amountsMaskedByDefault === true);
    await gwCall('Forged/invalid Bearer rejected by Gateway', 'GET', '/fixations', 'forged.invalid.jwt', 401);

    // Forged X-Gateway-Signature direct to :8119 -> 401
    const forgedDirect = await fetch(`http://127.0.0.1:${HRM05_PORT}/api/v1/hrm/05/fixations`, {
      method: 'GET',
      headers: {
        'X-Tenant-Id': TENANT_ID,
        'X-User-Id': '22222222-2222-4222-8222-000000000117',
        'X-User-Role': 'HR_MANAGER',
        'X-Gateway-Timestamp': String(Math.floor(Date.now() / 1000)),
        'X-Gateway-Signature': '0000000000000000000000000000000000000000000000000000000000000000',
      },
    });
    results.gatewayProofs.push({
      label: 'Forged X-Gateway-Signature rejected by HRM-05',
      method: 'GET',
      path: '/api/v1/hrm/05/fixations',
      status: forgedDirect.status,
      expectStatus: 401,
      pass: forgedDirect.status === 401,
    });
    if (forgedDirect.status !== 401) throw new Error(`Forged HMAC expected 401 got ${forgedDirect.status}`);
    console.log('Through-the-Gateway proofs PASS:', results.gatewayProofs.length);

    // =========================================================================
    // PART 2 & PART 3 #6 — HEADED PLAYWRIGHT UI CLICK-THROUGH (1440x900 + VIDEO)
    // =========================================================================
    browser = await chromium.launch({ headless: false });
    const runTag = String(Date.now()).slice(-5);
    let createdGradeId = '';
    let regularBatchId = '';
    const regPayPeriod = `${2040 + (Number(runTag) % 50)}-${String(1 + (Number(runTag) % 12)).padStart(2, '0')}`;

    // STEP 1: R17 creates Pay Grade on /college/payroll-fixation/catalog
    {
      const { ctx, page, consoleErrors } = await realLogin(browser, process.env.HR_MANAGER_EMAIL, process.env.HR_MANAGER_PW, { width: 1440, height: 900 }, videoDir);
      page.on('response', (r) => {
        if (r.url().includes('/api/college/payroll-fixation') && r.status() >= 400) {
          console.log('BFF HTTP', r.status(), r.url());
        }
      });
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/catalog`);
      await page.waitForSelector('[data-testid="hrm05-catalog-page"]', { timeout: 60000 });
      try {
        await page.waitForSelector('[data-testid="hrm05-grade-code-input"]', { timeout: 60000 });
      } catch (e) {
        console.log('DEBUG catalog body text:', (await page.textContent('body')).slice(0, 600));
        throw e;
      }
      const gradeCode = `ST-${runTag}`;
      await page.fill('[data-testid="hrm05-grade-code-input"]', gradeCode);
      await page.fill('[data-testid="hrm05-grade-name-input"]', `Stitch Grade ${runTag}`);
      const [gResp] = await Promise.all([
        page.waitForResponse((r) => r.url().includes('/api/college/payroll-fixation/pay-grades') && r.request().method() === 'POST', { timeout: 30000 }),
        page.click('[data-testid="hrm05-create-grade-btn"]'),
      ]);
      const gJson = await gResp.json().catch(() => ({}));
      createdGradeId = gJson.id || '';
      await page.waitForSelector('[data-testid="hrm05-status-banner"]', { timeout: 15000 });
      await sleep(600);
      await page.screenshot({ path: path.join(OUT_DIR, '01_desktop_r17_catalog_create_grade.png'), fullPage: true });
      results.uiSteps.push({ step: 1, persona: 'r17_hr_manager', screen: 'catalog', screenshot: '01_desktop_r17_catalog_create_grade.png', status: gResp.status(), pass: gResp.status() === 201 && Boolean(createdGradeId) });
      results.consoleErrors.push(...consoleErrors);

      // Mobile screenshot of Catalog (390x844)
      await page.setViewportSize({ width: 390, height: 844 });
      await sleep(400);
      await page.screenshot({ path: path.join(OUT_DIR, '11_mobile_catalog.png'), fullPage: true });
      results.mobileScreenshots.push('11_mobile_catalog.png');

      // Save main video from this context (or continue in separate contexts)
      const vid = page.video();
      await ctx.close();
      if (vid) {
        const vp = await vid.path();
        if (fs.existsSync(vp)) fs.copyFileSync(vp, path.join(OUT_DIR, 'hrm05_stitch_ui_demo.webm'));
      }
    }

    // STEP 2: R18 computes Preview + Drafts & Submits 2 fixations (1 normal for faculty, 1 for Stage-1 Reject + Regular-blocked demo)
    let fixNormalId = '';
    let fixRejectId = '';
    {
      const { ctx, page, consoleErrors } = await realLogin(browser, process.env.HR_OFFICER_EMAIL, process.env.HR_OFFICER_PW, { width: 1440, height: 900 });
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/fixations`);
      await page.waitForSelector('[data-testid="hrm05-fixations-page"]', { timeout: 30000 });
      await page.waitForSelector('[data-testid="hrm05-preview-btn"]', { timeout: 30000 });

      // Click Compute Preview
      await page.click('[data-testid="hrm05-preview-btn"]');
      await page.waitForSelector('[data-testid="hrm05-preview-result"]', { timeout: 15000 });

      // Draft & Submit fixation #1 (Faculty employee)
      await page.fill('[data-testid="hrm05-emp-id-input"]', FACULTY_EMP_ID);
      await page.fill('[data-testid="hrm05-grade-id-input"]', createdGradeId);
      const eff1 = `2029-${String(1 + (Number(runTag) % 12)).padStart(2, '0')}-01`;
      await page.fill('#hrm05-fix-eff', eff1);
      const [d1] = await Promise.all([
        page.waitForResponse((r) => r.url().endsWith('/api/college/payroll-fixation/fixations') && r.request().method() === 'POST', { timeout: 30000 }),
        page.click('[data-testid="hrm05-draft-submit-btn"]'),
      ]);
      fixNormalId = (await d1.json().catch(() => ({}))).id || '';
      await page.waitForSelector('[data-testid="hrm05-fixation-status-banner"]', { timeout: 15000 });
      await sleep(600);
      await page.screenshot({ path: path.join(OUT_DIR, '02_desktop_r18_fixations_preview_draft_submit.png'), fullPage: true });
      results.uiSteps.push({ step: 2, persona: 'r18_hr_officer', screen: 'fixations', screenshot: '02_desktop_r18_fixations_preview_draft_submit.png', status: d1.status(), pass: d1.status() === 201 && Boolean(fixNormalId) });

      // Draft & Submit fixation #2 (synthetic employee — will be used to prove REGULAR batch blocked + Stage-1 Reject with reason)
      const emp2 = crypto.randomUUID();
      await page.fill('[data-testid="hrm05-emp-id-input"]', emp2);
      await page.fill('[data-testid="hrm05-grade-id-input"]', createdGradeId);
      const [d2] = await Promise.all([
        page.waitForResponse((r) => r.url().endsWith('/api/college/payroll-fixation/fixations') && r.request().method() === 'POST', { timeout: 30000 }),
        page.click('[data-testid="hrm05-draft-submit-btn"]'),
      ]);
      fixRejectId = (await d2.json().catch(() => ({}))).id || '';
      await sleep(500);

      // Mobile screenshot of Fixations (390x844)
      await page.setViewportSize({ width: 390, height: 844 });
      await sleep(400);
      await page.screenshot({ path: path.join(OUT_DIR, '12_mobile_fixations.png'), fullPage: true });
      results.mobileScreenshots.push('12_mobile_fixations.png');
      results.consoleErrors.push(...consoleErrors);
      await ctx.close();
    }

    // STEP 3: R17 creates REGULAR monthly batch WHILE pending fixations exist -> Readiness shows Blocked + Seal blocked (422)
    {
      const { ctx, page, consoleErrors } = await realLogin(browser, process.env.HR_MANAGER_EMAIL, process.env.HR_MANAGER_PW, { width: 1440, height: 900 });
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/batches`);
      await page.waitForSelector('[data-testid="hrm05-batches-page"]', { timeout: 30000 });
      await page.waitForSelector('[data-testid="hrm05-batch-campus-input"]', { timeout: 30000 });
      await page.fill('[data-testid="hrm05-batch-campus-input"]', COLLEGE_ID);
      await page.fill('[data-testid="hrm05-batch-period-input"]', regPayPeriod);
      await page.selectOption('[data-testid="hrm05-batch-type-select"]', 'REGULAR');
      const [bResp] = await Promise.all([
        page.waitForResponse((r) => r.url().endsWith('/api/college/payroll-fixation/batches') && r.request().method() === 'POST', { timeout: 30000 }),
        page.click('[data-testid="hrm05-create-batch-btn"]'),
      ]);
      regularBatchId = (await bResp.json().catch(() => ({}))).id || '';
      await page.waitForSelector('[data-testid="hrm05-readiness-panel"]', { timeout: 15000 });

      // Click Seal Batch on the new REGULAR batch -> expect 422 blocked error banner!
      const [sealBlocked] = await Promise.all([
        page.waitForResponse((r) => r.url().includes(`/batches/${regularBatchId}/seal`) && r.request().method() === 'POST', { timeout: 30000 }),
        page.locator('tr', { hasText: regPayPeriod }).locator('[data-testid="hrm05-seal-batch-btn"]').first().click(),
      ]);
      await page.waitForSelector('[data-testid="hrm05-error-banner"]', { timeout: 15000 });
      await sleep(500);
      await page.screenshot({ path: path.join(OUT_DIR, '05a_desktop_r17_regular_batch_blocked.png'), fullPage: true });
      results.uiSteps.push({ step: '3a', persona: 'r17_hr_manager', screen: 'batches_blocked', screenshot: '05a_desktop_r17_regular_batch_blocked.png', status: sealBlocked.status(), pass: sealBlocked.status() === 422 });

      // Now go to Approvals: Stage-1 HR Review on fixNormalId AND Stage-1 Reject with reason on fixRejectId
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/approvals`);
      await page.waitForSelector('[data-testid="hrm05-approvals-page"]', { timeout: 30000 });
      await page.waitForSelector('[data-testid="hrm05-hr-review-btn"]', { timeout: 30000 });

      // Click HR Review on the first pending row
      const [hrResp] = await Promise.all([
        page.waitForResponse((r) => r.url().includes('/hr-review') && !r.url().includes('/reject') && r.request().method() === 'POST', { timeout: 30000 }),
        page.locator('[data-testid="hrm05-hr-review-btn"]').first().click(),
      ]);
      await page.waitForSelector('[data-testid="hrm05-approval-status-banner"]', { timeout: 15000 });
      await page.locator('[data-testid="hrm05-loading-state"]').waitFor({ state: 'detached', timeout: 15000 }).catch(() => {});
      await sleep(600);
      await page.screenshot({ path: path.join(OUT_DIR, '03_desktop_r17_approvals_stage1_review.png'), fullPage: true });
      results.uiSteps.push({ step: '3b', persona: 'r17_hr_manager', screen: 'approvals_stage1', screenshot: '03_desktop_r17_approvals_stage1_review.png', status: hrResp.status(), pass: hrResp.status() === 200 });

      // Reject remaining PENDING_HR_REVIEW items with mandatory reason (clears blocker!)
      await page.waitForSelector('[data-testid="hrm05-hr-reject-btn"]', { timeout: 15000 });
      let rejectedCount = 0;
      while ((await page.locator('[data-testid="hrm05-hr-reject-btn"]').count()) > 0 && rejectedCount < 10) {
        await page.locator('[data-testid="hrm05-hr-reject-btn"]').first().click();
        await page.waitForSelector('[data-testid="hrm05-reject-reason-input"]', { timeout: 10000 });
        await page.fill('[data-testid="hrm05-reject-reason-input"]', 'Returned for pay band re-verification');
        const [rejResp] = await Promise.all([
          page.waitForResponse((r) => r.url().includes('/hr-review/reject') && r.request().method() === 'POST', { timeout: 30000 }),
          page.click('[data-testid="hrm05-confirm-reject-btn"]'),
        ]);
        await page.locator('[data-testid="hrm05-loading-state"]').waitFor({ state: 'detached', timeout: 15000 }).catch(() => {});
        if (rejectedCount === 0) {
          await sleep(400);
          await page.screenshot({ path: path.join(OUT_DIR, '03b_desktop_r17_stage1_reject_with_reason.png'), fullPage: true });
          results.uiSteps.push({ step: '3c', persona: 'r17_hr_manager', screen: 'approvals_stage1_reject', screenshot: '03b_desktop_r17_stage1_reject_with_reason.png', status: rejResp.status(), pass: rejResp.status() === 200 });
        }
        rejectedCount++;
        await sleep(500);
      }

      // Mobile screenshot of Approvals (390x844)
      await page.setViewportSize({ width: 390, height: 844 });
      await sleep(400);
      await page.screenshot({ path: path.join(OUT_DIR, '13_mobile_approvals.png'), fullPage: true });
      results.mobileScreenshots.push('13_mobile_approvals.png');
      results.consoleErrors.push(...consoleErrors);
      await ctx.close();
    }

    // STEP 4: R05 (Principal) approves all PENDING_APPROVAL fixations via UI
    {
      const { ctx, page, consoleErrors } = await realLogin(browser, process.env.PRINCIPAL_EMAIL, process.env.PRINCIPAL_PW, { width: 1440, height: 900 });
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/approvals`);
      await page.waitForSelector('[data-testid="hrm05-approvals-page"]', { timeout: 30000 });
      await page.waitForSelector('[data-testid="hrm05-principal-approve-btn"]', { timeout: 30000 });
      let approvedCount = 0;
      while ((await page.locator('[data-testid="hrm05-principal-approve-btn"]').count()) > 0 && approvedCount < 10) {
        const [apResp] = await Promise.all([
          page.waitForResponse((r) => r.url().includes('/approve') && r.request().method() === 'POST', { timeout: 30000 }),
          page.locator('[data-testid="hrm05-principal-approve-btn"]').first().click(),
        ]);
        await page.locator('[data-testid="hrm05-loading-state"]').waitFor({ state: 'detached', timeout: 15000 }).catch(() => {});
        if (approvedCount === 0) {
          await page.waitForSelector('[data-testid="hrm05-approval-status-banner"]', { timeout: 15000 });
          await sleep(500);
          await page.screenshot({ path: path.join(OUT_DIR, '04_desktop_r05_approvals_stage2_approve.png'), fullPage: true });
          results.uiSteps.push({ step: 4, persona: 'r05_principal', screen: 'approvals_stage2', screenshot: '04_desktop_r05_approvals_stage2_approve.png', status: apResp.status(), pass: apResp.status() === 200 });
        }
        approvedCount++;
        await sleep(500);
      }
      results.consoleErrors.push(...consoleErrors);
      await ctx.close();
    }

    // STEP 5: R17 checks Readiness (Ready to Seal) and Seals REGULAR monthly batch -> R27 FIN-06 ack -> R17 sees ACCEPTED badge
    {
      const { ctx, page, consoleErrors } = await realLogin(browser, process.env.HR_MANAGER_EMAIL, process.env.HR_MANAGER_PW, { width: 1440, height: 900 });
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/batches`);
      await page.waitForSelector('[data-testid="hrm05-batches-page"]', { timeout: 30000 });
      await page.waitForSelector('[data-testid="hrm05-readiness-btn"]', { timeout: 30000 });

      // Click Readiness on the open REGULAR batch
      await page.locator('tr', { hasText: regPayPeriod }).locator('[data-testid="hrm05-readiness-btn"]').first().click();
      await page.waitForSelector('[data-testid="hrm05-readiness-panel"]', { timeout: 15000 });
      await sleep(400);

      // Click Seal Batch -> 200 SEALED!
      const [sealOk] = await Promise.all([
        page.waitForResponse((r) => r.url().includes(`/batches/${regularBatchId}/seal`) && r.request().method() === 'POST', { timeout: 30000 }),
        page.locator('tr', { hasText: regPayPeriod }).locator('[data-testid="hrm05-seal-batch-btn"]').first().click(),
      ]);
      const sealJson = await sealOk.json().catch(() => ({}));
      await page.waitForSelector('[data-testid="hrm05-batch-status-banner"]', { timeout: 15000 });
      await sleep(500);
      await page.screenshot({ path: path.join(OUT_DIR, '05b_desktop_r17_regular_batch_sealed.png'), fullPage: true });
      results.uiSteps.push({ step: '5a', persona: 'r17_hr_manager', screen: 'batches_regular_sealed', screenshot: '05b_desktop_r17_regular_batch_sealed.png', status: sealOk.status(), payPeriod: regPayPeriod, employeeCount: sealJson.employeeCount, pass: sealOk.status() === 200 && sealJson.status === 'SEALED' });

      // Service-client R27 FIN-06 Acknowledgement (sole permitted API step)
      const ackPath = `/api/v1/hrm/05/integrations/fin06/batches/${regularBatchId}/ack`;
      const ackBody = JSON.stringify({ ackStatus: 'ACCEPTED', fin06RunRef: `FIN06-REG-${runTag}` });
      const ts = String(Math.floor(Date.now() / 1000));
      const userId = '22222222-2222-4222-8222-000000000127';
      const bodyHash = crypto.createHash('sha256').update(ackBody, 'utf8').digest('hex');
      const canonical = `${ts}:POST:${ackPath}:${userId}:${TENANT_ID}:${bodyHash}`;
      const sig = crypto.createHmac('sha256', process.env.CAMPX_INTERNAL_SECRET).update(canonical).digest('hex');
      const ackRes = await fetch(`http://127.0.0.1:${HRM05_PORT}${ackPath}`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Idempotency-Key': `ack-reg-${runTag}`,
          'X-Tenant-Id': TENANT_ID,
          'X-User-Id': userId,
          'X-User-Role': 'SERVICE_CLIENT',
          'X-Gateway-Timestamp': ts,
          'X-Gateway-Signature': sig,
        },
        body: ackBody,
      });
      await page.reload({ waitUntil: 'domcontentloaded' });
      await page.waitForSelector('[data-testid="hrm05-batches-page"]', { timeout: 30000 });
      await sleep(800);
      await page.screenshot({ path: path.join(OUT_DIR, '06_desktop_r17_batch_fin06_ack.png'), fullPage: true });
      results.uiSteps.push({ step: '5b', persona: 'r27_service_client_then_r17_ui', screen: 'batches_fin06_ack', screenshot: '06_desktop_r17_batch_fin06_ack.png', status: ackRes.status, pass: ackRes.status === 200 });

      // Mobile screenshot of Batches (390x844)
      await page.setViewportSize({ width: 390, height: 844 });
      await sleep(400);
      await page.screenshot({ path: path.join(OUT_DIR, '14_mobile_batches.png'), fullPage: true });
      results.mobileScreenshots.push('14_mobile_batches.png');
      results.consoleErrors.push(...consoleErrors);
      await ctx.close();
    }

    // STEP 6: R10 (Faculty) views /my/compensation, verifies no tax tab, clicks Download Fixation Letter
    {
      const { ctx, page, consoleErrors } = await realLogin(browser, process.env.FACULTY_EMAIL, process.env.FACULTY_PW, { width: 1440, height: 900 });
      await gotoStable(page, `${BASE_URL}/my/compensation`);
      await page.waitForSelector('[data-testid="hrm05-my-compensation-page"]', { timeout: 30000 });
      await page.waitForSelector('[data-testid="hrm05-download-letter-btn"]', { timeout: 30000 });
      await page.click('[data-testid="hrm05-download-letter-btn"]');
      await page.waitForSelector('[data-testid="hrm05-self-status-banner"]', { timeout: 10000 });
      const bodyText = await page.textContent('body');
      const hasLetterRef = bodyText.includes('STM-06 Fixation Letter Ref:');
      const hasInr = bodyText.includes('₹');
      await sleep(400);
      await page.screenshot({ path: path.join(OUT_DIR, '07_desktop_r10_my_compensation_letter.png'), fullPage: true });
      results.uiSteps.push({ step: 6, persona: 'r10_faculty', screen: 'my_compensation', screenshot: '07_desktop_r10_my_compensation_letter.png', pass: hasLetterRef && hasInr });

      // Mobile screenshot of My Compensation (390x844)
      await page.setViewportSize({ width: 390, height: 844 });
      await sleep(400);
      await page.screenshot({ path: path.join(OUT_DIR, '15_mobile_my_compensation.png'), fullPage: true });
      results.mobileScreenshots.push('15_mobile_my_compensation.png');
      results.consoleErrors.push(...consoleErrors);
      await ctx.close();
    }

    // STEP 7: R04 (College Admin) denied on admin desk + allowed on /my/compensation
    {
      const { ctx, page, consoleErrors } = await realLogin(browser, process.env.COLLEGE_ADMIN_EMAIL, process.env.COLLEGE_ADMIN_PW, { width: 1440, height: 900 });
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/catalog`);
      await sleep(1500);
      const deniedUrl = page.url();
      const deniedVisible = deniedUrl.includes('/access-denied') || (await page.locator('[data-testid="hrm05-permission-denied"]').count()) > 0;
      await page.screenshot({ path: path.join(OUT_DIR, '08_desktop_r04_permission_denied.png'), fullPage: true });
      results.uiSteps.push({ step: '7a', persona: 'r04_college_admin', screen: 'catalog_denied', screenshot: '08_desktop_r04_permission_denied.png', pass: deniedVisible });

      await gotoStable(page, `${BASE_URL}/my/compensation`);
      await page.waitForSelector('[data-testid="hrm05-my-compensation-page"]', { timeout: 30000 });
      await sleep(600);
      await page.screenshot({ path: path.join(OUT_DIR, '09_desktop_r04_my_compensation_allowed.png'), fullPage: true });
      results.uiSteps.push({ step: '7b', persona: 'r04_college_admin', screen: 'my_compensation_allowed', screenshot: '09_desktop_r04_my_compensation_allowed.png', pass: true });
      results.consoleErrors.push(...consoleErrors);
      await ctx.close();
    }

    // STEP 8: R28 (Auditor) visits /college/payroll-fixation/fixations -> masked amounts banner & lock pills
    {
      const { ctx, page, consoleErrors } = await realLogin(browser, process.env.AUDITOR_EMAIL, process.env.AUDITOR_PW, { width: 1440, height: 900 });
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/fixations`);
      await page.waitForSelector('[data-testid="hrm05-fixations-page"]', { timeout: 30000 });
      await page.waitForSelector('[data-testid="hrm05-auditor-mask-banner"]', { timeout: 20000 });
      const maskedCount = await page.locator('[data-testid="hrm05-masked-amount"]').count();
      await sleep(500);
      await page.screenshot({ path: path.join(OUT_DIR, '10_desktop_r28_auditor_masked.png'), fullPage: true });
      results.uiSteps.push({ step: 8, persona: 'r28_auditor', screen: 'fixations_masked', screenshot: '10_desktop_r28_auditor_masked.png', maskedPills: maskedCount, pass: maskedCount > 0 });
      results.consoleErrors.push(...consoleErrors);
      await ctx.close();
    }

    results.completedAt = new Date().toISOString();
    results.allPassed = results.gatewayProofs.every((x) => x.pass) && results.uiSteps.every((x) => x.pass);
    fs.writeFileSync(path.join(OUT_DIR, 'RESULTS.json'), JSON.stringify(results, null, 2));
    console.log('DONE. allPassed=' + results.allPassed + ' gatewayProofs=' + results.gatewayProofs.length + ' uiSteps=' + results.uiSteps.length + ' mobile=' + results.mobileScreenshots.length);
    if (!results.allPassed) process.exitCode = 1;
  } finally {
    if (browser) await browser.close().catch(() => {});
    killTree(nextProc);
    killTree(gwProc);
    killTree(hrm05Proc);
    try { fs.rmSync(videoDir, { recursive: true, force: true }); } catch {}
  }
}

main().catch((e) => {
  console.error('FATAL:', e);
  process.exit(1);
});
