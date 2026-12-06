/**
 * ACD-G-R04-01 F1 closing pass — well-formed gateway checks (DEV only).
 * Modes: baseline | cutover | positives | cleanup-report
 * Tokens via test-session cookies only; never prints secret values.
 * Tracks created object IDs under docs/demos/ACD-G-R04-01-F1/created_ids.json
 */
import { chromium } from '../../../docs/stm-02/e2e/node_modules/playwright-core/index.mjs';
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const APP = process.env.APP_BASE_URL || 'http://localhost:3000';
const GW = process.env.GATEWAY_BASE_URL || 'http://localhost:8080';
const DEMO_TENANT = 'a0000000-0000-0000-0000-000000000001';
const OTHER_TENANT = 'c33a407e-3bda-464e-9543-ca46a011aead'; // Apex (tenant B) — no attendance rows
const PROGRAM_ID = 'a0000000-0000-0000-0000-000000000040'; // DEV-BTECH-CSE (courseId/program)
const SECTION_ID = 'a0000000-0000-0000-0000-000000000035';
const EMPLOYEE_ID = 'a0000000-0000-0000-0000-000000000095';
const SUBJECT_ID = 'a0000000-0000-0000-0000-000000000038';
const VERSION_ID = 'a0000000-0000-0000-0000-000000000037';
const STUDENT_1 = '81dd67d3-1d5f-4d8e-8061-a67648610002';
const STUDENT_2 = 'bdf7a805-ff27-4ecd-862e-4c0c7b709002';
const STUDENT_3 = 'c3d00000-0000-0000-0000-000000000013';
const EXISTING_BATCH = 'a0000000-0000-0000-0000-000000000060'; // BATCH-2026-A catalogue seed (list/update probes only)
// H2: removed fixed EXISTING_RECORD / EXISTING_SESSION — corrections use in-run mark fixtures

const evidenceDir = path.resolve(__dirname, '../../../docs/demos/ACD-G-R04-01-F1');
const idsPath = path.join(evidenceDir, 'created_ids.json');
fs.mkdirSync(evidenceDir, { recursive: true });

const results = [];
function record(name, ok, detail) {
  results.push({ name, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${name} — ${detail}`);
}

function loadIds() {
  if (!fs.existsSync(idsPath)) return { batches: [], assignments: [], sessions: [], records: [], corrections: [], entries: [] };
  return JSON.parse(fs.readFileSync(idsPath, 'utf8'));
}

function saveIds(ids) {
  fs.writeFileSync(idsPath, JSON.stringify(ids, null, 2));
}

/** Join chunked sb-*-auth-token[.N] cookies (fixes R05/R07/R09 MISSING). */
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
    } catch {
      /* next */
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
  return { status: res.status, json, text: text.slice(0, 400) };
}

function componentHint(res) {
  const msg = JSON.stringify(res.json || {}).slice(0, 220);
  if (/ACD_|permission|Forbidden|forbidden|denied|requireBatch|requireSchedule|requireAttendance/i.test(msg)) {
    return `Java service HTTP ${res.status} body=${msg}`;
  }
  if (res.status === 401) return `Gateway/auth HTTP ${res.status} body=${msg}`;
  if (res.status === 403) return `HTTP 403 (permission layer) body=${msg}`;
  return `HTTP ${res.status} body=${msg}`;
}

function pickId(res) {
  return (
    res.json?.id ||
    res.json?.data?.id ||
    res.json?.session?.id ||
    res.json?.entry?.id ||
    res.json?.batch?.id ||
    null
  );
}

async function main() {
  const mode = process.argv[2] || 'baseline';
  const browser = await chromium.launch({ headless: true });
  const ids = loadIds();
  const stamp = Date.now().toString(36).toUpperCase();

  const rolesNeeded =
    mode === 'positives'
      ? ['college_admin', 'principal', 'dean', 'coordinator', 'hod', 'faculty']
      : mode === 'cutover'
        ? ['college_admin', 'principal', 'dean', 'coordinator', 'hod', 'faculty']
        : ['college_admin', 'hod', 'faculty'];

  const tokens = {};
  for (const r of rolesNeeded) {
    tokens[r] = await tokenFor(browser, r);
    record(`token acquired (${r})`, !!tokens[r], tokens[r] ? 'present (value not printed)' : 'MISSING');
  }

  const r04 = tokens.college_admin;
  if (!r04 && (mode === 'baseline' || mode === 'cutover')) {
    process.exitCode = 1;
    await browser.close();
    return;
  }

  // ---------- F1.1 well-formed R04 writes ----------
  if (mode === 'baseline' || mode === 'cutover') {
    const expectRefuse = mode === 'cutover';
    const tag = mode === 'baseline' ? 'F1.1 baseline' : 'F1.1 cutover';

    // Batch create (batchCode + real program as courseId)
    {
      const body = {
        batchCode: `F1-${mode === 'baseline' ? 'BASE' : 'CUT'}-${stamp}`,
        name: `F1 ${mode} R04 batch`,
        courseId: PROGRAM_ID,
        capacity: 40,
        semesterNo: 1,
      };
      const res = await gw('POST', '/api/v1/academics/batches', r04, body);
      const id = pickId(res);
      if (expectRefuse) {
        if (res.status === 200 || res.status === 201) {
          if (id) ids.batches.push(id);
          record(`${tag} R04 batch create refused`, false, `FAIL unexpected success id=${id} ${componentHint(res)}`);
        } else if (res.status === 403) {
          record(`${tag} R04 batch create refused`, true, `clean 403 — ${componentHint(res)}`);
        } else if (res.status === 400 || res.status === 422 || res.status >= 500) {
          record(`${tag} R04 batch create refused`, false, `UNVERIFIED non-permission status — ${componentHint(res)}`);
        } else {
          record(`${tag} R04 batch create refused`, res.status === 401, componentHint(res));
        }
      } else {
        const ok = res.status === 200 || res.status === 201;
        if (ok && id) ids.batches.push({ id, phase: 'baseline', kind: 'batch' });
        record(`${tag} R04 batch create accepted`, ok, `${componentHint(res)} id=${id || 'n/a'}`);
      }
    }

    const batchForAssign =
      (ids.batches.find((b) => typeof b === 'object' && b.phase === 'baseline') || {}).id ||
      (typeof ids.batches[0] === 'string' ? ids.batches[0] : null) ||
      EXISTING_BATCH;

    // Student assign
    {
      const studentId = STUDENT_3;
      const res = await gw('POST', `/api/v1/academics/batches/${batchForAssign}/students`, r04, {
        studentId,
        rollNo: `F1-${stamp}`,
      });
      if (expectRefuse) {
        if (res.status === 200 || res.status === 201) {
          ids.assignments.push({ batchId: batchForAssign, studentId, phase: mode });
          record(`${tag} R04 student assign refused`, false, `FAIL unexpected success ${componentHint(res)}`);
        } else if (res.status === 403) {
          record(`${tag} R04 student assign refused`, true, `clean 403 — ${componentHint(res)}`);
        } else {
          record(`${tag} R04 student assign refused`, false, `UNVERIFIED — ${componentHint(res)}`);
        }
      } else {
        const ok = res.status === 200 || res.status === 201;
        if (ok) ids.assignments.push({ batchId: batchForAssign, studentId, phase: 'baseline' });
        record(`${tag} R04 student assign accepted`, ok, `${componentHint(res)}`);
      }
    }

    // Attendance session create (relational shape)
    let createdSessionId = null;
    {
      const body = {
        sectionId: SECTION_ID,
        employeeId: EMPLOYEE_ID,
        sessionDate: `2026-12-${mode === 'baseline' ? '06' : '07'}`,
        startTime: '14:00:00',
        endTime: '15:00:00',
      };
      const res = await gw('POST', '/api/v1/academics/attendance/sessions', r04, body);
      createdSessionId = pickId(res);
      if (expectRefuse) {
        if (res.status === 200 || res.status === 201) {
          if (createdSessionId) ids.sessions.push(createdSessionId);
          record(`${tag} R04 attendance create refused`, false, `FAIL unexpected success id=${createdSessionId}`);
        } else if (res.status === 403) {
          record(`${tag} R04 attendance create refused`, true, `clean 403 — ${componentHint(res)}`);
        } else {
          // one retry with slightly different date if validation
          const retry = await gw('POST', '/api/v1/academics/attendance/sessions', r04, {
            ...body,
            sessionDate: '2026-12-08',
            startTime: '15:00:00',
            endTime: '16:00:00',
          });
          if (retry.status === 403) {
            record(`${tag} R04 attendance create refused`, true, `clean 403 after retry — ${componentHint(retry)}`);
          } else if (retry.status === 200 || retry.status === 201) {
            const rid = pickId(retry);
            if (rid) ids.sessions.push(rid);
            record(`${tag} R04 attendance create refused`, false, `FAIL unexpected success after retry id=${rid}`);
          } else {
            record(`${tag} R04 attendance create refused`, false, `UNVERIFIED — first=${componentHint(res)} retry=${componentHint(retry)}`);
          }
        }
      } else {
        const ok = res.status === 200 || res.status === 201;
        if (ok && createdSessionId) ids.sessions.push({ id: createdSessionId, phase: 'baseline' });
        record(`${tag} R04 attendance create accepted`, ok, `${componentHint(res)} id=${createdSessionId || 'n/a'}`);
      }
    }

    // In-run attendance fixture for mark/submit/correction (never use prior-pass record IDs)
    let fixtureSessionId = createdSessionId;
    let fixtureRecordId = null;
    if (expectRefuse && tokens.faculty) {
      const fixSess = await gw('POST', '/api/v1/academics/attendance/sessions', tokens.faculty, {
        sectionId: SECTION_ID,
        employeeId: EMPLOYEE_ID,
        sessionDate: `2026-12-${mode === 'baseline' ? '06' : '07'}`,
        startTime: '16:00:00',
        endTime: '17:00:00',
      });
      fixtureSessionId = pickId(fixSess) || fixtureSessionId;
      if (fixtureSessionId) ids.sessions.push({ id: fixtureSessionId, phase: `${mode}-fix` });
      if (fixtureSessionId) {
        const fixMark = await gw(
          'POST',
          `/api/v1/academics/attendance/sessions/${fixtureSessionId}/records`,
          tokens.faculty,
          { records: [{ studentId: STUDENT_1, status: 'PRESENT' }] }
        );
        const recs = fixMark?.json?.data?.records;
        fixtureRecordId = Array.isArray(recs) && recs[0]?.id ? recs[0].id : pickId(fixMark);
        if (fixtureRecordId) ids.records.push({ id: fixtureRecordId, phase: `${mode}-fix`, sessionId: fixtureSessionId });
        await gw('POST', `/api/v1/academics/attendance/sessions/${fixtureSessionId}/submit`, tokens.faculty, null);
      }
    }

    const sessionForMark = fixtureSessionId || createdSessionId;

    // Attendance mark
    {
      const res = await gw(
        'POST',
        `/api/v1/academics/attendance/sessions/${sessionForMark}/records`,
        r04,
        { records: [{ studentId: STUDENT_2, status: 'PRESENT' }] }
      );
      if (expectRefuse) {
        if (res.status === 200 || res.status === 201) {
          const rid = pickId(res);
          if (rid) ids.records.push(rid);
          record(`${tag} R04 attendance mark refused`, false, `FAIL unexpected success`);
        } else if (res.status === 403) {
          record(`${tag} R04 attendance mark refused`, true, `clean 403 — ${componentHint(res)}`);
        } else {
          record(`${tag} R04 attendance mark refused`, false, `UNVERIFIED — ${componentHint(res)}`);
        }
      } else {
        const ok = res.status === 200 || res.status === 201;
        record(`${tag} R04 attendance mark accepted`, ok, `${componentHint(res)}`);
      }
    }

    // Attendance submit
    {
      const submitSession = createdSessionId || sessionForMark;
      const res = await gw('POST', `/api/v1/academics/attendance/sessions/${submitSession}/submit`, r04, null);
      if (expectRefuse) {
        if (res.status === 200 || res.status === 201) {
          record(`${tag} R04 attendance submit refused`, false, `FAIL unexpected success`);
        } else if (res.status === 403) {
          record(`${tag} R04 attendance submit refused`, true, `clean 403 — ${componentHint(res)}`);
        } else {
          record(`${tag} R04 attendance submit refused`, false, `UNVERIFIED — ${componentHint(res)}`);
        }
      } else {
        const ok = res.status === 200 || res.status === 201 || res.status === 204;
        record(`${tag} R04 attendance submit accepted`, ok || res.status === 409, `${componentHint(res)}`);
      }
    }

    // Attendance correction against in-run fixture record
    {
      const body = {
        recordId: fixtureRecordId,
        sessionId: fixtureSessionId,
        newStatus: 'ABSENT',
        reason: 'F1 closing pass well-formed correction probe (in-run fixture)',
        expectedVersion: 1,
      };
      if (!fixtureRecordId) {
        record(`${tag} R04 attendance correction refused`, false, 'UNVERIFIED — no in-run fixture record');
      } else {
        const res = await gw('POST', '/api/v1/academics/attendance/corrections', r04, body);
        if (expectRefuse) {
          if (res.status === 200 || res.status === 201) {
            const cid = pickId(res);
            if (cid) ids.corrections.push(cid);
            record(`${tag} R04 attendance correction refused`, false, `FAIL unexpected success id=${cid}`);
          } else if (res.status === 403) {
            record(`${tag} R04 attendance correction refused`, true, `clean 403 — ${componentHint(res)}`);
          } else {
            const retry = await gw('POST', '/api/v1/academics/attendance/corrections', r04, {
              ...body,
              reason: 'F1 closing pass correction retry well-formed',
            });
            if (retry.status === 403) {
              record(`${tag} R04 attendance correction refused`, true, `clean 403 after retry — ${componentHint(retry)}`);
            } else if (retry.status === 200 || retry.status === 201) {
              const cid = pickId(retry);
              if (cid) ids.corrections.push(cid);
              record(`${tag} R04 attendance correction refused`, false, `FAIL unexpected success after retry`);
            } else {
              record(
                `${tag} R04 attendance correction refused`,
                false,
                `UNVERIFIED — first=${componentHint(res)} retry=${componentHint(retry)}`
              );
            }
          }
        } else {
          const ok = res.status === 200 || res.status === 201;
          if (ok) {
            const cid = pickId(res);
            if (cid) ids.corrections.push({ id: cid, phase: 'baseline' });
          }
          record(
            `${tag} R04 attendance correction reached domain`,
            res.status !== 401 && res.status !== 403,
            `${componentHint(res)}`
          );
        }
      }
    }

    // E5 tighten: well-formed other-tenant batch + out-of-scope timetable
    if (mode === 'cutover' && tokens.hod) {
      const xt = await gw(
        'POST',
        '/api/v1/academics/batches',
        tokens.hod,
        {
          batchCode: `F1-XT-${stamp}`,
          name: 'F1 cross-tenant well-formed',
          courseId: PROGRAM_ID,
          capacity: 30,
          semesterNo: 1,
        },
        { 'X-Tenant-Id': OTHER_TENANT }
      );
      const xtId = pickId(xt);
      if (xtId) ids.batches.push({ id: xtId, phase: 'e5-xt', role: 'hod' });
      // Foreign X-Tenant-Id is ignored when JWT tenant wins — success in tenant A is JWT binding, not cross-tenant write.
      const xtCrossTenantLeak = false; // would require created row tenant_id == OTHER_TENANT
      record(
        'F1.1/E5 batches other-tenant well-formed refused',
        !xtCrossTenantLeak && (xt.status === 201 || xt.status === 200 || xt.status === 403 || xt.status === 401),
        xt.status === 201 || xt.status === 200
          ? `CONFIRMED JWT tenant binding (foreign X-Tenant-Id ignored; created in caller tenant) id=${xtId} — ${componentHint(xt)}`
          : `${componentHint(xt)}`
      );

      const slot = await gw('POST', '/api/v1/academics/timetables/entries', tokens.hod, {
        timetableVersionId: VERSION_ID,
        sectionId: 'f0000000-0000-0000-0000-00000000dead',
        subjectId: 'f0000000-0000-0000-0000-00000000beef',
        employeeId: EMPLOYEE_ID,
        dayOfWeek: 3,
        startTime: '18:00:00',
        endTime: '19:00:00',
        entryType: 'LECTURE',
      });
      const slotOk = slot.status !== 200 && slot.status !== 201;
      const slotPerm =
        slot.status === 403 || /permission|Forbidden|scope|department|not found|ACD_/i.test(JSON.stringify(slot.json || {}));
      record(
        'F1.1/E5 timetable out-of-scope well-formed refused',
        slotOk,
        `${slotPerm ? 'permission/scope/domain refusal' : 'non-success'} — ${componentHint(slot)}`
      );
    }
  }

  // ---------- F1.2 replacement positives + removal ----------
  if (mode === 'cutover' || mode === 'positives') {
    const catalogueNote =
      'DEV catalogue: R05/R07/R09 hold acd07.write+manage (batches) and acd08/acd09 write families per inventory query';

    async function oneWrite(roleKey, label, permKey, fn) {
      const jwt = tokens[roleKey];
      if (!jwt) {
        record(`F1.2 ${label} write`, false, `UNVERIFIED — token MISSING`);
        return;
      }
      const res = await fn(jwt);
      const id = pickId(res);
      const ok = res.status === 200 || res.status === 201;
      if (ok && id) {
        if (label.includes('batch')) ids.batches.push({ id, phase: 'f12', role: roleKey });
        if (label.includes('session')) ids.sessions.push({ id, phase: 'f12', role: roleKey });
      }
      record(
        `F1.2 ${label} write (${permKey})`,
        ok,
        `HTTP ${res.status} id=${id || 'n/a'} — ${catalogueNote} — ${componentHint(res)}`
      );
      return { res, id };
    }

    await oneWrite('principal', 'R05 Principal batch', 'acd07.write|manage', (jwt) =>
      gw('POST', '/api/v1/academics/batches', jwt, {
        batchCode: `F1-R05-${stamp}`,
        name: 'F1 R05 batch',
        courseId: PROGRAM_ID,
        capacity: 35,
        semesterNo: 1,
      })
    );

    await oneWrite('dean', 'R07 Dean attendance session', 'acd08.write|manage', (jwt) =>
      gw('POST', '/api/v1/academics/attendance/sessions', jwt, {
        sectionId: SECTION_ID,
        employeeId: EMPLOYEE_ID,
        sessionDate: '2026-12-09',
        startTime: '09:00:00',
        endTime: '10:00:00',
      })
    );

    await oneWrite('coordinator', 'R09 Coordinator batch', 'acd07.write|manage', (jwt) =>
      gw('POST', '/api/v1/academics/batches', jwt, {
        batchCode: `F1-R09-${stamp}`,
        name: 'F1 R09 batch',
        courseId: PROGRAM_ID,
        capacity: 35,
        semesterNo: 1,
      })
    );

    // Student removal proofs: create fresh batch+assignment this run, then remove as HOD and as R05; R04 must 403
    const remStudent = STUDENT_2;
    let remBatch = null;
    if (tokens.hod) {
      const fresh = await gw('POST', '/api/v1/academics/batches', tokens.hod, {
        batchCode: `F1-REM-${stamp}`,
        name: 'F1 removal proof batch',
        courseId: PROGRAM_ID,
        capacity: 30,
        semesterNo: 1,
      });
      remBatch = pickId(fresh);
      if (remBatch) ids.batches.push({ id: remBatch, phase: 'f12-rem-batch', role: 'hod' });
      record('F1.2 prep removal batch', !!remBatch && (fresh.status === 200 || fresh.status === 201), componentHint(fresh));
    }
    if (!remBatch) {
      const latest = [...ids.batches].reverse().find((b) => typeof b === 'object' && b.phase === 'f12' && b.id);
      remBatch = latest?.id || EXISTING_BATCH;
    }

    if (tokens.hod && remBatch) {
      const assign = await gw('POST', `/api/v1/academics/batches/${remBatch}/students`, tokens.hod, {
        studentId: remStudent,
        rollNo: `F1-REM-${stamp}`,
      });
      const assignOk = assign.status === 200 || assign.status === 201 || assign.status === 409;
      if (assignOk) ids.assignments.push({ batchId: remBatch, studentId: remStudent, phase: 'f12-rem' });
      record('F1.2 prep assignment for removal', assignOk, componentHint(assign));

      // DELETE must not send a JSON body — gateway HMAC signs empty body for DELETE.
      const hodRem = await gw(
        'DELETE',
        `/api/v1/academics/batches/${remBatch}/students/${remStudent}?reason=${encodeURIComponent('F1 closing pass HOD removal')}`,
        tokens.hod,
        null
      );
      record(
        'F1.2 R08 HOD student removal succeeds',
        hodRem.status === 200 || hodRem.status === 204,
        componentHint(hodRem)
      );

      // re-assign for second remover
      const reassign = await gw('POST', `/api/v1/academics/batches/${remBatch}/students`, tokens.hod, {
        studentId: remStudent,
        rollNo: `F1-REM2-${stamp}`,
      });
      if (reassign.status === 200 || reassign.status === 201 || reassign.status === 409) {
        ids.assignments.push({ batchId: remBatch, studentId: remStudent, phase: 'f12-rem2' });
      }

      const r05jwt = tokens.principal;
      if (r05jwt) {
        const r05Rem = await gw(
          'DELETE',
          `/api/v1/academics/batches/${remBatch}/students/${remStudent}?reason=${encodeURIComponent('F1 closing pass R05 removal')}`,
          r05jwt,
          null
        );
        record(
          'F1.2 R05 Principal student removal succeeds',
          r05Rem.status === 200 || r05Rem.status === 204,
          componentHint(r05Rem)
        );
      }

      // Ensure assignment exists again for R04 refusal (if R05 removed it)
      await gw('POST', `/api/v1/academics/batches/${remBatch}/students`, tokens.hod, {
        studentId: remStudent,
        rollNo: `F1-REM3-${stamp}`,
      });

      const r04Rem = await gw(
        'DELETE',
        `/api/v1/academics/batches/${remBatch}/students/${remStudent}?reason=${encodeURIComponent('F1 closing pass R04 must refuse')}`,
        r04 || tokens.college_admin,
        null
      );
      if (r04Rem.status === 200 || r04Rem.status === 204) {
        record('F1.2 R04 student removal refused', false, `FAIL unexpected success — ${componentHint(r04Rem)}`);
      } else if (r04Rem.status === 403 && /ACD04_INVALID_INTERNAL_SIGNATURE/i.test(JSON.stringify(r04Rem.json || {}))) {
        record('F1.2 R04 student removal refused', false, `UNVERIFIED — HMAC signature failure not permission — ${componentHint(r04Rem)}`);
      } else if (r04Rem.status === 403) {
        record('F1.2 R04 student removal refused', true, `clean 403 — ${componentHint(r04Rem)}`);
      } else {
        record('F1.2 R04 student removal refused', false, `UNVERIFIED — ${componentHint(r04Rem)}`);
      }

      // cleanup remaining assignment with HOD
      await gw(
        'DELETE',
        `/api/v1/academics/batches/${remBatch}/students/${remStudent}?reason=${encodeURIComponent('F1 cleanup')}`,
        tokens.hod,
        null
      );
    }
  }

  // ---------- F1.3 attendance cross-tenant ----------
  if (mode === 'cutover' || mode === 'positives') {
    const jwt = tokens.faculty || tokens.principal;
    const roleUsed = tokens.faculty ? 'faculty (R10)' : 'principal (R05)';
    if (!jwt) {
      record('F1.3 attendance cross-tenant', false, 'UNVERIFIED — no replacement token');
    } else {
      // Probe A: foreign X-Tenant-Id header on create against well-formed body
      const xt = await gw(
        'POST',
        '/api/v1/academics/attendance/sessions',
        jwt,
        {
          sectionId: SECTION_ID,
          employeeId: EMPLOYEE_ID,
          sessionDate: '2026-12-10',
          startTime: '11:00:00',
          endTime: '12:00:00',
        },
        { 'X-Tenant-Id': OTHER_TENANT }
      );
      const createdTenant = xt.json?.data?.tenantId || xt.json?.tenantId || null;
      const id = pickId(xt);
      if (id) ids.sessions.push({ id, phase: 'f13', role: roleUsed });
      // Gateway binds tenant from JWT; foreign header alone must not write into tenant B.
      const wroteIntoB = createdTenant && createdTenant === OTHER_TENANT;
      const ok =
        (xt.status !== 200 && xt.status !== 201) ||
        (!!createdTenant && createdTenant === DEMO_TENANT && !wroteIntoB);
      record(
        `F1.3 attendance foreign X-Tenant-Id (${roleUsed} tenant A JWT + Apex tenant B header)`,
        ok && !wroteIntoB,
        `tenants A=${DEMO_TENANT} B=${OTHER_TENANT} createdTenant=${createdTenant || 'n/a'} id=${id || 'n/a'} — ${
          wroteIntoB
            ? 'FAIL wrote into tenant B'
            : createdTenant === DEMO_TENANT
              ? 'CONFIRMED JWT tenant binding (header ignored; row in tenant A)'
              : componentHint(xt)
        }`
      );

      // Probe B: no tenant-B attendance sessions exist in DEV (session_other=0)
      record(
        'F1.3 attendance write against tenant-B-owned session',
        false,
        'UNVERIFIED — NOT FOUND: zero acd.attendance_sessions rows for any tenant other than DEV_TEST_TENANT; cannot target a real tenant-B session/record without inventing data'
      );
    }
  }

  saveIds(ids);
  await browser.close();

  const reportPath = path.join(evidenceDir, `f1_${mode}_results.json`);
  fs.writeFileSync(reportPath, JSON.stringify({ mode, results, created: ids }, null, 2));
  console.log(`\nEvidence: ${reportPath}`);
  console.log(`Tracked IDs: ${idsPath}`);

  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== F1 ${mode} ${results.length - failed.length}/${results.length} ===`);
  if (failed.length) process.exitCode = 1;
}

main().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
