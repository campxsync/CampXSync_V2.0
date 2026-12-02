/**
 * CADM-03-US-025 & US-026 — Principal (R05) approval queue (headed proof pass).
 * - R04 submits approvalRequired=true requests: Req A (approve), Req B (reject), Req C (target=R05 SoD test).
 * - Confirms R04 requester cannot approve own request (403).
 * - R05 opens /college/access/approvals in headed browser:
 *   - Approving Req C where R05 is target fails (409 CADM03_SOD_VIOLATION).
 *   - Approving Req A succeeds -> APPROVED; R04 applies -> ACTIVE -> revokes (cleanup).
 *   - Rejecting Req B succeeds -> REJECTED with reason stored in cadm03.assignment_decisions.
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

const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/proof_pass/us025_us026');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const SUBJECT_INVITEE = '2e897b80-b275-48c6-9061-0ba86ea7d154';
const PRINCIPAL_ID = 'c05a0000-0000-4000-8000-000000000005';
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

async function postJson(page, url, body) {
  return page.evaluate(async ({ url, body }) => {
    const res = await fetch(url, {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    return { status: res.status, body: await res.json().catch(() => ({})) };
  }, { url, body });
}

async function shot(page, name) {
  const file = path.join(OUT, `${name}.png`);
  await page.screenshot({ path: file, fullPage: true });
  return file;
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 150 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();

  const db = new pg.Client({
    host: 'aws-0-ap-south-1.pooler.supabase.com',
    port: 6543,
    user: 'postgres.azulbaxszsqxymqmlwfe',
    password: process.env.CAMPX_DB_PASSWORD || process.env.SUPABASE_PASSWORD || '',
    database: 'postgres',
    ssl: { rejectUnauthorized: false },
  });
  await db.connect();

  let reqA = null;
  let reqB = null;
  let reqC = null;

  try {
    // 1. R04 creates 3 approval-required requests
    await testSession(page, 'college_admin', '/college/access/request');

    const resA = await postJson(page, '/api/college/access/requests', {
      subjectUserId: SUBJECT_INVITEE,
      roleCode: 'R35',
      reason: 'US-025 Principal approve proof',
      approvalRequired: true,
      idempotencyKey: `us025-approve-${Date.now()}`,
    });
    reqA = resA.body?.id;
    push('Seed Req A (R35 AWAITING_APPROVAL)', resA.status === 201 && resA.body?.status === 'AWAITING_APPROVAL', `id=${reqA} status=${resA.body?.status}`);

    const resB = await postJson(page, '/api/college/access/requests', {
      subjectUserId: SUBJECT_INVITEE,
      roleCode: 'R36',
      reason: 'US-026 Principal reject proof',
      approvalRequired: true,
      idempotencyKey: `us026-reject-${Date.now()}`,
    });
    reqB = resB.body?.id;
    push('Seed Req B (R36 AWAITING_APPROVAL)', resB.status === 201 && resB.body?.status === 'AWAITING_APPROVAL', `id=${reqB} status=${resB.body?.status}`);

    const resC = await postJson(page, '/api/college/access/requests', {
      subjectUserId: PRINCIPAL_ID,
      roleCode: 'R33',
      reason: 'US-025 SoD approver!=target proof',
      approvalRequired: true,
      idempotencyKey: `us025-sod-target-${Date.now()}`,
    });
    reqC = resC.body?.id;
    push('Seed Req C (target=R05 SoD test)', resC.status === 201 && resC.body?.status === 'AWAITING_APPROVAL', `id=${reqC} status=${resC.body?.status}`);

    // 2. Requester (R04) cannot approve own request
    const r04SelfApprove = await postJson(page, `/api/college/access/requests/${reqA}/approve`, { reason: 'self approve attempt' });
    push('Requester R04 cannot approve own request', r04SelfApprove.status === 403, `http=${r04SelfApprove.status} code=${r04SelfApprove.body?.errorCode}`);

    // 3. R05 Principal opens /college/access/approvals (headed)
    await testSession(page, 'principal', '/college/access/approvals');
    await page.waitForSelector(`[data-testid="cadm03-approve-${reqA}"]`, { timeout: 20000 });
    await shot(page, '01_r05_approval_queue');

    // 3a. SoD: R05 tries to approve Req C where R05 is the target -> must be refused (409 CADM03_SOD_VIOLATION)
    const sodPromise = page.waitForResponse(
      (r) => r.url().includes(`/api/college/access/requests/${reqC}/approve`) && r.request().method() === 'POST',
      { timeout: 20000 }
    );
    await page.click(`[data-testid="cadm03-approve-${reqC}"]`);
    const sodResp = await sodPromise;
    const sodJson = await sodResp.json().catch(() => ({}));
    await page.waitForTimeout(800);
    await shot(page, '02_r05_sod_target_refused');
    push(
      'R05 approver==target refused (SoD)',
      sodResp.status() === 409 && sodJson?.errorCode === 'CADM03_SOD_VIOLATION',
      `http=${sodResp.status()} code=${sodJson?.errorCode} detail="${sodJson?.detail}"`
    );

    // 3b. US-025: R05 clicks Approve on Req A
    const approvePromise = page.waitForResponse(
      (r) => r.url().includes(`/api/college/access/requests/${reqA}/approve`) && r.request().method() === 'POST',
      { timeout: 20000 }
    );
    await page.click(`[data-testid="cadm03-approve-${reqA}"]`);
    const approveResp = await approvePromise;
    const approveJson = await approveResp.json().catch(() => ({}));
    await page.waitForTimeout(1000);
    await shot(page, '03_r05_after_approve');
    push(
      'US-025 R05 headed Approve',
      approveResp.status() === 200 && approveJson?.status === 'APPROVED',
      `http=${approveResp.status()} status=${approveJson?.status}`
    );

    // 3c. US-026: R05 clicks Reject on Req B
    const rejectPromise = page.waitForResponse(
      (r) => r.url().includes(`/api/college/access/requests/${reqB}/reject`) && r.request().method() === 'POST',
      { timeout: 20000 }
    );
    await page.click(`[data-testid="cadm03-reject-${reqB}"]`);
    const rejectResp = await rejectPromise;
    const rejectJson = await rejectResp.json().catch(() => ({}));
    await page.waitForTimeout(1000);
    await shot(page, '04_r05_after_reject');
    push(
      'US-026 R05 headed Reject with reason',
      rejectResp.status() === 200 && rejectJson?.status === 'REJECTED',
      `http=${rejectResp.status()} status=${rejectJson?.status}`
    );

    // 4. R04 views assignments, applies Req A -> ACTIVE, then revokes Req A & cancels Req C
    await testSession(page, 'college_admin', '/college/access/assignments');
    await page.waitForTimeout(1200);
    await shot(page, '05_r04_assignments_after_decisions');

    const applyRes = await postJson(page, `/api/college/access/requests/${reqA}/apply`, {});
    push('R04 applies approved Req A', applyRes.status === 200 && applyRes.body?.status === 'ACTIVE', `http=${applyRes.status} status=${applyRes.body?.status}`);

    // Verify DB decisions & statuses
    const decRes = await db.query(
      `SELECT d.request_id, d.decider_user_id, d.decision, d.reason, r.status
       FROM cadm03.assignment_decisions d
       JOIN cadm03.assignment_requests r ON r.id = d.request_id
       WHERE d.request_id IN ($1, $2)
       ORDER BY d.created_at ASC`,
      [reqA, reqB]
    );
    push('DB decisions recorded', decRes.rows.length === 2, JSON.stringify(decRes.rows));

    // Cleanup Req A (revoke) and Req C (cancel)
    await postJson(page, `/api/college/access/assignments/${reqA}/revoke`, {});
    await postJson(page, `/api/college/access/requests/${reqC}/cancel`, {});

    fs.writeFileSync(
      path.join(OUT, 'result.json'),
      JSON.stringify({ reqA, reqB, reqC, approveJson, rejectJson, sodJson, applyRes, decisions: decRes.rows }, null, 2)
    );
  } finally {
    await db.end();
    await context.close();
    await browser.close();
  }

  const md = [
    '# CADM-03-US-025 & US-026 Proof Pass (Principal Approval Queue)',
    '',
    `- Req A (Approved): \`${reqA}\``,
    `- Req B (Rejected): \`${reqB}\``,
    `- Req C (SoD approver=target refused): \`${reqC}\``,
    '',
    '| Check | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail).replace(/\|/g, '/')} |`),
    '',
    'Note: UI `/college/access/approvals` Reject button submits fixed `reason: "Rejected"` (no custom reason input field in UI).',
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
