import fs from 'fs';
import path from 'path';
import { spawn } from 'child_process';
import crypto from 'crypto';

const REPO_ROOT = process.cwd();
const SVC_DIR = path.join(REPO_ROOT, 'services', 'hrm-services', 'hrm-05-payroll-fixation-service');
const PORT = 8119;
const BASE = `http://127.0.0.1:${PORT}`;
const TENANT_ID = 'a0000000-0000-0000-0000-000000000001';
const HR_USER_ID = crypto.randomUUID();
const EMP_ID = crypto.randomUUID();

function sleep(ms) { return new Promise((r) => setTimeout(r, ms)); }

function startService() {
  const cp = fs.readFileSync(path.join(SVC_DIR, 'classpath.txt'), 'utf8').trim();
  const proc = spawn('C:\\Java\\jdk\\bin\\java.exe', [
    '-Xms32m', '-Xmx128m',
    '-Dcampx.internal.auth.enabled=false',
    '-cp', `target\\classes;${cp}`,
    'com.campx.hrm.payroll.Hrm05Application',
    String(PORT),
  ], { cwd: SVC_DIR, stdio: 'ignore' });
  return proc;
}

async function waitHealth(timeoutMs = 20000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    try {
      const r = await fetch(`${BASE}/health`);
      if (r.status === 200) return await r.json();
    } catch {}
    await sleep(400);
  }
  throw new Error('HRM-05 did not become healthy on :8119');
}

function headers(role) {
  return {
    'Content-Type': 'application/json',
    'X-Tenant-Id': TENANT_ID,
    'X-User-Id': HR_USER_ID,
    'X-User-Role': role,
    'X-Correlation-Id': `rst-${Date.now()}`,
  };
}

async function main() {
  let proc = startService();
  try {
    const h1 = await waitHealth();
    const tag = `RST_${Date.now().toString().slice(-6)}`;
    const gRes = await fetch(`${BASE}/api/v1/hrm/05/pay-grades`, {
      method: 'POST',
      headers: headers('HR_MANAGER'),
      body: JSON.stringify({
        gradeCode: tag,
        name: `Restart Proof Grade ${tag}`,
        designationRef: 'ASST_PROF',
        minCtc: '500000.00',
        maxCtc: '1200000.00',
      }),
    });
    const gBody = await gRes.json();
    if (gRes.status !== 201) throw new Error(`Create grade failed: ${gRes.status} ${JSON.stringify(gBody)}`);

    const fRes = await fetch(`${BASE}/api/v1/hrm/05/fixations`, {
      method: 'POST',
      headers: headers('HR_OFFICER'),
      body: JSON.stringify({
        employeeId: EMP_ID,
        payGradeId: gBody.id,
        designationRef: 'ASST_PROF',
        fixationReason: 'NEW_HIRE',
        effectiveFrom: '2026-12-01',
        items: [
          { componentCode: 'BASIC', componentName: 'Basic', category: 'EARNING', formulaType: 'FIXED', value: '45000' },
          { componentCode: 'HRA', componentName: 'HRA', category: 'ALLOWANCE', formulaType: 'PCT_OF_BASIC', value: '40' },
        ],
      }),
    });
    const fBody = await fRes.json();
    if (fRes.status !== 201) throw new Error(`Create fixation failed: ${fRes.status} ${JSON.stringify(fBody)}`);

    // Stop :8119
    proc.kill();
    await sleep(1500);

    // Restart :8119
    proc = startService();
    const h2 = await waitHealth();

    const getRes = await fetch(`${BASE}/api/v1/hrm/05/fixations`, { headers: headers('HR_MANAGER') });
    const getBody = await getRes.json();
    const found = (getBody.items || []).find((x) => x.id === fBody.id);

    const outDir = path.join(REPO_ROOT, 'docs', 'hrm', 'hrm-05', 'evidence', 'restart');
    fs.mkdirSync(outDir, { recursive: true });
    const proof = {
      storyId: 'US-003',
      target: 'azulbaxszsqxymqmlwfe',
      servicePort: PORT,
      healthBefore: h1.status,
      healthAfter: h2.status,
      createdGradeId: gBody.id,
      createdFixationId: fBody.id,
      gradeCode: tag,
      createGradeStatus: gRes.status,
      createFixationStatus: fRes.status,
      readBackAfterRestartStatus: getRes.status,
      persistedAfterRestart: Boolean(found && found.totalCtcAnnual === fBody.totalCtcAnnual),
      timestamp: new Date().toISOString(),
    };
    fs.writeFileSync(path.join(outDir, 'RESTART_PROOF.json'), JSON.stringify(proof, null, 2));
    console.log(JSON.stringify(proof, null, 2));
    if (!proof.persistedAfterRestart) process.exit(1);
  } finally {
    try { proc.kill(); } catch {}
  }
}

main().catch((err) => { console.error(err); process.exit(1); });
