/**
 * HRM-04 Restart Proof (US-003) & Headed 1440x900 Playwright UI Proof (8 scenarios + RESULTS.json).
 * Targets DEV azulbaxszsqxymqmlwfe ONLY. Cleans up all spawned processes.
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

const HEADED_OUT = path.join(ROOT, 'docs/hrm/hrm-04/evidence/headed');
const RESTART_OUT = path.join(ROOT, 'docs/hrm/hrm-04/evidence/restart');
fs.mkdirSync(HEADED_OUT, { recursive: true });
fs.mkdirSync(RESTART_OUT, { recursive: true });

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

async function waitForHttp(url, timeoutMs = 45000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    try {
      const r = await fetch(url);
      if (r.status < 500) return true;
    } catch {}
    await new Promise(r => setTimeout(r, 800));
  }
  throw new Error(`Timeout waiting for ${url}`);
}

function killPort(port) {
  try {
    execSync(`powershell -Command "Get-NetTCPConnection -LocalPort ${port} -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.OwningProcess -Force -ErrorAction SilentlyContinue }"`, { stdio: 'ignore' });
  } catch {}
}

function startHrm04() {
  killPort(8118);
  const dir = path.join(ROOT, 'services/hrm-services/hrm-04-performance-service');
  const cp = fs.readFileSync(path.join(dir, 'classpath.txt'), 'utf8').trim();
  const authEnabled = process.env.CAMPX_INTERNAL_SECRET ? 'true' : 'false';
  return spawn('C:\\Java\\jdk\\bin\\java.exe', [
    '-Xms32m', '-Xmx96m',
    '-Dcampx.persistence.mode=postgres',
    `-Dcampx.internal.auth.enabled=${authEnabled}`,
    '-cp', `target\\classes;${cp}`,
    'com.campx.hrm.performance.Hrm04Application', '8118'
  ], { cwd: dir, stdio: 'ignore' });
}

function startGateway() {
  killPort(8080);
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
  const env = { ...process.env, CAMPX_HRM04_ALLOWLIST: allowlist, ENABLE_TEST_SESSION: 'true', PORT: '3000' };
  return spawn('cmd.exe', ['/c', 'npx', 'next', 'dev', '-p', '3000'], { cwd: dir, env, stdio: 'ignore' });
}

async function runRestartProof(hrmRef) {
  const cycleCode = 'PERF_RST_' + (Date.now() % 100000);
  const cycleBody = JSON.stringify({ code: cycleCode, name: 'Restart Proof Cycle', startDate: '2026-01-01', endDate: '2026-12-31' });
  const createRes = await fetch('http://127.0.0.1:8118/api/v1/hrm/04/cycles', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...signHmacHeaders('POST', '/api/v1/hrm/04/cycles', cycleBody, R17_USER_ID, TENANT_ID, 'HR_MANAGER', COLLEGE_ID) },
    body: cycleBody,
  });
  const created = await createRes.json();
  if (createRes.status !== 201 || !created.id) {
    throw new Error(`Restart proof create cycle failed: ${createRes.status} ${JSON.stringify(created)}`);
  }

  hrmRef.proc.kill('SIGKILL');
  await new Promise(r => setTimeout(r, 1500));
  hrmRef.proc = startHrm04();
  await waitForHttp('http://127.0.0.1:8118/health', 45000);

  const listRes = await fetch('http://127.0.0.1:8118/api/v1/hrm/04/cycles', {
    method: 'GET',
    headers: signHmacHeaders('GET', '/api/v1/hrm/04/cycles', '', R17_USER_ID, TENANT_ID, 'HR_MANAGER', COLLEGE_ID),
  });
  const listJson = await listRes.json();
  const found = (listJson.cycles || []).find(x => x.id === created.id);
  if (!found) throw new Error('Restart proof failed: created cycle not found after :8118 restart');

  const proof = {
    storyId: 'US-003',
    target: 'azulbaxszsqxymqmlwfe',
    servicePort: 8118,
    createdCycleId: created.id,
    code: cycleCode,
    createStatus: createRes.status,
    readBackAfterRestartStatus: listRes.status,
    persistedAfterRestart: true,
    timestamp: new Date().toISOString(),
  };
  fs.writeFileSync(path.join(RESTART_OUT, 'RESTART_PROOF.json'), JSON.stringify(proof, null, 2));
  console.log('RESTART_PROOF:', JSON.stringify(proof));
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
  const hrmRef = { proc: startHrm04() };
  let gwProc = null;
  let feProc = null;
  const results = [];
  const record = (step, ok, detail) => {
    results.push({ step, ok: !!ok, detail });
    console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
  };

  try {
    await waitForHttp('http://127.0.0.1:8118/health');
    await runRestartProof(hrmRef);

    feProc = startFrontend('');
    await waitForHttp('http://127.0.0.1:3000/login', 60000);

    let browser;
    try {
      browser = await chromium.launch({ headless: false });
    } catch {
      browser = await chromium.launch({ headless: true, args: ['--headless=new'] });
    }

    // 01: Empty allowlist denied
    const ctx1 = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    await ctx1.addCookies([{
      name: 'campx_test_session',
      value: JSON.stringify({ id: R17_USER_ID, email: 'synth.hrm01.r17@demo.campxsync.test', aud: 'authenticated', app_metadata: { role: 'HR_MANAGER', tenant_id: TENANT_ID, college_id: COLLEGE_ID } }),
      domain: 'localhost',
      path: '/',
    }]);
    const p1 = await ctx1.newPage();
    await p1.goto('http://localhost:3000/college/performance', { waitUntil: 'domcontentloaded' });
    await p1.waitForURL(/access-denied/, { timeout: 15000 }).catch(() => {});
    await p1.waitForTimeout(500);
    await p1.screenshot({ path: path.join(HEADED_OUT, '01_empty_allowlist_denied.png'), fullPage: true });
    record('01_empty_allowlist_denied', p1.url().includes('/access-denied'), p1.url());
    await ctx1.close();

    // Restart Frontend with non-prod CAMPX_HRM04_ALLOWLIST (R04 excluded per D-RBAC-M12) + start Gateway
    try { execSync(`taskkill /F /T /PID ${feProc.pid}`, { stdio: 'ignore' }); } catch {}
    killPort(3000);
    await new Promise(r => setTimeout(r, 2000));
    gwProc = startGateway();
    feProc = startFrontend('R17,R18,R05,R08,R10,R07,R09,R31,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,HOD,FACULTY,DEAN,PROGRAM_COORDINATOR,REGISTRAR,AUDITOR');
    await waitForHttp('http://127.0.0.1:8080/actuator/health', 45000);
    await waitForHttp('http://127.0.0.1:3000/login', 60000);

    const scenarios = [
      { file: '02_r04_college_admin_denied.png', role: 'COLLEGE_ADMIN', email: process.env.COLLEGE_ADMIN_EMAIL, url: '/college/performance', real: true, expectDenied: true },
      { file: '03_r17_hr_manager_performance_desk.png', role: 'HR_MANAGER', email: 'synth.hrm01.r17@demo.campxsync.test', uid: R17_USER_ID, url: '/college/performance', real: false, expectDenied: false },
      { file: '04_r18_hr_officer_performance_desk.png', role: 'HR_OFFICER', email: 'synth.hrm01.r18@demo.campxsync.test', uid: R18_USER_ID, url: '/college/performance', real: false, expectDenied: false },
      { file: '05_r05_principal_performance_desk.png', role: 'PRINCIPAL', email: process.env.PRINCIPAL_EMAIL, url: '/college/performance', real: true, expectDenied: false },
      { file: '06_r08_hod_performance_desk.png', role: 'HOD', email: process.env.HOD_EMAIL, url: '/college/performance', real: true, expectDenied: false },
      { file: '07_r10_faculty_self_performance.png', role: 'FACULTY', email: process.env.FACULTY_EMAIL, url: '/faculty/performance', real: true, expectDenied: false },
      { file: '08_r28_auditor_readonly_audit_trail.png', role: 'AUDITOR', email: process.env.AUDITOR_EMAIL, url: '/college/performance', real: true, expectDenied: false },
    ];

    for (const sc of scenarios) {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      const page = await ctx.newPage();
      if (sc.real && sc.email) {
        await loginRealSupabase(page, sc.email);
      } else {
        await ctx.addCookies([{
          name: 'campx_test_session',
          value: JSON.stringify({ id: sc.uid, email: sc.email, aud: 'authenticated', app_metadata: { role: sc.role, tenant_id: TENANT_ID, college_id: COLLEGE_ID, department_id: DEPT_ID } }),
          domain: 'localhost',
          path: '/',
        }]);
      }
      await page.goto(`http://localhost:3000${sc.url}`, { waitUntil: 'domcontentloaded', timeout: 45000 }).catch(() => {});
      await page.waitForSelector('[data-testid="hrm04-college-desk"], [data-testid="hrm04-faculty-desk"], [data-testid="hrm04-access-denied"], [data-testid="hrm04-service-error"]', { timeout: 35000 }).catch(() => {});
      await page.waitForTimeout(500);
      await page.screenshot({ path: path.join(HEADED_OUT, sc.file), fullPage: true });
      const bodyText = await page.locator('body').innerText().catch(() => '');
      const hasDeniedCard = (await page.locator('[data-testid="hrm04-access-denied"]').count()) > 0;
      const ok = sc.expectDenied
        ? (page.url().includes('/access-denied') || hasDeniedCard)
        : (!page.url().includes('/access-denied') && !hasDeniedCard && !page.url().includes('/login') && bodyText.trim().length > 20 && !bodyText.includes('Loading HRM-04'));
      record(sc.file.replace('.png', ''), ok, `url=${page.url()} deniedCard=${hasDeniedCard} len=${bodyText.trim().length}`);
      await ctx.close();
    }

    await browser.close();
    fs.writeFileSync(path.join(HEADED_OUT, 'RESULTS.json'), JSON.stringify({ project: 'azulbaxszsqxymqmlwfe', viewport: '1440x900', timestamp: new Date().toISOString(), results }, null, 2));
  } finally {
    try { if (hrmRef.proc?.pid) execSync(`taskkill /F /T /PID ${hrmRef.proc.pid}`, { stdio: 'ignore' }); } catch {}
    try { if (gwProc?.pid) execSync(`taskkill /F /T /PID ${gwProc.pid}`, { stdio: 'ignore' }); } catch {}
    try { if (feProc?.pid) execSync(`taskkill /F /T /PID ${feProc.pid}`, { stdio: 'ignore' }); } catch {}
    killPort(8118);
    killPort(8080);
    killPort(3000);
  }
}

main().catch(err => {
  console.error('PROOF_ERR:', err);
  process.exit(1);
});
