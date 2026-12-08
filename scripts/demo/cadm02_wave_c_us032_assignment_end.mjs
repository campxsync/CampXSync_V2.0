/**
 * CADM-02 Wave C — US-032 synthetic assignment soft-end (DEV only).
 * Soft-ends ONE COLLEGE_ADMIN assignment for ba77…; peer campxsync unchanged; restores exactly.
 */
import fs from 'fs';
import path from 'path';
import crypto from 'crypto';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';
import { createClient } from '@supabase/supabase-js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/wave_c/us032');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const CADM02 = process.env.CAMPX_CADM02_BASE || 'http://127.0.0.1:8108';
const TENANT = 'a0000000-0000-0000-0000-000000000001';
const COLLEGE = 'a0000000-0000-0000-0000-000000000002';
const SYNTH = {
  userId: 'ba77b8f7-ab32-46bd-85d2-5aade3526880',
  assignmentId: 'a0000000-0000-0000-0000-000000000003',
  role: 'COLLEGE_ADMIN',
};
const PEER = {
  userId: '70a8ffae-b5ad-4c61-a401-16f220893df4',
  role: 'COLLEGE_ADMIN',
};

fs.mkdirSync(OUT, { recursive: true });
fs.mkdirSync(path.join(OUT, 'video'), { recursive: true });

function loadEnvFile(p) {
  if (!fs.existsSync(p)) return;
  for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (!m || process.env[m[1]]) continue;
    let v = m[2];
    if ((v.startsWith('"') && v.endsWith('"')) || (v.startsWith("'") && v.endsWith("'"))) v = v.slice(1, -1);
    process.env[m[1]] = v;
  }
}
loadEnvFile(path.join(ROOT, '.env.local'));
loadEnvFile(path.join(ROOT, 'frontend', '.env.local'));

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok: !!ok, detail: String(detail).slice(0, 400) });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${String(detail).slice(0, 200)}`);
}

function secret() {
  const s = process.env.CAMPX_INTERNAL_SECRET || process.env.CAMPX_GATEWAY_HMAC_SECRET;
  if (!s) throw new Error('CAMPX_INTERNAL_SECRET missing');
  return s;
}

function supabaseAdmin() {
  const url = process.env.NEXT_PUBLIC_SUPABASE_URL || process.env.SUPABASE_URL;
  const key = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!url || !key) throw new Error('Supabase admin URL/service role missing');
  return createClient(url, key, { auth: { persistSession: false, autoRefreshToken: false } });
}

async function sql(query) {
  const sb = supabaseAdmin();
  const { data, error } = await sb.rpc('exec_sql', { query }).catch(() => ({ data: null, error: { message: 'no rpc' } }));
  if (!error && data != null) return data;
  // Fallback: use PostgREST-less raw via fetch to postgres REST is unavailable; use service SQL through management is not here.
  // Direct: use fetch to Supabase SQL via undocumented — instead use pg through env if available.
  throw new Error(error?.message || 'sql rpc unavailable');
}

async function httpJson(url, opts = {}) {
  const ctrl = new AbortController();
  const t = setTimeout(() => ctrl.abort(), 45000);
  try {
    const res = await fetch(url, { ...opts, signal: ctrl.signal });
    const text = await res.text();
    let json = null;
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
    return { status: res.status, text: text.slice(0, 1200), json };
  } finally {
    clearTimeout(t);
  }
}

async function cadm02InviteAudit(userId, role) {
  const method = 'POST';
  const urlPath = '/api/v1/cadm/02/invite/audit-sequence';
  const bodyObj = { idempotencyKey: `us032-${userId.slice(0, 8)}-${Date.now()}` };
  const body = Buffer.from(JSON.stringify(bodyObj), 'utf8');
  const bodySha = crypto.createHash('sha256').update(body).digest('hex');
  const timestamp = String(Date.now());
  const canonical = `${timestamp}:${method}:${urlPath}:${userId}:${TENANT}:${bodySha}`;
  const signature = crypto.createHmac('sha256', secret()).update(canonical, 'utf8').digest('hex');
  return httpJson(`${CADM02}${urlPath}`, {
    method,
    headers: {
      Accept: 'application/json',
      'Content-Type': 'application/json',
      'X-User-Id': userId,
      'X-Tenant-Id': TENANT,
      'X-User-Role': role,
      'X-College-Id': COLLEGE,
      'X-Gateway-Timestamp': timestamp,
      'X-Gateway-Signature': signature,
    },
    body,
  });
}

async function fetchAssignmentViaRest() {
  // Use service role REST on a view is not available; use SQL through supabase-js from a small node-pg if present.
  const pg = await import('pg').catch(() => null);
  if (!pg) return null;
  const { Client } = pg;
  const client = new Client({
    connectionString: process.env.DATABASE_URL || process.env.SUPABASE_DB_URL,
    ssl: { rejectUnauthorized: false },
  });
  await client.connect();
  return client;
}

async function withPg(fn) {
  const url =
    process.env.DATABASE_URL ||
    process.env.SUPABASE_DB_URL ||
    process.env.CAMPX_DATABASE_URL;
  if (!url) {
    // Build from pieces if present
    const host = process.env.CAMPX_DB_HOST;
    const pass = process.env.CAMPX_DB_PASSWORD;
    const user = process.env.CAMPX_DB_USER || 'postgres';
    const db = process.env.CAMPX_DB_NAME || 'postgres';
    if (!host || !pass) throw new Error('No DATABASE_URL / CAMPX_DB_* for assignment SQL');
    const built = `postgresql://${user}:${encodeURIComponent(pass)}@${host}:5432/${db}`;
    const { Client } = await import('pg');
    const client = new Client({ connectionString: built, ssl: { rejectUnauthorized: false } });
    await client.connect();
    try {
      return await fn(client);
    } finally {
      await client.end();
    }
  }
  const { Client } = await import('pg');
  const client = new Client({ connectionString: url, ssl: { rejectUnauthorized: false } });
  await client.connect();
  try {
    return await fn(client);
  } finally {
    await client.end();
  }
}

async function snapshotAssignment(client) {
  const r = await client.query(
    `SELECT id::text, user_id::text, tenant_id::text, college_id::text, role_id::text,
            valid_from::text, valid_to::text, deleted_at::text, row_version,
            created_at::text, updated_at::text
     FROM iam.role_assignments WHERE id = $1`,
    [SYNTH.assignmentId]
  );
  return r.rows[0] || null;
}

async function hasManage(client, userId) {
  await client.query('BEGIN');
  try {
    await client.query('SET LOCAL ROLE authenticated');
    await client.query(`SELECT set_config('request.jwt.claims', $1, true)`, [
      JSON.stringify({
        sub: userId,
        tenant_id: TENANT,
        user_role: 'COLLEGE_ADMIN',
        role: 'authenticated',
      }),
    ]);
    const r = await client.query(`SELECT iam.has_permission('cadm02.users.manage') AS ok`);
    await client.query('ROLLBACK');
    return !!r.rows[0]?.ok;
  } catch (e) {
    await client.query('ROLLBACK').catch(() => {});
    throw e;
  }
}

async function softEnd(client) {
  // valid_to yesterday — both grant_scopes (>= current_date) and Java (> now()) refuse
  const r = await client.query(
    `UPDATE iam.role_assignments
     SET valid_to = (CURRENT_DATE - INTERVAL '1 day')::date,
         updated_at = now()
     WHERE id = $1 AND user_id = $2 AND tenant_id = $3 AND college_id = $4
     RETURNING id::text, valid_to::text`,
    [SYNTH.assignmentId, SYNTH.userId, TENANT, COLLEGE]
  );
  return r.rows[0] || null;
}

async function restore(client, original) {
  const r = await client.query(
    `UPDATE iam.role_assignments
     SET valid_to = $2::date,
         deleted_at = NULL,
         row_version = $3,
         updated_at = now()
     WHERE id = $1 AND user_id = $4
     RETURNING id::text, valid_to::text, deleted_at IS NULL AS active_row, row_version`,
    [SYNTH.assignmentId, original.valid_to, original.row_version, SYNTH.userId]
  );
  return r.rows[0] || null;
}

async function headedPeerUnaffected() {
  const browser = await chromium.launch({ headless: false, slowMo: 120 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await page.goto(
      `${BASE}/api/auth/test-session?role=college_admin&returnTo=${encodeURIComponent('/college/users/invite')}`,
      { waitUntil: 'domcontentloaded', timeout: 60000 }
    );
    await page.waitForLoadState('networkidle').catch(() => {});
    await page.waitForTimeout(1500);
    await page.screenshot({ path: path.join(OUT, '03_peer_invite_during_synth_ended.png'), fullPage: true });
    const url = page.url();
    const denied = /access-denied|forbidden/i.test(url);
    push('Headed peer college_admin invite reachable during synth soft-end', !denied, url);
  } catch (e) {
    push('Headed peer college_admin invite reachable during synth soft-end', false, e.message || e);
  } finally {
    await context.close();
    await browser.close();
  }
}

async function run() {
  let original = null;
  try {
    await withPg(async (client) => {
      original = await snapshotAssignment(client);
      push(
        'Unique assignment identified',
        original &&
          original.id === SYNTH.assignmentId &&
          original.user_id === SYNTH.userId &&
          original.tenant_id === TENANT &&
          original.college_id === COLLEGE,
        JSON.stringify(original)
      );
      fs.writeFileSync(path.join(OUT, '00_assignment_snapshot.json'), JSON.stringify(original, null, 2));

      const beforeSynth = await hasManage(client, SYNTH.userId);
      push('Before: synth has cadm02.users.manage', beforeSynth);

      const beforePeer = await hasManage(client, PEER.userId);
      push('Before: peer has cadm02.users.manage', beforePeer);

      const apiBefore = await cadm02InviteAudit(SYNTH.userId, SYNTH.role);
      const apiBeforeOk =
        apiBefore.status < 400 &&
        !/AUTHORITY_REVOKED|FORBIDDEN|CADM02_FORBIDDEN/i.test(apiBefore.text);
      push('Before: synth invite-audit ALLOWED', apiBeforeOk, `HTTP ${apiBefore.status} ${apiBefore.text.slice(0, 180)}`);
      fs.writeFileSync(
        path.join(OUT, '01_api_before.json'),
        JSON.stringify({ status: apiBefore.status, body: apiBefore.json || apiBefore.text }, null, 2)
      );

      const ended = await softEnd(client);
      push('Soft-end assignment valid_to=yesterday', !!ended && !!ended.valid_to, JSON.stringify(ended));
      fs.writeFileSync(path.join(OUT, '02_soft_end.json'), JSON.stringify(ended, null, 2));

      const midSynth = await hasManage(client, SYNTH.userId);
      push('During: synth manage REFUSED', midSynth === false, `has_permission=${midSynth}`);

      const midPeer = await hasManage(client, PEER.userId);
      push('During: peer manage still ALLOWED', midPeer === true, `has_permission=${midPeer}`);

      const apiMid = await cadm02InviteAudit(SYNTH.userId, SYNTH.role);
      const apiMidRefused =
        apiMid.status === 403 ||
        /AUTHORITY_REVOKED|CADM02_AUTHORITY_REVOKED|FORBIDDEN/i.test(apiMid.text);
      push('During: synth invite-audit REFUSED', apiMidRefused, `HTTP ${apiMid.status} ${apiMid.text.slice(0, 220)}`);
      fs.writeFileSync(
        path.join(OUT, '02b_api_during.json'),
        JSON.stringify({ status: apiMid.status, body: apiMid.json || apiMid.text }, null, 2)
      );

      const apiPeerMid = await cadm02InviteAudit(PEER.userId, PEER.role);
      const apiPeerOk =
        apiPeerMid.status < 400 &&
        !/AUTHORITY_REVOKED|CADM02_AUTHORITY_REVOKED/i.test(apiPeerMid.text);
      push('During: peer invite-audit ALLOWED', apiPeerOk, `HTTP ${apiPeerMid.status} ${apiPeerMid.text.slice(0, 180)}`);
      fs.writeFileSync(
        path.join(OUT, '02c_api_peer_during.json'),
        JSON.stringify({ status: apiPeerMid.status, body: apiPeerMid.json || apiPeerMid.text }, null, 2)
      );
    });

    await headedPeerUnaffected();

    await withPg(async (client) => {
      const restored = await restore(client, original);
      push(
        'Restore original valid_to',
        restored && restored.valid_to === original.valid_to && restored.active_row === true,
        JSON.stringify(restored)
      );
      fs.writeFileSync(path.join(OUT, '04_restore.json'), JSON.stringify(restored, null, 2));

      const afterSynth = await hasManage(client, SYNTH.userId);
      push('After restore: synth manage ALLOWED', afterSynth === true);

      const afterPeer = await hasManage(client, PEER.userId);
      push('After restore: peer manage ALLOWED', afterPeer === true);

      const apiAfter = await cadm02InviteAudit(SYNTH.userId, SYNTH.role);
      const apiAfterOk =
        apiAfter.status < 400 &&
        !/AUTHORITY_REVOKED|CADM02_AUTHORITY_REVOKED/i.test(apiAfter.text);
      push('After restore: synth invite-audit ALLOWED', apiAfterOk, `HTTP ${apiAfter.status} ${apiAfter.text.slice(0, 180)}`);
      fs.writeFileSync(
        path.join(OUT, '05_api_after.json'),
        JSON.stringify({ status: apiAfter.status, body: apiAfter.json || apiAfter.text }, null, 2)
      );

      const finalSnap = await snapshotAssignment(client);
      push(
        'Final row matches original valid_to',
        finalSnap && finalSnap.valid_to === original.valid_to && !finalSnap.deleted_at,
        JSON.stringify({ valid_to: finalSnap?.valid_to, deleted_at: finalSnap?.deleted_at })
      );
      fs.writeFileSync(path.join(OUT, '06_final_snapshot.json'), JSON.stringify(finalSnap, null, 2));
    });
  } catch (e) {
    push('demo-exception', false, e.message || e);
    // Best-effort restore
    if (original) {
      try {
        await withPg(async (client) => {
          await restore(client, original);
          push('Emergency restore attempted', true, original.valid_to);
        });
      } catch (re) {
        push('Emergency restore failed', false, re.message || re);
      }
    }
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(
    path.join(OUT, 'DEMO.md'),
    [
      '# CADM-02 Wave C — US-032 assignment soft-end',
      '',
      `**Date:** ${new Date().toISOString()}`,
      `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
      `**Synthetic user:** ${SYNTH.userId}`,
      `**Assignment:** ${SYNTH.assignmentId}`,
      `**Peer:** ${PEER.userId}`,
      '',
      '| Step | Result | Detail |',
      '|---|---|---|',
      ...results.map(
        (r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`
      ),
      '',
      '## Note',
      '',
      'Protected operation = `POST /api/v1/cadm/02/invite/audit-sequence` as synth userId via loopback HMAC (same grant check as UI BFF).',
      'Browser headed film covers peer College Admin invite surface during soft-end (peer unaffected).',
      'No shared `iam.role_permissions` rows were modified.',
      '',
    ].join('\n')
  );
  console.log(`Wrote ${path.join(OUT, 'DEMO.md')} (${pass} pass / ${fail} fail)`);
  process.exit(fail === 0 ? 0 : 1);
}

run();
