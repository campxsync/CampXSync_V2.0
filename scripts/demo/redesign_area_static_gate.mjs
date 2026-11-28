/**
 * Static redesign gate for a named area.
 * Usage: node scripts/demo/redesign_area_static_gate.mjs <area>
 * Areas: shared-shell-public | student | faculty | college | iadm01..iadm08
 */
import fs from 'node:fs';
import path from 'node:path';

const area = process.argv[2] || 'shared-shell-public';
const root = process.cwd();
const read = (rel) => fs.readFileSync(path.join(root, rel), 'utf8');
const inventBan = ['SOC-2 Type II', 'NAAC/NIRF', 'FERPA Section 9'];

const AREAS = {
  'shared-shell-public': {
    files: [
      'frontend/src/components/shell/sidebar.tsx',
      'frontend/src/components/shell/topbar.tsx',
      'frontend/src/components/shell/breadcrumbs.tsx',
      'frontend/src/components/landing/campx-story-landing.tsx',
      'frontend/src/app/(auth)/login/page.tsx',
      'frontend/src/app/access-denied/page.tsx',
      'frontend/src/components/ui/button.tsx',
      'frontend/src/components/ui/card.tsx',
      'frontend/src/components/ui/input.tsx',
      'frontend/src/components/ui/empty-state.tsx',
      'frontend/src/components/ui/error-state.tsx',
      'frontend/src/components/ui/notice-banner.tsx',
    ],
    selectors: [
      'login-quick-student-documents',
      'login-quick-college-lifecycle',
      'login-quick-faculty-advisees',
      'iadm04-denied-sign-out',
    ],
    mustKeep: [
      'CampXSync',
      'demonstration placeholder',
      'Main Navigation',
      'Breadcrumb navigation',
      'demo-title',
    ],
    aria: ['aria-label="Main Navigation"', 'aria-label="Breadcrumb navigation"', 'aria-labelledby="demo-title"'],
  },
  student: {
    files: [
      'frontend/src/app/(dashboard)/student/page.tsx',
      'frontend/src/app/(dashboard)/student/documents/page.tsx',
      'frontend/src/app/(dashboard)/student/lifecycle/page.tsx',
    ],
    selectors: [
      'student-dashboard',
      'student-dashboard-heading',
      'student-account-link-status',
      'student-documents-heading',
    ],
    mustKeep: ['Account link status'],
    aria: ['aria-label="Account link status"'],
  },
  faculty: {
    files: [
      'frontend/src/app/(dashboard)/faculty/page.tsx',
      'frontend/src/app/(dashboard)/faculty/advisees/page.tsx',
    ],
    selectors: [],
    mustKeep: [],
    aria: [],
    globSelectorsFrom: 'frontend/src/app/(dashboard)/faculty',
  },
  college: {
    files: [
      'frontend/src/app/(dashboard)/college/page.tsx',
      'frontend/src/app/(dashboard)/college/security/page.tsx',
    ],
    selectors: [],
    mustKeep: [],
    aria: [],
    globSelectorsFrom: 'frontend/src/app/(dashboard)/college',
  },
  iadm01: {
    files: [
      'frontend/src/app/(dashboard)/platform/institutes/new/onboarding-wizard.tsx',
      'frontend/src/app/(dashboard)/platform/institutes/page.tsx',
    ],
    selectors: ['iadm01-onboard-wizard', 'iadm01-onboard-stepper', 'iadm01-field-name'],
    mustKeep: [],
    aria: [],
  },
  iadm06: {
    files: [
      'frontend/src/app/(dashboard)/platform/analytics/page.tsx',
      'frontend/src/app/(dashboard)/institution/analytics/page.tsx',
    ],
    selectors: [
      'iadm06-platform-desk',
      'iadm06-demo-values-label',
      'iadm06-access-denied',
      'iadm06-suppression-threshold',
    ],
    mustKeep: ['DEMO ONLY', 'WITHHELD'],
    aria: [],
  },
};

const cfg = AREAS[area];
if (!cfg) {
  console.error(`Unknown area: ${area}`);
  process.exit(2);
}

function collectTestIds(dirRel) {
  const dir = path.join(root, dirRel);
  if (!fs.existsSync(dir)) return [];
  const out = [];
  const walk = (d) => {
    for (const ent of fs.readdirSync(d, { withFileTypes: true })) {
      const p = path.join(d, ent.name);
      if (ent.isDirectory()) walk(p);
      else if (ent.name.endsWith('.tsx')) {
        const src = fs.readFileSync(p, 'utf8');
        for (const m of src.matchAll(/data-testid=["'`]([^"'`$]+)["'`]/g)) out.push(m[1]);
      }
    }
  };
  walk(dir);
  return [...new Set(out)];
}

let failed = 0;
const joined = cfg.files.map((f) => read(f)).join('\n');

for (const s of cfg.selectors) {
  const ok = joined.includes(s);
  if (!ok) failed += 1;
  console.log(`${ok ? 'PASS' : 'FAIL'} selector ${s}`);
}
for (const s of cfg.mustKeep) {
  const ok = joined.includes(s);
  if (!ok) failed += 1;
  console.log(`${ok ? 'PASS' : 'FAIL'} must-keep ${s}`);
}
for (const s of cfg.aria || []) {
  const ok = joined.includes(s);
  if (!ok) failed += 1;
  console.log(`${ok ? 'PASS' : 'FAIL'} aria ${s}`);
}
for (const b of inventBan) {
  const ok = !joined.includes(b);
  if (!ok) failed += 1;
  console.log(`${ok ? 'PASS' : 'FAIL'} must-not ${b}`);
}

if (cfg.globSelectorsFrom) {
  const ids = collectTestIds(cfg.globSelectorsFrom);
  console.log(`INFO ${area} data-testid count=${ids.length}`);
  if (ids.length === 0) {
    failed += 1;
    console.log('FAIL expected data-testid present in area pages');
  } else {
    console.log('PASS area has data-testid contract surface');
  }
}

console.log(failed === 0 ? `\nSTATIC GATE PASS (${area})` : `\nSTATIC GATE FAIL (${area}) count=${failed}`);
process.exit(failed === 0 ? 0 : 1);
