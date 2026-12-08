/**
 * CADM-02 Wave C — US-032 API + headed peer film (assignment soft-end applied out-of-band via approved SQL).
 * Expects env: CAMPX_US032_PHASE=before|during|after
 */
import fs from 'fs';
import path from 'path';
import crypto from 'crypto';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const PHASE = (process.env.CAMPX_US032_PHASE || 'during').toLowerCase();
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/wave_c/us032');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const CADM02 = process.env.CAMPX_CADM02_BASE || 'http://127.0.0.1:8108';
const TENANT = 'a0000000-0000-0000-0000-000000000001';
const COLLEGE = 'a0000000-0000-0000-0000-000000000002';
const SYNTH = 'ba77b8f7-ab32-46bd-85d2-5aade3526880';
const PEER = '70a8ffae-b5ad-4c61-a401-16f220893df4';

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
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${String(detail).slice(0, 220)}`);
}

function secret() {
  const s = process.env.CAMPX_INTERNAL_SECRET || process.env.CAMPX_GATEWAY_HMAC_SECRET;
  if (!s) throw new Error('CAMPX_INTERNAL_SECRET missing');
  return s;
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
    return { status: res.status, text: text.slice(0, 1500), json };
  } finally {
    clearTimeout(t);
  }
}

async function inviteAudit(userId) {
  const method = 'POST';
  const urlPath = '/api/v1/cadm/02/invite/audit-sequence';
  const bodyObj = { idempotencyKey: `us032-${PHASE}-${userId.slice(0, 8)}-${Date.now()}` };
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
      'X-User-Role': 'COLLEGE_ADMIN',
      'X-College-Id': COLLEGE,
      'X-Gateway-Timestamp': timestamp,
      'X-Gateway-Signature': signature,
    },
    body,
  });
}

function isRefused(r) {
  return (
    r.status === 403 ||
    /CADM02_AUTHORITY_REVOKED|AUTHORITY_REVOKED|CADM02_FORBIDDEN|permission denied/i.test(r.text)
  );
}
/** Manage grant was exercised (even if invite audit later conflicts). */
function isAllowed(r) {
  if (isRefused(r)) return false;
  // 2xx/4xx business outcomes after permission check still prove manage was allowed.
  return r.status !== 401 && r.status !== 403;
}

async function headedPeer() {
  if (PHASE !== 'during') return;
  const browser = await chromium.launch({ headless: false, slowMo: 140 });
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
    const denied = /access-denied|forbidden/i.test(page.url());
    push('Headed peer invite reachable during soft-end', !denied, page.url());
  } catch (e) {
    push('Headed peer invite reachable during soft-end', false, e.message || e);
  } finally {
    await context.close();
    await browser.close();
  }
}

async function run() {
  const synth = await inviteAudit(SYNTH);
  const peer = await inviteAudit(PEER);
  fs.writeFileSync(
    path.join(OUT, `${PHASE}_api_synth.json`),
    JSON.stringify({ status: synth.status, body: synth.json || synth.text }, null, 2)
  );
  fs.writeFileSync(
    path.join(OUT, `${PHASE}_api_peer.json`),
    JSON.stringify({ status: peer.status, body: peer.json || peer.text }, null, 2)
  );

  if (PHASE === 'before' || PHASE === 'after') {
    push(`${PHASE}: synth invite-audit ALLOWED`, isAllowed(synth), `HTTP ${synth.status} ${synth.text.slice(0, 180)}`);
    push(`${PHASE}: peer invite-audit ALLOWED`, isAllowed(peer), `HTTP ${peer.status} ${peer.text.slice(0, 180)}`);
  } else {
    push('during: synth invite-audit REFUSED', isRefused(synth), `HTTP ${synth.status} ${synth.text.slice(0, 220)}`);
    push('during: peer invite-audit ALLOWED', isAllowed(peer), `HTTP ${peer.status} ${peer.text.slice(0, 180)}`);
    await headedPeer();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  const demoPath = path.join(OUT, `DEMO_${PHASE.toUpperCase()}.md`);
  fs.writeFileSync(
    demoPath,
    [
      `# CADM-02 Wave C — US-032 API/headed (${PHASE})`,
      '',
      `**Date:** ${new Date().toISOString()}`,
      `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
      '',
      '| Step | Result | Detail |',
      '|---|---|---|',
      ...results.map(
        (r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`
      ),
      '',
    ].join('\n')
  );
  console.log(`Wrote ${demoPath}`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
