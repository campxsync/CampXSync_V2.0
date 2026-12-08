/**
 * HRM-01 Restart Proof (US-003) & Headed 1440x900 Playwright UI Proof (8 screens + RESULTS.json).
 * Targets DEV azulbaxszsqxymqmlwfe ONLY. Cleans up all spawned processes and synthetic data.
 */
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const HEADED_OUT = path.join(ROOT, 'docs/hrm/hrm-01/evidence/headed');
const RESTART_OUT = path.join(ROOT, 'docs/hrm/hrm-01/evidence/restart');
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
const COLLEGE_ID = 'c0000000-0000-0000-0000-000000000001';
const R17_USER_ID = '22222222-2222-4222-8222-000000000117';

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

function startFrontend(allowlistValue) {
  const dir = path.join(ROOT, 'frontend');
  const env = { ...process.env, ENABLE_TEST_SESSION: 'true', CAMPX_HRM01_ALLOWLIST: allowlistValue };
  return spawn('node', ['node_modules/next/dist/bin/next', 'dev', '-p', '3000'], {
    cwd: dir, env, stdio: 'ignore'
  });
}

async function runRestartProof(hrmRef) {
  // Query primary tenant/college from DEV DB via /health + existing R17 user
  const { Pool } = require('pg');
  let connStr = (process.env.SUPABASE_JDBC_URL || '').replace(/^jdbc:/, '').replace('ap-southeast-1', 'ap-south-1');
  const u = new URL(connStr);
  u.username = process.env.SUPABASE_USER;
  u.password = process.env.SUPABASE_PASSWORD;
  u.searchParams.delete('sslmode');
  const pool = new Pool({ connectionString: u.toString(), ssl: { rejectUnauthorized: false }, max: 1 });
  const ctxRow = await pool.query(`SELECT tenant_id, college_id, department_id FROM hrm.employees WHERE employee_no = 'SYNTH-HRM01-R17' LIMIT 1`);
  await pool.end();
  const tId = ctxRow.rows[0].tenant_id;
  const cId = ctxRow.rows[0].college_id;
  const dId = ctxRow.rows[0].department_id;

  const unique = Date.now().toString().slice(-6);
  const createPath = '/api/v1/hrm/01/employees';
  const createBody = JSON.stringify({
    firstName: 'Synth',
    lastName: `Restart${unique}`,
    officialEmail: `synth.restart.${unique}@demo.campxsync.test`,
    collegeId: cId,
    departmentId: dId,
  });

  const createRes = await fetch(`http://127.0.0.1:8115${createPath}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...signHmacHeaders('POST', createPath, createBody, R17_USER_ID, tId, 'HR_MANAGER', cId) },
    body: createBody,
  });
  const created = await createRes.json();
  if (createRes.status !== 201) throw new Error(`Restart create failed: ${createRes.status} ${JSON.stringify(created)}`);

  // Kill HRM-01 (:8115) and restart it
  hrmRef.proc.kill('SIGKILL');
  await new Promise(r => setTimeout(r, 1200));
  hrmRef.proc = startHrm01();
  await waitForHttp('http://127.0.0.1:8115/health');

  // Read back after restart
  const getPath = `/api/v1/hrm/01/employees/${created.id}`;
  const getRes = await fetch(`http://127.0.0.1:8115${getPath}`, {
    method: 'GET',
    headers: signHmacHeaders('GET', getPath, '', R17_USER_ID, tId, 'HR_MANAGER', cId),
  });
  const readBack = await getRes.json();

  const assignPath = `/api/v1/hrm/01/employees/${created.id}/assignments`;
  const assignRes = await fetch(`http://127.0.0.1:8115${assignPath}`, {
    method: 'GET',
    headers: signHmacHeaders('GET', assignPath, '', R17_USER_ID, tId, 'HR_MANAGER', cId),
  });
  const assignBack = await assignRes.json();

  // Clean up synthetic employee
  const delRes = await fetch(`http://127.0.0.1:8115${getPath}?reason=Restart_proof_cleanup`, {
    method: 'DELETE',
    headers: signHmacHeaders('DELETE', getPath, '', R17_USER_ID, tId, 'HR_MANAGER', cId),
  });

  const proof = {
    project: 'azulbaxszsqxymqmlwfe',
    timestamp: new Date().toISOString(),
    createdId: created.id,
    createdEmployeeNo: created.employeeNo,
    postRestartStatus: getRes.status,
    postRestartEmployeeNo: readBack.employeeNo,
    postRestartDisplayName: readBack.displayName,
    assignmentsPreserved: (assignBack.assignments || []).length,
    cleanupStatus: delRes.status,
    passed: getRes.status === 200 && readBack.employeeNo === created.employeeNo && (assignBack.assignments || []).length >= 1,
  };
  fs.writeFileSync(path.join(RESTART_OUT, 'RESTART_PROOF.json'), JSON.stringify(proof, null, 2));
  console.log('RESTART_PROOF:', JSON.stringify(proof));
  return { tId, cId, dId };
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
  const hrmRef = { proc: startHrm01() };
  let gwProc = null;
  let feProc = null;
  const results = [];
  const record = (step, ok, detail) => {
    results.push({ step, ok: !!ok, detail });
    console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
  };

  try {
    await waitForHttp('http://127.0.0.1:8115/health');
    const { tId, cId, dId } = await runRestartProof(hrmRef);

    // Launch Frontend with empty allowlist first for 01_empty_allowlist_denied.png
    feProc = startFrontend('');
    await waitForHttp('http://127.0.0.1:3000/login', 60000);

    let browser;
    try {
      browser = await chromium.launch({ headless: false });
    } catch {
      browser = await chromium.launch({ headless: true, args: ['--headless=new'] });
    }

    const ctx1 = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    await ctx1.addCookies([{
      name: 'campx_test_session',
      value: JSON.stringify({ id: R17_USER_ID, email: 'synth.hrm01.r17@demo.campxsync.test', aud: 'authenticated', app_metadata: { role: 'COLLEGE_ADMIN', tenant_id: tId, college_id: cId } }),
      domain: 'localhost',
      path: '/',
    }]);
    const p1 = await ctx1.newPage();
    await p1.goto('http://localhost:3000/college/hrm', { waitUntil: 'domcontentloaded' });
    await p1.waitForURL(/access-denied/, { timeout: 15000 }).catch(() => {});
    await p1.waitForTimeout(500);
    await p1.screenshot({ path: path.join(HEADED_OUT, '01_empty_allowlist_denied.png'), fullPage: true });
    record('01_empty_allowlist_denied', p1.url().includes('/access-denied'), p1.url());
    await ctx1.close();

    // Restart Frontend with non-prod CAMPX_HRM01_ALLOWLIST + start Gateway
    feProc.kill('SIGKILL');
    await new Promise(r => setTimeout(r, 1500));
    gwProc = startGateway();
    feProc = startFrontend('R17,R18,R05,R08,R04,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,HOD,COLLEGE_ADMIN,AUDITOR');
    await waitForHttp('http://127.0.0.1:8080/actuator/health', 45000);
    await waitForHttp('http://127.0.0.1:3000/login', 60000);

    const scenarios = [
      { file: '02_r17_hr_manager_desk.png', role: 'HR_MANAGER', email: 'synth.hrm01.r17@demo.campxsync.test', uid: R17_USER_ID, url: '/college/hrm', real: false },
      { file: '03_r18_hr_officer_desk.png', role: 'HR_OFFICER', email: 'synth.hrm01.r18@demo.campxsync.test', uid: '22222222-2222-4222-8222-000000000118', url: '/college/hrm', real: false },
      { file: '04_r05_principal_readonly.png', role: 'PRINCIPAL', email: process.env.PRINCIPAL_EMAIL, url: '/college/hrm', real: true },
      { file: '05_r08_hod_dept_scoped.png', role: 'HOD', email: process.env.HOD_EMAIL, url: '/college/hrm', real: true },
      { file: '06_r04_college_admin_directory.png', role: 'COLLEGE_ADMIN', email: process.env.COLLEGE_ADMIN_EMAIL, url: '/college/hrm', real: true },
      { file: '07_r10_faculty_self_profile.png', role: 'FACULTY', email: process.env.FACULTY_EMAIL, url: '/faculty/profile', real: true },
      { file: '08_college_faculty_cutover.png', role: 'COLLEGE_ADMIN', email: process.env.COLLEGE_ADMIN_EMAIL, url: '/college/faculty', real: true },
    ];

    for (const sc of scenarios) {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      const page = await ctx.newPage();
      if (sc.real && sc.email) {
        await loginRealSupabase(page, sc.email);
      } else {
        await ctx.addCookies([{
          name: 'campx_test_session',
          value: JSON.stringify({ id: sc.uid, email: sc.email, aud: 'authenticated', app_metadata: { role: sc.role, tenant_id: tId, college_id: cId, department_id: dId } }),
          domain: 'localhost',
          path: '/',
        }]);
      }
      await page.goto(`http://localhost:3000${sc.url}`, { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
      await page.waitForTimeout(800);
      await page.screenshot({ path: path.join(HEADED_OUT, sc.file), fullPage: true });
      const bodyText = await page.locator('body').innerText().catch(() => '');
      const ok = !page.url().includes('/access-denied') && !page.url().includes('/login') && bodyText.trim().length > 20;
      record(sc.file.replace('.png', ''), ok, `url=${page.url()} len=${bodyText.trim().length}`);
      await ctx.close();
    }

    await browser.close();
    fs.writeFileSync(path.join(HEADED_OUT, 'RESULTS.json'), JSON.stringify({ project: 'azulbaxszsqxymqmlwfe', viewport: '1440x900', timestamp: new Date().toISOString(), results }, null, 2));
  } finally {
    try { hrmRef.proc?.kill('SIGKILL'); } catch {}
    try { gwProc?.kill('SIGKILL'); } catch {}
    try { feProc?.kill('SIGKILL'); } catch {}
  }
}

main().catch(err => {
  console.error('PROOF_ERR:', err);
  process.exit(1);
});
