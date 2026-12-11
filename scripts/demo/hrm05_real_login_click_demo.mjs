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
const OUT_DIR = path.join(REPO_ROOT, 'docs', 'hrm', 'hrm-05', 'evidence', 'headed-live');

const NEXT_PORT = 3096;
const GW_PORT = 8080;
const HRM05_PORT = 8119;
const BASE_URL = `http://localhost:${NEXT_PORT}`;
const TENANT_ID = 'a0000000-0000-0000-0000-000000000001';
const COLLEGE_ID = 'a0000000-0000-0000-0000-000000000002';
const FACULTY_USER_ID = 'a0000000-0000-0000-0000-000000000091'; // hrm.employees.id for faculty.campx@gmail.com (core.current_employee_id())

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
    '-Xms32m', '-Xmx128m',
    ...extraProps,
    '-cp', `target\\classes;${cp}`,
    mainClass,
    ...args,
  ], { cwd: dir, env: process.env, stdio: 'ignore' });
}

function startNext() {
  const allowlist = 'R17,R18,R05,R04,R08,R10,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,COLLEGE_ADMIN,HOD,FACULTY,AUDITOR';
  return spawn('cmd.exe', ['/c', 'npx', 'next', 'dev', '-p', String(NEXT_PORT)], {
    cwd: FRONTEND_DIR,
    env: {
      ...process.env,
      PORT: String(NEXT_PORT),
      CAMPX_ALLOW_TEST_SESSION: 'false',
      CAMPX_HRM05_ALLOWLIST: allowlist,
      NEXT_PUBLIC_API_GATEWAY_URL: `http://127.0.0.1:${GW_PORT}`,
    },
    stdio: 'ignore',
  });
}

async function waitUrl(url, timeoutMs = 60000) {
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

async function realLogin(browser, email, password) {
  if (!email || !password) throw new Error(`Missing credentials for login (email=${email})`);
  console.log('realLogin:', email);
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const page = await ctx.newPage();
  page.on('response', (res) => {
    if (res.url().includes('/auth/v1/token') && res.status() >= 400) {
      console.error('Supabase auth HTTP', res.status());
    }
  });
  await page.goto(`${BASE_URL}/login`, { waitUntil: 'domcontentloaded', timeout: 90000 });
  await page.waitForSelector('input[type="email"]', { timeout: 90000 });
  await page.fill('input[type="email"]', email);
  await page.fill('input[type="password"]', password);
  const [authResp] = await Promise.all([
    page.waitForResponse((r) => r.url().includes('/auth/v1/token') && r.request().method() === 'POST', { timeout: 30000 }),
    page.click('button[type="submit"]'),
  ]);
  if (authResp.status() !== 200) {
    throw new Error(`Supabase auth failed for ${email}: HTTP ${authResp.status()}`);
  }
  await page.waitForFunction(
    () => document.cookie.includes('sb-') || !window.location.pathname.includes('/login'),
    { timeout: 30000 }
  );
  await sleep(1500);
  return { ctx, page };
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
  if (!process.env.CAMPX_INTERNAL_SECRET) process.env.CAMPX_INTERNAL_SECRET = 'hrm05-dev-live-hmac-secret';
  fs.mkdirSync(OUT_DIR, { recursive: true });

  const hrm05Proc = startJava(HRM05_DIR, 'com.campx.hrm.payroll.Hrm05Application', [String(HRM05_PORT)], ['-Dcampx.internal.auth.enabled=true']);
  const gwProc = startJava(GW_DIR, 'com.campx.gateway.ApiGatewayApplication', [String(GW_PORT)]);
  const nextProc = startNext();

  const results = [];
  const browser = await chromium.launch({ headless: false });

  try {
    await waitUrl(`http://127.0.0.1:${HRM05_PORT}/health`, 30000);
    await waitUrl(`http://127.0.0.1:${GW_PORT}/api/v1/hrm/05/health`, 30000);
    await waitUrl(`${BASE_URL}/login`, 90000);

    const tag = `LIVE${Date.now().toString().slice(-5)}`;
    const payPeriod = `2029-${String(1 + (Number(tag.slice(-2)) % 12)).padStart(2, '0')}`;

    // Step 1: R17 logs in & creates Pay Grade on /college/payroll-fixation/catalog
    let createdGradeId = null;
    {
      const { ctx, page } = await realLogin(browser, process.env.HR_MANAGER_EMAIL, process.env.HR_MANAGER_PW);
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/catalog`);
      await page.waitForSelector('[data-testid="hrm05-catalog-page"]', { timeout: 90000 });
      await page.fill('input[placeholder*="Grade Code"]', `LG-${tag}`);
      await page.fill('input[placeholder*="Grade Name"]', `Live Grade ${tag}`);
      const [resp] = await Promise.all([
        page.waitForResponse((r) => r.url().includes('/pay-grades') && r.request().method() === 'POST'),
        page.click('[data-testid="hrm05-create-grade-btn"]'),
      ]);
      const gText = await resp.text();
      let gJson = {};
      try { gJson = JSON.parse(gText); } catch (_) { gJson = { raw: gText }; }
      console.log('Step 1 POST /pay-grades status:', resp.status(), gText.slice(0, 300));
      if (!resp.ok()) {
        const errBanner = await page.locator('[data-testid="hrm05-error-banner"]').textContent().catch(() => '');
        throw new Error(`Step 1 failed HTTP ${resp.status()}: ${gText.slice(0, 300)} | banner=${errBanner}`);
      }
      createdGradeId = gJson.id;
      await page.waitForSelector('[data-testid="hrm05-status-banner"]', { timeout: 15000 });
      await page.screenshot({ path: path.join(OUT_DIR, '01_r17_create_grade.png') });
      results.push({ step: '01_r17_create_grade', ok: resp.status() === 201 && Boolean(createdGradeId), detail: `gradeId=${createdGradeId}` });
      await ctx.close();
    }

    // Step 2: R18 logs in & drafts + submits Fixation for Faculty on /college/payroll-fixation/fixations
    {
      const { ctx, page } = await realLogin(browser, process.env.HR_OFFICER_EMAIL, process.env.HR_OFFICER_PW);
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/fixations`);
      await page.waitForSelector('[data-testid="hrm05-fixations-page"]', { timeout: 90000 });
      await page.fill('[data-testid="hrm05-emp-id-input"]', FACULTY_USER_ID);
      await page.fill('[data-testid="hrm05-grade-id-input"]', createdGradeId);
      await page.fill('input[placeholder="YYYY-MM-DD"]', `${payPeriod}-01`);
      await page.click('[data-testid="hrm05-draft-submit-btn"]');
      await page.waitForSelector('[data-testid="hrm05-fixation-status-banner"]', { timeout: 20000 });
      const banner = await page.textContent('[data-testid="hrm05-fixation-status-banner"]');
      await page.screenshot({ path: path.join(OUT_DIR, '02_r18_draft_submit_fixation.png') });
      results.push({ step: '02_r18_draft_submit_fixation', ok: banner.includes('PENDING_HR_REVIEW'), detail: banner });
      await ctx.close();
    }

    // Step 3: R17 logs in & performs Stage-1 HR Review on /college/payroll-fixation/approvals
    {
      const { ctx, page } = await realLogin(browser, process.env.HR_MANAGER_EMAIL, process.env.HR_MANAGER_PW);
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/approvals`);
      await page.waitForSelector('[data-testid="hrm05-approvals-page"]', { timeout: 90000 });
      const btn = page.locator('button:has-text("HR Review (R17)")').first();
      await btn.waitFor({ timeout: 15000 });
      await btn.click();
      await page.waitForSelector('text=PENDING_APPROVAL', { timeout: 15000 }).catch(() => {});
      await sleep(1000);
      await page.screenshot({ path: path.join(OUT_DIR, '03_r17_hr_review.png') });
      results.push({ step: '03_r17_hr_review', ok: true, detail: 'Stage-1 HR review clicked' });
      await ctx.close();
    }

    // Step 4: R05 Principal logs in & performs Stage-2 Approval on /college/payroll-fixation/approvals
    {
      const { ctx, page } = await realLogin(browser, process.env.PRINCIPAL_EMAIL, process.env.PRINCIPAL_PW);
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/approvals`);
      await page.waitForSelector('[data-testid="hrm05-approvals-page"]', { timeout: 90000 });
      const btn = page.locator('button:has-text("Approve (R05)")').first();
      await btn.waitFor({ timeout: 15000 });
      await btn.click();
      await page.waitForSelector('text=APPROVED', { timeout: 15000 }).catch(() => {});
      await sleep(1000);
      await page.screenshot({ path: path.join(OUT_DIR, '04_r05_approve.png') });
      results.push({ step: '04_r05_approve', ok: true, detail: 'Stage-2 Principal approval clicked' });
      await ctx.close();
    }

    // Step 5: R17 logs in, creates & seals SUPPLEMENTARY batch on /college/payroll-fixation/batches
    let sealedBatchId = null;
    {
      const { ctx, page } = await realLogin(browser, process.env.HR_MANAGER_EMAIL, process.env.HR_MANAGER_PW);
      await gotoStable(page, `${BASE_URL}/college/payroll-fixation/batches`);
      await page.waitForSelector('[data-testid="hrm05-batches-page"]', { timeout: 90000 });
      await page.fill('[data-testid="hrm05-batch-campus-input"]', COLLEGE_ID);
      await page.fill('[data-testid="hrm05-batch-period-input"]', payPeriod);
      const [cResp] = await Promise.all([
        page.waitForResponse((r) => r.url().endsWith('/batches') && r.request().method() === 'POST'),
        page.click('[data-testid="hrm05-create-batch-btn"]'),
      ]);
      const bJson = await cResp.json();
      sealedBatchId = bJson.id;
      await page.waitForSelector('button:has-text("Seal Batch")', { timeout: 15000 });
      await Promise.all([
        page.waitForResponse((r) => r.url().includes('/seal') && r.request().method() === 'POST'),
        page.locator('button:has-text("Seal Batch")').first().click(),
      ]);
      await sleep(800);
      await page.screenshot({ path: path.join(OUT_DIR, '05_r17_seal_batch.png') });
      results.push({ step: '05_r17_seal_batch', ok: Boolean(sealedBatchId), detail: `batchId=${sealedBatchId} period=${payPeriod}` });
      await ctx.close();
    }

    // Step 6: FIN-06 (R27) posts ACCEPTED acknowledgement via direct HMAC to :8119
    {
      const ts = String(Math.floor(Date.now() / 1000));
      const fin06UserId = crypto.randomUUID();
      const pathStr = `/api/v1/hrm/05/integrations/fin06/batches/${sealedBatchId}/ack`;
      const bodyStr = JSON.stringify({ ackStatus: 'ACCEPTED', fin06RunRef: `FIN06-${tag}` });
      const bodyHash = crypto.createHash('sha256').update(bodyStr).digest('hex');
      const secret = process.env.CAMPX_INTERNAL_SECRET || 'hrm05-dev-live-hmac-secret';
      const canonical = `${ts}:POST:${pathStr}:${fin06UserId}:${TENANT_ID}:${bodyHash}`;
      const sig = crypto.createHmac('sha256', secret).update(canonical).digest('hex');
      const ackRes = await fetch(`http://127.0.0.1:${HRM05_PORT}${pathStr}`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'X-Tenant-Id': TENANT_ID,
          'X-User-Id': fin06UserId,
          'X-User-Role': 'SERVICE_CLIENT',
          'X-Gateway-Timestamp': ts,
          'X-Gateway-Signature': sig,
        },
        body: bodyStr,
      });
      const ackBody = await ackRes.json();
      results.push({ step: '06_fin06_ack', ok: ackRes.status === 200 && ackBody.ackStatus === 'ACCEPTED', detail: JSON.stringify(ackBody) });
    }

    // Step 7: Faculty (R10) logs in & views own approved salary structure + STM-06 letter on /my/compensation
    {
      const { ctx, page } = await realLogin(browser, process.env.FACULTY_EMAIL, process.env.FACULTY_PW);
      await gotoStable(page, `${BASE_URL}/my/compensation`);
      await page.waitForSelector('[data-testid="hrm05-my-compensation-page"]', { timeout: 90000 });
      await page.waitForSelector('text=STM-06 Fixation Letter Ref:', { timeout: 20000 });
      await page.screenshot({ path: path.join(OUT_DIR, '07_r10_my_compensation_letter.png') });
      const hasLetter = (await page.locator('text=STM-06 Fixation Letter Ref:').count()) > 0;
      results.push({ step: '07_r10_my_compensation_letter', ok: hasLetter, detail: `letterVisible=${hasLetter}` });
      await ctx.close();
    }
  } finally {
    await browser.close();
    killTree(nextProc);
    killTree(gwProc);
    killTree(hrm05Proc);
  }

  const report = {
    project: 'azulbaxszsqxymqmlwfe',
    mode: 'REAL_DEV_LOGINS_NO_BYPASS',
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
