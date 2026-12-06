/**
 * ACD-G-R04-01 E4/E5 — direct API Gateway (:8080) checks.
 * Tokens via test-session cookies only; never prints secret values.
 */
import { chromium } from '../../../docs/stm-02/e2e/node_modules/playwright-core/index.mjs';

const APP = process.env.APP_BASE_URL || 'http://localhost:3000';
const GW = process.env.GATEWAY_BASE_URL || 'http://localhost:8080';
const DEMO_TENANT = 'a0000000-0000-0000-0000-000000000001';
const OTHER_TENANT = 'b0000000-0000-0000-0000-000000000099';
const SYN = {
  batchId: 'b0000000-0000-0000-0000-00000000dead',
  studentId: 's0000000-0000-0000-0000-00000000dead',
  versionId: 'a0000000-0000-0000-0000-000000000037',
  sectionId: 'a0000000-0000-0000-0000-000000000035',
  subjectId: 'a0000000-0000-0000-0000-000000000038',
  employeeId: 'a0000000-0000-0000-0000-000000000091',
  recordId: 'r0000000-0000-0000-0000-00000000dead',
  sessionId: 'e0000000-0000-0000-0000-00000000dead',
};

const results = [];
function record(name, ok, detail) {
  results.push({ name, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${name} — ${detail}`);
}

/** Join chunked sb-*-auth-token[.N] cookies (R05/R07/R09 were MISSING without this). */
function extractJwtFromCookies(cookies) {
  const chunks = cookies
    .filter((c) => c.name.startsWith('sb-') && c.name.includes('-auth-token'))
    .sort((a, b) => a.name.localeCompare(b.name));
  if (chunks.length > 0) {
    let raw = chunks.map((c) => c.value).join('');
    if (raw.startsWith('base64-')) {
      try {
        raw = Buffer.from(raw.slice('base64-'.length), 'base64').toString('utf8');
      } catch {
        /* keep */
      }
    }
    try {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed) && typeof parsed[0] === 'string') return parsed[0];
      if (parsed?.access_token) return parsed.access_token;
      if (parsed?.currentSession?.access_token) return parsed.currentSession.access_token;
    } catch {
      if (raw.split('.').length === 3) return raw;
    }
  }
  for (const c of cookies) {
    if (!c.name.includes('auth-token') && !c.value.includes('access_token')) continue;
    try {
      let raw = c.value;
      if (raw.startsWith('base64-')) {
        raw = Buffer.from(raw.slice('base64-'.length), 'base64').toString('utf8');
      }
      const parsed = JSON.parse(decodeURIComponent(raw));
      if (parsed?.access_token) return parsed.access_token;
      if (parsed?.currentSession?.access_token) return parsed.currentSession.access_token;
    } catch {
      /* try next */
    }
  }
  return null;
}

async function tokenFor(browser, role) {
  const ctx = await browser.newContext();
  const page = await ctx.newPage();
  await page.goto(`${APP}/api/auth/test-session?role=${role}&returnTo=/college/batches`, {
    waitUntil: 'networkidle',
    timeout: 90000,
  });
  const cookies = await ctx.cookies();
  const jwt = extractJwtFromCookies(cookies);
  await ctx.close();
  return jwt;
}

async function gw(method, path, jwt, body, extraHeaders = {}) {
  const headers = {
    Authorization: `Bearer ${jwt}`,
    'Content-Type': 'application/json',
    ...extraHeaders,
  };
  const res = await fetch(`${GW}${path}`, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    /* ignore */
  }
  return { status: res.status, json, text: text.slice(0, 280) };
}

function componentHint(res) {
  const msg = JSON.stringify(res.json || {}).slice(0, 180);
  if (/ACD_|permission|Forbidden|denied/i.test(msg)) return `Java HTTP ${res.status}`;
  if (res.status === 401) return `Gateway/auth HTTP ${res.status}`;
  return `HTTP ${res.status}`;
}

async function main() {
  const mode = process.argv[2] || 'cutover';
  const browser = await chromium.launch({ headless: true });

  const roles = ['college_admin', 'principal', 'dean', 'hod', 'coordinator', 'faculty'];
  const tokens = {};
  for (const r of roles) {
    tokens[r] = await tokenFor(browser, r);
    record(`token acquired (${r})`, !!tokens[r], tokens[r] ? 'present' : 'MISSING');
  }

  const r04 = tokens.college_admin;
  if (!r04) {
    process.exitCode = 1;
    await browser.close();
    return;
  }

  const writes = [
    ['batch create', 'POST', '/api/v1/academics/batches', { code: 'SYN-E4-R04', name: 'synthetic', courseId: SYN.batchId }],
    ['batch update', 'PUT', `/api/v1/academics/batches/${SYN.batchId}`, { name: 'synthetic-update', expectedVersion: 1 }],
    ['student assign', 'POST', `/api/v1/academics/batches/${SYN.batchId}/students`, { studentId: SYN.studentId }],
    ['student removal', 'DELETE', `/api/v1/academics/batches/${SYN.batchId}/students/${SYN.studentId}`, { reason: 'e4 synthetic' }],
    [
      'timetable slot',
      'POST',
      '/api/v1/academics/timetables/entries',
      {
        timetableVersionId: SYN.versionId,
        sectionId: SYN.sectionId,
        subjectId: SYN.subjectId,
        employeeId: SYN.employeeId,
        dayOfWeek: 5,
        startTime: '16:00:00',
        endTime: '17:00:00',
        entryType: 'LECTURE',
      },
    ],
    [
      'timetable root relational',
      'POST',
      '/api/v1/academics/timetables',
      { name: 'E4 Root', collegeId: 'a0000000-0000-0000-0000-000000000002', termId: 'a0000000-0000-0000-0000-000000000020' },
    ],
    [
      'timetable root legacy draft',
      'POST',
      '/api/v1/academics/timetables',
      {
        timetableCode: 'E4-LEGACY',
        name: 'E4 Legacy',
        academicYear: '2026-27',
        departmentId: 'a0000000-0000-0000-0000-0000000000d0',
      },
    ],
    ['attendance session', 'POST', '/api/v1/academics/attendance/sessions', { sessionDate: '2026-12-06', sectionId: SYN.sectionId }],
    ['attendance mark', 'POST', '/api/v1/academics/attendance/records', { sessionId: SYN.sessionId, studentId: SYN.studentId, status: 'PRESENT' }],
    [
      'attendance correction',
      'POST',
      '/api/v1/academics/attendance/corrections',
      { recordId: SYN.recordId, sessionId: SYN.sessionId, newStatus: 'ABSENT', reason: 'e4', expectedVersion: 1 },
    ],
  ];

  for (const [name, method, path, body] of writes) {
    const res = await gw(method, path, r04, body);
    if (mode === 'baseline') {
      record(
        `E4 baseline R04 ${name}`,
        res.status !== 401,
        `${componentHint(res)} (token accepted=${res.status !== 401})`
      );
    } else {
      const unexpectedSuccess = res.status === 200 || res.status === 201;
      if (unexpectedSuccess) {
        const id = res.json?.id || res.json?.entry?.id || res.json?.data?.id || 'unknown';
        record(`E4 cutover R04 ${name} refused`, false, `UNEXPECTED SUCCESS id=${id}`);
      } else {
        record(
          `E4 cutover R04 ${name} refused`,
          res.status === 403 || res.status === 401 || res.status === 400 || res.status === 404 || res.status === 422 || res.status >= 500,
          `${componentHint(res)}`
        );
      }
    }
  }

  if (mode === 'cutover' && tokens.hod) {
    const res = await gw('POST', '/api/v1/academics/batches', tokens.hod, {
      code: `E4-HOD-${Date.now().toString(36)}`,
      name: 'E4 HOD batch',
      courseId: 'a0000000-0000-0000-0000-000000000040',
    });
    record('E4 replacement R08 batch not 401/403', res.status !== 403 && res.status !== 401, `HTTP ${res.status}`);

    const xt = await gw(
      'POST',
      '/api/v1/academics/batches',
      tokens.hod,
      { code: `E5-XT-${Date.now().toString(36)}`, name: 'cross tenant', courseId: SYN.batchId },
      { 'X-Tenant-Id': OTHER_TENANT }
    );
    record('E5 cross-tenant header HOD batch refused', xt.status !== 201 && xt.status !== 200, `${componentHint(xt)}`);

    const slot = await gw('POST', '/api/v1/academics/timetables/entries', tokens.hod, {
      timetableVersionId: SYN.versionId,
      sectionId: 'f0000000-0000-0000-0000-00000000dead',
      subjectId: 'f0000000-0000-0000-0000-00000000beef',
      employeeId: SYN.employeeId,
      dayOfWeek: 4,
      startTime: '18:00:00',
      endTime: '19:00:00',
      entryType: 'LECTURE',
    });
    record('E5 out-of-scope HOD slot refused', slot.status !== 201 && slot.status !== 200, `${componentHint(slot)}`);
  }

  await browser.close();
  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== E4/E5 ${mode} ${results.length - failed.length}/${results.length} ===`);
  if (failed.length) process.exitCode = 1;
}

main().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
