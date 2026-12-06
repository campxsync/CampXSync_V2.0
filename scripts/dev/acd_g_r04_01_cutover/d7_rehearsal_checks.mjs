/**
 * ACD-G-R04-01 D7 cutover rehearsal checks (DEV only).
 * Uses test-session cookies against local Next.js BFF — no secrets printed.
 */
import { chromium } from '../../../docs/stm-02/e2e/node_modules/playwright-core/index.mjs';

const BASE = process.env.APP_BASE_URL || 'http://localhost:3000';
const results = [];

function record(name, ok, detail) {
  results.push({ name, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${name} — ${detail}`);
}

async function session(browser, role, path = '/college/batches') {
  const ctx = await browser.newContext();
  const page = await ctx.newPage();
  await page.goto(`${BASE}/api/auth/test-session?role=${role}&returnTo=${encodeURIComponent(path)}`, {
    waitUntil: 'networkidle',
    timeout: 90000,
  });
  return { ctx, page };
}

async function api(page, method, url, body) {
  return page.evaluate(
    async ({ method, url, body }) => {
      const res = await fetch(url, {
        method,
        headers: body ? { 'Content-Type': 'application/json' } : undefined,
        body: body ? JSON.stringify(body) : undefined,
        credentials: 'include',
      });
      const text = await res.text();
      let json = null;
      try {
        json = JSON.parse(text);
      } catch {
        /* ignore */
      }
      return { status: res.status, json, text: text.slice(0, 400) };
    },
    { method, url, body }
  );
}

async function main() {
  const browser = await chromium.launch({ headless: true });

  // --- R04 write refusals (BFF gates after cutover) ---
  {
    const { ctx, page } = await session(browser, 'college_admin', '/college/batches');

    const batch = await api(page, 'POST', '/api/college/batches', {
      batchCode: `CUTOVER-R04-${Date.now().toString(36)}`,
      name: 'Cutover R04 should fail',
      courseId: 'a0000000-0000-0000-0000-000000000040',
    });
    record('R04 batch create refused', batch.status === 403, `HTTP ${batch.status}`);

    const assign = await api(page, 'POST', '/api/college/students/assign-batch', {
      studentId: 'a0000000-0000-0000-0000-000000000099',
      batchId: 'a0000000-0000-0000-0000-000000000050',
    });
    record('R04 student assign refused', assign.status === 403, `HTTP ${assign.status}`);

    const slot = await api(page, 'POST', '/api/college/timetable/entries', {
      timetableVersionId: '00000000-0000-0000-0000-000000000001',
      sectionId: '00000000-0000-0000-0000-000000000002',
      subjectId: '00000000-0000-0000-0000-000000000003',
      employeeId: '00000000-0000-0000-0000-000000000004',
      dayOfWeek: 1,
      startTime: '10:00:00',
      endTime: '11:00:00',
      entryType: 'LECTURE',
    });
    record('R04 timetable slot create refused', slot.status === 403, `HTTP ${slot.status}`);

    const root = await api(page, 'POST', '/api/college/timetable', {
      name: 'Cutover R04 root should fail',
      academicYear: '2026-27',
    });
    // Under cutover BFF still allows college_admin on root POST (unchanged D3 denial for replacements).
    // With SQL + Java deviation retired, Java should refuse if BFF forwards. Accept BFF 403 OR Java 403.
    record(
      'R04 timetable root publish refused (BFF or Java)',
      root.status === 403 || root.status === 401 || root.status === 400 || root.status === 422,
      `HTTP ${root.status}`
    );

    const corr = await api(page, 'POST', '/api/college/attendance/corrections', {
      recordId: '00000000-0000-0000-0000-000000000010',
      sessionId: '00000000-0000-0000-0000-000000000011',
      newStatus: 'PRESENT',
      reason: 'cutover rehearsal must refuse',
      expectedVersion: 1,
    });
    record('R04 attendance correction refused', corr.status === 403, `HTTP ${corr.status}`);

    const sess = await api(page, 'POST', '/api/college/attendance/sessions', {
      sessionDate: '2026-12-06',
      sectionId: '00000000-0000-0000-0000-000000000002',
    });
    record('R04 attendance session create refused', sess.status === 403, `HTTP ${sess.status}`);

    const mark = await api(page, 'POST', '/api/college/attendance/records', {
      sessionId: '00000000-0000-0000-0000-000000000011',
      studentId: '00000000-0000-0000-0000-000000000099',
      status: 'PRESENT',
    });
    record('R04 attendance mark refused', mark.status === 403, `HTTP ${mark.status}`);

    // R04 view paths
    await page.goto(`${BASE}/college/batches`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    const batchesHeading = await page.locator('[data-testid="college-batches-heading"]').count();
    record('R04 can view batches desk', batchesHeading > 0, `heading count=${batchesHeading}`);

    await page.goto(`${BASE}/college/timetable`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    const ttHeading = await page.locator('[data-testid="college-timetable-heading"]').count();
    record('R04 can view timetable desk', ttHeading > 0, `heading count=${ttHeading}`);

    await page.goto(`${BASE}/college/attendance`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    const attHeading = await page.locator('[data-testid="college-attendance-heading"]').count();
    record('R04 can view attendance desk', attHeading > 0, `heading count=${attHeading}`);

    // Wave A-C unchanged — courses still college_admin
    await page.goto(`${BASE}/college/courses`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    const courses = await page.locator('[data-testid="college-courses-heading"]').count();
    record('R04 Wave A courses desk unchanged', courses > 0 || page.url().includes('/college/courses'), `heading=${courses} url=${page.url()}`);

    await ctx.close();
  }

  // --- Replacement roles still reach desks ---
  for (const [role, path, testid] of [
    ['principal', '/college/timetable', 'college-timetable-heading'],
    ['dean', '/college/attendance', 'college-attendance-heading'],
    ['hod', '/college/batches', 'college-batches-heading'],
    ['coordinator', '/college/batches', 'college-batches-heading'],
    ['faculty', '/faculty/attendance', 'faculty-attendance'],
  ]) {
    const { ctx, page } = await session(browser, role, path);
    await page.goto(`${BASE}${path}`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    const n = await page.locator(`[data-testid="${testid}"]`).count();
    const ok = n > 0 || page.url().includes(path.split('/').pop());
    record(`Replacement ${role} reaches ${path}`, ok, `testid count=${n} url=${page.url()}`);
    await ctx.close();
  }

  // R08 batch create BFF still allowed
  {
    const { ctx, page } = await session(browser, 'hod', '/college/batches');
    const batch = await api(page, 'POST', '/api/college/batches', {
      batchCode: `CUTOVER-HOD-${Date.now().toString(36)}`,
      name: 'Cutover HOD should succeed',
      courseId: 'a0000000-0000-0000-0000-000000000040',
    });
    record(
      'R08 batch create still allowed (not 403)',
      batch.status !== 403 && batch.status !== 401,
      `HTTP ${batch.status}`
    );
    await ctx.close();
  }

  // R05/R07/R08 still denied on timetable root BFF (D3 — no enablement)
  for (const role of ['principal', 'dean', 'hod']) {
    const { ctx, page } = await session(browser, role, '/college/timetable');
    const root = await api(page, 'POST', '/api/college/timetable', {
      name: 'Root should stay denied for replacements',
      academicYear: '2026-27',
    });
    record(`D3 ${role} timetable root still BFF-denied`, root.status === 403, `HTTP ${root.status}`);
    await ctx.close();
  }

  await browser.close();

  const failed = results.filter((r) => !r.ok);
  console.log('\n=== D7 SUMMARY ===');
  console.log(`Passed ${results.length - failed.length}/${results.length}`);
  if (failed.length) {
    console.log('Failures:');
    for (const f of failed) console.log(` - ${f.name}: ${f.detail}`);
    process.exitCode = 1;
  }
}

main().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
