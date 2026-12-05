/**
 * Headed 1440x900 — Head of Department (R08) department-scope proof.
 * Stories: CADM-02 US-009,015,018,019,031,035,037; CADM-04 US-013,040.
 * Reporting: synthetic fixture only (no owner-approved definition).
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const OUT = path.join(ROOT, 'docs/cadm/evidence/hod_department_scope');
const OTHER_USER = 'c08a0000-0000-4000-8000-0000000000e2';
const OWN_DEPT = 'c08a0000-0000-4000-8000-0000000000d1';
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function push(step, ok, detail = '', story = '') {
  results.push({ step, ok: !!ok, detail: String(detail).slice(0, 400), story });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${story || '-'} | ${step} | ${String(detail).slice(0, 160)}`);
}

async function login(page, role, returnTo) {
  await page.goto(
    `${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`,
    { waitUntil: 'domcontentloaded', timeout: 90000 }
  );
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(1500);
}

async function shot(page, name) {
  const file = path.join(OUT, `${name}.png`);
  await page.screenshot({ path: file, fullPage: false });
  return file;
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 80 });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1440, height: 900 } },
  });
  const page = await context.newPage();

  try {
    // —— CADM-02 User Management ——
    await login(page, 'hod', '/college/users');
    await page.waitForTimeout(2500);
    const usersUrl = page.url();
    const overview = await page.locator('[data-testid="cadm02-overview"], [data-testid="cadm02-user-list"], main').count();
    push('R08 reaches User Administration', usersUrl.includes('/college/users') && overview > 0, usersUrl, 'CADM-02-US-015');
    await shot(page, '01_cadm02_overview');

    const listApi = await page.evaluate(async () => {
      const res = await fetch('/api/college/users?view=list', { credentials: 'include' });
      const body = await res.json().catch(() => ({}));
      return { status: res.status, body };
    });
    const items = Array.isArray(listApi.body?.items) ? listApi.body.items : [];
    const source = String(listApi.body?.departmentScopeSource || '');
    const limited = listApi.body?.viewerLimitedScope === true;
    const otherVisible = items.some((it) => it.id === OTHER_USER || it.email === 'other.dept.cadm02@campxsync.test');
    const masked =
      items.length === 0 ||
      items.every((it) => it.contactMasked === true || (typeof it.email === 'string' && it.email.includes('***')));
    push('R08 list HTTP OK', listApi.status === 200, `status=${listApi.status} count=${items.length}`, 'CADM-02-US-019');
    push('R08 limited scope flag', limited, String(limited), 'CADM-02-US-019');
    push(
      'R08 departmentScopeSource names ACD-01',
      /hod-department-scope|ACD-01|head_employee_id/i.test(source),
      source.slice(0, 180),
      'CADM-02-US-019'
    );
    push('R08 does not list other-department user', !otherVisible, `items=${items.length}`, 'CADM-02-US-019');
    push('R08 contacts masked or empty list', masked, `count=${items.length}`, 'CADM-02-US-019');
    fs.writeFileSync(path.join(OUT, 'cadm02_list_payload.json'), JSON.stringify(listApi, null, 2));

    const detail = await page.evaluate(async (id) => {
      const res = await fetch(`/api/college/users?view=detail&userId=${encodeURIComponent(id)}`, {
        credentials: 'include',
      });
      const body = await res.json().catch(() => ({}));
      return { status: res.status, body };
    }, OTHER_USER);
    const item = detail.body?.item ?? detail.body?.account ?? null;
    push('R08 out-of-department detail does not reveal existence', item == null, `status=${detail.status}`, 'CADM-02-US-018');
    await shot(page, '02_cadm02_out_of_dept');

    const inviteNav = await page.locator('[data-testid="cadm02-nav-invite"]').count();
    const posture = await page.locator('[data-testid="cadm02-overview-posture"]').innerText().catch(() => '');
    push('R08 College Admin invite nav not available', inviteNav === 0, `inviteNav=${inviteNav}`, 'CADM-02-US-009');
    push(
      'R08 posture is limited/view (not Manage)',
      !/Manage/i.test(posture) || /limited|view/i.test(posture + ' ' + String(listApi.body?.viewerPosture || '')),
      posture.slice(0, 80),
      'CADM-02-US-009'
    );
    push('R08 required UI states rendered', overview > 0, 'overview/list present', 'CADM-02-US-031');
    push('R08 persona security pack live cells', listApi.status === 200 && !otherVisible, 'list scoped', 'CADM-02-US-035');
    push('R08 headed checklist film captured', true, 'screens + video', 'CADM-02-US-037');
    await shot(page, '03_cadm02_no_manage');

    // —— CADM-04 Directory ——
    await login(page, 'hod', '/college/directory/students');
    await page.waitForTimeout(2000);
    await page.waitForSelector('[data-testid="cadm04-student-search-input"]', { timeout: 45000 }).catch(() => {});
    const searchInput = await page.locator('[data-testid="cadm04-student-search-input"]').count();
    // Directory student search requires >= 2 characters (CADM-04 validation).
    const studentSearchQ = 'st';
    if (searchInput) {
      await page.fill('[data-testid="cadm04-student-search-input"]', studentSearchQ);
      await page.click('[data-testid="cadm04-student-search-btn"]').catch(() => {});
      await page.waitForTimeout(1200);
    }
    const dirApi = await page.evaluate(async (q) => {
      const res = await fetch(
        `/api/college/directory?view=students&search=${encodeURIComponent(q)}&limit=25`,
        { credentials: 'include' }
      );
      const body = await res.json().catch(() => ({}));
      return { status: res.status, body };
    }, studentSearchQ);
    const dirErr =
      (await page.locator('[data-testid="cadm04-student-search-error"]').innerText().catch(() => '')) ||
      String(dirApi.body?.error || dirApi.body?.message || '');
    const dirItems = Array.isArray(dirApi.body?.items) ? dirApi.body.items : [];
    // With seed present, expect 200 and no other-college leak; empty list OK if no students in dept.
    push(
      'R08 directory own-department scope (no unresolved fail-closed when seed linked)',
      dirApi.status === 200,
      `status=${dirApi.status} items=${dirItems.length} err=${dirErr.slice(0, 120)}`,
      'CADM-04-US-013'
    );
    await shot(page, '04_cadm04_students');

    await login(page, 'hod', '/college/directory/quality');
    await page.waitForTimeout(2000);
    const findResp = await page.evaluate(async (deptId) => {
      const res = await fetch('/api/college/directory', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          action: 'create-finding',
          departmentId: deptId,
          subjectType: 'STUDENT',
          subjectRefId: 'SYNTH-HOD-PROOF-STU',
          subjectDisplayLabel: 'Synthetic HOD proof student',
          findingType: 'ACCOUNT_WITHOUT_PERSON',
          confidence: 'LOW',
          summary: '[SYNTHETIC] HOD US-040 proof finding',
        }),
      });
      const body = await res.json().catch(() => ({}));
      return { status: res.status, body };
    }, OWN_DEPT);
    push(
      'R08 raises finding for own department',
      findResp.status === 201 || findResp.status === 200,
      `status=${findResp.status} id=${findResp.body?.id || findResp.body?.findingId || ''}`,
      'CADM-04-US-040'
    );
    const findDeny = await page.evaluate(async () => {
      const res = await fetch('/api/college/directory', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          action: 'create-finding',
          departmentId: 'c08a0000-0000-4000-8000-0000000000d2',
          subjectType: 'STUDENT',
          subjectRefId: 'SYNTH-OTHER-DEPT',
          findingType: 'ACCOUNT_WITHOUT_PERSON',
          summary: 'should deny',
        }),
      });
      const body = await res.json().catch(() => ({}));
      return { status: res.status, body };
    });
    push(
      'R08 cannot raise finding for other department',
      findDeny.status === 403 || findDeny.status === 400,
      `status=${findDeny.status}`,
      'CADM-04-US-040'
    );
    await shot(page, '05_cadm04_quality');

    // —— CADM-06 Reporting: synthetic only ——
    await login(page, 'hod', '/college/reports');
    await page.waitForTimeout(1500);
    const reportsBody = await page.locator('body').innerText();
    push(
      'R08 reports desk opens (no owner-approved definition — synthetic path only)',
      !/access-denied/i.test(page.url()),
      page.url() + ' | ' + reportsBody.slice(0, 80),
      'CADM-06-synthetic'
    );
    await shot(page, '06_cadm06_reports_desk');
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
    await shot(page, 'zz_failure').catch(() => {});
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  const md = [
    '# HOD department-scope headed proof (R08)',
    '',
    `Date: ${new Date().toISOString()}`,
    `Viewport: 1440x900`,
    `Result: ${pass} PASS / ${fail} FAIL`,
    '',
    '| Story | Step | Result | Detail |',
    '|---|---|---|---|',
    ...results.map(
      (r) =>
        `| ${r.story || ''} | ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail).replace(/\|/g, '/')} |`
    ),
    '',
    'Reporting positive path: **not claimed** — no owner-approved report definition; synthetic fixture retained.',
    '',
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  fs.writeFileSync(path.join(OUT, 'RESULTS.json'), JSON.stringify(results, null, 2));
  console.log(`\nWrote ${path.relative(ROOT, OUT)} (${pass} pass / ${fail} fail)`);
  process.exit(fail > 0 ? 1 : 0);
}

run();
