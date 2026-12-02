/**
 * CADM-03 Fix Pass — US-026 Required Reject Reason + Requester Detail Proof (headed):
 *   1. R04 submits an approvalRequired=true request (R36).
 *   2. Direct API negative test: empty/short reject reason returns 400 CADM03_BAD_REQUEST.
 *   3. R05 opens /college/access/approvals (headed):
 *      - Clicking Reject with empty reason shows UI validation error.
 *      - Entering custom rejection reason and clicking Reject succeeds -> REJECTED.
 *   4. R04 (requester) opens /college/access/assignments/<id> (headed) and sees the stored rejection reason.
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

const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/fix_pass/us026');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const SUBJECT_INVITEE = '2e897b80-b275-48c6-9061-0ba86ea7d154';
const REJECT_REASON = 'Missing HOD endorsement for the requested term';
fs.mkdirSync(OUT, { recursive: true });

function loadEnvFile(filePath) {
  const map = {};
  if (!fs.existsSync(filePath)) return map;
  for (const line of fs.readFileSync(filePath, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^\s*([A-Za-z0-9_]+)\s*=\s*(.*)\s*$/);
    if (m) {
      let val = m[2];
      if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) val = val.slice(1, -1);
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

async function testSession(page, role, returnTo) {
  await page.goto(`${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`, {
    waitUntil: 'domcontentloaded',
    timeout: 90000,
  });
  await page.waitForTimeout(1200);
}

async function run() {
  const envLocal = loadEnvFile(path.join(ROOT, 'frontend/.env.local'));
  const browser = await chromium.launch({ headless: false, slowMo: 120 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  const db = new pg.Client({
    host: 'aws-0-ap-south-1.pooler.supabase.com',
    port: 6543,
    user: 'postgres.azulbaxszsqxymqmlwfe',
    password: process.env.CAMPX_DB_PASSWORD || process.env.SUPABASE_PASSWORD || envLocal.CAMPX_DB_PASSWORD || envLocal.SUPABASE_PASSWORD || '',
    database: 'postgres',
    ssl: { rejectUnauthorized: false },
  });
  await db.connect();

  let reqId = null;

  try {
    // 1. R04 submits request
    await testSession(page, 'college_admin', '/college/access/request');
    const sub = await page.evaluate(async (subjectUserId) => {
      const res = await fetch('/api/college/access/requests', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          subjectUserId,
          roleCode: 'R36',
          reason: 'US-026 fix pass custom reject reason proof',
          approvalRequired: true,
          idempotencyKey: `us026-fix-${Date.now()}`,
        }),
      });
      return { status: res.status, body: await res.json().catch(() => ({})) };
    }, SUBJECT_INVITEE);
    reqId = sub.body?.id;
    push('R04 seeded AWAITING_APPROVAL request', sub.status === 201 && sub.body?.status === 'AWAITING_APPROVAL', `id=${reqId}`);

    // 2. R05 switches to approvals; negative API test for empty reason -> 400
    await testSession(page, 'principal', '/college/access/approvals');
    const emptyApiRes = await page.evaluate(async (id) => {
      const res = await fetch(`/api/college/access/requests/${id}/reject`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reason: '  ' }),
      });
      return { status: res.status, body: await res.json().catch(() => ({})) };
    }, reqId);
    push('API rejects empty reject reason (400)', emptyApiRes.status === 400 && emptyApiRes.body?.errorCode === 'CADM03_BAD_REQUEST', JSON.stringify(emptyApiRes));

    // 3. Headed UI: click Reject with blank reason -> UI error shown
    await page.waitForSelector(`[data-testid="cadm03-reject-reason-${reqId}"]`, { timeout: 25000 });
    await page.click(`[data-testid="cadm03-reject-${reqId}"]`);
    await page.waitForSelector('[data-testid="cadm03-approvals-action-error"]', { timeout: 10000 });
    const uiErrTxt = await page.locator('[data-testid="cadm03-approvals-action-error"]').innerText();
    await page.screenshot({ path: path.join(OUT, '01_blank_reason_blocked.png'), fullPage: true });
    push('UI blocks Reject without reason', /rejection reason/i.test(uiErrTxt), uiErrTxt.trim());

    // 4. Headed UI: fill custom reason & click Reject
    await page.fill(`[data-testid="cadm03-reject-reason-${reqId}"]`, REJECT_REASON);
    const rejPromise = page.waitForResponse(
      (r) => r.url().includes(`/api/college/access/requests/${reqId}/reject`) && r.request().method() === 'POST',
      { timeout: 20000 }
    );
    await page.click(`[data-testid="cadm03-reject-${reqId}"]`);
    const rejResp = await rejPromise;
    const rejJson = await rejResp.json().catch(() => ({}));
    await page.waitForTimeout(1000);
    await page.screenshot({ path: path.join(OUT, '02_r05_rejected_with_reason.png'), fullPage: true });
    push('R05 headed Reject with custom reason succeeds', rejResp.status() === 200 && rejJson?.status === 'REJECTED', JSON.stringify(rejJson));

    // 5. Verify DB decision row
    const decRes = await db.query(
      `SELECT decision, reason FROM cadm03.assignment_decisions WHERE request_id = $1 ORDER BY created_at DESC LIMIT 1`,
      [reqId]
    );
    push('DB stored exact rejection reason', decRes.rows[0]?.reason === REJECT_REASON, JSON.stringify(decRes.rows[0]));

    // 6. R04 (requester) views /college/access/assignments/<id> and sees rejection reason
    await testSession(page, 'college_admin', `/college/access/assignments/${reqId}`);
    await page.waitForSelector('[data-testid="cadm03-decision-reason"]', { timeout: 25000 });
    const shownStatus = await page.locator('[data-testid="cadm03-decision-status"]').innerText();
    const shownReason = await page.locator('[data-testid="cadm03-decision-reason"]').innerText();
    await page.screenshot({ path: path.join(OUT, '03_r04_detail_sees_reason.png'), fullPage: true });
    push(
      'Requester R04 sees rejection reason on request detail',
      shownStatus.includes('REJECTED') && shownReason.trim() === REJECT_REASON,
      `status="${shownStatus.trim()}" reason="${shownReason.trim()}"`
    );

    fs.writeFileSync(
      path.join(OUT, 'result.json'),
      JSON.stringify({ reqId, emptyApiRes, rejJson, dbDecision: decRes.rows[0], shownStatus, shownReason }, null, 2)
    );
  } finally {
    if (reqId) {
      await db.query(`DELETE FROM cadm03.status_history WHERE request_id = $1`, [reqId]).catch(() => {});
      await db.query(`DELETE FROM cadm03.assignment_decisions WHERE request_id = $1`, [reqId]).catch(() => {});
      await db.query(`DELETE FROM cadm03.assignment_requests WHERE id = $1`, [reqId]).catch(() => {});
    }
    await db.end();
    await context.close();
    await browser.close();
  }

  const md = [
    '# CADM-03-US-026 Fix Pass (Required Reject Reason + Requester Detail)',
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
