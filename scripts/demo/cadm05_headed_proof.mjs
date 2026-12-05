/**
 * CADM-05 Headed 1440x900 Playwright Proof, Stitch Side-by-Side, p95 & Route-Guard Verification.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const OUT = path.join(ROOT, 'docs/cadm/cadm-05/evidence/headed');
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function record(step, ok, detail = '') {
  results.push({ step, ok: !!ok, detail: String(detail).slice(0, 300) });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${String(detail).slice(0, 180)}`);
}

function loadEnvFile(filePath) {
  if (!fs.existsSync(filePath)) return;
  for (const line of fs.readFileSync(filePath, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)\s*$/);
    if (!m) continue;
    let val = m[2].trim();
    if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
      val = val.slice(1, -1);
    }
    if (!process.env[m[1]]) process.env[m[1]] = val;
  }
}
loadEnvFile(path.join(ROOT, '.env.audit'));
loadEnvFile(path.join(ROOT, 'frontend/.env.local'));

const ROLE_EMAIL_MAP = {
  college_admin: process.env.COLLEGE_ADMIN_EMAIL,
  principal: process.env.PRINCIPAL_EMAIL,
  hod: process.env.HOD_EMAIL,
  registrar: process.env.REGISTRAR_PILOT_EMAIL,
  institution_admin: process.env.INSTITUTION_ADMIN_EMAIL,
  faculty: process.env.FACULTY_EMAIL,
  // Wave-2 denial personas (@campx-demo.test) — CADM-05-US-025
  dean: process.env.DEAN_EMAIL,
  facility_manager: process.env.FACILITY_MANAGER_EMAIL,
  auditor: process.env.AUDITOR_EMAIL,
  department_staff: process.env.DEPARTMENT_STAFF_EMAIL,
  academic_records: process.env.ACADEMIC_RECORDS_OFFICER_EMAIL,
  iam_operator: process.env.IAM_OPERATOR_EMAIL,
  faculty_advisor: process.env.FACULTY_ADVISOR_EMAIL,
};

async function loginAs(page, role, returnTo) {
  const email = ROLE_EMAIL_MAP[role];
  if (!email) throw new Error(`Missing email for role ${role}`);
  const supabaseUrl = (process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL || '').replace(/\/+$/, '');
  const serviceKey = process.env.CAMPX_SUPABASE_SERVICE_ROLE_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY;
  const anonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY || process.env.CAMPX_SUPABASE_ANON_KEY;
  if (!supabaseUrl || !serviceKey || !anonKey) {
    throw new Error('Missing Supabase env vars for real auth');
  }
  const linkRes = await fetch(`${supabaseUrl}/auth/v1/admin/generate_link`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${serviceKey}`, apikey: serviceKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ type: 'magiclink', email }),
  });
  const linkBody = await linkRes.json();
  const emailOtp = linkBody?.email_otp || linkBody?.properties?.email_otp;
  if (!linkRes.ok || !emailOtp) throw new Error(`generate_link failed for ${role}`);
  const verifyRes = await fetch(`${supabaseUrl}/auth/v1/verify`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${anonKey}`, apikey: anonKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ type: 'email', email, token: emailOtp }),
  });
  const session = await verifyRes.json();
  if (!verifyRes.ok || !session?.access_token) throw new Error(`verify failed for ${role}`);
  const projectRef = new URL(supabaseUrl).hostname.split('.')[0];
  const storageKey = `sb-${projectRef}-auth-token`;
  const sessionJson = JSON.stringify({
    access_token: session.access_token,
    refresh_token: session.refresh_token,
    expires_at: session.expires_at,
    expires_in: session.expires_in,
    token_type: session.token_type || 'bearer',
    user: session.user,
  });
  const cookieVal = `base64-${Buffer.from(sessionJson).toString('base64url')}`;
  const context = page.context();
  await context.clearCookies();
  await context.addCookies([{ name: storageKey, value: cookieVal, domain: new URL(BASE).hostname, path: '/', httpOnly: false }]);
  await page.goto(`${BASE}${returnTo}`, { waitUntil: 'domcontentloaded', timeout: 60000 });
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(700);
}

async function makeSideBySide(browser, stitchImgPath, liveImgPath, outPath, title) {
  const sB64 = fs.readFileSync(stitchImgPath).toString('base64');
  const lB64 = fs.readFileSync(liveImgPath).toString('base64');
  const page = await browser.newPage({ viewport: { width: 1600, height: 640 } });
  await page.setContent(`
    <html><body style="margin:0;background:#0f172a;color:#f8fafc;font-family:Inter,sans-serif;padding:16px">
      <div style="font-size:14px;font-weight:600;margin-bottom:12px">${title}</div>
      <div style="display:grid;grid-template-columns:1fr 1fr;gap:16px">
        <div>
          <div style="font-size:12px;color:#94a3b8;margin-bottom:6px">Stitch Approved Design</div>
          <img src="data:image/png;base64,${sB64}" style="width:100%;border:1px solid #334155;border-radius:6px"/>
        </div>
        <div>
          <div style="font-size:12px;color:#94a3b8;margin-bottom:6px">Live Next.js Screen (1440x900)</div>
          <img src="data:image/png;base64,${lB64}" style="width:100%;border:1px solid #334155;border-radius:6px"/>
        </div>
      </div>
    </body></html>
  `);
  await page.waitForTimeout(300);
  await page.screenshot({ path: outPath, fullPage: true });
  await page.close();
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 40 });
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const page = await context.newPage();

  try {
    // 1. R04 College Admin: overview + active campuses + isolation + no write/export
    await loginAs(page, 'college_admin', '/college/resources');
    await page.waitForSelector('[data-testid="cadm05-campuses-table"]', { timeout: 30000 });
    const overviewText = await page.locator('main').last().innerText();
    await page.screenshot({ path: path.join(OUT, '01_r04_overview_search.png'), fullPage: false });
    const r04Ok =
      overviewText.includes('MAIN') &&
      overviewText.includes('NORTH') &&
      !overviewText.includes('OLD') &&
      !overviewText.includes('COL2-MAIN') &&
      /Read-Only V1/i.test(overviewText) &&
      /Room Directory Unavailable/i.test(overviewText);
    record('R04 overview active campuses, isolation, read-only, room unavailable', r04Ok);

    // 2. Search NORTH
    await page.fill('[data-testid="cadm05-search-input"]', 'NORTH');
    await page.click('[data-testid="cadm05-search-submit"]');
    await page.waitForTimeout(800);
    const searchText = await page.locator('[data-testid="cadm05-campuses-table"]').innerText();
    await page.screenshot({ path: path.join(OUT, '02_r04_search_north.png'), fullPage: false });
    record('R04 search active campuses (NORTH)', searchText.includes('NORTH') && !searchText.includes('MAIN'));

    // Reset search and open MAIN detail
    await page.fill('[data-testid="cadm05-search-input"]', '');
    await page.click('[data-testid="cadm05-search-submit"]');
    await page.waitForSelector('[data-testid="cadm05-campus-detail-MAIN"]', { timeout: 15000 });
    await page.click('[data-testid="cadm05-campus-detail-MAIN"]');
    await page.waitForSelector('[data-testid="cadm05-campus-detail-card"]', { timeout: 15000 });
    const detailText = await page.locator('main').last().innerText();
    const writeButtons = await page.locator('button, a').filter({ hasText: /\b(Edit|Delete|Create|Export)\b/i }).count();
    await page.screenshot({ path: path.join(OUT, '03_r04_campus_detail.png'), fullPage: false });
    record(
      'R04 campus detail verbatim status + unknown availability + read-only',
      detailText.includes('ACTIVE') && detailText.includes('unknown') && writeButtons === 0
    );

    // 3. Decommissioned HELD + Room unavailable tab
    await page.goto(`${BASE}/college/resources?tab=decommissioned`, { waitUntil: 'networkidle' });
    await page.waitForSelector('[data-testid="cadm05-decommissioned-held-banner"]', { timeout: 15000 });
    await page.screenshot({ path: path.join(OUT, '04_r04_rooms_decommissioned_held.png'), fullPage: false });
    const decommText = await page.locator('main').last().innerText();
    record(
      'R04 decommissioned HELD + room dependency unavailable banners',
      /Decommissioned Resources View is HELD/i.test(decommText) && /Room Directory Unavailable/i.test(decommText)
    );

    // 4. Measure live p95 latency for 20 BFF->Gateway->CADM-05->IADM-01 calls
    const latencies = [];
    for (let i = 0; i < 20; i++) {
      const t0 = Date.now();
      const status = await page.evaluate(async () => {
        const r = await fetch('/api/college/resources?view=campuses&limit=25', { cache: 'no-store' });
        return r.status;
      });
      latencies.push(Date.now() - t0);
      if (status !== 200) throw new Error(`Expected 200 during p95 check, got ${status}`);
    }
    latencies.sort((a, b) => a - b);
    const p95 = latencies[Math.ceil(0.95 * latencies.length) - 1];
    record('Live 25-row search p95 <= 2000ms (US-030)', p95 <= 2000, `p95=${p95}ms min=${latencies[0]}ms max=${latencies[latencies.length - 1]}ms`);

    // 5. R05 Principal, R08 HOD, R31 Registrar allowed on /college/resources
    for (const [role, label, file] of [
      ['principal', 'R05 Principal on /college/resources', '05_r05_principal.png'],
      ['hod', 'R08 HOD on /college/resources (no dept filter)', '06_r08_hod.png'],
      ['registrar', 'R31 Registrar on /college/resources', '07_r31_registrar.png'],
    ]) {
      await loginAs(page, role, '/college/resources');
      await page.waitForSelector('[data-testid="cadm05-campuses-table"]', { timeout: 30000 });
      await page.screenshot({ path: path.join(OUT, file), fullPage: false });
      const txt = await page.locator('main').last().innerText();
      record(label, txt.includes('MAIN') && !page.url().includes('/access-denied'));
    }

    // 6. Negative route-guard checks (US-031): other /college/* pages stay closed
    await loginAs(page, 'principal', '/college/students');
    record('R05 Principal denied on /college/students', page.url().includes('/access-denied'), page.url());
    await loginAs(page, 'hod', '/college/access');
    record('R08 HOD denied on /college/access', page.url().includes('/access-denied'), page.url());
    await loginAs(page, 'registrar', '/college/batches');
    record('R31 Registrar denied on /college/batches', page.url().includes('/access-denied'), page.url());

    // 7. Denied roles in browser (US-025) — includes Wave-2 demo personas
    for (const [role, label, file] of [
      ['institution_admin', 'CADM-05-US-025 R03 Institution Admin denied on /college/resources', '08_r03_denied.png'],
      ['faculty', 'CADM-05-US-025 R10 Faculty denied on /college/resources', '09_r10_denied.png'],
      ['dean', 'CADM-05-US-025 Dean (R07) denied on /college/resources', '10_r07_dean_denied.png'],
      ['facility_manager', 'CADM-05-US-025 Facility Manager (R24) denied on /college/resources', '11_r24_facility_denied.png'],
      ['auditor', 'CADM-05-US-025 Auditor (R28) denied on /college/resources', '12_r28_auditor_denied.png'],
      ['department_staff', 'CADM-05-US-025 Department Staff (R34) denied on /college/resources', '13_r34_dept_staff_denied.png'],
      ['academic_records', 'CADM-05-US-025 Academic Records Officer (R35) denied on /college/resources', '14_r35_records_denied.png'],
      ['iam_operator', 'CADM-05-US-025 Provisioning Operator (R38) denied on /college/resources', '15_r38_iam_op_denied.png'],
      ['faculty_advisor', 'CADM-05-US-025 Faculty Advisor (R39) denied on /college/resources', '16_r39_advisor_denied.png'],
    ]) {
      if (!ROLE_EMAIL_MAP[role]) {
        record(label, false, `missing env email for ${role}`);
        continue;
      }
      await loginAs(page, role, '/college/resources');
      await page.screenshot({ path: path.join(OUT, file), fullPage: false });
      const bodyTxt = await page.locator('body').innerText();
      record(
        label,
        page.url().includes('/access-denied') || /You do not have access to Campus Resources/i.test(bodyTxt),
        page.url()
      );
    }

    // 8. Side-by-side Stitch vs Live screenshots (US-034)
    await makeSideBySide(
      browser,
      path.join(ROOT, 'docs/design/stitch/cadm-05/s01_resources_overview/screen.png'),
      path.join(OUT, '01_r04_overview_search.png'),
      path.join(OUT, 'sidebyside_s01_overview.png'),
      'CADM-05 S01 — Campus Resources Overview (Stitch vs Live 1440x900)'
    );
    await makeSideBySide(
      browser,
      path.join(ROOT, 'docs/design/stitch/cadm-05/s02_campus_detail/screen.png'),
      path.join(OUT, '03_r04_campus_detail.png'),
      path.join(OUT, 'sidebyside_s02_detail.png'),
      'CADM-05 S02 — Campus Detail (Stitch vs Live 1440x900)'
    );
    await makeSideBySide(
      browser,
      path.join(ROOT, 'docs/design/stitch/cadm-05/s03_unavailable_decommissioned/screen.png'),
      path.join(OUT, '04_r04_rooms_decommissioned_held.png'),
      path.join(OUT, 'sidebyside_s03_unavailable_held.png'),
      'CADM-05 S03 — Dependency Unavailable & Decommissioned HELD (Stitch vs Live 1440x900)'
    );
    record('Side-by-side Stitch vs Live PNGs generated', true);

    fs.writeFileSync(path.join(OUT, 'RESULTS.json'), JSON.stringify({ results, p95Ms: p95 }, null, 2));
    const failed = results.filter((r) => !r.ok);
    console.log(`\nSUMMARY: ${results.length - failed.length}/${results.length} passed`);
    if (failed.length > 0) process.exitCode = 1;
  } finally {
    await browser.close();
  }
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});
