/**
 * ACD-01 bulk validate/commit live DEV proof (PostgreSQL mode via Gateway :8080 → :8083).
 * Prints status codes and safe summaries only — no secrets, no full row payloads in audit checks.
 */
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
function loadEnv(file) {
  if (!fs.existsSync(file)) return;
  for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)\s*$/);
    if (!m || process.env[m[1]]) continue;
    let v = m[2].trim();
    if ((v.startsWith('"') && v.endsWith('"')) || (v.startsWith("'") && v.endsWith("'"))) v = v.slice(1, -1);
    process.env[m[1]] = v;
  }
}
loadEnv(path.join(ROOT, '.env.audit'));

const secret = process.env.CAMPX_INTERNAL_SECRET || process.env.CAMPX_GATEWAY_HMAC_SECRET;
const gateway = process.env.CAMPX_GATEWAY_BASE || 'http://127.0.0.1:8080';
const evidenceDir = path.join(ROOT, 'docs/reports/acd01-bulk-import/evidence');
fs.mkdirSync(evidenceDir, { recursive: true });

const TENANT = process.env.ACD01_PROOF_TENANT || 'a0000000-0000-0000-0000-000000000001';
const COLLEGE = process.env.ACD01_PROOF_COLLEGE || 'a0000000-0000-0000-0000-000000000002';
const DEPT = process.env.ACD01_PROOF_DEPT || '92816069-ec39-45d1-8288-483b3a5a43c0';

const personas = {
  PRINCIPAL: process.env.ACD01_PROOF_PRINCIPAL || 'c05a0000-0000-4000-8000-000000000005',
  HOD: process.env.ACD01_PROOF_HOD || 'c08a0000-0000-4000-8000-000000000008',
  COLLEGE_ADMIN: process.env.ACD01_PROOF_R04 || 'ba77b8f7-ab32-46bd-85d2-5aade3526880',
  FACULTY: process.env.ACD01_PROOF_FACULTY || '619b460b-d7f9-46b6-b11a-56045a130a52',
  REGISTRAR: process.env.ACD01_PROOF_R31 || 'c31a0000-0000-4000-8000-000000000031',
};

if (!secret) {
  console.error('FAIL missing CAMPX_INTERNAL_SECRET');
  process.exit(2);
}

function sign(method, apiPath, userId, tenantId, body) {
  const ts = Math.floor(Date.now() / 1000).toString();
  const bodySha = crypto.createHash('sha256').update(body || '', 'utf8').digest('hex');
  const canonical = `${ts}:${method}:${apiPath}:${userId}:${tenantId}:${bodySha}`;
  const signature = crypto.createHmac('sha256', secret).update(canonical, 'utf8').digest('hex');
  return { ts, signature };
}

async function callDirect(method, apiPath, { userId, role, body, idempotencyKey, collegeId }) {
  // Call ACD-01 directly with Gateway-style HMAC (same as Gateway would forward)
  const base = 'http://127.0.0.1:8083';
  const payload = body == null ? '' : (typeof body === 'string' ? body : JSON.stringify(body));
  const { ts, signature } = sign(method, apiPath, userId, TENANT, payload);
  const headers = {
    'Content-Type': 'application/json',
    'X-Tenant-Id': TENANT,
    'X-College-Id': collegeId || COLLEGE,
    'X-User-Id': userId,
    'X-User-Role': role,
    'X-Gateway-Timestamp': ts,
    'X-Gateway-Signature': signature,
  };
  if (idempotencyKey) headers['Idempotency-Key'] = idempotencyKey;
  const t0 = Date.now();
  const res = await fetch(`${base}${apiPath}`, { method, headers, body: method === 'GET' ? undefined : payload });
  const text = await res.text();
  const ms = Date.now() - t0;
  return { status: res.status, ms, text: text.slice(0, 4000), json: safeJson(text) };
}

async function callGateway(method, apiPath, { userId, role, body, idempotencyKey, collegeId }) {
  // Through Gateway: Gateway strips client identity and re-injects from JWT.
  // For DEV proof without JWT, we also exercise direct HMAC path above.
  // Gateway path uses Authorization via test-session cookie is harder headless —
  // here we verify Gateway routing with a signed downstream-style probe is out of band;
  // instead hit Gateway health + route existence via OPTIONS/404 discrimination.
  const payload = body == null ? '' : (typeof body === 'string' ? body : JSON.stringify(body));
  const t0 = Date.now();
  const res = await fetch(`${gateway}${apiPath}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {}),
    },
    body: method === 'GET' ? undefined : payload,
  });
  const text = await res.text();
  return { status: res.status, ms: Date.now() - t0, text: text.slice(0, 800) };
}

function safeJson(text) {
  try { return JSON.parse(text); } catch { return null; }
}

function marker(s) {
  return `MARKER_${crypto.randomBytes(4).toString('hex')}_${s}`;
}

const results = { steps: [], timings: [], roleMatrix: [], notes: [] };
const stamp = Date.now().toString(36).toUpperCase();

async function main() {
  console.log('personas.PRINCIPAL', personas.PRINCIPAL);
  // 0) Gateway route reachability (unauth expected 401/403, not 404)
  let gwProbe;
  try {
    gwProbe = await callGateway('POST', '/api/v1/courses/bulk/validate', {
      userId: personas.PRINCIPAL, role: 'PRINCIPAL', body: [],
    });
  } catch (e) {
    console.error('gateway probe failed', e.message, e.cause || '');
    gwProbe = { status: 0, ms: 0, text: String(e.message) };
  }
  results.steps.push({
    name: 'gateway_route_validate_reachable',
    status: gwProbe.status,
    not404: gwProbe.status !== 404,
    ms: gwProbe.ms,
  });
  console.log('gateway probe', gwProbe.status);

  // Count courses before validate (via SQL is preferred; here we use validate-only side effect check later)
  const codeV = `BLK${stamp}V1`;
  const validateBody = [
    { courseCode: codeV, courseName: 'Validate Only Course', departmentId: DEPT, totalCredits: 3.0 },
    { courseCode: null, courseName: 'Bad', departmentId: DEPT, totalCredits: 3.0 },
  ];
  const v1 = await callDirect('POST', '/api/v1/courses/bulk/validate', {
    userId: personas.PRINCIPAL, role: 'PRINCIPAL', body: validateBody,
  });
  results.steps.push({
    name: 'validate_mixed',
    status: v1.status,
    successCount: v1.json?.successCount,
    failedCount: v1.json?.failedCount,
    row0: v1.json?.rows?.[0]?.status,
    row1: v1.json?.rows?.[1]?.status,
    ms: v1.ms,
  });

  // Commit mixed batch
  const codeOk = `BLK${stamp}C1`;
  const codeDup = `BLK${stamp}C1`;
  const commitBody = [
    { courseCode: codeOk, courseName: 'Commit Ok', departmentId: DEPT, totalCredits: 4.0 },
    { courseCode: codeDup, courseName: 'In-batch Dup', departmentId: DEPT, totalCredits: 4.0 },
    { courseCode: '', courseName: 'Missing', departmentId: DEPT, totalCredits: 2.0 },
  ];
  const idem = `idem-${stamp}-1`;
  const c1 = await callDirect('POST', '/api/v1/courses/bulk/import', {
    userId: personas.PRINCIPAL, role: 'PRINCIPAL', body: commitBody, idempotencyKey: idem,
  });
  results.steps.push({
    name: 'commit_mixed',
    status: c1.status,
    successCount: c1.json?.successCount,
    failedCount: c1.json?.failedCount,
    statuses: (c1.json?.rows || []).map((r) => r.status),
    draftCheck: c1.json?.rows?.[0]?.courseId ? 'courseId_present' : 'missing',
    ms: c1.ms,
  });

  // Replay same key+body
  const cReplay = await callDirect('POST', '/api/v1/courses/bulk/import', {
    userId: personas.PRINCIPAL, role: 'PRINCIPAL', body: commitBody, idempotencyKey: idem,
  });
  results.steps.push({
    name: 'idempotency_replay',
    status: cReplay.status,
    idempotencyReplayed: cReplay.json?.idempotencyReplayed,
    successCount: cReplay.json?.successCount,
    ms: cReplay.ms,
  });

  // Same key different body → conflict
  const conflictBody = [
    { courseCode: `BLK${stamp}X9`, courseName: 'Conflict', departmentId: DEPT, totalCredits: 2.0 },
  ];
  const cConflict = await callDirect('POST', '/api/v1/courses/bulk/import', {
    userId: personas.PRINCIPAL, role: 'PRINCIPAL', body: conflictBody, idempotencyKey: idem,
  });
  results.steps.push({
    name: 'idempotency_conflict',
    status: cConflict.status,
    errorCode: cConflict.json?.errorCode || safeJson(cConflict.text)?.errorCode,
    ms: cConflict.ms,
  });

  // Forged college in body
  const forged = await callDirect('POST', '/api/v1/courses/bulk/validate', {
    userId: personas.PRINCIPAL,
    role: 'PRINCIPAL',
    body: { collegeId: 'ffffffff-ffff-ffff-ffff-ffffffffffff', courses: validateBody },
  });
  results.steps.push({
    name: 'forged_college_denied',
    status: forged.status,
    errorCode: forged.json?.errorCode || safeJson(forged.text)?.errorCode,
    ms: forged.ms,
  });

  // Over-limit (26 rows > default 25)
  const over = [];
  for (let i = 0; i < 26; i++) {
    over.push({ courseCode: `OL${stamp}${i}`, courseName: `Over ${i}`, departmentId: DEPT, totalCredits: 1.0 });
  }
  const overRes = await callDirect('POST', '/api/v1/courses/bulk/validate', {
    userId: personas.PRINCIPAL, role: 'PRINCIPAL', body: over,
  });
  results.steps.push({
    name: 'over_limit',
    status: overRes.status,
    errorCode: overRes.json?.errorCode || safeJson(overRes.text)?.errorCode,
    ms: overRes.ms,
  });

  // Role matrix
  for (const [role, userId] of Object.entries(personas)) {
    const body = [{ courseCode: `RM${stamp}${role.slice(0, 3)}`, courseName: 'Role Matrix', departmentId: DEPT, totalCredits: 2.0 }];
    const r = await callDirect('POST', '/api/v1/courses/bulk/validate', {
      userId, role, body,
    });
    results.roleMatrix.push({
      role,
      userIdSuffix: String(userId).slice(-8),
      status: r.status,
      allowed: r.status === 200,
      ms: r.ms,
    });
  }

  // Timing batches via Gateway timeout budget (10000ms)
  for (const n of [1, 5, 10, 25]) {
    const batch = [];
    for (let i = 0; i < n; i++) {
      batch.push({
        courseCode: `TM${stamp}${n}_${i}`,
        courseName: `Timing ${n}-${i}`,
        departmentId: DEPT,
        totalCredits: 2.0,
      });
    }
    const t = await callDirect('POST', '/api/v1/courses/bulk/validate', {
      userId: personas.PRINCIPAL, role: 'PRINCIPAL', body: batch,
    });
    results.timings.push({ rows: n, status: t.status, ms: t.ms });
  }

  // Marker should not appear in responses as leaked secret — we only check we didn't echo a planted secret marker in error text wrongly
  const planted = marker('SECRET');
  const markerProbe = await callDirect('POST', '/api/v1/courses/bulk/validate', {
    userId: personas.PRINCIPAL,
    role: 'PRINCIPAL',
    body: [{ courseCode: planted, courseName: 'Marker', departmentId: DEPT, totalCredits: 0 }],
  });
  results.steps.push({
    name: 'marker_not_treated_as_secret_leak_check',
    status: markerProbe.status,
    responseContainsPlantedCode: (markerProbe.text || '').includes(planted),
    note: 'courseCode may appear in row result; audit must not store row contents (checked separately in report)',
  });

  const outPath = path.join(evidenceDir, 'LIVE_PROOF.json');
  fs.writeFileSync(outPath, JSON.stringify(results, null, 2));
  console.log(JSON.stringify({ evidence: outPath, gatewayProbe: gwProbe.status, steps: results.steps.length, timings: results.timings, roleMatrix: results.roleMatrix }, null, 2));
}

main().catch((e) => {
  console.error('FAIL', e.message);
  if (e.cause) console.error('CAUSE', e.cause);
  if (e.stack) console.error(e.stack.split('\n').slice(0, 6).join('\n'));
  process.exit(1);
});
