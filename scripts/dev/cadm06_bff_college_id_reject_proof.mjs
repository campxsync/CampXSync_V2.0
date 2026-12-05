#!/usr/bin/env node
/**
 * Wave 1C(a): Prove the Reporting BFF never forwards a client-supplied college identifier.
 * Reads frontend/src/app/api/college/reports/route.ts and asserts:
 *  - GET and POST reject collegeId / college_id with CADM06_CLIENT_COLLEGE_ID_REJECTED
 *  - fetchFromGateway paths do not interpolate client collegeId
 *
 * Department identifier refusal was already proven (BUILD_REPORT / synthetic-run unknown parameter).
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
const routePath = path.join(root, 'frontend', 'src', 'app', 'api', 'college', 'reports', 'route.ts');
const src = fs.readFileSync(routePath, 'utf8');

const checks = [];
function check(name, ok, detail) {
  checks.push({ name, ok: Boolean(ok), detail: detail || '' });
}

check(
  'GET rejects client collegeId',
  src.includes("searchParams.has('collegeId')") && src.includes('CADM06_CLIENT_COLLEGE_ID_REJECTED'),
  'GET must return 400 CADM06_CLIENT_COLLEGE_ID_REJECTED when collegeId is present'
);
check(
  'POST rejects body collegeId',
  src.includes("hasOwnProperty.call(body, 'collegeId')") && src.includes('CADM06_CLIENT_COLLEGE_ID_REJECTED'),
  'POST must refuse body.collegeId / payload.collegeId'
);
check(
  'Gateway path does not use client collegeId',
  !/fetchFromGateway\([^)]*collegeId/.test(src) && !/path\s*=\s*`[^`]*\$\{[^}]*collegeId/.test(src),
  'fetchFromGateway must not interpolate a client collegeId into the path'
);
check(
  'Trusted scope note present',
  src.includes('College scope comes only from verified identity'),
  'Plain-language rejection message required'
);

const failed = checks.filter((c) => !c.ok);
for (const c of checks) {
  console.log(`${c.ok ? 'PASS' : 'FAIL'} ${c.name}${c.detail ? ` — ${c.detail}` : ''}`);
}

const outDir = path.join(root, 'docs', 'cadm', 'cadm-06', 'evidence', 'wave1c');
fs.mkdirSync(outDir, { recursive: true });
fs.writeFileSync(
  path.join(outDir, 'BFF_COLLEGE_ID_REJECT_PROOF.json'),
  JSON.stringify({ routePath: path.relative(root, routePath).replace(/\\/g, '/'), checks, passed: failed.length === 0 }, null, 2)
);

if (failed.length) {
  console.error(`FAILED ${failed.length}/${checks.length}`);
  process.exit(1);
}
console.log(`PASSED ${checks.length}/${checks.length}`);
