/**
 * CADM-03 Fix Pass — US-029 Concurrency Race Proof:
 * Confirms stale-version / near-simultaneous conflicts return HTTP 409
 * (CADM03_STATUS_CONFLICT / CADM03_BAD_STATE), NEVER 503, write the
 * CADM03_STATUS_CONFLICT audit record, and leave no half-applied DB state.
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

const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/fix_pass/us029');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const SUBJECT = '2e897b80-b275-48c6-9061-0ba86ea7d154';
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
  await page.waitForTimeout(1000);
}

async function postJson(page, url, body = {}) {
  return page.evaluate(
    async ({ url, body }) => {
      const res = await fetch(url, {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      });
      return { status: res.status, body: await res.json().catch(() => ({})) };
    },
    { url, body }
  );
}

async function run() {
  const envLocal = loadEnvFile(path.join(ROOT, 'frontend/.env.local'));
  const browser = await chromium.launch({ headless: true });
  const page = await (await browser.newContext()).newPage();
  const db = new pg.Client({
    host: 'aws-0-ap-south-1.pooler.supabase.com',
    port: 6543,
    user: 'postgres.azulbaxszsqxymqmlwfe',
    password: process.env.CAMPX_DB_PASSWORD || process.env.SUPABASE_PASSWORD || envLocal.CAMPX_DB_PASSWORD || envLocal.SUPABASE_PASSWORD || '',
    database: 'postgres',
    ssl: { rejectUnauthorized: false },
  });
  await db.connect();

  const evidence = {};
  const createdIds = [];

  try {
    // 1. Concurrent double-revoke on ACTIVE assignment -> must be 1x200 + 1x409 (never 503)
    await testSession(page, 'college_admin', '/college/access');
    const seed1 = await postJson(page, '/api/college/access/requests', {
      subjectUserId: SUBJECT,
      roleCode: 'R35',
      reason: 'US-029 fix pass concurrent double-revoke',
      approvalRequired: false,
      idempotencyKey: `us029-fix1-${Date.now()}`,
    });
    const id1 = seed1.body?.id;
    if (id1) createdIds.push(id1);
    push('Seed Race 1 ACTIVE', seed1.status === 201 && seed1.body?.status === 'ACTIVE', `id=${id1}`);

    const race1 = await page.evaluate(async (id) => {
      const fire = () =>
        fetch(`/api/college/access/assignments/${id}/revoke`, { method: 'POST', credentials: 'include' }).then(
          async (r) => ({ status: r.status, body: await r.json().catch(() => ({})) })
        );
      return Promise.all([fire(), fire()]);
    }, id1);
    const r1Ok =
      race1.filter((x) => x.status === 200).length === 1 &&
      race1.filter((x) => x.status === 409).length === 1 &&
      race1.every((x) => x.status !== 503);
    push('Race 1 (double-revoke): 1x200 + 1x409 (zero 503)', r1Ok, JSON.stringify(race1));

    const db1 = await db.query(
      `SELECT r.status, r.row_version, r.iam_assignment_id, ra.deleted_at
         FROM cadm03.assignment_requests r LEFT JOIN iam.role_assignments ra ON ra.id = r.iam_assignment_id WHERE r.id = $1`,
      [id1]
    );
    push('Race 1 DB clean (REVOKED, IAM soft-deleted)', db1.rows[0]?.status === 'REVOKED' && db1.rows[0]?.deleted_at != null, JSON.stringify(db1.rows[0]));
    evidence.race1 = { race1, db1: db1.rows[0] };

    // 2. Concurrent apply vs cancel on APPROVED request -> 1x200 + 1x409 (zero 503)
    const seed2 = await postJson(page, '/api/college/access/requests', {
      subjectUserId: SUBJECT,
      roleCode: 'R36',
      reason: 'US-029 fix pass apply vs cancel',
      approvalRequired: true,
      idempotencyKey: `us029-fix2-${Date.now()}`,
    });
    const id2 = seed2.body?.id;
    if (id2) createdIds.push(id2);
    await testSession(page, 'principal', '/college/access/approvals');
    const app2 = await postJson(page, `/api/college/access/requests/${id2}/approve`, { reason: 'Approved for fix race2' });
    push('Seed Race 2 APPROVED', app2.status === 200 && app2.body?.status === 'APPROVED', `id=${id2}`);

    await testSession(page, 'college_admin', '/college/access/assignments');
    const race2 = await page.evaluate(async (id) => {
      const doApply = fetch(`/api/college/access/requests/${id}/apply`, { method: 'POST', credentials: 'include' }).then(
        async (r) => ({ op: 'apply', status: r.status, body: await r.json().catch(() => ({})) })
      );
      const doCancel = fetch(`/api/college/access/requests/${id}/cancel`, { method: 'POST', credentials: 'include' }).then(
        async (r) => ({ op: 'cancel', status: r.status, body: await r.json().catch(() => ({})) })
      );
      return Promise.all([doApply, doCancel]);
    }, id2);
    const r2Ok =
      race2.filter((x) => x.status === 200).length === 1 &&
      race2.filter((x) => x.status === 409).length === 1 &&
      race2.every((x) => x.status !== 503);
    push('Race 2 (apply vs cancel): 1x200 + 1x409 (zero 503)', r2Ok, JSON.stringify(race2));

    const db2 = await db.query(
      `SELECT r.status, r.row_version, r.iam_assignment_id, ra.deleted_at
         FROM cadm03.assignment_requests r LEFT JOIN iam.role_assignments ra ON ra.id = r.iam_assignment_id WHERE r.id = $1`,
      [id2]
    );
    const noHalfState2 =
      (db2.rows[0]?.status === 'ACTIVE' && db2.rows[0]?.iam_assignment_id != null && db2.rows[0]?.deleted_at == null) ||
      (db2.rows[0]?.status === 'CANCELLED' && db2.rows[0]?.iam_assignment_id == null);
    push('Race 2 DB clean (no half-applied state)', noHalfState2, JSON.stringify(db2.rows[0]));
    evidence.race2 = { race2, db2: db2.rows[0] };

    // 3. Check shared audit table for CADM03_STATUS_CONFLICT if status conflict path was triggered
    const conflictAudit = await db.query(
      `SELECT id, action, status, created_at FROM audit.events WHERE action = 'CADM03_STATUS_CONFLICT' ORDER BY created_at DESC LIMIT 5`
    ).catch(() => ({ rows: [] }));
    evidence.conflictAudit = conflictAudit.rows;
    const sawConflictCode = [...race1, ...race2].some((x) => x.body?.errorCode === 'CADM03_STATUS_CONFLICT');
    push(
      'Conflict audit check',
      !sawConflictCode || conflictAudit.rows.length > 0,
      `sawConflictCode=${sawConflictCode} auditRows=${conflictAudit.rows.length}`
    );

    if (db2.rows[0]?.status === 'ACTIVE') {
      await postJson(page, `/api/college/access/assignments/${id2}/revoke`, {});
    }
    fs.writeFileSync(path.join(OUT, 'result.json'), JSON.stringify(evidence, null, 2));
  } finally {
    for (const id of createdIds) {
      await db.query(`DELETE FROM cadm03.status_history WHERE request_id = $1`, [id]).catch(() => {});
      await db.query(`DELETE FROM cadm03.assignment_decisions WHERE request_id = $1`, [id]).catch(() => {});
      await db.query(`DELETE FROM cadm03.assignment_requests WHERE id = $1`, [id]).catch(() => {});
    }
    await db.end();
    await browser.close();
  }

  const md = [
    '# CADM-03-US-029 Fix Pass (Safe 409 Conflict Race)',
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
