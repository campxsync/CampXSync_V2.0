/**
 * ACD-G-R04-01 G1 — batch :8086 pooler stability proof (PRE-CUTOVER).
 * R08 HOD (Head of Department) via gateway :8080 — ≥60 well-formed calls,
 * ≥20 concurrent. Success = zero HTTP 500 with "prepared statement ... does not exist".
 * Tokens via test-session only; never prints JWTs.
 */
import { chromium } from '../../../docs/stm-02/e2e/node_modules/playwright-core/index.mjs';
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const APP = process.env.APP_BASE_URL || 'http://localhost:3000';
const GW = process.env.GATEWAY_BASE_URL || 'http://localhost:8080';
const PROGRAM_ID = 'a0000000-0000-0000-0000-000000000040'; // DEV-BTECH-CSE
const STUDENT_2 = 'bdf7a805-ff27-4ecd-862e-4c0c7b709002';
const EXISTING_BATCH = 'a0000000-0000-0000-0000-000000000060'; // BATCH-2026-A

const evidenceDir = path.resolve(__dirname, '../../../docs/demos/ACD-G-R04-01-G1');
fs.mkdirSync(evidenceDir, { recursive: true });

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
  await page.goto(`${APP}/api/auth/test-session?role=${role}&returnTo=/college/batches`, {
    waitUntil: 'networkidle',
    timeout: 90000,
  });
  const cookies = await ctx.cookies();
  const jwt = extractJwtFromCookies(cookies);
  await ctx.close();
  return jwt;
}

async function gw(method, pathName, jwt, body) {
  const headers = {
    Authorization: `Bearer ${jwt}`,
    'Content-Type': 'application/json',
  };
  const res = await fetch(`${GW}${pathName}`, {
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
  return { status: res.status, json, text: text.slice(0, 500) };
}

function pickId(res) {
  return (
    res?.json?.data?.id ||
    res?.json?.data?.batchId ||
    res?.json?.id ||
    res?.json?.batchId ||
    null
  );
}

function isPoolerPreparedStmtError(res) {
  const blob = `${res.text || ''} ${JSON.stringify(res.json || {})}`;
  return /prepared statement\s+"?S_?\d*"?\s+does not exist/i.test(blob);
}

async function main() {
  const stamp = Date.now().toString(36);
  const statusCounts = {};
  const calls = [];
  const createdBatches = [];
  const assignments = [];
  let poolerFailures = 0;
  let http500 = 0;

  const browser = await chromium.launch({ headless: true });
  const jwt = await tokenFor(browser, 'hod');
  await browser.close();
  if (!jwt) {
    console.error('FAIL — R08 HOD (Head of Department) test-session JWT missing');
    process.exit(2);
  }
  console.log('R08 HOD token acquired (value not printed)');

  const bump = (res, kind, meta = {}) => {
    statusCounts[res.status] = (statusCounts[res.status] || 0) + 1;
    const pooler = isPoolerPreparedStmtError(res);
    if (res.status >= 500) http500 += 1;
    if (pooler) poolerFailures += 1;
    calls.push({
      kind,
      status: res.status,
      pooler,
      snippet: (res.text || '').slice(0, 180),
      ...meta,
    });
    return res;
  };

  // Sequential warm-up: list + create + assign + remove + list (~10)
  for (let i = 0; i < 5; i++) {
    bump(await gw('GET', '/api/v1/academics/batches?page=0&size=10', jwt, null), 'list');
  }

  for (let i = 0; i < 5; i++) {
    const res = bump(
      await gw('POST', '/api/v1/academics/batches', jwt, {
        batchCode: `G1-SEQ-${stamp}-${i}`,
        name: `G1 sequential ${i}`,
        courseId: PROGRAM_ID,
        capacity: 30,
        semesterNo: 1,
      }),
      'create'
    );
    const id = pickId(res);
    if (id) createdBatches.push(id);
  }

  const assignBatch = createdBatches[0] || EXISTING_BATCH;
  for (let i = 0; i < 3; i++) {
    const assign = bump(
      await gw('POST', `/api/v1/academics/batches/${assignBatch}/students`, jwt, {
        studentId: STUDENT_2,
        rollNo: `G1-SEQ-${stamp}-${i}`,
      }),
      'assign',
      { batchId: assignBatch }
    );
    if (assign.status === 200 || assign.status === 201 || assign.status === 409) {
      assignments.push({ batchId: assignBatch, studentId: STUDENT_2 });
    }
    bump(
      await gw(
        'DELETE',
        `/api/v1/academics/batches/${assignBatch}/students/${STUDENT_2}?reason=${encodeURIComponent('G1 seq cleanup')}`,
        jwt,
        null
      ),
      'remove',
      { batchId: assignBatch }
    );
  }

  // Concurrent wave: ≥20 in parallel (creates + lists + assigns/removes)
  const concurrentJobs = [];
  for (let i = 0; i < 12; i++) {
    concurrentJobs.push(async () => {
      const res = await gw('POST', '/api/v1/academics/batches', jwt, {
        batchCode: `G1-CON-${stamp}-${i}`,
        name: `G1 concurrent ${i}`,
        courseId: PROGRAM_ID,
        capacity: 25,
        semesterNo: 1,
      });
      bump(res, 'create-concurrent');
      const id = pickId(res);
      if (id) createdBatches.push(id);
      return id;
    });
  }
  for (let i = 0; i < 10; i++) {
    concurrentJobs.push(async () => {
      bump(await gw('GET', '/api/v1/academics/batches?page=0&size=5', jwt, null), 'list-concurrent');
    });
  }
  // Use first concurrent create target after Promise.allSettled — schedule assign/remove against EXISTING + created
  for (let i = 0; i < 6; i++) {
    concurrentJobs.push(async () => {
      const batchId = createdBatches[i % Math.max(createdBatches.length, 1)] || EXISTING_BATCH;
      const assign = await gw('POST', `/api/v1/academics/batches/${batchId}/students`, jwt, {
        studentId: STUDENT_2,
        rollNo: `G1-CON-${stamp}-${i}`,
      });
      bump(assign, 'assign-concurrent', { batchId });
      if (assign.status === 200 || assign.status === 201 || assign.status === 409) {
        assignments.push({ batchId, studentId: STUDENT_2 });
      }
      bump(
        await gw(
          'DELETE',
          `/api/v1/academics/batches/${batchId}/students/${STUDENT_2}?reason=${encodeURIComponent('G1 concurrent cleanup')}`,
          jwt,
          null
        ),
        'remove-concurrent',
        { batchId }
      );
    });
  }

  // Run creates+lists first so assign batch ids exist, then second concurrent assign wave
  const wave1 = concurrentJobs.slice(0, 22); // 12 create + 10 list
  await Promise.all(wave1.map((fn) => fn()));

  const wave2 = [];
  for (let i = 0; i < 8; i++) {
    const batchId = createdBatches[i % createdBatches.length] || EXISTING_BATCH;
    wave2.push(async () => {
      const assign = await gw('POST', `/api/v1/academics/batches/${batchId}/students`, jwt, {
        studentId: STUDENT_2,
        rollNo: `G1-W2-${stamp}-${i}`,
      });
      bump(assign, 'assign-wave2', { batchId });
      bump(
        await gw(
          'DELETE',
          `/api/v1/academics/batches/${batchId}/students/${STUDENT_2}?reason=${encodeURIComponent('G1 w2 cleanup')}`,
          jwt,
          null
        ),
        'remove-wave2',
        { batchId }
      );
    });
  }
  // more lists to push total ≥60
  for (let i = 0; i < 10; i++) {
    wave2.push(async () => {
      bump(await gw('GET', '/api/v1/academics/batches?page=0&size=20', jwt, null), 'list-wave2');
    });
  }
  await Promise.all(wave2.map((fn) => fn()));

  // Fill to ≥60 if short
  while (calls.length < 60) {
    bump(await gw('GET', '/api/v1/academics/batches?page=0&size=10', jwt, null), 'list-fill');
  }

  // Cleanup: remove any leftover assignment, then soft-delete via archive if possible
  for (const b of [...new Set(createdBatches)]) {
    await gw(
      'DELETE',
      `/api/v1/academics/batches/${b}/students/${STUDENT_2}?reason=${encodeURIComponent('G1 final cleanup')}`,
      jwt,
      null
    );
  }

  const report = {
    story: 'ACD-G-R04-01 G1',
    role: 'R08 HOD (Head of Department)',
    gateway: GW,
    totalCalls: calls.length,
    statusCounts,
    http500,
    poolerPreparedStmtFailures: poolerFailures,
    concurrentWave1Jobs: wave1.length,
    createdBatches: [...new Set(createdBatches)],
    pass: poolerFailures === 0,
  };

  fs.writeFileSync(path.join(evidenceDir, 'g1_results.json'), JSON.stringify({ ...report, calls }, null, 2));
  fs.writeFileSync(
    path.join(evidenceDir, 'created_ids.json'),
    JSON.stringify(
      {
        batches: report.createdBatches.map((id) => ({ id, table: 'acd.batches', phase: 'g1' })),
        assignments: assignments.map((a) => ({ ...a, table: 'acd.batch_students', phase: 'g1' })),
      },
      null,
      2
    )
  );

  console.log(JSON.stringify(report, null, 2));
  console.log(poolerFailures === 0 ? 'G1_PASS' : 'G1_FAIL_POOLER');
  process.exit(poolerFailures === 0 ? 0 : 1);
}

main().catch((e) => {
  console.error('G1_ERROR', e?.message || e);
  process.exit(3);
});
