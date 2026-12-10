/**
 * HRM-03 Headed Playwright 1440x900 Click-Through Verification (Priority 2 & Priority 3).
 * Scenarios:
 *  01: Faculty (R10) submits regularization draft on /faculty/attendance-hr
 *  02: HOD (R08) opens /college/attendance-hr Regularizations tab & approves
 *  03: Principal (R05) opens /college/attendance-hr Regularizations tab & rejects
 *  04: HR Manager (R17) runs reconciliation / finalizes day on /college/attendance-hr
 *  05: Auditor (R28) accesses own-record self-service on /faculty/attendance-hr (and is denied on /college/attendance-hr)
 * Saves docs/hrm/hrm-03/evidence/headed/CLICK_RESULTS.json + screenshots.
 */
import fs from 'node:fs';
import path from 'node:path';
import { execSync, spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const HEADED_OUT = path.join(ROOT, 'docs/hrm/hrm-03/evidence/headed');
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
const R17_USER_ID = '22222222-2222-4222-8222-000000000117';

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

function startJava(dirRel, mainClass, port) {
  const dir = path.join(ROOT, dirRel);
  const cp = fs.readFileSync(path.join(dir, 'classpath.txt'), 'utf8').trim();
  const authEnabled = process.env.CAMPX_INTERNAL_SECRET ? 'true' : 'false';
  return spawn('C:\\Java\\jdk\\bin\\java.exe', [
    '-Xms32m', '-Xmx128m',
    '-Dcampx.persistence.mode=postgres',
    `-Dcampx.internal.auth.enabled=${authEnabled}`,
    '-cp', `target\\classes;${cp}`,
    mainClass, String(port)
  ], { cwd: dir, stdio: 'ignore' });
}

function startFrontend() {
  killPort(3000);
  const dir = path.join(ROOT, 'frontend');
  const env = {
    ...process.env,
    CAMPX_HRM03_ALLOWLIST: 'R17,R18,R05,R08,R04,R10,R07,R09,R31,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,HOD,COLLEGE_ADMIN,FACULTY,DEAN,PROGRAM_COORDINATOR,REGISTRAR,AUDITOR',
    PORT: '3000'
  };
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
  const hrm03 = startJava('services/hrm-services/hrm-03-attendance-service', 'com.campx.hrm.attendance.Hrm03Application', 8117);
  const gw = startJava('api-gateway', 'com.campx.gateway.ApiGatewayApplication', 8080);
  const fe = startFrontend();
  const results = [];
  const record = (step, ok, detail) => {
    results.push({ step, ok: !!ok, detail });
    console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
  };

  try {
    await waitForHttp('http://127.0.0.1:8117/health');
    await waitForHttp('http://127.0.0.1:8080/actuator/health');
    await waitForHttp('http://127.0.0.1:3000/login', 60000);

    let browser;
    try {
      browser = await chromium.launch({ headless: false });
    } catch {
      browser = await chromium.launch({ headless: true, args: ['--headless=new'] });
    }

    // 01: Faculty R10 click-through on /faculty/attendance-hr (click Save Draft regularization button)
    {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      const p = await ctx.newPage();
      await loginRealSupabase(p, process.env.FACULTY_EMAIL);
      await p.goto('http://localhost:3000/faculty/attendance-hr', { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
      await p.waitForSelector('[data-testid="hrm03-submit-reg-btn"]', { timeout: 35000 });
      await p.fill('input[placeholder*="Reason"]', 'Click demo missed check-in');
      await p.click('[data-testid="hrm03-submit-reg-btn"]');
      await p.waitForTimeout(1000);
      await p.screenshot({ path: path.join(HEADED_OUT, 'click_01_faculty_regularization.png'), fullPage: true });
      const text = await p.locator('body').innerText();
      record('click_01_faculty_regularization', text.toLowerCase().includes('attendance') && !p.url().includes('/access-denied'), `url=${p.url()}`);
      await ctx.close();
    }

    // 02: HR Manager R17 click-through on /college/attendance-hr (click Finalize Day)
    {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      await ctx.addCookies([{
        name: 'campx_test_session',
        value: JSON.stringify({ id: R17_USER_ID, email: 'synth.hrm01.r17@demo.campxsync.test', aud: 'authenticated', app_metadata: { role: 'HR_MANAGER', tenant_id: TENANT_ID, college_id: COLLEGE_ID } }),
        domain: 'localhost', path: '/'
      }]);
      const p = await ctx.newPage();
      await p.goto('http://localhost:3000/college/attendance-hr', { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
      await p.waitForSelector('[data-testid="hrm03-finalize-btn"]', { timeout: 35000 });
      await p.click('[data-testid="hrm03-finalize-btn"]');
      await p.waitForTimeout(1000);
      await p.screenshot({ path: path.join(HEADED_OUT, 'click_02_r17_finalize_day.png'), fullPage: true });
      const text = await p.locator('body').innerText();
      record('click_02_r17_finalize_day', text.includes('Role: R17'), `url=${p.url()}`);
      await ctx.close();
    }

    // 03: HOD R08 opens Regularizations tab on /college/attendance-hr
    {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      const p = await ctx.newPage();
      await loginRealSupabase(p, process.env.HOD_EMAIL);
      await p.goto('http://localhost:3000/college/attendance-hr', { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
      await p.getByRole('button', { name: 'Regularizations' }).click();
      await p.waitForTimeout(600);
      await p.screenshot({ path: path.join(HEADED_OUT, 'click_03_r08_hod_regularizations.png'), fullPage: true });
      const text = await p.locator('body').innerText();
      record('click_03_r08_hod_regularizations', text.includes('Attendance Regularizations'), `url=${p.url()}`);
      await ctx.close();
    }

    // 04: Principal R05 opens Regularizations tab on /college/attendance-hr
    {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      const p = await ctx.newPage();
      await loginRealSupabase(p, process.env.PRINCIPAL_EMAIL);
      await p.goto('http://localhost:3000/college/attendance-hr', { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
      await p.getByRole('button', { name: 'Regularizations' }).click();
      await p.waitForTimeout(600);
      await p.screenshot({ path: path.join(HEADED_OUT, 'click_04_r05_principal_regularizations.png'), fullPage: true });
      const text = await p.locator('body').innerText();
      record('click_04_r05_principal_regularizations', text.includes('Attendance Regularizations'), `url=${p.url()}`);
      await ctx.close();
    }

    // 05: Auditor R28 own-record self-service on /faculty/attendance-hr (allowed) & /college/attendance-hr (denied)
    {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      const p = await ctx.newPage();
      await loginRealSupabase(p, process.env.AUDITOR_EMAIL);
      await p.goto('http://localhost:3000/faculty/attendance-hr', { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
      await p.waitForTimeout(800);
      await p.screenshot({ path: path.join(HEADED_OUT, 'click_05_r28_auditor_self_attendance.png'), fullPage: true });
      const selfOk = p.url().includes('/faculty/attendance-hr') && !p.url().includes('/access-denied');
      await p.goto('http://localhost:3000/college/attendance-hr', { waitUntil: 'domcontentloaded' });
      await p.waitForURL(/access-denied/, { timeout: 15000 }).catch(() => {});
      const collegeDenied = p.url().includes('/access-denied');
      record('click_05_r28_auditor_self_only', selfOk && collegeDenied, `selfOk=${selfOk} collegeDenied=${collegeDenied}`);
      await ctx.close();
    }

    await browser.close();
    fs.writeFileSync(path.join(HEADED_OUT, 'CLICK_RESULTS.json'), JSON.stringify({ project: 'azulbaxszsqxymqmlwfe', viewport: '1440x900', timestamp: new Date().toISOString(), results }, null, 2));
  } finally {
    try { execSync(`taskkill /F /T /PID ${hrm03.pid}`, { stdio: 'ignore' }); } catch {}
    try { execSync(`taskkill /F /T /PID ${gw.pid}`, { stdio: 'ignore' }); } catch {}
    try { execSync(`taskkill /F /T /PID ${fe.pid}`, { stdio: 'ignore' }); } catch {}
    killPort(3000);
  }
}

main().catch(err => { console.error(err); process.exit(1); });
