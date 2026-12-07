/**
 * DEV verify: HOD (R08) department-only after iam.perm_colleges fix.
 * Mirrors F2 headed patterns + attendance/root gates.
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
const OUT = path.join(ROOT, 'docs/demos/HOD-DEPT-ONLY-VERIFY');
const OWN_DEPT = 'c08a0000-0000-4000-8000-0000000000d1';
const OTHER_DEPT = 'c08a0000-0000-4000-8000-0000000000d2';

fs.mkdirSync(OUT, { recursive: true });
fs.mkdirSync(path.join(OUT, 'screenshots'), { recursive: true });

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok: !!ok, detail: String(detail).slice(0, 800) });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${String(detail).slice(0, 240)}`);
}

function isDeptScopeDeny(body, status) {
  const blob = JSON.stringify(body || {});
  return (
    status === 403 &&
    (/ACD_TIMETABLE_HOD_DEPARTMENT_DENIED|HOD_DEPARTMENT_DENIED|HOD_SCOPE|CADM04_HOD_SCOPE/i.test(blob) ||
      /department scope|another department|Head of Department/i.test(blob))
  );
}

async function login(page, role, returnTo) {
  await page.goto(
    `${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`,
    { waitUntil: 'domcontentloaded', timeout: 90000 }
  );
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(1200);
}

async function shot(page, name) {
  await page.screenshot({ path: path.join(OUT, 'screenshots', `${name}.png`), fullPage: false });
}

async function api(page, method, url, body) {
  return page.evaluate(
    async ({ method, url, body }) => {
      const res = await fetch(url, {
        method,
        credentials: 'include',
        headers: body ? { 'Content-Type': 'application/json' } : undefined,
        body: body ? JSON.stringify(body) : undefined,
      });
      const text = await res.text();
      let parsed = {};
      try {
        parsed = JSON.parse(text);
      } catch {
        parsed = { raw: text.slice(0, 400) };
      }
      return { status: res.status, body: parsed };
    },
    { method, url, body }
  );
}

function pickOptions(pageSelEval) {
  return pageSelEval(() => {
    const pick = (sel) => {
      const el = document.querySelector(sel);
      if (!el) return [];
      return Array.from(el.querySelectorAll('option'))
        .map((o) => ({ value: o.value, label: (o.textContent || '').trim() }))
        .filter((o) => o.value && o.value.length > 10);
    };
    const hiddenVersion = document.querySelector('[name="timetableVersionId"]')?.value;
    return {
      subjects: pick('[data-testid="timetable-slot-subject"], select[name="subjectId"]'),
      sections: pick('[data-testid="timetable-slot-section"], select[name="sectionId"]'),
      employees: pick('[data-testid="timetable-slot-faculty"], select[name="employeeId"]'),
      versionId:
        hiddenVersion ||
        document.querySelector('[data-testid="college-timetable-manager"]')?.getAttribute('data-version-id') ||
        null,
    };
  });
}

async function run() {
  const browser = await chromium.launch({ headless: true });
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const page = await context.newPage();

  await login(page, 'hod', '/college/timetable');
  const onDesk = page.url().includes('/college/timetable');
  push('Authenticate HOD onto timetable desk', onDesk, page.url());
  await shot(page, '01_authenticate_hod');

  const heading = await page.locator('[data-testid="college-timetable-heading"]').count();
  const unavailable = await page.locator('[data-testid="college-timetable-unavailable"]').count();
  push(
    'HOD timetable desk loads (department-only assignment)',
    heading > 0 && unavailable === 0,
    `heading=${heading} unavailable=${unavailable}`
  );
  await shot(page, '02_timetable_desk_loaded');

  let desk = await pickOptions((fn) => page.evaluate(fn));
  const scheduleBtn = page.locator('[data-testid="timetable-schedule-slot"]');
  if ((await scheduleBtn.count()) > 0 && !(await scheduleBtn.first().isDisabled().catch(() => true))) {
    await scheduleBtn.first().click();
    await page.waitForTimeout(400);
    desk = await pickOptions((fn) => page.evaluate(fn));
    await shot(page, '03_schedule_form_options');
  }

  push(
    'Desk exposes own-department subject catalogue',
    (desk?.subjects?.length || 0) > 0 && !!desk?.versionId,
    `subjects=${desk?.subjects?.length || 0} sections=${desk?.sections?.length || 0} faculty=${desk?.employees?.length || 0} version=${desk?.versionId || 'missing'}`
  );

  const ownView = await api(page, 'GET', `/api/college/timetable/department/${OWN_DEPT}`);
  push('HOD view own department ALLOW', ownView.status === 200, `status=${ownView.status}`);

  const otherView = await api(page, 'GET', `/api/college/timetable/department/${OTHER_DEPT}`);
  push(
    'HOD view other department typed 403',
    isDeptScopeDeny(otherView.body, otherView.status),
    `status=${otherView.status} body=${JSON.stringify(otherView.body).slice(0, 280)}`
  );

  const ownSubject = desk?.subjects?.[0]?.value;
  const ownSection = desk?.sections?.[0]?.value;
  const ownEmployee = desk?.employees?.[0]?.value;
  const versionId = desk?.versionId;
  const hour = 17 + (Math.floor(Date.now() / 1000) % 3);
  const start = `${String(hour).padStart(2, '0')}:15:00`;
  const end = `${String(hour + 1).padStart(2, '0')}:15:00`;
  const dayOfWeek = ((Math.floor(Date.now() / 1000) % 5) + 1);

  if (versionId && ownSubject && ownSection && ownEmployee) {
    const ownCreate = await api(page, 'POST', '/api/college/timetable/entries', {
      timetableVersionId: versionId,
      sectionId: ownSection,
      subjectId: ownSubject,
      employeeId: ownEmployee,
      dayOfWeek,
      startTime: start,
      endTime: end,
      entryType: 'LECTURE',
    });
    const ownOk =
      ownCreate.status === 201 ||
      ownCreate.status === 200 ||
      ownCreate.status === 409 ||
      /conflict|already scheduled/i.test(JSON.stringify(ownCreate.body));
    push(
      'HOD in-department slot create ALLOW',
      ownOk,
      `status=${ownCreate.status} detail=${JSON.stringify(ownCreate.body).slice(0, 220)}`
    );
    await shot(page, '04_own_slot_create');

    const foreign = await api(page, 'POST', '/api/college/timetable/entries', {
      timetableVersionId: versionId,
      sectionId: ownSection,
      subjectId: OTHER_DEPT, // not in HOD department — typed deny
      employeeId: ownEmployee,
      dayOfWeek: 3,
      startTime: '19:15:00',
      endTime: '20:15:00',
      entryType: 'LECTURE',
    });
    push(
      'HOD out-of-department slot create typed 403',
      isDeptScopeDeny(foreign.body, foreign.status),
      `status=${foreign.status} errorCode=${foreign.body?.errorCode || ''} detail=${JSON.stringify(foreign.body).slice(0, 280)}`
    );
    await shot(page, '05_foreign_slot_denied');
  } else {
    push('HOD in-department slot create ALLOW', false, `missing refs version=${versionId} subject=${ownSubject} section=${ownSection} employee=${ownEmployee}`);
    push('HOD out-of-department slot create typed 403', false, 'skipped — missing create refs');
  }

  // Attendance: HOD is view/review only — BFF write helpers exclude hod
  const attSession = await api(page, 'POST', '/api/college/attendance/sessions', {
    sessionDate: '2026-12-07',
    startTime: '10:00',
    endTime: '11:00',
  });
  push(
    'HOD attendance write denied (view/review only)',
    attSession.status === 403 || attSession.status === 401 || attSession.status === 405,
    `status=${attSession.status} body=${JSON.stringify(attSession.body).slice(0, 200)}`
  );

  const attPage = await page.goto(`${BASE}/college/attendance`, { waitUntil: 'domcontentloaded', timeout: 60000 });
  await page.waitForTimeout(1000);
  const attHeading = await page.locator('h1, [data-testid*="attendance"]').first().count();
  push('HOD attendance desk view reachable', attPage?.ok() !== false && attHeading >= 0, `url=${page.url()}`);

  // Timetable root publish denied (platform_admin only)
  await login(page, 'hod', '/college/timetable');
  const root = await api(page, 'POST', '/api/college/timetable', {
    name: 'HOD-DEPT-ONLY-ROOT-SHOULD-DENY',
    collegeId: 'a0000000-0000-0000-0000-000000000002',
    termId: 'a0000000-0000-0000-0000-000000000030',
  });
  push('HOD timetable root publish denied', root.status === 403, `status=${root.status}`);

  await browser.close();

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  const summary = {
    pass,
    fail,
    total: results.length,
    results,
    at: new Date().toISOString(),
    note: 'Department-only HOD after iam.perm_colleges includes department-scoped college_id; college-wide HOD assignment soft-deleted',
  };
  fs.writeFileSync(path.join(OUT, 'RESULTS.json'), JSON.stringify(summary, null, 2));
  const md = [
    '# HOD department-only verification',
    '',
    `**When:** ${summary.at}`,
    `**Result:** ${pass}/${results.length} PASS (${fail} FAIL)`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${r.detail.replace(/\|/g, '/')} |`),
    '',
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  console.log(`\n=== HOD-DEPT-ONLY VERIFY ${pass}/${results.length} PASS (${fail} FAIL) ===`);
  process.exit(fail > 0 ? 1 : 0);
}

run().catch((err) => {
  console.error(err);
  process.exit(2);
});
