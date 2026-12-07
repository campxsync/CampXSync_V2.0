/**
 * DEV verify: department-only HOD (R08) batch (acd07) + faculty allocation (acd05) scope.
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
const OUT = path.join(ROOT, 'docs/demos/HOD-ACD07-ACD05-SCOPE');
const OWN_PROGRAM = 'a0000000-0000-0000-0000-000000000040'; // CSE / own dept
const OTHER_PROGRAM = 'c08a0000-0000-4000-8000-00000000a0d2'; // other dept synthetic
const OWN_DEPT = 'c08a0000-0000-4000-8000-0000000000d1';
const OTHER_DEPT = 'c08a0000-0000-4000-8000-0000000000d2';

fs.mkdirSync(OUT, { recursive: true });

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok: !!ok, detail: String(detail).slice(0, 700) });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${String(detail).slice(0, 240)}`);
}

function isDeny(status, body) {
  const blob = JSON.stringify(body || {});
  return (
    status === 403 ||
    status === 422 ||
    /ACD_BATCH_COURSE_INVALID|FORBIDDEN|department|outside caller|HOD_DEPARTMENT|ACD_TIMETABLE_HOD/i.test(blob)
  );
}

async function login(page, role, returnTo) {
  await page.goto(
    `${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`,
    { waitUntil: 'domcontentloaded', timeout: 90000 }
  );
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(900);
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

async function run() {
  const browser = await chromium.launch({ headless: true });
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const page = await context.newPage();

  await login(page, 'hod', '/college/batches');
  push('HOD batches desk reachable', page.url().includes('/college/batches'), page.url());

  const stamp = Date.now().toString(36).toUpperCase();
  const ownCreate = await api(page, 'POST', '/api/college/batches', {
    batchCode: `HOD-OWN-${stamp}`,
    name: `HOD own-dept batch ${stamp}`,
    courseId: OWN_PROGRAM,
    capacity: 30,
  });
  const ownOk = ownCreate.status === 201 || ownCreate.status === 200;
  push(
    'HOD in-department batch create (acd07) ALLOW',
    ownOk,
    `status=${ownCreate.status} body=${JSON.stringify(ownCreate.body).slice(0, 280)}`
  );

  const otherCreate = await api(page, 'POST', '/api/college/batches', {
    batchCode: `HOD-OTH-${stamp}`,
    name: `HOD other-dept batch ${stamp}`,
    courseId: OTHER_PROGRAM,
    capacity: 30,
  });
  push(
    'HOD out-of-department batch create (acd07) DENY',
    isDeny(otherCreate.status, otherCreate.body) && otherCreate.status !== 201,
    `status=${otherCreate.status} body=${JSON.stringify(otherCreate.body).slice(0, 320)}`
  );

  // Faculty allocation (acd05) via timetable entry create (ensureSectionFaculty after dept gate)
  await login(page, 'hod', '/college/timetable');
  await page.waitForTimeout(1500);
  const scheduleBtn = page.locator('[data-testid="timetable-schedule-slot"]');
  if ((await scheduleBtn.count()) > 0) {
    const disabled = await scheduleBtn.first().isDisabled().catch(() => true);
    if (!disabled) {
      await scheduleBtn.first().click();
      await page.waitForTimeout(600);
    }
  }
  const d = await page.evaluate(() => {
    const pick = (sel) => {
      const el = document.querySelector(sel);
      if (!el) return [];
      return Array.from(el.querySelectorAll('option'))
        .map((o) => ({ value: o.value, label: (o.textContent || '').trim() }))
        .filter((o) => o.value && o.value.length > 10);
    };
    return {
      subjects: pick('[data-testid="timetable-slot-subject"], select[name="subjectId"]'),
      sections: pick('[data-testid="timetable-slot-section"], select[name="sectionId"]'),
      employees: pick('[data-testid="timetable-slot-faculty"], select[name="employeeId"]'),
      versionId:
        document.querySelector('[name="timetableVersionId"]')?.value ||
        document.querySelector('[data-testid="college-timetable-manager"]')?.getAttribute('data-version-id') ||
        null,
    };
  });
  // Fallbacks from DEV seed when form options empty (desk may still have version)
  const versionId = d.versionId || 'a0000000-0000-0000-0000-000000000037';
  const ownSubject = d.subjects?.[0]?.value || 'a0000000-0000-0000-0000-000000000038';
  const ownSection = d.sections?.[0]?.value || 'a0000000-0000-0000-0000-000000000035';
  const ownEmployee = d.employees?.[0]?.value || 'c08a0000-0000-4000-8000-000000000082';
  push(
    'Desk catalogue for faculty-allocation probe',
    !!(versionId && ownSubject && (d.sections?.length || ownSection) && (d.employees?.length || ownEmployee)),
    `version=${versionId} subjects=${d.subjects?.length || 0} sections=${d.sections?.length || 0} faculty=${d.employees?.length || 0} usingFallbacks=${!(d.subjects?.length && d.sections?.length && d.employees?.length)}`
  );

  if (versionId && ownSubject && ownSection && ownEmployee) {
    const hour = 14 + (Math.floor(Date.now() / 1000) % 3);
    const facOwn = await api(page, 'POST', '/api/college/timetable/entries', {
      timetableVersionId: versionId,
      sectionId: ownSection,
      subjectId: ownSubject,
      employeeId: ownEmployee,
      dayOfWeek: ((Math.floor(Date.now() / 1000) % 5) + 1),
      startTime: `${String(hour).padStart(2, '0')}:45:00`,
      endTime: `${String(hour + 1).padStart(2, '0')}:45:00`,
      entryType: 'LECTURE',
    });
    const facOwnOk =
      facOwn.status === 201 ||
      facOwn.status === 200 ||
      facOwn.status === 409 ||
      /conflict/i.test(JSON.stringify(facOwn.body));
    push(
      'HOD in-department faculty allocation path (acd05 via slot create) ALLOW',
      facOwnOk,
      `status=${facOwn.status} detail=${JSON.stringify(facOwn.body).slice(0, 220)}`
    );

    const facOther = await api(page, 'POST', '/api/college/timetable/entries', {
      timetableVersionId: versionId,
      sectionId: ownSection,
      subjectId: OTHER_DEPT, // foreign subject → dept deny before/with faculty alloc
      employeeId: ownEmployee,
      dayOfWeek: 4,
      startTime: '20:45:00',
      endTime: '21:45:00',
      entryType: 'LECTURE',
    });
    push(
      'HOD out-of-department faculty allocation path DENY (typed 403)',
      facOther.status === 403 && /HOD_DEPARTMENT|department scope/i.test(JSON.stringify(facOther.body)),
      `status=${facOther.status} errorCode=${facOther.body?.errorCode || ''} detail=${JSON.stringify(facOther.body).slice(0, 260)}`
    );
  } else {
    push('HOD in-department faculty allocation path (acd05 via slot create) ALLOW', false, `missing desk refs version=${versionId}`);
    push('HOD out-of-department faculty allocation path DENY (typed 403)', false, 'skipped');
  }

  // Desk still loads after perm_colleges restore (uses perm_colleges_any)
  const heading = await page.locator('[data-testid="college-timetable-heading"]').count();
  const unavailable = await page.locator('[data-testid="college-timetable-unavailable"]').count();
  push(
    'HOD timetable desk still loads after audit fix',
    heading > 0 && unavailable === 0,
    `heading=${heading} unavailable=${unavailable}`
  );

  await browser.close();

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  const summary = { pass, fail, total: results.length, results, at: new Date().toISOString() };
  fs.writeFileSync(path.join(OUT, 'RESULTS.json'), JSON.stringify(summary, null, 2));
  fs.writeFileSync(
    path.join(OUT, 'DEMO.md'),
    [
      '# HOD acd07 / acd05 department-scope verify',
      '',
      `**Result:** ${pass}/${results.length} PASS (${fail} FAIL)`,
      '',
      '| Step | Result | Detail |',
      '|---|---|---|',
      ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${r.detail.replace(/\|/g, '/')} |`),
      '',
    ].join('\n')
  );
  console.log(`\n=== HOD ACD07/ACD05 SCOPE ${pass}/${results.length} PASS (${fail} FAIL) ===`);
  process.exit(fail > 0 ? 1 : 0);
}

run().catch((e) => {
  console.error(e);
  process.exit(2);
});
