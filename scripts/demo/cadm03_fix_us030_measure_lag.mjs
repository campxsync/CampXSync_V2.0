/**
 * CADM-03 Fix Pass — Part B Item 1 Step 1 (no code changes):
 * Reproduce the 5-minute cache lag for BOTH:
 *   1) Assignment: R04 assigns R10 (FACULTY) to student2 -> measure time until
 *      frontend ROLE_RESOLUTION_CACHE (/api/auth/resolve + /faculty) AND
 *      API Gateway IDENTITY_CACHE (GET :8080/api/v1/auth/me) both reflect FACULTY.
 *   2) Revocation: R04 revokes R10 from student2 -> measure time until BOTH
 *      ROLE_RESOLUTION_CACHE and IDENTITY_CACHE revert to STUDENT / /faculty denied.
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

const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/fix_pass/us030_lag');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const GW = process.env.CAMPX_GATEWAY_BASE || 'http://127.0.0.1:8080';
const STUDENT2_ID = 'bdf7a805-ff27-4ecd-862e-4c0c7b7090ae';
const POLL_MS = 15000;
const MAX_WAIT_MS = 390000; // 6.5 min ceiling (> 5 min TTL)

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

async function extractAccessTokenFromContext(context) {
  const cookies = await context.cookies(BASE);
  const authCookies = cookies
    .filter((c) => c.name.includes('-auth-token'))
    .sort((a, b) => a.name.localeCompare(b.name));
  if (authCookies.length === 0) return null;
  // Combine chunked cookies (.0, .1) or single cookie
  const baseOnly = authCookies.find((c) => c.name.endsWith('-auth-token'));
  let raw = baseOnly
    ? baseOnly.value
    : authCookies
        .filter((c) => /\.\d+$/.test(c.name))
        .sort((a, b) => Number(a.name.split('.').pop()) - Number(b.name.split('.').pop()))
        .map((c) => c.value)
        .join('');
  try {
    raw = decodeURIComponent(raw);
  } catch {
    // ignore
  }
  if (raw.startsWith('base64-')) {
    raw = Buffer.from(raw.slice('base64-'.length), 'base64url').toString('utf8');
  }
  try {
    const parsed = JSON.parse(raw);
    return parsed?.access_token || null;
  } catch {
    return null;
  }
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

async function queryFrontendResolve(page) {
  return page.evaluate(async () => {
    const res = await fetch('/api/auth/resolve?returnTo=%2Ffaculty', { cache: 'no-store' });
    const body = await res.json().catch(() => ({}));
    return { status: res.status, role: body?.role || null, allowed: body?.allowed ?? null };
  });
}

async function queryGatewayAuthMe(token) {
  if (!token) return { status: 0, businessRole: null, roles: [], error: 'NO_TOKEN' };
  const res = await fetch(`${GW}/api/v1/auth/me`, {
    method: 'GET',
    headers: { Authorization: `Bearer ${token}` },
  });
  const body = await res.json().catch(() => ({}));
  return {
    status: res.status,
    businessRole: body?.role || null,
    normalizedRole: body?.normalizedRole || null,
    roles: Array.isArray(body?.roles) ? body.roles : [],
    userStatus: body?.status || null,
    errorCode: body?.errorCode || null,
  };
}

async function checkFacultyPage(page) {
  await page.goto(`${BASE}/faculty`, { waitUntil: 'load', timeout: 60000 }).catch(() => {});
  await page.waitForTimeout(1000);
  const text = await page.locator('body').innerText().catch(() => '');
  const denied = page.url().includes('/access-denied') || /Access Restricted|ERR_AUTH_SCOPE_INSUFFICIENT/i.test(text);
  return { url: page.url(), denied };
}

async function run() {
  const envAudit = loadEnvFile(path.join(ROOT, '.env.audit'));
  const envLocal = loadEnvFile(path.join(ROOT, 'frontend/.env.local'));
  const s2Email = envAudit.STUDENT2_EMAIL;
  const s2Pw = envAudit.STUDENT2_PW;
  if (!s2Email || !s2Pw) {
    throw new Error('Missing STUDENT2_EMAIL or STUDENT2_PW in .env.audit');
  }

  const db = new pg.Client({
    host: 'aws-0-ap-south-1.pooler.supabase.com',
    port: 6543,
    user: 'postgres.azulbaxszsqxymqmlwfe',
    password: process.env.CAMPX_DB_PASSWORD || process.env.SUPABASE_PASSWORD || envLocal.CAMPX_DB_PASSWORD || envLocal.SUPABASE_PASSWORD || '',
    database: 'postgres',
    ssl: { rejectUnauthorized: false },
  });
  await db.connect();

  const browser = await chromium.launch({ headless: true });
  const ctxUser = await browser.newContext({ viewport: { width: 1280, height: 720 } });
  const ctxAdmin = await browser.newContext({ viewport: { width: 1280, height: 720 } });
  const userPage = await ctxUser.newPage();
  const adminPage = await ctxAdmin.newPage();

  let requestId = null;
  const timeline = [];
  const report = {
    startedAt: new Date().toISOString(),
    targetUserId: STUDENT2_ID,
    warmBaseline: null,
    assignment: { assignedAt: null, immediateAfterRelogin: null, frontendObservedSec: null, gatewayObservedSec: null, facultyPageAllowedAt: null, polls: [] },
    revocation: { revokedAt: null, immediateAfterRelogin: null, frontendObservedSec: null, gatewayObservedSec: null, facultyPageDeniedAt: null, polls: [] },
    timeline,
  };

  try {
    // Clean any leftover active R10 on student2 before warming baseline
    await db.query(
      `UPDATE iam.role_assignments ra
          SET deleted_at = now()
         FROM iam.roles r
        WHERE ra.role_id = r.id AND ra.user_id = $1 AND r.code = 'FACULTY' AND ra.deleted_at IS NULL`,
      [STUDENT2_ID]
    );

    // 1. Warm BOTH caches (student2 logs in -> ROLE_RESOLUTION_CACHE; calls Gateway /api/v1/auth/me -> IDENTITY_CACHE)
    await loginRealUser(userPage, s2Email, s2Pw);
    let accessToken = await extractAccessTokenFromContext(ctxUser);
    const warmFe = await queryFrontendResolve(userPage);
    const warmGw = await queryGatewayAuthMe(accessToken);
    const warmFac = await checkFacultyPage(userPage);
    report.warmBaseline = { warmFe, warmGw, warmFac, warmedAt: new Date().toISOString() };
    console.log('WARM_BASELINE:', JSON.stringify(report.warmBaseline));
    if (warmFe.role !== 'student' || warmGw.businessRole !== 'STUDENT' || !warmFac.denied) {
      throw new Error(`Unexpected baseline before assign: ${JSON.stringify(report.warmBaseline)}`);
    }

    // 2. R04 assigns R10 (FACULTY) to student2 via CADM-03
    await adminPage.goto(
      `${BASE}/api/auth/test-session?role=college_admin&returnTo=${encodeURIComponent('/college/access/request')}`,
      { waitUntil: 'domcontentloaded', timeout: 90000 }
    );
    await adminPage.waitForTimeout(1000);
    const assignRes = await adminPage.evaluate(async (subjectUserId) => {
      const res = await fetch('/api/college/access/requests', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          subjectUserId,
          roleCode: 'R10',
          reason: 'US-030 fix pass Step 1 lag measurement',
          approvalRequired: false,
          idempotencyKey: `us030-lag-${Date.now()}`,
        }),
      });
      return { status: res.status, body: await res.json().catch(() => ({})) };
    }, STUDENT2_ID);
    requestId = assignRes.body?.id;
    const assignedAtMs = Date.now();
    report.assignment.assignedAt = new Date(assignedAtMs).toISOString();
    report.assignment.requestId = requestId;
    console.log('ASSIGNED:', JSON.stringify(assignRes));
    if (assignRes.status !== 201 || assignRes.body?.status !== 'ACTIVE') {
      throw new Error(`Assign failed: ${JSON.stringify(assignRes)}`);
    }

    // Immediate sign-out & sign-in to prove re-login hits stale cache too
    await userPage.goto(`${BASE}/student`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    const logoutBtn = userPage.locator('[data-testid="student-secure-logout"]');
    if ((await logoutBtn.count()) > 0) {
      await logoutBtn.click();
      await userPage.waitForTimeout(1500);
    }
    await loginRealUser(userPage, s2Email, s2Pw);
    accessToken = await extractAccessTokenFromContext(ctxUser);
    const immFe = await queryFrontendResolve(userPage);
    const immGw = await queryGatewayAuthMe(accessToken);
    const immFac = await checkFacultyPage(userPage);
    report.assignment.immediateAfterRelogin = {
      elapsedSec: Math.round((Date.now() - assignedAtMs) / 1000),
      fe: immFe,
      gw: immGw,
      fac: immFac,
    };
    console.log('ASSIGN_IMMEDIATE_AFTER_RELOGIN:', JSON.stringify(report.assignment.immediateAfterRelogin));

    // Poll every 15s until BOTH caches switch to faculty / FACULTY
    let feAssignedSec = immFe.role === 'faculty' ? report.assignment.immediateAfterRelogin.elapsedSec : null;
    let gwAssignedSec = immGw.businessRole === 'FACULTY' ? report.assignment.immediateAfterRelogin.elapsedSec : null;
    while ((feAssignedSec === null || gwAssignedSec === null) && Date.now() - assignedAtMs < MAX_WAIT_MS) {
      await new Promise((r) => setTimeout(r, POLL_MS));
      const elapsedSec = Math.round((Date.now() - assignedAtMs) / 1000);
      const fe = await queryFrontendResolve(userPage);
      const gw = await queryGatewayAuthMe(accessToken);
      const entry = { elapsedSec, fe, gw };
      report.assignment.polls.push(entry);
      console.log(`ASSIGN_POLL t+${elapsedSec}s: fe=${fe.role} gw=${gw.businessRole}`);
      if (feAssignedSec === null && fe.role === 'faculty') {
        feAssignedSec = elapsedSec;
        const fac = await checkFacultyPage(userPage);
        report.assignment.facultyPageAllowedAt = { elapsedSec, ...fac };
      }
      if (gwAssignedSec === null && gw.businessRole === 'FACULTY') {
        gwAssignedSec = elapsedSec;
      }
    }
    report.assignment.frontendObservedSec = feAssignedSec;
    report.assignment.gatewayObservedSec = gwAssignedSec;
    console.log(`ASSIGN_LAG_SUMMARY: fe=${feAssignedSec}s gw=${gwAssignedSec}s`);

    // Ensure BOTH caches freshly warmed with FACULTY before revoke!
    await queryFrontendResolve(userPage);
    await queryGatewayAuthMe(accessToken);

    // 3. R04 revokes R10 immediately after FACULTY is cached
    const revRes = await adminPage.evaluate(async (id) => {
      const res = await fetch(`/api/college/access/assignments/${id}/revoke`, {
        method: 'POST',
        credentials: 'include',
      });
      return { status: res.status, body: await res.json().catch(() => ({})) };
    }, requestId);
    const revokedAtMs = Date.now();
    report.revocation.revokedAt = new Date(revokedAtMs).toISOString();
    console.log('REVOKED:', JSON.stringify(revRes));

    // Immediate sign-out & sign-in to check if re-login still gets stale FACULTY!
    await userPage.goto(`${BASE}/student`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    const logoutBtn2 = userPage.locator('[data-testid="student-secure-logout"]');
    if ((await logoutBtn2.count()) > 0) {
      await logoutBtn2.click();
      await userPage.waitForTimeout(1500);
    }
    await loginRealUser(userPage, s2Email, s2Pw);
    accessToken = await extractAccessTokenFromContext(ctxUser);
    const revImmFe = await queryFrontendResolve(userPage);
    const revImmGw = await queryGatewayAuthMe(accessToken);
    const revImmFac = await checkFacultyPage(userPage);
    report.revocation.immediateAfterRelogin = {
      elapsedSec: Math.round((Date.now() - revokedAtMs) / 1000),
      fe: revImmFe,
      gw: revImmGw,
      fac: revImmFac,
    };
    console.log('REVOKE_IMMEDIATE_AFTER_RELOGIN:', JSON.stringify(report.revocation.immediateAfterRelogin));

    let feRevokedSec = revImmFe.role === 'student' ? report.revocation.immediateAfterRelogin.elapsedSec : null;
    let gwRevokedSec = revImmGw.businessRole === 'STUDENT' ? report.revocation.immediateAfterRelogin.elapsedSec : null;
    while ((feRevokedSec === null || gwRevokedSec === null) && Date.now() - revokedAtMs < MAX_WAIT_MS) {
      await new Promise((r) => setTimeout(r, POLL_MS));
      const elapsedSec = Math.round((Date.now() - revokedAtMs) / 1000);
      const fe = await queryFrontendResolve(userPage);
      const gw = await queryGatewayAuthMe(accessToken);
      const entry = { elapsedSec, fe, gw };
      report.revocation.polls.push(entry);
      console.log(`REVOKE_POLL t+${elapsedSec}s: fe=${fe.role} gw=${gw.businessRole}`);
      if (feRevokedSec === null && fe.role === 'student') {
        feRevokedSec = elapsedSec;
        const fac = await checkFacultyPage(userPage);
        report.revocation.facultyPageDeniedAt = { elapsedSec, ...fac };
      }
      if (gwRevokedSec === null && gw.businessRole === 'STUDENT') {
        gwRevokedSec = elapsedSec;
      }
    }
    report.revocation.frontendObservedSec = feRevokedSec;
    report.revocation.gatewayObservedSec = gwRevokedSec;
    report.finishedAt = new Date().toISOString();
    console.log(`REVOKE_LAG_SUMMARY: fe=${feRevokedSec}s gw=${gwRevokedSec}s`);

    fs.writeFileSync(path.join(OUT, 'lag_measurement.json'), JSON.stringify(report, null, 2));
  } finally {
    // Cleanup temporary test assignment row if any
    if (requestId) {
      await db.query(`DELETE FROM cadm03.status_history WHERE request_id = $1`, [requestId]).catch(() => {});
      await db.query(`DELETE FROM cadm03.assignment_requests WHERE id = $1`, [requestId]).catch(() => {});
    }
    await db
      .query(
        `UPDATE iam.role_assignments ra
            SET deleted_at = now()
           FROM iam.roles r
          WHERE ra.role_id = r.id AND ra.user_id = $1 AND r.code = 'FACULTY' AND ra.deleted_at IS NULL`,
        [STUDENT2_ID]
      )
      .catch(() => {});
    await db.end();
    await ctxUser.close();
    await ctxAdmin.close();
    await browser.close();
  }
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
