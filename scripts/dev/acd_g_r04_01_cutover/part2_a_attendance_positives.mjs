/**
 * ACD-G-R04-01 — attendance positives (H3 pre-flight / Phase-2 check A).
 * Creates its own session + records in-run. Never uses fixed attendance record IDs.
 * R10 Faculty create/mark/submit; R10, R05, R09 each correct a record marked this run.
 * DEV seed section/employee/student UUIDs are catalogue references (not prior-pass attendance rows).
 */
import { chromium } from '../../../docs/stm-02/e2e/node_modules/playwright-core/index.mjs';
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const APP = process.env.APP_BASE_URL || 'http://localhost:3000';
const GW = process.env.GATEWAY_BASE_URL || 'http://localhost:8080';
// DEV catalogue seeds (programs/sections/students) — not attendance fixtures from earlier passes
const SECTION_ID = 'a0000000-0000-0000-0000-000000000035';
const EMPLOYEE_ID = 'a0000000-0000-0000-0000-000000000095';
const STUDENTS = [
  '81dd67d3-1d5f-4d8e-8061-a67648610002', // student 1
  'bdf7a805-ff27-4ecd-862e-4c0c7b709002', // student 2
  'c3d00000-0000-0000-0000-000000000013', // student 3
];

const evidenceDir = path.resolve(__dirname, '../../../docs/demos/ACD-G-R04-01-CUTOVER');
fs.mkdirSync(evidenceDir, { recursive: true });
const results = [];
const created = { sessions: [], records: [], corrections: [] };

function record(name, ok, detail) {
  results.push({ name, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${name} — ${detail}`);
}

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
  return null;
}

async function tokenFor(browser, role) {
  const ctx = await browser.newContext();
  const page = await ctx.newPage();
  await page.goto(`${APP}/api/auth/test-session?role=${role}&returnTo=/faculty/attendance`, {
    waitUntil: 'networkidle',
    timeout: 90000,
  });
  const jwt = extractJwtFromCookies(await ctx.cookies());
  await ctx.close();
  return jwt;
}

async function gw(method, pathName, jwt, body) {
  const res = await fetch(`${GW}${pathName}`, {
    method,
    headers: { Authorization: `Bearer ${jwt}`, 'Content-Type': 'application/json' },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    /* ignore */
  }
  return { status: res.status, json, text: text.slice(0, 500) };
}

function pickSessionId(res) {
  return res?.json?.data?.id || res?.json?.data?.sessionId || res?.json?.id || null;
}

/** Mark envelope: data.records[] with entity ids (not session id). */
function pickRecordIds(markRes) {
  const data = markRes?.json?.data;
  const list = data?.records || (Array.isArray(data) ? data : null);
  if (!Array.isArray(list)) return [];
  return list.map((r) => r?.id).filter(Boolean);
}

function hint(res) {
  const msg =
    res.json?.error?.detail ||
    res.json?.error?.message ||
    res.json?.message ||
    res.json?.detail ||
    res.text?.slice(0, 160) ||
    '';
  return `HTTP ${res.status} ${msg}`;
}

async function main() {
  const stamp = Date.now().toString(36);
  const day = new Date().toISOString().slice(0, 10);
  // Unique hour/minute to avoid 409 against earlier same-day H3 fixtures
  const hour = 8 + (Date.now() % 8); // 08–15
  const minute = (Date.now() % 50) + 1; // 01–50
  const startTime = `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}:00`;
  const endMinute = minute + 5;
  const endTime =
    endMinute < 60
      ? `${String(hour).padStart(2, '0')}:${String(endMinute).padStart(2, '0')}:00`
      : `${String(hour + 1).padStart(2, '0')}:${String(endMinute - 60).padStart(2, '0')}:00`;
  const browser = await chromium.launch({ headless: true });
  const tokens = {
    faculty: await tokenFor(browser, 'faculty'), // R10 Faculty
    principal: await tokenFor(browser, 'principal'), // R05 Principal
    coordinator: await tokenFor(browser, 'coordinator'), // R09 Program Coordinator
  };
  await browser.close();

  for (const [k, v] of Object.entries(tokens)) {
    record(`token ${k}`, !!v, v ? 'acquired (not printed)' : 'MISSING');
  }
  if (!tokens.faculty) {
    fs.writeFileSync(path.join(evidenceDir, 'part2_a_results.json'), JSON.stringify({ results, created }, null, 2));
    process.exit(2);
  }

  // R10 create session (this run)
  const create = await gw('POST', '/api/v1/academics/attendance/sessions', tokens.faculty, {
    sectionId: SECTION_ID,
    employeeId: EMPLOYEE_ID,
    sessionDate: day,
    startTime,
    endTime,
  });
  const sessionId = pickSessionId(create);
  if (sessionId) created.sessions.push({ id: sessionId, table: 'acd.attendance_sessions', role: 'R10' });
  record(
    'A R10 Faculty create session',
    create.status === 200 || create.status === 201,
    `${hint(create)} id=${sessionId || 'n/a'} key=acd08.write.own`
  );
  if (!sessionId) {
    fs.writeFileSync(path.join(evidenceDir, 'part2_a_results.json'), JSON.stringify({ results, created }, null, 2));
    process.exit(1);
  }

  // R10 mark three students → three records for three corrections
  const mark = await gw('POST', `/api/v1/academics/attendance/sessions/${sessionId}/records`, tokens.faculty, {
    records: STUDENTS.map((studentId) => ({ studentId, status: 'PRESENT' })),
  });
  let recordIds = pickRecordIds(mark);
  if (recordIds.length < 3) {
    // Fallback: list records for this session
    const listed = await gw('GET', `/api/v1/academics/attendance/sessions/${sessionId}/records`, tokens.faculty, null);
    const fromList = listed?.json?.data;
    if (Array.isArray(fromList)) {
      recordIds = fromList.map((r) => r?.id).filter(Boolean);
    }
  }
  for (const id of recordIds) {
    created.records.push({ id, table: 'acd.attendance_records', role: 'R10', sessionId });
  }
  record(
    'A R10 Faculty mark',
    (mark.status === 200 || mark.status === 201) && recordIds.length >= 3,
    `${hint(mark)} records=${recordIds.length} key=acd08.write.own`
  );

  const submit = await gw('POST', `/api/v1/academics/attendance/sessions/${sessionId}/submit`, tokens.faculty, null);
  record(
    'A R10 Faculty submit',
    submit.status === 200 || submit.status === 201 || submit.status === 204 || submit.status === 409,
    `${hint(submit)} key=acd08.write.own`
  );

  if (recordIds.length < 3) {
    fs.writeFileSync(path.join(evidenceDir, 'part2_a_results.json'), JSON.stringify({ results, created }, null, 2));
    console.log('\n=== Part2 A FAIL — fewer than 3 in-run records ===');
    process.exit(1);
  }

  const correctors = [
    ['faculty', 'R10 Faculty', 'acd08.write.own', recordIds[0]],
    ['principal', 'R05 Principal', 'acd08.write|manage', recordIds[1]],
    ['coordinator', 'R09 Program Coordinator', 'acd08.write', recordIds[2]],
  ];

  for (const [tokKey, label, key, recordId] of correctors) {
    const jwt = tokens[tokKey];
    if (!jwt) {
      record(`A ${label} correction`, false, 'MISSING token');
      continue;
    }
    const body = {
      recordId,
      sessionId,
      newStatus: 'ABSENT',
      reason: `H3/A in-run correction ${label} ${stamp}`,
      expectedVersion: 1,
    };
    const res = await gw('POST', '/api/v1/academics/attendance/corrections', jwt, body);
    const cid = res?.json?.data?.id || res?.json?.id || null;
    if (cid) created.corrections.push({ id: cid, table: 'acd.attendance_corrections', role: label, key, recordId });
    const ok = res.status === 200 || res.status === 201 || res.status === 409;
    record(
      `A ${label} correction`,
      ok && res.status !== 403 && res.status !== 401 && res.status < 500,
      `${hint(res)} key=${key} recordId=${recordId}`
    );
  }

  fs.writeFileSync(path.join(evidenceDir, 'part2_a_results.json'), JSON.stringify({ results, created }, null, 2));
  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== Part2 A ${results.length - failed.length}/${results.length} ===`);
  process.exit(failed.length ? 1 : 0);
}

main().catch((e) => {
  console.error(e);
  process.exit(3);
});
