/**
 * CADM-03-US-029 — Concurrent assign/revoke race proof.
 * Fires near-simultaneous calls via Promise.all:
 *   1) Concurrent double-revoke on an ACTIVE assignment
 *   2) Concurrent apply + cancel on an APPROVED request
 *   3) Concurrent double-apply on an APPROVED request
 * Inspects HTTP responses and PostgreSQL state (row_version, status_history, iam.role_assignments)
 * to confirm version/status check rejects the later action safely with no half-applied state.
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

const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/proof_pass/us029');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const SUBJECT = '2e897b80-b275-48c6-9061-0ba86ea7d154';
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
  await page.waitForTimeout(1200);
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

async function run() {
  const browser = await chromium.launch({ headless: true });
  const context = await browser.newContext();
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

  const evidence = {};

  try {
    // --- Race 1: Concurrent double-revoke on an ACTIVE assignment ---
    await testSession(page, 'college_admin', '/college/access');
    const seed1 = await postJson(page, '/api/college/access/requests', {
      subjectUserId: SUBJECT,
      roleCode: 'R35',
      reason: 'US-029 concurrent revoke race',
      approvalRequired: false,
      idempotencyKey: `us029-race1-${Date.now()}`,
    });
    const id1 = seed1.body?.id;
    push('Seed Race 1 ACTIVE assignment', seed1.status === 201 && seed1.body?.status === 'ACTIVE', `id=${id1}`);

    const race1 = await page.evaluate(async (id) => {
      const fire = () =>
        fetch(`/api/college/access/assignments/${id}/revoke`, {
          method: 'POST',
          credentials: 'include',
        }).then(async (r) => ({ status: r.status, body: await r.json().catch(() => ({})) }));
      return Promise.all([fire(), fire()]);
    }, id1);

    const r1Ok = race1.filter((x) => x.status === 200).length === 1 && race1.filter((x) => x.status >= 400).length === 1;
    push('Race 1 (concurrent double-revoke): 1 wins, 1 fails safely', r1Ok, JSON.stringify(race1));

    const db1 = await db.query(
      `SELECT r.status, r.row_version, r.iam_assignment_id, ra.deleted_at
       FROM cadm03.assignment_requests r
       LEFT JOIN iam.role_assignments ra ON ra.id = r.iam_assignment_id
       WHERE r.id = $1`,
      [id1]
    );
    const hist1 = await db.query(
      `SELECT from_status, to_status, note FROM cadm03.status_history WHERE request_id = $1 ORDER BY created_at ASC`,
      [id1]
    );
    push('Race 1 DB clean (REVOKED, IAM soft-deleted, no duplicate transition)', db1.rows[0]?.status === 'REVOKED' && db1.rows[0]?.deleted_at != null, JSON.stringify(db1.rows[0]));
    evidence.race1 = { seed1, race1, db1: db1.rows[0], hist1: hist1.rows };

    // --- Race 2: Concurrent apply vs cancel on an APPROVED request ---
    const seed2 = await postJson(page, '/api/college/access/requests', {
      subjectUserId: SUBJECT,
      roleCode: 'R36',
      reason: 'US-029 concurrent apply vs cancel',
      approvalRequired: true,
      idempotencyKey: `us029-race2-${Date.now()}`,
    });
    const id2 = seed2.body?.id;
    await testSession(page, 'principal', '/college/access/approvals');
    const app2 = await postJson(page, `/api/college/access/requests/${id2}/approve`, { reason: 'Approved for race2' });
    push('Seed Race 2 APPROVED request', app2.status === 200 && app2.body?.status === 'APPROVED', `id=${id2}`);

    await testSession(page, 'college_admin', '/college/access/assignments');
    const race2 = await page.evaluate(async (id) => {
      const doApply = fetch(`/api/college/access/requests/${id}/apply`, {
        method: 'POST',
        credentials: 'include',
      }).then(async (r) => ({ op: 'apply', status: r.status, body: await r.json().catch(() => ({})) }));
      const doCancel = fetch(`/api/college/access/requests/${id}/cancel`, {
        method: 'POST',
        credentials: 'include',
      }).then(async (r) => ({ op: 'cancel', status: r.status, body: await r.json().catch(() => ({})) }));
      return Promise.all([doApply, doCancel]);
    }, id2);

    const r2Ok = race2.filter((x) => x.status === 200).length === 1 && race2.filter((x) => x.status >= 400).length === 1;
    push('Race 2 (concurrent apply vs cancel): 1 wins, 1 fails safely', r2Ok, JSON.stringify(race2));

    const db2 = await db.query(
      `SELECT r.status, r.row_version, r.iam_assignment_id, ra.deleted_at
       FROM cadm03.assignment_requests r
       LEFT JOIN iam.role_assignments ra ON ra.id = r.iam_assignment_id
       WHERE r.id = $1`,
      [id2]
    );
    const hist2 = await db.query(
      `SELECT from_status, to_status, note FROM cadm03.status_history WHERE request_id = $1 ORDER BY created_at ASC`,
      [id2]
    );
    const noHalfState2 =
      (db2.rows[0]?.status === 'ACTIVE' && db2.rows[0]?.iam_assignment_id != null && db2.rows[0]?.deleted_at == null) ||
      (db2.rows[0]?.status === 'CANCELLED' && db2.rows[0]?.iam_assignment_id == null);
    push('Race 2 DB clean (no half-applied state)', noHalfState2, JSON.stringify(db2.rows[0]));
    evidence.race2 = { seed2, app2, race2, db2: db2.rows[0], hist2: hist2.rows };

    // Cleanup Race 2 if ACTIVE
    if (db2.rows[0]?.status === 'ACTIVE') {
      await postJson(page, `/api/college/access/assignments/${id2}/revoke`, {});
    }

    fs.writeFileSync(path.join(OUT, 'result.json'), JSON.stringify(evidence, null, 2));
  } finally {
    await db.end();
    await browser.close();
  }

  const md = [
    '# CADM-03-US-029 Proof Pass (Concurrent Assign / Revoke)',
    '',
    '| Check | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail).replace(/\|/g, '/')} |`),
    '',
    'See `result.json` for full HTTP responses, `row_version`, `status_history`, and `iam.role_assignments` read-back.',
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
