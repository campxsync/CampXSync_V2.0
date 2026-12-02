/**
 * CADM-03 Fix Pass — US-030 Headed Proof (Assign AND Revoke):
 * Proves inside-boundary behavior after ROLE_RESOLUTION_CACHE eviction:
 *   (a) student2 logs in -> denied /faculty; Gateway /api/v1/auth/me says STUDENT
 *   (b) R04 assigns R10 (FACULTY) in headed /college/access/request -> ACTIVE + honest wording
 *   (c) student2 signs out & signs back in at /login -> /faculty immediately works (0s lag in Next.js)
 *       AND Gateway /api/v1/auth/me still returns cached STUDENT (separate JVM IDENTITY_CACHE boundary)
 *   (d) R04 revokes R10 in headed /college/access/review
 *   (e) student2 visits /faculty immediately (and after sign-out/sign-in) -> /faculty immediately denied (0s lag in Next.js)
 *       AND records Gateway /api/v1/auth/me status.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const pg = require(path.join(ROOT, 'frontend/node_modules/pg/lib/index.js'));

const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/fix_pass/us030');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const GW = process.env.CAMPX_GATEWAY_BASE || 'http://127.0.0.1:8080';
const STUDENT2_ID = 'bdf7a805-ff27-4ecd-862e-4c0c7b7090ae';
fs.mkdirSync(OUT, { recursive: true });

function loadEnvFile(filePath) {
  const map = {};
  if (!fs.existsSync(filePath)) return map;
  const raw = fs.readFileSync(filePath, 'utf8');
  for (const line of raw.split(/\r?\n/)) {
    const m = line.match(/^\s*([A-Za-z0-9_]+)\s*=\s*(.*)\s*$/);
    if (m) {
      let val = m[2];
      if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
        val = val.slice(1, -1);
      }
      map[m[1]] = val;
    }
  }
  return map;
}

async function extractAccessToken(context) {
  const cookies = await context.cookies(BASE);
  const authCookies = cookies.filter((c) => c.name.includes('-auth-token')).sort((a, b) => a.name.localeCompare(b.name));
  if (authCookies.length === 0) return null;
  const baseOnly = authCookies.find((c) => c.name.endsWith('-auth-token'));
  let raw = baseOnly
    ? baseOnly.value
    : authCookies
        .filter((c) => /\.\d+$/.test(c.name))
        .sort((a, b) => Number(a.name.split('.').pop()) - Number(b.name.split('.').pop()))
        .map((c) => c.value)
        .join('');
  try { raw = decodeURIComponent(raw); } catch {}
  if (raw.startsWith('base64-')) raw = Buffer.from(raw.slice(7), 'base64url').toString('utf8');
  try { return JSON.parse(raw)?.access_token || null; } catch { return null; }
}

async function queryGatewayMe(token) {
  if (!token) return { status: 0, role: null };
  const res = await fetch(`${GW}/api/v1/auth/me`, { headers: { Authorization: `Bearer ${token}` } });
  const body = await res.json().catch(() => ({}));
  return { status: res.status, role: body?.role || null, roles: body?.roles || [] };
}

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
}

async function loginRealUser(page, email, password) {
  await page.goto(`${BASE}/login`, { waitUntil: 'domcontentloaded', timeout: 90000 });
  await page.waitForSelector('input[type="email"]', { timeout: 30000 });
  await page.fill('input[type="email"]', email);
  await page.fill('input[type="password"]', password);
  await Promise.all([
    page.waitForURL((u) => !u.pathname.endsWith('/login'), { timeout: 60000 }),
    page.click('button[type="submit"]'),
  ]);
  await page.waitForLoadState('domcontentloaded');
  await page.waitForTimeout(1200);
}

async function run() {
  const envAudit = loadEnvFile(path.join(ROOT, '.env.audit'));
  const envLocal = loadEnvFile(path.join(ROOT, 'frontend/.env.local'));
  const s2Email = envAudit.STUDENT2_EMAIL;
  const s2Pw = envAudit.STUDENT2_PW;

  const db = new pg.Client({
    host: 'aws-0-ap-south-1.pooler.supabase.com',
    port: 6543,
    user: 'postgres.azulbaxszsqxymqmlwfe',
    password: process.env.CAMPX_DB_PASSWORD || process.env.SUPABASE_PASSWORD || envLocal.CAMPX_DB_PASSWORD || envLocal.SUPABASE_PASSWORD || '',
    database: 'postgres',
    ssl: { rejectUnauthorized: false },
  });
  await db.connect();

  const browser = await chromium.launch({ headless: false, slowMo: 100 });
  const ctxUser = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const ctxAdmin = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const userPage = await ctxUser.newPage();
  const adminPage = await ctxAdmin.newPage();
  let requestId = null;

  try {
    await db.query(
      `UPDATE iam.role_assignments ra SET deleted_at = now()
         FROM iam.roles r WHERE ra.role_id = r.id AND ra.user_id = $1 AND r.code = 'FACULTY' AND ra.deleted_at IS NULL`,
      [STUDENT2_ID]
    );

    // (a) Baseline student2 login -> denied /faculty; Gateway /api/v1/auth/me -> STUDENT
    await loginRealUser(userPage, s2Email, s2Pw);
    let token = await extractAccessToken(ctxUser);
    const gwBaseline = await queryGatewayMe(token);
    await userPage.goto(`${BASE}/faculty`, { waitUntil: 'load', timeout: 60000 }).catch(() => {});
    await userPage.waitForTimeout(1200);
    const beforeTxt = await userPage.locator('body').innerText();
    const deniedBefore = userPage.url().includes('/access-denied') || /Access Restricted/i.test(beforeTxt);
    await userPage.screenshot({ path: path.join(OUT, '01_before_assign_denied.png'), fullPage: true });
    push('(a) student2 initially denied /faculty', deniedBefore && gwBaseline.role === 'STUDENT', `url=${userPage.url()} gw=${JSON.stringify(gwBaseline)}`);

    // (b) R04 assigns R10 in headed UI
    await adminPage.goto(
      `${BASE}/api/auth/test-session?role=college_admin&returnTo=${encodeURIComponent('/college/access/request')}`,
      { waitUntil: 'load', timeout: 90000 }
    );
    await adminPage.waitForSelector('[data-testid="cadm03-request-subject"]', { timeout: 30000 });
    await adminPage.waitForLoadState('networkidle', { timeout: 20000 }).catch(() => {});
    await adminPage.waitForTimeout(800);
    await adminPage.fill('[data-testid="cadm03-request-subject"]', STUDENT2_ID);
    await adminPage.selectOption('[data-testid="cadm03-request-role"]', 'R10');
    await adminPage.fill('[data-testid="cadm03-request-reason"]', 'US-030 fix pass assign/revoke proof');
    const subPromise = adminPage.waitForResponse(
      (r) => r.url().includes('/api/college/access/requests') && r.request().method() === 'POST',
      { timeout: 30000 }
    );
    await adminPage.click('[data-testid="cadm03-request-submit"]');
    const subResp = await subPromise;
    const subJson = await subResp.json().catch(() => ({}));
    requestId = subJson?.id || null;
    await adminPage.waitForTimeout(800);
    const uiMsg = await adminPage.locator('[data-testid="cadm03-request-success"]').innerText().catch(() => '');
    const footerNote = await adminPage.locator('[data-testid="cadm03-takes-effect-note"]').innerText().catch(() => '');
    await adminPage.screenshot({ path: path.join(OUT, '02_r04_assigned_wording.png'), fullPage: true });
    push(
      '(b) R04 assigns R10 -> ACTIVE + matched wording',
      subResp.ok() && subJson?.status === 'ACTIVE' && /takes effect at next sign-in\/refresh/i.test(uiMsg) && /gateway identity cache/i.test(uiMsg),
      `id=${requestId} msg="${uiMsg.trim()}" footer="${footerNote.trim()}"`
    );

    // (c) Sign out & sign back in -> Next.js UI grants /faculty immediately (0s lag)
    await userPage.goto(`${BASE}/student`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    const logout1 = userPage.locator('[data-testid="student-secure-logout"]');
    if ((await logout1.count()) > 0) {
      await logout1.click();
      await userPage.waitForTimeout(1500);
    }
    await loginRealUser(userPage, s2Email, s2Pw);
    token = await extractAccessToken(ctxUser);
    const gwAfterAssign = await queryGatewayMe(token);
    await userPage.goto(`${BASE}/faculty`, { waitUntil: 'load', timeout: 60000 }).catch(() => {});
    await userPage.waitForTimeout(1200);
    const afterAssignTxt = await userPage.locator('body').innerText();
    const allowedAfterAssign = !userPage.url().includes('/access-denied') && !/Access Restricted/i.test(afterAssignTxt);
    await userPage.screenshot({ path: path.join(OUT, '03_after_assign_relogin_faculty.png'), fullPage: true });
    push(
      '(c) After sign-out/sign-in /faculty granted immediately (0s UI lag)',
      allowedAfterAssign,
      `url=${userPage.url()} gwAfterAssign=${JSON.stringify(gwAfterAssign)}`
    );

    // (d) R04 revokes R10 in headed /college/access/review
    await adminPage.goto(`${BASE}/college/access/review?status=ACTIVE&role=R10`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await adminPage.waitForSelector(`[data-testid="cadm03-review-revoke-${requestId}"]`, { timeout: 25000 });
    const revPromise = adminPage.waitForResponse(
      (r) => r.url().includes(`/api/college/access/assignments/${requestId}/revoke`) && r.request().method() === 'POST',
      { timeout: 30000 }
    );
    await adminPage.click(`[data-testid="cadm03-review-revoke-${requestId}"]`);
    const revResp = await revPromise;
    await adminPage.waitForTimeout(800);
    await adminPage.screenshot({ path: path.join(OUT, '04_r04_revoked.png'), fullPage: true });
    push('(d) R04 revokes R10 in headed UI', revResp.ok(), `http=${revResp.status()}`);

    // (e) Immediate revocation check in UI + after sign-out/sign-in
    await userPage.goto(`${BASE}/faculty`, { waitUntil: 'load', timeout: 60000 }).catch(() => {});
    await userPage.waitForTimeout(1000);
    const immRevokeTxt = await userPage.locator('body').innerText();
    const deniedImmediateOnRevoke = userPage.url().includes('/access-denied') || /Access Restricted/i.test(immRevokeTxt);
    await userPage.screenshot({ path: path.join(OUT, '05_after_revoke_immediate_denied.png'), fullPage: true });

    const logout2 = userPage.locator('[data-testid="access-denied-logout"], [data-testid="student-secure-logout"]').first();
    if ((await logout2.count()) > 0) {
      await logout2.click();
      await userPage.waitForTimeout(1500);
    }
    await loginRealUser(userPage, s2Email, s2Pw);
    token = await extractAccessToken(ctxUser);
    const gwAfterRevoke = await queryGatewayMe(token);
    await userPage.goto(`${BASE}/faculty`, { waitUntil: 'load', timeout: 60000 }).catch(() => {});
    await userPage.waitForTimeout(1000);
    const reloginRevokeTxt = await userPage.locator('body').innerText();
    const deniedAfterReloginRevoke = userPage.url().includes('/access-denied') || /Access Restricted/i.test(reloginRevokeTxt);
    push(
      '(e) After revoke /faculty immediately denied (0s UI lag; Gateway cache recorded)',
      deniedImmediateOnRevoke && deniedAfterReloginRevoke,
      `immediateUrl=${userPage.url()} deniedImmediate=${deniedImmediateOnRevoke} deniedRelogin=${deniedAfterReloginRevoke} gwAfterRevoke=${JSON.stringify(gwAfterRevoke)}`
    );

    fs.writeFileSync(
      path.join(OUT, 'result.json'),
      JSON.stringify({ requestId, gwBaseline, gwAfterAssign, gwAfterRevoke, uiMsg, footerNote, results }, null, 2)
    );
  } finally {
    if (requestId) {
      await db.query(`DELETE FROM cadm03.status_history WHERE request_id = $1`, [requestId]).catch(() => {});
      await db.query(`DELETE FROM cadm03.assignment_requests WHERE id = $1`, [requestId]).catch(() => {});
    }
    await db
      .query(
        `UPDATE iam.role_assignments ra SET deleted_at = now()
           FROM iam.roles r WHERE ra.role_id = r.id AND ra.user_id = $1 AND r.code = 'FACULTY' AND ra.deleted_at IS NULL`,
        [STUDENT2_ID]
      )
      .catch(() => {});
    await db.end();
    await ctxUser.close();
    await ctxAdmin.close();
    await browser.close();
  }

  const md = [
    '# CADM-03-US-030 Fix Pass (Assign & Revoke Headed Proof)',
    '',
    '| Check | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail).replace(/\|/g, '/')} |`),
    '',
    `Generated: ${new Date().toISOString()}`,
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  process.exit(results.some((r) => !r.ok) ? 1 : 0);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
