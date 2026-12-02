/**
 * CADM-03-US-030 — Access only after role confirmation, including browser sign-in / token refresh (headed).
 * Picks allowlisted role R10 (FACULTY), which grants access to /faculty (denied to STUDENT).
 * Target: student2.campx@gmail.com (credentials loaded from .env.audit, never printed).
 * Steps:
 *  (a) student2 signs in at /login -> /student; visiting /faculty redirects to /access-denied?reason=forbidden
 *  (b) R04 assigns R10 via CADM-03 /college/access/request -> ACTIVE + "Assigned — takes effect at next sign-in/refresh."
 *  (c) Before refresh/sign-in, student2 visits /faculty -> record actual result
 *  (d) student2 signs out & signs back in at /login (new token) and visits /faculty -> record actual result
 * Cleanup: R04 revokes the temporary R10 assignment.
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

const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/proof_pass/us030');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const STUDENT2_ID = 'bdf7a805-ff27-4ecd-862e-4c0c7b7090ae';
fs.mkdirSync(OUT, { recursive: true });

function loadEnvAudit() {
  const raw = fs.readFileSync(path.join(ROOT, '.env.audit'), 'utf8');
  const map = {};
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
  await page.waitForTimeout(1500);
}

async function run() {
  const envAudit = loadEnvAudit();
  const s2Email = envAudit.STUDENT2_EMAIL;
  const s2Pw = envAudit.STUDENT2_PW;
  if (!s2Email || !s2Pw) {
    throw new Error('Missing STUDENT2_EMAIL or STUDENT2_PW in .env.audit');
  }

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

  const db = new pg.Client({
    host: 'aws-0-ap-south-1.pooler.supabase.com',
    port: 6543,
    user: 'postgres.azulbaxszsqxymqmlwfe',
    password: process.env.CAMPX_DB_PASSWORD || process.env.SUPABASE_PASSWORD || '',
    database: 'postgres',
    ssl: { rejectUnauthorized: false },
  });
  await db.connect();

  let requestId = null;

  try {
    // (a) Target user signs in and lacks /faculty access
    await loginRealUser(userPage, s2Email, s2Pw);
    const initialUrl = userPage.url();
    await userPage.goto(`${BASE}/faculty`, { waitUntil: 'load', timeout: 90000 }).catch(() => {});
    await userPage.waitForTimeout(2000);
    const bodyBeforeAssign = await userPage.locator('body').innerText();
    const deniedBeforeAssign =
      userPage.url().includes('/access-denied') || /Access Restricted|ERR_AUTH_SCOPE_INSUFFICIENT/i.test(bodyBeforeAssign);
    await userPage.screenshot({ path: path.join(OUT, '01_before_assign_faculty_denied.png'), fullPage: true });
    push(
      '(a) Target user initially denied /faculty',
      deniedBeforeAssign,
      `initial=${initialUrl} url=${userPage.url()} deniedBanner=${/Access Restricted/i.test(bodyBeforeAssign)}`
    );

    // (b) R04 assigns R10 (FACULTY) in CADM-03 UI
    await adminPage.goto(
      `${BASE}/api/auth/test-session?role=college_admin&returnTo=${encodeURIComponent('/college/access/request')}`,
      { waitUntil: 'domcontentloaded', timeout: 90000 }
    );
    await adminPage.waitForTimeout(1500);
    await adminPage.fill('[data-testid="cadm03-request-subject"]', STUDENT2_ID);
    await adminPage.selectOption('[data-testid="cadm03-request-role"]', 'R10');
    await adminPage.fill('[data-testid="cadm03-request-reason"]', 'US-030 access after confirmation proof');

    const submitPromise = adminPage.waitForResponse(
      (r) => r.url().includes('/api/college/access/requests') && r.request().method() === 'POST',
      { timeout: 30000 }
    );
    await adminPage.click('[data-testid="cadm03-request-submit"]');
    const submitResp = await submitPromise;
    const submitJson = await submitResp.json().catch(() => ({}));
    requestId = submitJson?.id || null;
    await adminPage.waitForTimeout(1000);
    const uiMsg = await adminPage.locator('[data-testid="cadm03-request-success"]').innerText().catch(() => '');
    await adminPage.screenshot({ path: path.join(OUT, '02_r04_assigned_active.png'), fullPage: true });

    push(
      '(b) R04 assigns R10 -> ACTIVE + takes-effect wording',
      submitResp.ok() && submitJson?.status === 'ACTIVE' && /takes effect at next sign-in\/refresh/i.test(uiMsg),
      `http=${submitResp.status()} id=${requestId} status=${submitJson?.status} msg="${uiMsg.trim()}"`
    );

    // (c) Before refresh/sign-in, target user visits /faculty
    await userPage.goto(`${BASE}/faculty`, { waitUntil: 'load', timeout: 60000 }).catch(() => {});
    await userPage.waitForTimeout(2000);
    const bodyBeforeRefresh = await userPage.locator('body').innerText();
    const deniedBeforeRefresh =
      userPage.url().includes('/access-denied') || /Access Restricted|ERR_AUTH_SCOPE_INSUFFICIENT/i.test(bodyBeforeRefresh);
    await userPage.screenshot({ path: path.join(OUT, '03_before_refresh_faculty.png'), fullPage: true });
    push(
      '(c) Before sign-in/refresh access still absent',
      deniedBeforeRefresh,
      `url=${userPage.url()} deniedBanner=${/Access Restricted/i.test(bodyBeforeRefresh)}`
    );

    // (d) Sign out and sign back in (fresh Supabase session/token) -> check /api/auth/resolve and /faculty
    await userPage.goto(`${BASE}/student`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await userPage.waitForTimeout(1000);
    const logoutBtn = userPage.locator('[data-testid="student-secure-logout"]');
    if ((await logoutBtn.count()) > 0) {
      await logoutBtn.click();
      await userPage.waitForTimeout(2000);
    }
    await loginRealUser(userPage, s2Email, s2Pw);
    const resolveAfterSignIn = await userPage.evaluate(async () => {
      const res = await fetch('/api/auth/resolve?returnTo=%2Ffaculty', { cache: 'no-store' });
      return { status: res.status, body: await res.json().catch(() => ({})) };
    });
    await userPage.goto(`${BASE}/faculty`, { waitUntil: 'load', timeout: 60000 }).catch(() => {});
    await userPage.waitForTimeout(2000);
    const bodyAfterSignIn = await userPage.locator('body').innerText();
    const deniedAfterSignIn =
      userPage.url().includes('/access-denied') || /Access Restricted|ERR_AUTH_SCOPE_INSUFFICIENT/i.test(bodyAfterSignIn);
    await userPage.screenshot({ path: path.join(OUT, '04_after_signin_faculty.png'), fullPage: true });

    const worksAfterSignIn = !deniedAfterSignIn && resolveAfterSignIn.body?.role === 'faculty';
    push(
      '(d) After sign-in/refresh /faculty access works immediately',
      worksAfterSignIn,
      `url=${userPage.url()} deniedBanner=${/Access Restricted/i.test(bodyAfterSignIn)} resolve=${JSON.stringify(resolveAfterSignIn.body)}`
    );

    // Check DB row
    const dbCheck = await db.query(
      `SELECT ar.id, ar.status, ar.iam_assignment_id, ra.deleted_at, r.code AS iam_role
       FROM cadm03.assignment_requests ar
       LEFT JOIN iam.role_assignments ra ON ra.id = ar.iam_assignment_id
       LEFT JOIN iam.roles r ON r.id = ra.role_id
       WHERE ar.id = $1`,
      [requestId]
    );

    // Cleanup: revoke temporary R10 assignment
    let revokeJson = null;
    if (requestId) {
      revokeJson = await adminPage.evaluate(async (id) => {
        const res = await fetch(`/api/college/access/assignments/${id}/revoke`, {
          method: 'POST',
          credentials: 'include',
        });
        return { status: res.status, body: await res.json().catch(() => ({})) };
      }, requestId);
      push('Cleanup revoke R10', revokeJson.status === 200, JSON.stringify(revokeJson));
    }

    fs.writeFileSync(
      path.join(OUT, 'result.json'),
      JSON.stringify(
        {
          targetUserId: STUDENT2_ID,
          requestId,
          initialUrl,
          deniedBeforeAssign,
          deniedBeforeRefresh,
          resolveAfterSignIn,
          deniedAfterSignIn,
          worksAfterSignIn,
          dbCheck: dbCheck.rows[0] || null,
          revokeJson,
        },
        null,
        2
      )
    );
  } finally {
    await db.end();
    await ctxUser.close();
    await ctxAdmin.close();
    await browser.close();
  }

  const md = [
    '# CADM-03-US-030 Proof Pass (Access Only After Confirmation + Browser Sign-In/Refresh)',
    '',
    `- Role tested: \`R10\` (\`FACULTY\`) on \`student2\` (\`${STUDENT2_ID}\`)`,
    `- Request ID: \`${requestId || 'n/a'}\``,
    '',
    '| Check | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail).replace(/\|/g, '/')} |`),
    '',
    `Generated: ${new Date().toISOString()}`,
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  process.exit(0);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
