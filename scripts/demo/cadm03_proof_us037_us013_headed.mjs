/**
 * CADM-03-US-037 & US-013 — Headed proof pass:
 *   - US-037: Registrar (R31) revokes ONLY assignments made under own delegation;
 *             assignment made by R04 (not under R31 delegation) must be refused (403).
 *   - US-013: Open /college/access/assignments/<id> and record what assignment detail + history UI shows.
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

const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/proof_pass/us037_us013');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const SUBJECT_OWN = '2e897b80-b275-48c6-9061-0ba86ea7d154';
const SUBJECT_OTHER = '6757de28-ae2d-46bb-9e07-9d0e26fd818f';
const REGISTRAR_ID = 'c31a0000-0000-4000-8000-000000000031';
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

async function postJson(page, url, body = {}) {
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
  const browser = await chromium.launch({ headless: false, slowMo: 130 });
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

  let delId = null;
  let reqOther = null;
  let reqOwn = null;

  try {
    // 1. Setup as R04: clear any active delegation for R31, issue fresh ['R39'] delegation, and create R04 assignment
    await testSession(page, 'college_admin', '/college/access/delegations');
    const existingDels = await page.evaluate(async () => {
      const r = await fetch('/api/college/access?view=delegations', { credentials: 'include' });
      const b = await r.json().catch(() => ({}));
      return Array.isArray(b.items) ? b.items : [];
    });
    for (const d of existingDels) {
      if (String(d.status).toUpperCase() === 'ACTIVE' && d.id) {
        await postJson(page, `/api/college/access/delegations/${d.id}/revoke`);
      }
    }

    const delRes = await postJson(page, '/api/college/access/delegations', {
      delegateUserId: REGISTRAR_ID,
      roleSubset: ['R39'],
    });
    delId = delRes.body?.id;
    push('Setup: R04 issues R39 delegation to R31', delRes.status === 201 && !!delId, `delId=${delId}`);

    const otherRes = await postJson(page, '/api/college/access/requests', {
      subjectUserId: SUBJECT_OTHER,
      roleCode: 'R39',
      reason: 'US-037 assignment made by R04 (outside R31 delegation)',
      approvalRequired: false,
      idempotencyKey: `us037-other-${Date.now()}`,
    });
    reqOther = otherRes.body?.id;
    push('Setup: R04 creates ACTIVE assignment reqOther', otherRes.status === 201 && otherRes.body?.status === 'ACTIVE', `reqOther=${reqOther}`);

    // 2. As R31 Registrar: create own-delegation ACTIVE assignment reqOwn
    await testSession(page, 'registrar', '/college/access/request');
    const ownRes = await postJson(page, '/api/college/access/requests', {
      subjectUserId: SUBJECT_OWN,
      roleCode: 'R39',
      reason: 'US-037 assignment made by R31 under own delegation',
      approvalRequired: false,
      idempotencyKey: `us037-own-${Date.now()}`,
    });
    reqOwn = ownRes.body?.id;
    push('R31 creates ACTIVE assignment reqOwn under own delegation', ownRes.status === 201 && ownRes.body?.status === 'ACTIVE', `reqOwn=${reqOwn}`);

    // 3. Headed as R31 on /college/access/assignments
    await page.goto(`${BASE}/college/access/assignments`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await page.waitForSelector(`[data-testid="cadm03-revoke-${reqOther}"]`, { timeout: 20000 });
    await shot(page, '01_r31_assignments_before_revoke');

    // 3a. R31 clicks Revoke on reqOther (made by R04) -> must be REFUSED (403)
    const refusePromise = page.waitForResponse(
      (r) => r.url().includes(`/api/college/access/assignments/${reqOther}/revoke`) && r.request().method() === 'POST',
      { timeout: 20000 }
    );
    await page.click(`[data-testid="cadm03-revoke-${reqOther}"]`);
    const refuseResp = await refusePromise;
    const refuseJson = await refuseResp.json().catch(() => ({}));
    await page.waitForTimeout(800);
    await shot(page, '02_r31_revoke_other_refused');
    push(
      'US-037 R31 revoke of R04 assignment REFUSED',
      refuseResp.status() === 403,
      `http=${refuseResp.status()} code=${refuseJson?.errorCode} detail="${refuseJson?.detail}"`
    );

    // 3b. R31 clicks Revoke on reqOwn (made under own delegation) -> must SUCCEED (200 REVOKED)
    const allowPromise = page.waitForResponse(
      (r) => r.url().includes(`/api/college/access/assignments/${reqOwn}/revoke`) && r.request().method() === 'POST',
      { timeout: 20000 }
    );
    await page.click(`[data-testid="cadm03-revoke-${reqOwn}"]`);
    const allowResp = await allowPromise;
    const allowJson = await allowResp.json().catch(() => ({}));
    await page.waitForTimeout(1000);
    await shot(page, '03_r31_revoke_own_succeeded');
    push(
      'US-037 R31 revoke of own-delegation assignment SUCCEEDS',
      allowResp.status() === 200 && allowJson?.status === 'REVOKED',
      `http=${allowResp.status()} status=${allowJson?.status}`
    );

    // 4. US-013: Open assignment detail page for reqOwn (which transitioned SUBMITTED -> VALIDATED -> APPROVED -> APPLYING -> ACTIVE -> REVOKED)
    await testSession(page, 'college_admin', `/college/access/assignments/${reqOwn}`);
    await page.waitForSelector('[data-testid="cadm03-assignment-detail"]', { timeout: 20000 });
    await page.waitForTimeout(1000);
    const detailText = await page.locator('[data-testid="cadm03-assignment-detail"]').innerText();
    const historyUiText = await page.locator('[data-testid="cadm03-assignment-history"]').innerText().catch(() => '');
    const apiDetail = await page.evaluate(async (id) => {
      const r = await fetch(`/api/college/access?view=detail&assignmentId=${id}`, { credentials: 'include' });
      return { status: r.status, body: await r.json().catch(() => ({})) };
    }, reqOwn);
    await shot(page, '04_us013_assignment_detail_history');

    const dbHist = await db.query(
      `SELECT from_status, to_status, actor_user_id, note, created_at FROM cadm03.status_history WHERE request_id = $1 ORDER BY created_at ASC`,
      [reqOwn]
    );
    push(
      'US-013 detail API returns history vs UI display recorded',
      Array.isArray(apiDetail.body?.item?.history) && apiDetail.body.item.history.length >= 4,
      `apiHistoryRows=${apiDetail.body?.item?.history?.length || 0} uiHistoryText="${historyUiText.trim()}"`
    );

    // Cleanup: R04 revokes reqOther and revokes delegation
    await postJson(page, `/api/college/access/assignments/${reqOther}/revoke`);
    if (delId) await postJson(page, `/api/college/access/delegations/${delId}/revoke`);

    fs.writeFileSync(
      path.join(OUT, 'result.json'),
      JSON.stringify(
        {
          delId,
          reqOther,
          reqOwn,
          refuseResp: { status: refuseResp.status(), body: refuseJson },
          allowResp: { status: allowResp.status(), body: allowJson },
          historyUiText: historyUiText.trim(),
          detailText: detailText.replace(/\s+/g, ' ').trim(),
          apiHistoryCount: apiDetail.body?.item?.history?.length || 0,
          apiHistory: apiDetail.body?.item?.history || [],
          dbHistory: dbHist.rows,
        },
        null,
        2
      )
    );
  } finally {
    await db.end();
    await context.close();
    await browser.close();
  }

  const md = [
    '# CADM-03-US-037 & US-013 Proof Pass',
    '',
    `- Delegation ID: \`${delId}\``,
    `- R04 assignment (other): \`${reqOther}\``,
    `- R31 assignment (own delegation): \`${reqOwn}\``,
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
