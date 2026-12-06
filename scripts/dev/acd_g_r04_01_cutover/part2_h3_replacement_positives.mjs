/**
 * ACD-G-R04-01 H3/D — replacement positives (gateway + BFF), own fixtures only.
 * R05/R09 batch create (GW); R08 assign+removal; R05 removal; R07 attendance session;
 * R08 batch create via BFF (backend-for-frontend).
 */
import { chromium } from '../../../docs/stm-02/e2e/node_modules/playwright-core/index.mjs';
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const APP = process.env.APP_BASE_URL || 'http://localhost:3000';
const GW = process.env.GATEWAY_BASE_URL || 'http://localhost:8080';
const PROGRAM_ID = 'a0000000-0000-0000-0000-000000000040'; // DEV-BTECH-CSE catalogue
const SECTION_ID = 'a0000000-0000-0000-0000-000000000035';
const EMPLOYEE_ID = 'a0000000-0000-0000-0000-000000000095';
const STUDENT = 'bdf7a805-ff27-4ecd-862e-4c0c7b709002';

const evidenceDir = path.resolve(__dirname, '../../../docs/demos/ACD-G-R04-01-CUTOVER');
fs.mkdirSync(evidenceDir, { recursive: true });
const results = [];
const created = { batches: [], assignments: [], sessions: [] };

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

async function tokenFor(browser, role, returnTo = '/college/batches') {
  const ctx = await browser.newContext();
  const page = await ctx.newPage();
  await page.goto(`${APP}/api/auth/test-session?role=${role}&returnTo=${returnTo}`, {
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
  return { status: res.status, json, text: text.slice(0, 400) };
}

function pickId(res) {
  return res?.json?.data?.id || res?.json?.data?.batchId || res?.json?.id || null;
}

function hint(res) {
  const msg = res.json?.error?.message || res.json?.message || res.text?.slice(0, 120) || '';
  return `HTTP ${res.status} ${msg}`;
}

async function bffBatchCreate(browser, role, body) {
  const ctx = await browser.newContext();
  const page = await ctx.newPage();
  await page.goto(`${APP}/api/auth/test-session?role=${role}&returnTo=/college/batches`, {
    waitUntil: 'networkidle',
    timeout: 90000,
  });
  const result = await page.evaluate(async (payload) => {
    const res = await fetch('/api/college/batches', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
    const text = await res.text();
    let json = null;
    try {
      json = JSON.parse(text);
    } catch {
      /* ignore */
    }
    return { status: res.status, json, text: text.slice(0, 300) };
  }, body);
  await ctx.close();
  return result;
}

async function main() {
  const stamp = Date.now().toString(36);
  const day = new Date().toISOString().slice(0, 10);
  const hour = 8 + (Date.now() % 8);
  const minute = (Date.now() % 50) + 1;
  const startTime = `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}:00`;
  const endMinute = minute + 5;
  const endTime =
    endMinute < 60
      ? `${String(hour).padStart(2, '0')}:${String(endMinute).padStart(2, '0')}:00`
      : `${String(hour + 1).padStart(2, '0')}:${String(endMinute - 60).padStart(2, '0')}:00`;
  const browser = await chromium.launch({ headless: true });
  const tokens = {
    principal: await tokenFor(browser, 'principal'),
    coordinator: await tokenFor(browser, 'coordinator'),
    hod: await tokenFor(browser, 'hod'),
    dean: await tokenFor(browser, 'dean'),
  };

  for (const [k, v] of Object.entries(tokens)) {
    record(`token ${k}`, !!v, v ? 'acquired (not printed)' : 'MISSING');
  }

  // R05 batch create GW
  if (tokens.principal) {
    const res = await gw('POST', '/api/v1/academics/batches', tokens.principal, {
      batchCode: `H3-R05-${stamp}`,
      name: 'H3 R05 batch',
      courseId: PROGRAM_ID,
      capacity: 30,
      semesterNo: 1,
    });
    const id = pickId(res);
    if (id) created.batches.push({ id, table: 'acd.batches', role: 'R05' });
    record('D R05 Principal batch create GW', res.status === 200 || res.status === 201, `${hint(res)} id=${id || 'n/a'} key=acd07.write|manage`);
  }

  // R09 batch create GW
  if (tokens.coordinator) {
    const res = await gw('POST', '/api/v1/academics/batches', tokens.coordinator, {
      batchCode: `H3-R09-${stamp}`,
      name: 'H3 R09 batch',
      courseId: PROGRAM_ID,
      capacity: 30,
      semesterNo: 1,
    });
    const id = pickId(res);
    if (id) created.batches.push({ id, table: 'acd.batches', role: 'R09' });
    record('D R09 Coordinator batch create GW', res.status === 200 || res.status === 201, `${hint(res)} id=${id || 'n/a'} key=acd07.write|manage`);
  }

  // R08 create batch, assign, remove; then R05 assign+remove on fresh assign
  let remBatch = null;
  if (tokens.hod) {
    const fresh = await gw('POST', '/api/v1/academics/batches', tokens.hod, {
      batchCode: `H3-REM-${stamp}`,
      name: 'H3 removal batch',
      courseId: PROGRAM_ID,
      capacity: 25,
      semesterNo: 1,
    });
    remBatch = pickId(fresh);
    if (remBatch) created.batches.push({ id: remBatch, table: 'acd.batches', role: 'R08' });
    record('D R08 HOD prep batch', !!remBatch && (fresh.status === 200 || fresh.status === 201), hint(fresh));

    if (remBatch) {
      const assign = await gw('POST', `/api/v1/academics/batches/${remBatch}/students`, tokens.hod, {
        studentId: STUDENT,
        rollNo: `H3-${stamp}`,
      });
      const assignOk = assign.status === 200 || assign.status === 201 || assign.status === 409;
      if (assignOk) created.assignments.push({ batchId: remBatch, studentId: STUDENT, table: 'acd.batch_students', role: 'R08' });
      record('D R08 HOD student assign', assignOk, `${hint(assign)} key=acd07.write|manage`);

      const rem = await gw(
        'DELETE',
        `/api/v1/academics/batches/${remBatch}/students/${STUDENT}?reason=${encodeURIComponent('H3 R08 removal')}`,
        tokens.hod,
        null
      );
      record('D R08 HOD student removal', rem.status === 200 || rem.status === 204, hint(rem));

      const reassign = await gw('POST', `/api/v1/academics/batches/${remBatch}/students`, tokens.hod, {
        studentId: STUDENT,
        rollNo: `H3-R05-${stamp}`,
      });
      if (reassign.status === 200 || reassign.status === 201 || reassign.status === 409) {
        created.assignments.push({ batchId: remBatch, studentId: STUDENT, table: 'acd.batch_students', role: 'R08-re' });
      }

      if (tokens.principal) {
        const r05rem = await gw(
          'DELETE',
          `/api/v1/academics/batches/${remBatch}/students/${STUDENT}?reason=${encodeURIComponent('H3 R05 removal')}`,
          tokens.principal,
          null
        );
        record('D R05 Principal student removal', r05rem.status === 200 || r05rem.status === 204, hint(r05rem));
      }
    }
  }

  // R07 attendance session
  if (tokens.dean) {
    const res = await gw('POST', '/api/v1/academics/attendance/sessions', tokens.dean, {
      sectionId: SECTION_ID,
      employeeId: EMPLOYEE_ID,
      sessionDate: day,
      startTime,
      endTime,
    });
    const id = pickId(res);
    if (id) created.sessions.push({ id, table: 'acd.attendance_sessions', role: 'R07' });
    record('D R07 Dean attendance session', res.status === 200 || res.status === 201, `${hint(res)} key=acd08.write|manage`);
  }

  // R08 batch create via BFF
  const bff = await bffBatchCreate(browser, 'hod', {
    batchCode: `H3-BFF-${stamp}`,
    name: 'H3 R08 BFF batch',
    courseId: PROGRAM_ID,
    capacity: 20,
    semesterNo: 1,
  });
  const bffId = pickId(bff);
  if (bffId) created.batches.push({ id: bffId, table: 'acd.batches', role: 'R08-BFF' });
  record('D R08 HOD batch create BFF', bff.status === 200 || bff.status === 201, `${hint(bff)} id=${bffId || 'n/a'}`);

  await browser.close();
  fs.writeFileSync(path.join(evidenceDir, 'part2_h3_d_results.json'), JSON.stringify({ results, created }, null, 2));
  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== H3 D ${results.length - failed.length}/${results.length} ===`);
  process.exit(failed.length ? 1 : 0);
}

main().catch((e) => {
  console.error(e);
  process.exit(3);
});
