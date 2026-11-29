/**
 * Static redesign gate for Phase 3 trial screens.
 * Checks that selector contracts and must-keep label strings still exist in source.
 * Does not start the stack. Run: node scripts/demo/redesign_trial_static_gate.mjs
 */
import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();
const read = (rel) => fs.readFileSync(path.join(root, rel), 'utf8');

const checks = [
  {
    area: 'login',
    file: 'frontend/src/app/(auth)/login/page.tsx',
    selectors: [
      'login-quick-student-documents',
      'login-quick-college-lifecycle',
      'login-quick-faculty-advisees',
    ],
    mustKeep: ['CampXSync', 'Quick Dev Testing Sign-In'],
  },
  {
    area: 'iadm06',
    file: 'frontend/src/app/(dashboard)/platform/analytics/page.tsx',
    selectors: [
      'iadm06-platform-desk',
      'iadm06-demo-values-label',
      'iadm06-access-denied',
      'iadm06-suppression-threshold',
      'iadm06-fault-controls',
      'iadm06-export-request',
      'iadm06-withheld-',
    ],
    mustKeep: ['DEMO ONLY', 'WITHHELD'],
  },
  {
    area: 'iadm01-wizard',
    file: 'frontend/src/app/(dashboard)/platform/institutes/new/onboarding-wizard.tsx',
    selectors: [
      'iadm01-onboard-wizard',
      'iadm01-onboard-stepper',
      'iadm01-field-name',
      'iadm01-register-submit',
      'iadm01-notification-deferred',
    ],
    mustKeep: [],
  },
  {
    area: 'student',
    file: 'frontend/src/app/(dashboard)/student/page.tsx',
    selectors: [
      'student-dashboard',
      'student-dashboard-heading',
      'student-account-link-status',
      'student-dashboard-error',
      'student-dashboard-empty',
    ],
    mustKeep: ['Account link status'],
  },
];

let failed = 0;
for (const c of checks) {
  const src = read(c.file);
  const missingSel = c.selectors.filter((s) => !src.includes(s));
  const missingKeep = c.mustKeep.filter((s) => !src.includes(s));
  const ok = missingSel.length === 0 && missingKeep.length === 0;
  if (!ok) failed += 1;
  console.log(
    `${ok ? 'PASS' : 'FAIL'} ${c.area}` +
      (missingSel.length ? ` missing-selectors=[${missingSel.join(', ')}]` : '') +
      (missingKeep.length ? ` missing-must-keep=[${missingKeep.join(', ')}]` : '')
  );
}

// Must-not: redesign must not add invented certification claims on trial pages
const inventBan = ['SOC-2 Type II', 'NAAC/NIRF', 'FERPA Section 9'];
for (const rel of [
  'frontend/src/app/(auth)/login/page.tsx',
  'frontend/src/app/(dashboard)/platform/analytics/page.tsx',
  'frontend/src/app/(dashboard)/student/page.tsx',
]) {
  const src = read(rel);
  const hits = inventBan.filter((b) => src.includes(b));
  const ok = hits.length === 0;
  if (!ok) failed += 1;
  console.log(`${ok ? 'PASS' : 'FAIL'} must-not-invent ${rel}${hits.length ? ` hits=[${hits.join(', ')}]` : ''}`);
}

console.log(failed === 0 ? '\nSTATIC GATE PASS' : `\nSTATIC GATE FAIL (${failed})`);
process.exit(failed === 0 ? 0 : 1);
