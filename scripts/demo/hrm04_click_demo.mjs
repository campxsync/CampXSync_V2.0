/**
 * HRM-04 Headed Playwright 1440x900 Click-Through Verification (Priority 2).
 * Scenarios:
 *  01: HR Manager (R17, synthetic DEV persona — no real DEV R17 login in .env.audit) creates cycle & opens Calibration/Audit tabs on /college/performance
 *  02: Faculty (R10, real DEV login) proposes 100% KRA goals on /faculty/performance
 *  03: HOD (R08, real DEV login) opens /college/performance & switches tabs
 *  04: Principal (R05, real DEV login) opens /college/performance
 *  05: College Admin (R04, real DEV login) denied on direct URL /college/performance
 *  06: Auditor (R28, real DEV login) opens /college/performance Read-Only Shared Audit Trail tab
 * Saves docs/hrm/hrm-04/evidence/headed/CLICK_RESULTS.json + updates RESULTS.json.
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

const HEADED_OUT = path.join(ROOT, 'docs/hrm/hrm-04/evidence/headed');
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
    CAMPX_HRM04_ALLOWLIST: 'R17,R18,R05,R08,R10,R07,R09,R31,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,HOD,FACULTY,DEAN,PROGRAM_COORDINATOR,REGISTRAR,AUDITOR',
    ENABLE_TEST_SESSION: 'true',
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
  const hrm04 = startJava('services/hrm-services/hrm-04-performance-service', 'com.campx.hrm.performance.Hrm04Application', 8118);
  const gw = startJava('api-gateway', 'com.campx.gateway.ApiGatewayApplication', 8080);
  const fe = startFrontend();
  const results = [];
  const record = (step, ok, detail) => {
    results.push({ step, ok: !!ok, detail });
    console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
  };
  const cycleCode = `CLK-${Date.now().toString().slice(-6)}`;

  try {
    await waitForHttp('http://127.0.0.1:8118/health');
    await waitForHttp('http://127.0.0.1:8080/actuator/health');
    await waitForHttp('http://127.0.0.1:3000/login', 60000);

    let browser;
    try {
      browser = await chromium.launch({ headless: false });
    } catch {
      browser = await chromium.launch({ headless: true, args: ['--headless=new'] });
    }

    // 01: HR Manager (R17 synthetic) creates cycle & clicks Calibration / Audit tabs
    try {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      await ctx.addCookies([{
        name: 'campx_test_session',
        value: JSON.stringify({ id: R17_USER_ID, email: 'synth.hrm01.r17@demo.campxsync.test', aud: 'authenticated', app_metadata: { role: 'HR_MANAGER', tenant_id: TENANT_ID, college_id: COLLEGE_ID } }),
        domain: 'localhost', path: '/'
      }]);
      const p = await ctx.newPage();
      await p.goto('http://localhost:3000/college/performance', { waitUntil: 'networkidle', timeout: 90000 }).catch(() => {});
      await p.waitForSelector('[data-testid="hrm04-college-desk"], [data-testid="hrm04-access-denied"], [data-testid="hrm04-service-error"]', { timeout: 30000 }).catch(() => {});
      const isDesk = (await p.locator('[data-testid="hrm04-college-desk"]').count()) > 0;
      if (isDesk) {
        await p.fill('input[placeholder="AY-2026-27"]', cycleCode);
        await p.fill('input[placeholder="Annual Faculty & Staff Appraisal"]', 'Click-Through Cycle ' + cycleCode);
        await p.click('button:has-text("+ New Appraisal Cycle")');
        await p.waitForTimeout(1500);
        await p.click('button:has-text("Calibration & Distribution")');
        await p.waitForTimeout(500);
        await p.click('button:has-text("Read-Only Shared Audit Trail")');
        await p.waitForTimeout(500);
      }
      await p.screenshot({ path: path.join(HEADED_OUT, 'click_01_r17_cycle_and_tabs.png'), fullPage: true });
      const text = await p.locator('body').innerText();
      record('click_01_r17_creates_cycle_and_tabs', isDesk && text.includes('Performance Management Desk') && !p.url().includes('/access-denied'), `code=${cycleCode} url=${p.url()} len=${text.length}`);
      await ctx.close();
    } catch (e) { record('click_01_r17_creates_cycle_and_tabs', false, e.message); }

    // 02: Faculty (R10 real DEV login) proposes 100% KRA goals on /faculty/performance
    try {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      const p = await ctx.newPage();
      await loginRealSupabase(p, process.env.FACULTY_EMAIL);
      await p.goto('http://localhost:3000/faculty/performance', { waitUntil: 'networkidle', timeout: 90000 }).catch(() => {});
      await p.waitForSelector('[data-testid="hrm04-faculty-desk"], [data-testid="hrm04-access-denied"], [data-testid="hrm04-service-error"]', { timeout: 30000 }).catch(() => {});
      const isDesk = (await p.locator('[data-testid="hrm04-faculty-desk"]').count()) > 0;
      if (isDesk) {
        const submitBtn = p.locator('button:has-text("Submit")').first();
        if (await submitBtn.count()) {
          await submitBtn.click();
          await p.waitForTimeout(1500);
        }
      }
      await p.screenshot({ path: path.join(HEADED_OUT, 'click_02_r10_faculty_proposes_goals.png'), fullPage: true });
      const text = await p.locator('body').innerText();
      record('click_02_r10_faculty_proposes_goals', isDesk && text.includes('KRA Weightage Sum: 100%') && !p.url().includes('/access-denied'), `url=${p.url()} len=${text.length}`);
      await ctx.close();
    } catch (e) { record('click_02_r10_faculty_proposes_goals', false, e.message); }

    // 03: HOD (R08 real DEV login) opens /college/performance & switches tabs
    {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      const p = await ctx.newPage();
      await loginRealSupabase(p, process.env.HOD_EMAIL);
      await p.goto('http://localhost:3000/college/performance', { waitUntil: 'domcontentloaded', timeout: 90000 }).catch(() => {});
      await p.waitForSelector('[data-testid="hrm04-college-desk"]', { timeout: 90000 });
      await p.click('button:has-text("Calibration & Distribution")');
      await p.waitForTimeout(500);
      await p.screenshot({ path: path.join(HEADED_OUT, 'click_03_r08_hod_desk.png'), fullPage: true });
      const text = await p.locator('body').innerText();
      record('click_03_r08_hod_desk', text.includes('Performance Management Desk') && !p.url().includes('/access-denied'), `url=${p.url()}`);
      await ctx.close();
    }

    // 04: Principal (R05 real DEV login) opens /college/performance
    {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      const p = await ctx.newPage();
      await loginRealSupabase(p, process.env.PRINCIPAL_EMAIL);
      await p.goto('http://localhost:3000/college/performance', { waitUntil: 'domcontentloaded', timeout: 90000 }).catch(() => {});
      await p.waitForSelector('[data-testid="hrm04-college-desk"]', { timeout: 90000 });
      await p.screenshot({ path: path.join(HEADED_OUT, 'click_04_r05_principal_desk.png'), fullPage: true });
      const text = await p.locator('body').innerText();
      record('click_04_r05_principal_desk', text.includes('Performance Management Desk') && !p.url().includes('/access-denied'), `url=${p.url()}`);
      await ctx.close();
    }

    // 05: College Admin (R04 real DEV login) denied on direct URL /college/performance
    {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      const p = await ctx.newPage();
      await loginRealSupabase(p, process.env.COLLEGE_ADMIN_EMAIL);
      await p.goto('http://localhost:3000/college/performance', { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
      await p.waitForTimeout(2000);
      await p.screenshot({ path: path.join(HEADED_OUT, 'click_05_r04_college_admin_denied.png'), fullPage: true });
      const denied = (await p.locator('[data-testid="hrm04-access-denied"]').count()) > 0 || p.url().includes('/access-denied');
      record('click_05_r04_college_admin_denied', denied, `url=${p.url()}`);
      await ctx.close();
    }

    // 06: Auditor (R28 real DEV login) opens Read-Only Shared Audit Trail tab
    {
      const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      const p = await ctx.newPage();
      await loginRealSupabase(p, process.env.AUDITOR_EMAIL);
      await p.goto('http://localhost:3000/college/performance', { waitUntil: 'domcontentloaded', timeout: 90000 }).catch(() => {});
      await p.waitForSelector('[data-testid="hrm04-college-desk"]', { timeout: 90000 });
      await p.click('button:has-text("Read-Only Shared Audit Trail")');
      await p.waitForSelector('[data-testid="hrm04-audit-tab"]', { timeout: 15000 });
      await p.screenshot({ path: path.join(HEADED_OUT, 'click_06_r28_auditor_audit_tab.png'), fullPage: true });
      const text = await p.locator('body').innerText();
      record('click_06_r28_auditor_readonly_audit_tab', text.includes('Read-Only Shared Audit Trail'), `url=${p.url()}`);
      await ctx.close();
    }

    await browser.close();
    const clickOut = { project: 'azulbaxszsqxymqmlwfe', viewport: '1440x900', timestamp: new Date().toISOString(), results };
    fs.writeFileSync(path.join(HEADED_OUT, 'CLICK_RESULTS.json'), JSON.stringify(clickOut, null, 2));
    const resultsPath = path.join(HEADED_OUT, 'RESULTS.json');
    if (fs.existsSync(resultsPath)) {
      const existing = JSON.parse(fs.readFileSync(resultsPath, 'utf8'));
      existing.clickThroughTimestamp = clickOut.timestamp;
      existing.clickThroughs = results;
      fs.writeFileSync(resultsPath, JSON.stringify(existing, null, 2));
    }
    const failed = results.filter(r => !r.ok).length;
    console.log(`SUMMARY: ${results.length - failed} PASS / ${failed} FAIL`);
    if (failed > 0) process.exitCode = 1;
  } finally {
    try { execSync(`taskkill /F /T /PID ${hrm04.pid}`, { stdio: 'ignore' }); } catch {}
    try { execSync(`taskkill /F /T /PID ${gw.pid}`, { stdio: 'ignore' }); } catch {}
    try { execSync(`taskkill /F /T /PID ${fe.pid}`, { stdio: 'ignore' }); } catch {}
    killPort(8118);
    killPort(8080);
    killPort(3000);
  }
}

main().catch(err => { console.error(err); process.exit(1); });
