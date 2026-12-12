/**
 * HRM-06 Restart Proof (US-003):
 * 1. Starts HRM-06 on :8120 against DEV Supabase (azulbaxszsqxymqmlwfe)
 * 2. Creates persisted requisition + posting + application via HTTP
 * 3. Stops :8120 cleanly
 * 4. Restarts :8120
 * 5. Verifies GET /requisitions and GET /audit-trail return identical persisted records
 * 6. Writes docs/hrm/hrm-06/evidence/restart/RESTART_PROOF.json
 */
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';

const REPO = 'D:/CampXSync/CampXSync_V2.0';
const SVC_DIR = path.join(REPO, 'services/hrm-services/hrm-06-recruitment-onboarding-service');
const OUT_FILE = path.join(REPO, 'docs/hrm/hrm-06/evidence/restart/RESTART_PROOF.json');

function loadEnvAudit() {
  const env = { ...process.env };
  const p = path.join(REPO, '.env.audit');
  if (fs.existsSync(p)) {
    for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
      const t = line.trim();
      if (!t || t.startsWith('#') || !t.includes('=')) continue;
      const eq = t.indexOf('=');
      const k = t.slice(0, eq).trim();
      let v = t.slice(eq + 1).trim();
      if ((v.startsWith('"') && v.endsWith('"')) || (v.startsWith("'") && v.endsWith("'"))) v = v.slice(1, -1);
      if (!env[k]) env[k] = v;
    }
  }
  return env;
}

function startHrm06(env) {
  const cp = fs.readFileSync(path.join(SVC_DIR, 'classpath.txt'), 'utf8').trim();
  return spawn(
    'C:/Java/jdk/bin/java.exe',
    ['-Xms32m', '-Xmx96m', '-Dcampx.internal.auth.enabled=false', '-cp', `target\\classes;${cp}`, 'com.campx.hrm.recruitment.Hrm06Application', '8120'],
    { cwd: SVC_DIR, env, stdio: 'ignore' }
  );
}

async function waitForHealth(timeoutMs = 15000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    try {
      const r = await fetch('http://localhost:8120/health');
      if (r.ok) return true;
    } catch {}
    await new Promise((r) => setTimeout(r, 400));
  }
  throw new Error('HRM-06 :8120 did not become healthy in time');
}

async function api(method, subPath, headers, body) {
  const r = await fetch(`http://localhost:8120/api/v1/hrm/06${subPath}`, {
    method,
    headers: { 'Content-Type': 'application/json', ...headers },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await r.text();
  return { status: r.status, body: text ? JSON.parse(text) : {} };
}

async function main() {
  const env = loadEnvAudit();
  const tenantId = env.DEMO_TENANT_ID || 'a0000000-0000-0000-0000-000000000001';
  const collegeId = env.DEMO_COLLEGE_ID || '017bc470-649a-48ae-8a6f-8161894db8ff';
  const deptId = crypto.randomUUID();
  const hrId = crypto.randomUUID();
  const r05Id = crypto.randomUUID();
  const candId = crypto.randomUUID();

  let proc = startHrm06(env);
  try {
    await waitForHealth();
    const hrHdr = { 'X-Tenant-Id': tenantId, 'X-User-Id': hrId, 'X-User-Role': 'HR_MANAGER', 'X-College-Id': collegeId, 'X-Department-Id': deptId };
    const r05Hdr = { 'X-Tenant-Id': tenantId, 'X-User-Id': r05Id, 'X-User-Role': 'PRINCIPAL', 'X-College-Id': collegeId };
    const candHdr = { 'X-Tenant-Id': tenantId, 'X-User-Id': candId, 'X-User-Role': 'CANDIDATE', 'X-College-Id': collegeId };

    const req = await api('POST', '/requisitions', hrHdr, {
      title: 'Restart Proof Lecturer',
      designationRef: 'LECTURER',
      employmentType: 'REGULAR',
      staffCategory: 'TEACHING',
      postType: 'NEW_POST',
      approvedVacancies: 2,
    });
    if (req.status !== 201) throw new Error(`Create req failed: ${req.status} ${JSON.stringify(req.body)}`);
    const reqId = req.body.id;

    await api('POST', `/requisitions/${reqId}/submit`, hrHdr, {});
    await api('POST', `/requisitions/${reqId}/approve`, r05Hdr, { version: 2 });

    const post = await api('POST', '/postings', hrHdr, {
      requisitionId: reqId,
      channel: 'EXTERNAL',
      openAt: new Date(Date.now() - 60000).toISOString(),
      closeAt: new Date(Date.now() + 7 * 86400000).toISOString(),
    });
    if (post.status !== 201) throw new Error(`Create posting failed: ${post.status}`);

    const app = await api('POST', '/candidate/applications', candHdr, {
      postingId: post.body.id,
      fullName: 'Restart Proof Candidate',
      email: `restart-${Date.now()}@example.edu`,
      consentTextVersion: 'v1.1',
    });
    if (app.status !== 201) throw new Error(`Apply failed: ${app.status} ${JSON.stringify(app.body)}`);

    // Stop :8120
    proc.kill('SIGTERM');
    await new Promise((r) => setTimeout(r, 1500));

    // Restart :8120
    proc = startHrm06(env);
    await waitForHealth();

    const afterReqs = await api('GET', '/requisitions', hrHdr);
    const afterApps = await api('GET', '/applications', hrHdr);
    const afterAudit = await api('GET', '/audit-trail', hrHdr);

    const foundReq = (afterReqs.body.items || []).some((x) => x.id === reqId);
    const foundApp = (afterApps.body.items || []).some((x) => x.id === app.body.id);
    const foundAudit = (afterAudit.body.items || []).some((x) => x.applicationId === app.body.id);

    const proof = {
      story: 'US-003',
      service: 'hrm-06-recruitment-onboarding-service',
      port: 8120,
      targetDatabase: 'azulbaxszsqxymqmlwfe',
      executedAt: new Date().toISOString(),
      requisitionId: reqId,
      postingId: post.body.id,
      applicationId: app.body.id,
      persistedAfterRestart: {
        requisitionFound: foundReq,
        applicationFound: foundApp,
        auditStageHistoryFound: foundAudit,
      },
      passed: Boolean(foundReq && foundApp && foundAudit),
    };

    fs.mkdirSync(path.dirname(OUT_FILE), { recursive: true });
    fs.writeFileSync(OUT_FILE, JSON.stringify(proof, null, 2));
    console.log(JSON.stringify(proof, null, 2));
    if (!proof.passed) process.exit(1);
  } finally {
    try { proc.kill('SIGTERM'); } catch {}
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
