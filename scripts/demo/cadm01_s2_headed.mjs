/**
 * CADM-01 headed save demo — Panel 15 + E7 (US-033).
 * Covers: successful edit, blocked (no delegation), stale version, revoke-before-save,
 * audit-unavailable, wrong-college denial, history, read-only R05/R31/R03.
 * Delegations created only via IADM-02 grant path (US-032).
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-01/evidence');
const BASE = process.env.CAMPX_UI_BASE || 'http://127.0.0.1:3000';
const GATEWAY = (process.env.CAMPX_GATEWAY_BASE || 'http://127.0.0.1:8080').replace(/\/$/, '');
fs.mkdirSync(OUT, { recursive: true });

function loadEnv(rel) {
  const p = path.join(ROOT, rel);
  if (!fs.existsSync(p)) return;
  for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (m && !process.env[m[1]]) process.env[m[1]] = m[2].replace(/^['"]|['"]$/g, '');
  }
}
loadEnv('.env.audit');
loadEnv('frontend/.env.local');

const SUPABASE_URL = process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL;
const ANON = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY || process.env.SUPABASE_ANON_KEY;
if (!SUPABASE_URL || !ANON) {
  console.error('Missing SUPABASE_URL / anon key after loading .env.audit and frontend/.env.local');
  process.exit(1);
}

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
}

async function login(email, password) {
  const res = await fetch(`${SUPABASE_URL}/auth/v1/token?grant_type=password`, {
    method: 'POST',
    headers: { apikey: ANON, 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  const body = await res.json();
  if (!res.ok) throw new Error(`login failed ${res.status}`);
  return body.access_token;
}

async function gw(token, method, pathName, bodyObj) {
  const res = await fetch(`${GATEWAY}${pathName}`, {
    method,
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
      'X-Correlation-Id': `cadm01-demo-${Date.now()}`,
    },
    body: bodyObj ? JSON.stringify(bodyObj) : undefined,
  });
  const text = await res.text();
  let json;
  try {
    json = JSON.parse(text);
  } catch {
    json = { raw: text };
  }
  return { status: res.status, json };
}

async function testSession(page, role, returnTo = '/college/profile') {
  await page.goto(`${BASE}/api/auth/test-session?role=${role}&returnTo=${encodeURIComponent(returnTo)}`, {
    waitUntil: 'domcontentloaded',
    timeout: 60000,
  });
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(1500);
}

async function shot(page, name) {
  const p = path.join(OUT, name);
  await page.screenshot({ path: p, fullPage: true });
  return p;
}

const browser = await chromium.launch({ headless: false });
const context = await browser.newContext({
  recordVideo: { dir: OUT, size: { width: 1440, height: 900 } },
});
const page = await context.newPage();

let collegeId = null;
let grantId = null;
let platformToken = null;

try {
  // Discover R04 college via UI
  await testSession(page, 'college_admin');
  await page.goto(`${BASE}/college/profile`, { waitUntil: 'domcontentloaded' });
  await page.waitForSelector('[data-testid="cadm01-college-desk"]', { timeout: 30000 });
  const overview = await page.evaluate(async () => {
    const r = await fetch('/api/college/profile?view=overview', { cache: 'no-store' });
    return r.json();
  });
  collegeId = overview.collegeId;
  push('discover-r04-college', Boolean(collegeId), String(collegeId || overview.detail || ''));

  // US-032: grant website via IADM-02 path (Platform Admin)
  const paEmail = process.env.PLATFORM_ADMIN_EMAIL;
  const paPw = process.env.PLATFORM_ADMIN_PW;
  if (!paEmail || !paPw || !collegeId) {
    push('iadm-grant-preflight', false, 'Missing PLATFORM_ADMIN credentials or collegeId');
  } else {
    platformToken = await login(paEmail, paPw);
    const grant = await gw(platformToken, 'POST', '/api/v1/iadm/02/delegations', {
      collegeId,
      itemKey: 'website',
      reason: 'DEMO CADM-01-US-032 website delegation via IADM-02 grant path',
    });
    grantId = grant.json.delegationId || grant.json.id || null;
    if (!grantId && (grant.status === 201 || grant.status === 409)) {
      const list = await gw(platformToken, 'GET', `/api/v1/iadm/02/delegations?collegeId=${collegeId}`);
      const items = Array.isArray(list.json.items) ? list.json.items : [];
      const active = items.find((i) => i.itemKey === 'website' && i.status === 'ACTIVE');
      grantId = active?.delegationId || null;
    }
    push(
      'US-032 grant website via IADM-02',
      grant.status === 201 || grant.status === 409,
      `status=${grant.status} id=${grantId || grant.json.errorCode || ''}`
    );
  }

  // Reload after grant — wait for hydration + profile fields
  await page.reload({ waitUntil: 'networkidle' }).catch(() => {});
  await page.waitForSelector('[data-testid="cadm01-college-desk"]', { timeout: 30000 });
  await page.waitForTimeout(2500);
  try {
    await page.waitForSelector('[data-testid="cadm01-input-website"], [data-testid="cadm01-field-website"]', {
      timeout: 20000,
    });
  } catch {
    /* continue — recorded as fail below */
  }

  // Successful edit (website)
  const websiteInput = page.locator('[data-testid="cadm01-input-website"]');
  const canEdit = (await websiteInput.count()) > 0;
  push('US-018 website editable after grant', canEdit, canEdit ? 'input visible' : 'still read-only');
  if (canEdit) {
    const nextUrl = `https://demo-cadm01-${Date.now()}.campxsync.edu`;
    await websiteInput.fill(nextUrl);
    await page.click('[data-testid="cadm01-save-website"]');
    await page.waitForSelector('[data-testid="cadm01-s06-saved"]', { timeout: 20000 });
    await shot(page, 'R04_us018_saved.png');
    push('US-018/024 successful save + S06 saved', true, nextUrl);
    // Wait for profile to remount after post-save reload
    await page.waitForSelector('[data-testid="cadm01-field-email-wrap"]', { timeout: 20000 });
  }

  // Blocked edit — email not delegated (wrap present, no input)
  await page.waitForSelector('[data-testid="cadm01-field-email-wrap"], [data-testid="cadm01-profile"]', {
    timeout: 20000,
  }).catch(() => {});
  const emailWrap = (await page.locator('[data-testid="cadm01-field-email-wrap"]').count()) > 0;
  const emailInput = (await page.locator('[data-testid="cadm01-input-email"]').count()) > 0;
  push('US-018/022 email not editable without delegation', emailWrap && !emailInput, `wrap=${emailWrap} input=${emailInput}`);
  await shot(page, 'R04_us022_email_blocked.png');

  // Stale version conflict via fault switch
  await page.selectOption('[data-testid="cadm01-fault-select"]', 'stale-version');
  await page.waitForTimeout(2000);
  await page.waitForSelector('[data-testid="cadm01-input-website"]', { timeout: 20000 }).catch(() => {});
  if ((await page.locator('[data-testid="cadm01-input-website"]').count()) > 0) {
    await page.fill('[data-testid="cadm01-input-website"]', 'https://stale-conflict.campxsync.edu');
    await page.click('[data-testid="cadm01-save-website"]');
    await page.waitForSelector('[data-testid="cadm01-s06-conflict"]', { timeout: 20000 });
    await shot(page, 'R04_us023_conflict.png');
    push('US-023 stale-version conflict panel', true, 'S06 conflict');
  } else {
    push('US-023 stale-version conflict panel', false, 'website input missing');
  }
  await page.selectOption('[data-testid="cadm01-fault-select"]', '');
  await page.waitForSelector('[data-testid="cadm01-input-website"]', { timeout: 20000 }).catch(() => {});
  await page.waitForTimeout(1000);

  // Audit unavailable
  await page.selectOption('[data-testid="cadm01-fault-select"]', 'audit-unavailable');
  await page.waitForTimeout(2000);
  await page.waitForSelector('[data-testid="cadm01-input-website"]', { timeout: 20000 }).catch(() => {});
  if ((await page.locator('[data-testid="cadm01-input-website"]').count()) > 0) {
    await page.fill('[data-testid="cadm01-input-website"]', 'https://audit-fail.campxsync.edu');
    await page.click('[data-testid="cadm01-save-website"]');
    await page.waitForSelector('[data-testid="cadm01-s06-technical"]', { timeout: 20000 });
    const noSuccess = (await page.locator('[data-testid="cadm01-s06-saved"]').count()) === 0;
    await shot(page, 'R04_us029_audit_unavailable.png');
    push('US-029 audit unavailable — no success', noSuccess, 'S06 technical');
  } else {
    push('US-029 audit unavailable — no success', false, 'website input missing');
  }
  await page.selectOption('[data-testid="cadm01-fault-select"]', '');
  await page.waitForTimeout(1000);

  // Revoke before save (US-021)
  if (platformToken && grantId) {
    const rev = await gw(platformToken, 'POST', `/api/v1/iadm/02/delegations/${grantId}/revoke`, {
      reason: 'DEMO CADM-01-US-021 revoke before save',
    });
    push('US-021 revoke via IADM-02', rev.status === 200 || rev.status === 201, `status=${rev.status}`);
    // Re-grant for later steps after filming blocked save — first attempt save while revoked
    await page.reload({ waitUntil: 'domcontentloaded' });
    await page.waitForTimeout(2000);
    // After revoke, input should disappear OR save blocked
    const stillEditable = (await page.locator('[data-testid="cadm01-input-website"]').count()) > 0;
    if (stillEditable) {
      await page.fill('[data-testid="cadm01-input-website"]', 'https://should-block.campxsync.edu');
      await page.click('[data-testid="cadm01-save-website"]');
      await page.waitForSelector('[data-testid="cadm01-s06-blocked"]', { timeout: 20000 });
      await shot(page, 'R04_us021_revoked_before_save.png');
      push('US-021 save blocked after revoke', true, 'S06 blocked');
    } else {
      await shot(page, 'R04_us021_revoked_before_save.png');
      push('US-021 editable cleared after revoke', true, 'input removed on reload');
    }
    // Re-grant for history / leftover demos
    const regrant = await gw(platformToken, 'POST', '/api/v1/iadm/02/delegations', {
      collegeId,
      itemKey: 'website',
      reason: 'DEMO CADM-01 re-grant after revoke film',
    });
    grantId = regrant.json.delegationId || grantId;
    push('re-grant website after revoke film', regrant.status === 201 || regrant.status === 409, `status=${regrant.status}`);
  } else {
    push('US-021 revoke before save', false, 'no grantId');
  }

  // Wrong college denial (DEV fault switch)
  await page.selectOption('[data-testid="cadm01-fault-select"]', 'no-access');
  let noAccess = false;
  try {
    await page.waitForSelector('[data-testid="cadm01-no-access"]', { timeout: 15000 });
    noAccess = true;
  } catch {
    noAccess = (await page.locator('[data-testid="cadm01-no-access"]').count()) > 0;
  }
  await shot(page, 'R04_us033_wrong_college.png');
  push('wrong-college / no-access denial', noAccess, noAccess ? 'panel visible' : 'panel missing');
  await page.selectOption('[data-testid="cadm01-fault-select"]', '');
  await page.waitForTimeout(1500);

  // History entry
  await testSession(page, 'college_admin');
  await page.goto(`${BASE}/college/profile`, { waitUntil: 'networkidle' }).catch(() => {});
  await page.waitForTimeout(2500);
  await page.locator('#cadm01-history').scrollIntoViewIfNeeded().catch(() => {});
  const historyVisible = (await page.locator('[data-testid="cadm01-history"]').count()) > 0;
  await shot(page, 'R04_us025_history_after_save.png');
  push('US-025 history visible for R04', historyVisible, '');

  // Read-only roles
  for (const persona of [
    { role: 'principal', id: 'R05', label: /Principal — View only/i },
    { role: 'registrar', id: 'R31', label: /Registrar — View only/i },
    { role: 'institution_admin', id: 'R03', label: /View only/i },
  ]) {
    await testSession(page, persona.role);
    await page.goto(`${BASE}/college/profile`, { waitUntil: 'domcontentloaded' });
    await page.waitForTimeout(2000);
    const posture = await page.locator('[data-testid="cadm01-role-posture"]').innerText().catch(() => '');
    const noEdit = (await page.locator('[data-testid="cadm01-input-website"]').count()) === 0;
    await shot(page, `${persona.id}_us017_readonly.png`);
    push(`${persona.id} View only / no edit`, persona.label.test(posture) && noEdit, posture);
  }
} catch (e) {
  push('fatal', false, e instanceof Error ? e.message : String(e));
  await shot(page, 'S2_fatal.png').catch(() => {});
} finally {
  await context.close();
  await browser.close();
}

const passed = results.filter((r) => r.ok).length;
const failed = results.filter((r) => !r.ok).length;
const md = [
  '# CADM-01 S2 headed demo (US-033 Panel 15 + E7)',
  '',
  `Date: ${new Date().toISOString()}`,
  `College: ${collegeId || 'unknown'}`,
  `Result: ${passed} PASS / ${failed} FAIL`,
  '',
  '| Step | OK | Detail |',
  '|---|---|---|',
  ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail).replace(/\|/g, '/')} |`),
  '',
  'Videos: Playwright recordings under this evidence folder.',
  'Delegations: IADM-02 grant/revoke only (no CADM-01 delegation writes).',
].join('\n');
fs.writeFileSync(path.join(OUT, 'DEMO_S2.md'), md);
fs.writeFileSync(path.join(OUT, 'DEMO_S2.json'), JSON.stringify({ passed, failed, results, collegeId }, null, 2));
console.log(`\nS2 demo done: ${passed} PASS / ${failed} FAIL → ${path.join(OUT, 'DEMO_S2.md')}`);
process.exit(failed > 0 ? 1 : 0);
