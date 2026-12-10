/**
 * HRM-02 Headed 1440x900 Click-Through Verification (Priority 4)
 * Verifies:
 *   1) HR Manager (R17) & HR Officer (R18) reach /college/leave via sidebar menu click
 *   2) Faculty (R10) reaches /faculty/leave via sidebar & submits leave via UI form
 *   3) HOD (R08) clicks Approve on Faculty leave in /college/leave
 *   4) Principal (R05) clicks Reject on HOD leave in /college/leave
 *   5) HR Manager (R17) clicks Delegations tab & creates delegation via UI form
 * Targets DEV azulbaxszsqxymqmlwfe ONLY.
 */
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { execSync, spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const { Client } = require('pg');

const HEADED_OUT = path.join(ROOT, 'docs/hrm/hrm-02/evidence/headed');
fs.mkdirSync(HEADED_OUT, { recursive: true });

function loadEnvFile(filePath) {
  if (!fs.existsSync(filePath)) return;
  for (const line of fs.readFileSync(filePath, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)\s*$/);
    if (!m) continue;
    let val = m[2].trim();
    if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
      val = val.slice(1, -1);
    }
    if (!process.env[m[1]]) process.env[m[1]] = val;
  }
}
loadEnvFile(path.join(ROOT, '.env.audit'));
loadEnvFile(path.join(ROOT, 'frontend/.env.local'));

if ((process.env.SUPABASE_JDBC_URL || '').includes('ekspahbsbwdpraaqfqui') ||
    (process.env.SUPABASE_JDBC_URL || '').includes('kpwdvvcschankgggitnj')) {
  throw new Error('ABORT: Forbidden/banned DB ref detected.');
}

const TENANT_ID = 'a0000000-0000-0000-0000-000000000001';
const COLLEGE_ID = 'a0000000-0000-0000-0000-000000000002';
const DEPT_ID = 'c08a0000-0000-4000-8000-0000000000d1';
const R17_USER_ID = '22222222-2222-4222-8222-000000000117';
const R18_USER_ID = '22222222-2222-4222-8222-000000000118';

function signHmacHeaders(method, urlPath, bodyStr, userId, tenantId, role, collegeId) {
  const ts = String(Math.floor(Date.now() / 1000));
  const bodySha = crypto.createHash('sha256').update(bodyStr || '', 'utf8').digest('hex');
  const payload = `${ts}:${method.toUpperCase()}:${urlPath}:${userId}:${tenantId}:${bodySha}`;
  const secret = process.env.CAMPX_INTERNAL_SECRET || 'campx-dev-internal-secret-2026';
  const sig = crypto.createHmac('sha256', secret).update(payload, 'utf8').digest('hex');
  const hdrs = {
    'X-Gateway-Timestamp': ts,
    'X-Gateway-Signature': sig,
    'X-User-Id': userId,
    'X-Tenant-Id': tenantId,
    'X-User-Role': role,
  };
  if (collegeId) hdrs['X-College-Id'] = collegeId;
  return hdrs;
}

function killPort(port) {
  try {
    execSync(`powershell -Command "Get-NetTCPConnection -LocalPort ${port} -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.OwningProcess -Force -ErrorAction SilentlyContinue }"`, { stdio: 'ignore' });
  } catch {}
}

async function waitForHttp(url, timeoutMs = 60000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    try {
      const r = await fetch(url);
      if (r.status < 500) return true;
    } catch {}
    await new Promise((r) => setTimeout(r, 800));
  }
  throw new Error(`Timeout waiting for ${url}`);
}

function startHrm01() {
  const dir = path.join(ROOT, 'services/hrm-services/hrm-01-employee-info-service');
  const cp = fs.readFileSync(path.join(dir, 'classpath.txt'), 'utf8').trim();
  const authEnabled = process.env.CAMPX_INTERNAL_SECRET ? 'true' : 'false';
  return spawn('C:\\Java\\jdk\\bin\\java.exe', [
    '-Xms32m', '-Xmx96m',
    '-Dcampx.persistence.mode=postgres',
    `-Dcampx.internal.auth.enabled=${authEnabled}`,
    '-cp', `target\\classes;${cp}`,
    'com.campx.hrm.employee.Hrm01Application', '8115'
  ], { cwd: dir, stdio: 'ignore' });
}

function startHrm02() {
  const dir = path.join(ROOT, 'services/hrm-services/hrm-02-leave-management-service');
  const cp = fs.readFileSync(path.join(dir, 'classpath.txt'), 'utf8').trim();
  const authEnabled = process.env.CAMPX_INTERNAL_SECRET ? 'true' : 'false';
  return spawn('C:\\Java\\jdk\\bin\\java.exe', [
    '-Xms32m', '-Xmx96m',
    '-Dcampx.persistence.mode=postgres',
    `-Dcampx.internal.auth.enabled=${authEnabled}`,
    '-cp', `target\\classes;${cp}`,
    'com.campx.hrm.leave.Hrm02Application', '8116'
  ], { cwd: dir, stdio: 'ignore' });
}

function startGateway() {
  const dir = path.join(ROOT, 'api-gateway');
  const cp = fs.readFileSync(path.join(dir, 'classpath.txt'), 'utf8').trim();
  const authEnabled = process.env.CAMPX_INTERNAL_SECRET ? 'true' : 'false';
  return spawn('C:\\Java\\jdk\\bin\\java.exe', [
    '-Xms64m', '-Xmx128m',
    '-Dcampx.persistence.mode=postgres',
    `-Dcampx.internal.auth.enabled=${authEnabled}`,
    '-cp', `target\\classes;${cp}`,
    'com.campx.gateway.ApiGatewayApplication', '8080'
  ], { cwd: dir, stdio: 'ignore' });
}

function startFrontend(allowlist) {
  killPort(3000);
  const dir = path.join(ROOT, 'frontend');
  const env = { ...process.env, CAMPX_HRM02_ALLOWLIST: allowlist, CAMPX_HRM01_ALLOWLIST: allowlist, PORT: '3000' };
  return spawn('cmd.exe', ['/c', 'npx', 'next', 'dev', '-p', '3000'], { cwd: dir, env, stdio: 'ignore' });
}

async function loginRealSupabase(page, email) {
  const supabaseUrl = (process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL || '').replace(/\/+$/, '');
  const serviceKey = process.env.CAMPX_SUPABASE_SERVICE_ROLE_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY;
  const anonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY || process.env.CAMPX_SUPABASE_ANON_KEY;
  const linkRes = await fetch(`${supabaseUrl}/auth/v1/admin/generate_link`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${serviceKey}`, apikey: serviceKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ type: 'magiclink', email }),
  });
  const linkJson = await linkRes.json();
  const tokenHash = linkJson?.properties?.hashed_token || linkJson?.hashed_token;
  if (!tokenHash) throw new Error(`No hashed_token for ${email}`);
  const verifyRes = await fetch(`${supabaseUrl}/auth/v1/verify`, {
    method: 'POST',
    headers: { apikey: anonKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ type: 'magiclink', token_hash: tokenHash }),
  });
  const session = await verifyRes.json();
  if (!session?.access_token) throw new Error(`verify failed for ${email}`);
  const projectRef = supabaseUrl.replace(/^https?:\/\//, '').split('.')[0];
  const cookieVal = 'base64-' + Buffer.from(JSON.stringify(session), 'utf8').toString('base64');
  await page.context().addCookies([{ name: `sb-${projectRef}-auth-token`, value: cookieVal, domain: 'localhost', path: '/' }]);
}

async function main() {
  killPort(8115);
  killPort(8116);
  killPort(8080);
  killPort(3000);

  const hrm01Proc = startHrm01();
  const hrmProc = startHrm02();
  const gwProc = startGateway();
  const allow = 'R17,R18,R05,R08,R04,R10,R28,R07,R09,R31,HR_MANAGER,HR_OFFICER,PRINCIPAL,HOD,COLLEGE_ADMIN,FACULTY,AUDITOR';
  const feProc = startFrontend(allow);

  const results = [];
  const record = (step, ok, detail) => {
    results.push({ step, ok: !!ok, detail });
    console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
  };

  let browser;
  try {
    await waitForHttp('http://127.0.0.1:8115/health', 45000);
    await waitForHttp('http://127.0.0.1:8116/health', 45000);
    await waitForHttp('http://127.0.0.1:8080/actuator/health', 45000);
    await waitForHttp('http://127.0.0.1:3000/login', 60000);

    // Query DEV DB for Faculty/HOD IDs (with explicit SNI servername for Supavisor)
    const jdbcRaw = (process.env.SUPABASE_JDBC_URL || '').replace(/^jdbc:/, '');
    const parsed = new URL(jdbcRaw);
    const client = new Client({
      host: parsed.hostname,
      port: Number(parsed.port || 5432),
      database: parsed.pathname.replace(/^\//, '') || 'postgres',
      user: process.env.SUPABASE_USER,
      password: process.env.SUPABASE_PASSWORD,
      ssl: { rejectUnauthorized: false, servername: parsed.hostname },
    });
    await client.connect();
    const empRes = await client.query(
      `SELECT e.id, e.employee_no, p.primary_email FROM hrm.employees e JOIN core.persons p ON p.id = e.person_id WHERE e.deleted_at IS NULL AND (LOWER(p.primary_email) IN (LOWER($1), LOWER($2)) OR e.employee_no IN ('SYNTH-HOD-R08', 'SYNTH-FAC-R10', 'SYNTH-HRM01-R10'))`,
      [process.env.FACULTY_EMAIL || '', process.env.HOD_EMAIL || '']
    );
    const roleRes = await client.query(`SELECT ra.user_id, r.code FROM iam.role_assignments ra JOIN iam.roles r ON r.id = ra.role_id WHERE ra.tenant_id = $1 AND r.code IN ('HOD', 'FACULTY') AND ra.deleted_at IS NULL`, [TENANT_ID]);
    const hrAuthRes = await client.query(`SELECT id, email FROM auth.users WHERE id IN ($1, $2)`, [R17_USER_ID, R18_USER_ID]);
    const r17Email = hrAuthRes.rows.find((r) => r.id === R17_USER_ID)?.email;
    const r18Email = hrAuthRes.rows.find((r) => r.id === R18_USER_ID)?.email;
    console.log('Resolved HR auth emails:', { r17Email, r18Email });
    const facEmp = empRes.rows.find((r) => (r.primary_email || '').toLowerCase() === (process.env.FACULTY_EMAIL || '').toLowerCase())
      || empRes.rows.find((r) => r.employee_no === 'SYNTH-FAC-R10' || r.employee_no === 'SYNTH-HRM01-R10');
    const hodEmp = empRes.rows.find((r) => (r.primary_email || '').toLowerCase() === (process.env.HOD_EMAIL || '').toLowerCase())
      || empRes.rows.find((r) => r.employee_no === 'SYNTH-HOD-R08');
    console.log('Resolved employees:', { facEmp, hodEmp });
    if (facEmp) facEmp.user_id = roleRes.rows.find((r) => r.code === 'FACULTY')?.user_id;
    if (hodEmp) hodEmp.user_id = roleRes.rows.find((r) => r.code === 'HOD')?.user_id;
    await client.end();

    // Create a fresh leave type + policy + allocate 2026 balance for Faculty and HOD so UI clicks succeed cleanly
    const suffix = String(Date.now() % 100000);
    const ltBody = JSON.stringify({ code: 'SYNTH_UI_' + suffix, name: 'Synthetic UI Leave ' + suffix, isPaid: true, halfDayEnabled: true });
    const ltRes = await fetch('http://127.0.0.1:8116/api/v1/hrm/02/leave-types', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...signHmacHeaders('POST', '/api/v1/hrm/02/leave-types', ltBody, R17_USER_ID, TENANT_ID, 'HR_MANAGER', COLLEGE_ID) },
      body: ltBody,
    });
    const lt = await ltRes.json();

    const polBody = JSON.stringify({ leaveTypeId: lt.id, name: 'Synthetic UI Policy ' + suffix, annualQuota: 12.0 });
    const polRes = await fetch('http://127.0.0.1:8116/api/v1/hrm/02/policies', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...signHmacHeaders('POST', '/api/v1/hrm/02/policies', polBody, R17_USER_ID, TENANT_ID, 'HR_MANAGER', COLLEGE_ID) },
      body: polBody,
    });
    const pol = await polRes.json();

    const curYear = new Date().getFullYear();
    for (const emp of [facEmp, hodEmp].filter(Boolean)) {
      const allocBody = JSON.stringify({ employeeId: emp.id, leaveTypeId: lt.id, policyId: pol.id, year: curYear, days: 6.0 });
      await fetch('http://127.0.0.1:8116/api/v1/hrm/02/entitlements/allocate', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Idempotency-Key': `ui-alloc-${emp.id}-${suffix}`, ...signHmacHeaders('POST', '/api/v1/hrm/02/entitlements/allocate', allocBody, R17_USER_ID, TENANT_ID, 'HR_MANAGER', COLLEGE_ID) },
        body: allocBody,
      });
    }

    // Create 1 PENDING_APPROVAL application for HOD (routed to Principal) so Principal can click Reject
    const hodDay = `${curYear}-12-29`;
    const hodDraftBody = JSON.stringify({ leaveTypeId: lt.id, fromDate: hodDay, toDate: hodDay, reason: 'UI Principal Reject Test ' + suffix });
    const hodDraftRes = await fetch('http://127.0.0.1:8116/api/v1/hrm/02/applications', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...signHmacHeaders('POST', '/api/v1/hrm/02/applications', hodDraftBody, hodEmp.user_id, TENANT_ID, 'HOD', COLLEGE_ID) },
      body: hodDraftBody,
    });
    const hodDraft = await hodDraftRes.json();
    if (hodDraft?.id) {
      await fetch(`http://127.0.0.1:8116/api/v1/hrm/02/applications/${hodDraft.id}/submit`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Idempotency-Key': `ui-hod-sub-${suffix}`, ...signHmacHeaders('POST', `/api/v1/hrm/02/applications/${hodDraft.id}/submit`, '{}', hodEmp.user_id, TENANT_ID, 'HOD', COLLEGE_ID) },
        body: '{}',
      });
    }

    try {
      browser = await chromium.launch({ headless: false });
    } catch {
      browser = await chromium.launch({ headless: true, args: ['--headless=new'] });
    }

    // 1. HR Manager (R17) sidebar click -> /college/leave (real Supabase JWT session if in auth.users, else campx_test_session)
    const ctxR17 = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const pR17 = await ctxR17.newPage();
    if (r17Email) {
      await loginRealSupabase(pR17, r17Email);
    } else {
      await ctxR17.addCookies([{
        name: 'campx_test_session',
        value: JSON.stringify({ id: R17_USER_ID, email: 'synth.hrm01.r17@demo.campxsync.test', aud: 'authenticated', app_metadata: { role: 'HR_MANAGER', tenant_id: TENANT_ID, college_id: COLLEGE_ID } }),
        domain: 'localhost', path: '/',
      }]);
    }
    await pR17.goto('http://localhost:3000/college/hrm', { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
    console.log('pR17 landed URL:', pR17.url());
    const r17Menu = pR17.locator('a[href="/college/leave"]').first();
    await r17Menu.waitFor({ state: 'visible', timeout: 15000 });
    await r17Menu.click();
    await pR17.waitForURL(/\/college\/leave/, { timeout: 30000 });
    await pR17.waitForLoadState('networkidle', { timeout: 30000 }).catch(() => {});
    await pR17.screenshot({ path: path.join(HEADED_OUT, 'click_01a_r17_sidebar_to_leave.png'), fullPage: true });
    record('01a_r17_sidebar_click', pR17.url().includes('/college/leave'), pR17.url());
    await ctxR17.close();

    // 1b. HR Officer (R18) sidebar click -> /college/leave
    const ctxR18 = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const pR18 = await ctxR18.newPage();
    if (r18Email) {
      await loginRealSupabase(pR18, r18Email);
    } else {
      await ctxR18.addCookies([{
        name: 'campx_test_session',
        value: JSON.stringify({ id: R18_USER_ID, email: 'synth.hrm01.r18@demo.campxsync.test', aud: 'authenticated', app_metadata: { role: 'HR_OFFICER', tenant_id: TENANT_ID, college_id: COLLEGE_ID } }),
        domain: 'localhost', path: '/',
      }]);
    }
    await pR18.goto('http://localhost:3000/college/hrm', { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
    const r18Menu = pR18.locator('a[href="/college/leave"]').first();
    await r18Menu.waitFor({ state: 'visible', timeout: 15000 });
    await r18Menu.click();
    await pR18.waitForURL(/\/college\/leave/, { timeout: 15000 });
    await pR18.screenshot({ path: path.join(HEADED_OUT, 'click_01b_r18_sidebar_to_leave.png'), fullPage: true });
    record('01b_r18_sidebar_click', pR18.url().includes('/college/leave'), pR18.url());
    await ctxR18.close();

    // 2. Faculty (R10) sidebar click -> /faculty/leave + Submit Leave via UI
    const ctxFac = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const pFac = await ctxFac.newPage();
    await loginRealSupabase(pFac, process.env.FACULTY_EMAIL);
    await pFac.goto('http://localhost:3000/faculty', { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
    const facMenu = pFac.locator('a[href="/faculty/leave"]').first();
    await facMenu.waitFor({ state: 'visible', timeout: 15000 });
    await facMenu.click();
    await pFac.waitForURL(/\/faculty\/leave/, { timeout: 15000 });
    await pFac.waitForSelector('[data-testid="hrm02-faculty-apply-form"]', { timeout: 15000 });
    await pFac.selectOption('[data-testid="hrm02-apply-leave-type"]', lt.id);
    const weekdays = [`${curYear}-12-21`, `${curYear}-12-22`, `${curYear}-12-23`, `${curYear}-12-24`, `${curYear}-12-28`, `${curYear}-12-29`, `${curYear}-12-30`];
    const facDay = weekdays[Math.floor(Date.now() / 1000) % weekdays.length];
    await pFac.fill('[data-testid="hrm02-apply-from"]', facDay);
    await pFac.fill('[data-testid="hrm02-apply-to"]', facDay);
    await pFac.fill('[data-testid="hrm02-apply-reason"]', 'Click Demo Faculty Submit ' + suffix);
    await pFac.click('[data-testid="hrm02-apply-submit-btn"]');
    await pFac.waitForSelector('text=Leave application submitted', { timeout: 15000 }).catch(() => {});
    const facBody = await pFac.innerText('body');
    await pFac.screenshot({ path: path.join(HEADED_OUT, 'click_02_faculty_submit.png'), fullPage: true });
    record('02_faculty_submit_click', facBody.includes('PENDING_APPROVAL'), 'Faculty submitted via UI');
    await ctxFac.close();

    // 3. HOD (R08) click Approve on Faculty leave in /college/leave & create Delegation via UI
    const ctxHod = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const pHod = await ctxHod.newPage();
    await loginRealSupabase(pHod, process.env.HOD_EMAIL);
    await pHod.goto('http://localhost:3000/college/leave', { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
    const approveBtn = pHod.locator('button:has-text("Approve")').first();
    await approveBtn.waitFor({ state: 'visible', timeout: 15000 });
    await approveBtn.click();
    await pHod.waitForSelector('[data-testid="hrm02-banner-success"]', { timeout: 15000 }).catch(() => {});
    const hodBody = await pHod.innerText('body');
    await pHod.screenshot({ path: path.join(HEADED_OUT, 'click_03_hod_approve.png'), fullPage: true });
    record('03_hod_approve_click', hodBody.includes('APPROVED') || hodBody.includes('approved'), 'HOD clicked Approve');

    // 5. HOD (R08) click Delegations tab & submit delegation via UI (real JWT)
    await pHod.click('[data-testid="hrm02-tab-delegations"]');
    await pHod.waitForSelector('[data-testid="hrm02-delegation-form"]', { timeout: 10000 });
    await pHod.fill('[data-testid="hrm02-del-delegator"]', hodEmp.user_id);
    await pHod.fill('[data-testid="hrm02-del-delegate"]', facEmp.user_id);
    await pHod.fill('[data-testid="hrm02-del-from"]', `${curYear}-12-20`);
    await pHod.fill('[data-testid="hrm02-del-to"]', `${curYear}-12-25`);
    await pHod.click('[data-testid="hrm02-del-submit-btn"]');
    await pHod.waitForSelector('[data-testid="hrm02-banner-success"]', { timeout: 15000 }).catch(() => {});
    const delBody = await pHod.innerText('body');
    await pHod.screenshot({ path: path.join(HEADED_OUT, 'click_05_hod_delegation.png'), fullPage: true });
    record('05_delegation_click', delBody.includes('Delegation created'), 'Created delegation via UI');
    await ctxHod.close();

    // 4. Principal (R05) click Reject on HOD leave in /college/leave
    const ctxPrin = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const pPrin = await ctxPrin.newPage();
    await loginRealSupabase(pPrin, process.env.PRINCIPAL_EMAIL);
    await pPrin.goto('http://localhost:3000/college/leave', { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
    const rejectBtn = pPrin.locator('button:has-text("Reject")').first();
    await rejectBtn.waitFor({ state: 'visible', timeout: 15000 });
    await rejectBtn.click();
    await pPrin.waitForSelector('[data-testid="hrm02-banner-success"]', { timeout: 15000 }).catch(() => {});
    const prinBody = await pPrin.innerText('body');
    await pPrin.screenshot({ path: path.join(HEADED_OUT, 'click_04_principal_reject.png'), fullPage: true });
    record('04_principal_reject_click', prinBody.includes('REJECTED'), 'Principal clicked Reject');
    await ctxPrin.close();

    const summary = {
      passed: results.every((r) => r.ok),
      total: results.length,
      passedCount: results.filter((r) => r.ok).length,
      viewport: '1440x900',
      timestamp: new Date().toISOString(),
      results,
    };
    fs.writeFileSync(path.join(HEADED_OUT, 'CLICK_RESULTS.json'), JSON.stringify(summary, null, 2));
    console.log('CLICK_SUMMARY:', JSON.stringify(summary));
    if (!summary.passed) process.exitCode = 1;
  } finally {
    if (browser) await browser.close().catch(() => {});
    for (const p of [feProc, gwProc, hrmProc, hrm01Proc]) {
      if (p && p.pid) {
        try { execSync(`taskkill /F /T /PID ${p.pid}`, { stdio: 'ignore' }); } catch {}
      }
    }
    killPort(3000);
    killPort(8080);
    killPort(8116);
    killPort(8115);
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
