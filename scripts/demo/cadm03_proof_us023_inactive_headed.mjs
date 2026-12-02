/**
 * CADM-03-US-023 — Request a role for a not-yet-active account (headed proof pass).
 * Uses CADM-02 invite flow (without CADM-03 creating/activating accounts),
 * submits a role request in CADM-03 UI as R04 College Admin, and checks effective access + DB.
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

const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/proof_pass/us023');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
}

async function testSession(page, role, returnTo) {
  await page.goto(
    `${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`,
    { waitUntil: 'domcontentloaded', timeout: 90000 }
  );
  await page.waitForTimeout(1500);
}

async function shot(page, name) {
  const file = path.join(OUT, `${name}.png`);
  await page.screenshot({ path: file, fullPage: true });
  return file;
}

async function run() {
  const ts = Date.now();
  const inviteEmail = `cadm03.us023.${ts}@demo.campxsync.test`;
  const browser = await chromium.launch({ headless: false, slowMo: 120 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();

  let invitedUserId = null;
  let requestId = null;
  let uiRequestMessage = '';
  let uiEffectiveText = '';

  const db = new pg.Client({
    host: 'aws-0-ap-south-1.pooler.supabase.com',
    port: 6543,
    user: 'postgres.azulbaxszsqxymqmlwfe',
    password: process.env.CAMPX_DB_PASSWORD || process.env.SUPABASE_PASSWORD || '',
    database: 'postgres',
    ssl: { rejectUnauthorized: false },
  });
  await db.connect();

  try {
    // 1. R04 invites a new user via CADM-02 /college/users/invite (headed UI)
    await testSession(page, 'college_admin', '/college/users/invite');
    await page.waitForSelector('[data-testid="cadm02-invite-name"]', { timeout: 30000 });
    await page.fill('[data-testid="cadm02-invite-name"]', 'CADM03 US023 Invitee');
    await page.fill('[data-testid="cadm02-invite-email"]', inviteEmail);
    const submitInviteResPromise = page.waitForResponse(
      (r) => r.url().includes('/api/college/users') && r.request().method() === 'POST',
      { timeout: 30000 }
    );
    await page.click('[data-testid="cadm02-invite-submit"]');
    const inviteRes = await submitInviteResPromise;
    const inviteBody = await inviteRes.json().catch(() => ({}));
    invitedUserId = inviteBody?.profile?.id || inviteBody?.userId || inviteBody?.id || null;
    if (!invitedUserId) {
      const q = await db.query(
        'SELECT id FROM iam.user_profiles WHERE lower(email) = lower($1) AND deleted_at IS NULL LIMIT 1',
        [inviteEmail]
      );
      invitedUserId = q.rows[0]?.id || null;
    }
    await page.waitForTimeout(1000);
    await shot(page, '01_cadm02_invite');
    push('CADM-02 invite created profile', inviteRes.ok() && !!invitedUserId, `http=${inviteRes.status()} userId=${invitedUserId}`);

    // Verify in DB: no auth.users row (not active in Supabase Auth) and profile status
    const preDb = await db.query(
      `SELECT up.id, up.status AS profile_status, au.id AS auth_id, au.email_confirmed_at, au.last_sign_in_at
       FROM iam.user_profiles up
       LEFT JOIN auth.users au ON au.id = up.id
       WHERE up.id = $1`,
      [invitedUserId]
    );
    const preRow = preDb.rows[0] || {};
    push(
      'Invited account not active in Auth',
      preRow.auth_id == null || preRow.email_confirmed_at == null,
      `profile_status=${preRow.profile_status} auth_id=${preRow.auth_id}`
    );

    // Note: CADM-02 invite creates iam.user_profiles with status='ACTIVE' and preferences.cadm02Invite=true,
    // while auth_id is null (account not yet active in Supabase Auth). We preserve CADM-02's exact row.

    // 2. R04 opens CADM-03 /college/access/request?targetUserId=... and submits in headed UI
    await page.goto(`${BASE}/college/access/request?targetUserId=${encodeURIComponent(invitedUserId)}`, {
      waitUntil: 'domcontentloaded',
      timeout: 60000,
    });
    await page.waitForSelector('[data-testid="cadm03-request-role"]', { timeout: 45000 });
    await page.waitForTimeout(800);
    await page.selectOption('[data-testid="cadm03-request-role"]', 'R34');
    await page.fill('[data-testid="cadm03-request-reason"]', 'US-023 pre-activation role request proof');

    const reqResPromise = page.waitForResponse(
      (r) => r.url().includes('/api/college/access/requests') && r.request().method() === 'POST',
      { timeout: 30000 }
    );
    await page.click('[data-testid="cadm03-request-submit"]');
    const reqRes = await reqResPromise;
    const reqBody = await reqRes.json().catch(() => ({}));
    requestId = reqBody?.id || null;
    await page.waitForTimeout(1000);

    const msgLoc = page.locator('[data-testid="cadm03-request-success"], [data-testid="cadm03-request-error"]');
    uiRequestMessage = (await msgLoc.allInnerTexts()).join(' | ').trim();
    await shot(page, '02_cadm03_request_submitted');

    push(
      'CADM-03 request allowed for not-yet-active account',
      reqRes.ok() && !!requestId,
      `http=${reqRes.status()} status=${reqBody?.status} ui="${uiRequestMessage}"`
    );

    const hasWaitsForActivationCopy = /waits for account activation/i.test(uiRequestMessage);
    push(
      'AC(1) UI wording "waits for account activation"',
      hasWaitsForActivationCopy,
      `actual_ui_message="${uiRequestMessage}" (expected "waits for account activation" if AC met)`
    );

    // 3. Check CADM-03 effective access UI & DB state
    await page.goto(`${BASE}/college/access/effective?subjectUserId=${encodeURIComponent(invitedUserId)}`, {
      waitUntil: 'domcontentloaded',
      timeout: 60000,
    });
    await page.waitForTimeout(1500);
    uiEffectiveText = (await page.locator('[data-testid="cadm03-effective-access"]').innerText()).replace(/\s+/g, ' ').trim();
    await shot(page, '03_cadm03_effective_access');

    const postDb = await db.query(
      `SELECT up.status AS profile_status, au.id AS auth_id,
              ar.id AS req_id, ar.status AS req_status, ar.iam_assignment_id,
              ra.id AS iam_id, ra.deleted_at
       FROM iam.user_profiles up
       LEFT JOIN auth.users au ON au.id = up.id
       LEFT JOIN cadm03.assignment_requests ar ON ar.id = $2
       LEFT JOIN iam.role_assignments ra ON ra.id = ar.iam_assignment_id
       WHERE up.id = $1`,
      [invitedUserId, requestId]
    );
    const postRow = postDb.rows[0] || {};
    push(
      'CADM-03 did NOT activate or create Auth user',
      postRow.auth_id == null,
      `profile_status=${postRow.profile_status} auth_id=${postRow.auth_id} req_status=${postRow.req_status}`
    );

    // Cleanup: revoke CADM-03 request if active, soft-delete synthetic test profile
    if (requestId && postRow.req_status === 'ACTIVE') {
      await page.evaluate(async (id) => {
        await fetch(`/api/college/access/assignments/${id}/revoke`, { method: 'POST', credentials: 'include' });
      }, requestId);
    }
    await db.query(`UPDATE iam.user_profiles SET deleted_at = now() WHERE id = $1`, [invitedUserId]);
    fs.writeFileSync(
      path.join(OUT, 'result.json'),
      JSON.stringify({ inviteEmail, invitedUserId, requestId, reqBody, uiRequestMessage, uiEffectiveText, postRow }, null, 2)
    );
  } finally {
    await db.end();
    await context.close();
    await browser.close();
  }

  const md = [
    '# CADM-03-US-023 Proof Pass (Request role for not-yet-active account)',
    '',
    `- Invited test account: \`${inviteEmail}\` (\`${invitedUserId || 'n/a'}\`)`,
    `- Request ID: \`${requestId || 'n/a'}\``,
    `- UI message observed: \`${uiRequestMessage}\``,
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
