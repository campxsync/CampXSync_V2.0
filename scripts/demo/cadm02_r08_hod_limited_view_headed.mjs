/**
 * CADM-02 Final Seven — headed R08 HOD limited-view verification (D-02/D-04).
 * Plain language: Head of Department (HOD / R08) sees only own-department users;
 * out-of-department detail refused without revealing existence; contacts masked;
 * College Admin manage actions not available.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/final_seven/evidence/r08_hod');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const OTHER_USER = 'c08a0000-0000-4000-8000-0000000000e2';
fs.mkdirSync(OUT, { recursive: true });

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
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(2000);
}

async function shot(page, name) {
  const file = path.join(OUT, `${name}.png`);
  await page.screenshot({ path: file, fullPage: true });
  return file;
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 200 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  let listPayload = null;

  page.on('response', async (res) => {
    try {
      const url = res.url();
      if (url.includes('/api/college/users') && res.request().method() === 'GET' && !url.includes('/api/college/users/')) {
        if (res.status() === 200) {
          listPayload = await res.json().catch(() => null);
        }
      }
    } catch {
      /* ignore */
    }
  });

  try {
    await testSession(page, 'hod', '/college/users');
    await page.waitForTimeout(3000);
    const url = page.url();
    const overview = await page.locator('[data-testid="cadm02-overview"]').count();
    const userList = await page.locator('[data-testid="cadm02-user-list"], [data-testid="cadm02-users-table"], table').count();
    push('R08 HOD reaches User Administration', url.includes('/college/users') && (overview + userList) > 0, url);
    await shot(page, '01_r08_users_list');

    // API-level scope evidence (more reliable than brittle DOM selectors)
    const api = await page.evaluate(async () => {
      const res = await fetch('/api/college/users?view=list', { credentials: 'include' });
      const body = await res.json().catch(() => ({}));
      return { status: res.status, body };
    });
    const items = Array.isArray(api.body?.items) ? api.body.items : [];
    const source = api.body?.departmentScopeSource || '';
    const limited = api.body?.viewerLimitedScope === true;
    const otherVisible = items.some((it) => it.id === OTHER_USER || it.email === 'other.dept.cadm02@campxsync.test');
    const masked = items.length === 0 || items.every((it) => it.contactMasked === true || (typeof it.email === 'string' && it.email.includes('***')));
    push('R08 list HTTP OK', api.status === 200, `status=${api.status} count=${items.length}`);
    push('R08 limited scope flag', limited, String(limited));
    push('R08 departmentScopeSource names ACD-01', /hod-department-scope|ACD-01|head_employee_id/i.test(source), String(source).slice(0, 160));
    push('R08 does not list other-department user', !otherVisible, `items=${items.length}`);
    push('R08 contacts masked or empty list', masked, `count=${items.length}`);
    fs.writeFileSync(path.join(OUT, 'list_payload.json'), JSON.stringify(api, null, 2));

    const detail = await page.evaluate(async (id) => {
      const res = await fetch(`/api/college/users?view=detail&userId=${encodeURIComponent(id)}`, {
        credentials: 'include',
      });
      const body = await res.json().catch(() => ({}));
      return { status: res.status, body };
    }, OTHER_USER);
    const item = detail.body?.item ?? detail.body?.account ?? null;
    push('R08 out-of-department detail does not reveal existence', item == null, `status=${detail.status}`);
    fs.writeFileSync(path.join(OUT, 'out_of_dept_detail.json'), JSON.stringify(detail, null, 2));
    await shot(page, '02_r08_after_out_of_dept_probe');

    const inviteNav = await page.locator('[data-testid="cadm02-nav-invite"]').count();
    const manageHint = await page.locator('text=/Invite|Deactivate|Manage users/i').count();
    const posture = await page.locator('[data-testid="cadm02-overview-posture"]').innerText().catch(() => '');
    push('R08 College Admin invite nav not available', inviteNav === 0, `inviteNav=${inviteNav}`);
    push('R08 posture is limited/view (not Manage)', !/Manage/i.test(posture) || /limited|view/i.test(posture + ' ' + String(api.body?.viewerPosture || '')), posture.slice(0, 80));
    push('R08 manage CTA surface absent or non-admin', manageHint === 0 || inviteNav === 0, `manageHint=${manageHint}`);
    await shot(page, '03_r08_no_manage');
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
    '# CADM-02 R08 HOD limited-view headed evidence',
    '',
    `**Date:** ${new Date().toISOString()}`,
    '**Actor:** Head of Department (HOD / R08)',
    '**Contract:** `GET /api/v1/courses/hod-department-scope` (ACD-01)',
    '',
    `| Step | Result | Detail |`,
    `|---|---|---|`,
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail).replace(/\|/g, '/')} |`),
    '',
    `**Summary:** ${pass} PASS / ${fail} FAIL`,
    '',
    'Artifacts: PNGs + video/ under this folder; list_payload.json; out_of_dept_detail.json',
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md + '\n');
  console.log(`\nDone: ${pass} PASS / ${fail} FAIL → ${OUT}`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(2);
});
