import React from 'react';
import { Eye, Network, Shield } from 'lucide-react';
import { cn } from '@/lib/utils';

export const COLLEGE_DEMO_NODE = '#ENG-CORVALLIS (DEMO)';

export type CadmDeskKey =
  | 'dashboard'
  | 'documents'
  | 'lifecycle'
  | 'governance'
  | 'security'
  | 'guardians'
  | 'students'
  | 'faculty'
  | 'departments'
  | 'batches'
  | 'enrollment'
  | 'timetable'
  | 'attendance'
  | 'audit'
  | 'account-provisioning'
  | 'admissions'
  | 'admissions-approvals'
  | 'admissions-intakes'
  | 'admissions-offers'
  | 'application-detail';

export interface CadmDeskMeta {
  eyebrow: string;
  title: string;
  description: string;
  badge?: string;
}

export const CADM_DESK_META: Record<CadmDeskKey, CadmDeskMeta> = {
  dashboard: {
    eyebrow: 'CADM ORCHESTRATION',
    title: 'College dashboard',
    description:
      'Collegiate administration workspace for College of Engineering (#ENG-CORVALLIS DEMO). Scoped operational overview and department routing.',
    badge: 'R04 COLLEGE ADMIN',
  },
  documents: {
    eyebrow: 'ENCLAVE CREDENTIAL DESK (DEMO)',
    title: 'CADM - Documents',
    description:
      'Collegiate document verification desk, incoming student credential dossier review, official transcript ingestion, and attestation queue scoped to Enclave #ENG-CORVALLIS (DEMO ONLY).',
  },
  lifecycle: {
    eyebrow: 'CADM - LIFECYCLE • DEMO VALUES ONLY',
    title: 'Lifecycle',
    description:
      'Collegiate student lifecycle events, academic leave petitions, program status adjustments, and graduation audit filings scoped to the College of Engineering Enclave (DEMO ONLY).',
    badge: 'R31 / R04',
  },
  governance: {
    eyebrow: 'Collegiate Enclave Governance',
    title: 'CADM - Governance',
    description:
      'Policy enforcement matrices, localized FERPA/HIPAA lifecycle schedules, and student subject data privacy petitions scoped to the Engineering College Enclave.',
  },
  security: {
    eyebrow: 'Collegiate Enclave Governance',
    title: 'CADM - Security',
    description:
      'Node #ENG-CORVALLIS (DEMO) · Federated collegiate node · Read-only collegiate security posture and published standards.',
  },
  guardians: {
    eyebrow: 'COLLEGIATE PROXY DESK (DEMO)',
    title: 'Guardians',
    description:
      'Collegiate parent and guardian proxy records, emergency contact authorizations, and FERPA disclosure releases scoped to Enclave #ENG-CORVALLIS (DEMO ONLY).',
  },
  students: {
    eyebrow: 'COLLEGIATE STUDENT REGISTER (DEMO)',
    title: 'Students',
    description:
      'Collegiate enrolled scholar roster, program batch allocations, and academic standing registry scoped to Enclave #ENG-CORVALLIS (DEMO ONLY).',
  },
  faculty: {
    eyebrow: 'COLLEGIATE FACULTY REGISTER (DEMO)',
    title: 'CADM - Faculty Directory',
    description:
      'Collegiate faculty registry, departmental chairs, instructional appointments, and advisory load allocations scoped to Enclave #ENG-CORVALLIS (DEMO ONLY).',
  },
  departments: {
    eyebrow: 'ACADEMIC ORG CHART (DEMO)',
    title: 'Departments',
    description:
      'Academic department hierarchy, degree program catalogs, and collegiate organizational nodes for the Engineering Enclave (DEMO ONLY).',
  },
  batches: {
    eyebrow: 'COHORT ALLOCATION DESK (DEMO)',
    title: 'Batches',
    description:
      'Collegiate intake cohorts, section allocations, and batch capacity planning for degree programs (DEMO ONLY).',
  },
  enrollment: {
    eyebrow: 'COURSE REGISTRATION DESK (DEMO)',
    title: 'Enrollment',
    description:
      'Monitor active course seat allocations, credit load verifications, and add/drop period request queues.',
  },
  timetable: {
    eyebrow: 'INSTRUCTIONAL SCHEDULING (DEMO)',
    title: 'Timetable',
    description:
      'Published collegiate timetable slots, room assignments, and faculty teaching load grid scoped to #ENG-CORVALLIS (DEMO).',
  },
  attendance: {
    eyebrow: 'STATUTORY ATTENDANCE DESK (DEMO)',
    title: 'CADM - Attendance',
    description:
      'Institutional attendance oversight, session submission tracking, shortage metrics, and audited attendance records.',
  },
  audit: {
    eyebrow: 'GOVERNANCE AUDIT TRAIL (DEMO)',
    title: 'Audit',
    description:
      'Tamper-evident administrative mutation log and collegiate governance audit events for the Engineering Enclave.',
  },
  'account-provisioning': {
    eyebrow: 'IDENTITY PROVISIONING (DEMO)',
    title: 'Account Provisioning',
    description:
      'Collegiate identity onboarding, role grants, and first-login credential handover for students and faculty (DEMO ONLY).',
  },
  admissions: {
    eyebrow: 'ADMISSIONS ORCHESTRATION (DEMO)',
    title: 'CADM - Admissions',
    description:
      'Undergraduate and graduate applicant pipelines, collegiate intake routing, and department admissions decisions (DEMO ONLY).',
  },
  'admissions-approvals': {
    eyebrow: 'DEAN APPROVAL QUEUE (DEMO)',
    title: 'Approvals',
    description:
      'Pending collegiate admission endorsements, dean clearance queue, and departmental approval workflows (DEMO ONLY).',
  },
  'admissions-intakes': {
    eyebrow: 'INTAKE CYCLE PLANNING (DEMO)',
    title: 'Intakes',
    description:
      'Collegiate applicant intake windows, program cohort allocations, and active admission cycle schedules (DEMO ONLY).',
  },
  'admissions-offers': {
    eyebrow: 'ADMISSION OFFERS DESK (DEMO)',
    title: 'Offers',
    description:
      'Conditional and final admission offers, enrollment handover triggers, and offer letter issuance (DEMO ONLY).',
  },
  'application-detail': {
    eyebrow: 'APPLICANT DOSSIER (DEMO)',
    title: 'Application detail',
    description:
      'Single applicant dossier review, document checklist, departmental scoring, and admission decision actions (DEMO ONLY).',
  },
};

export function getCadmDeskMeta(key: CadmDeskKey): CadmDeskMeta {
  return CADM_DESK_META[key];
}

/** Stitch-aligned section surface for functional blocks (logic/testids unchanged inside). */
export const collegeDeskSectionClass =
  'rounded-xl border border-slate-200/80 bg-white/90 shadow-sm backdrop-blur-sm';

export function CollegeDeskShell({
  children,
  className,
  'data-testid': testId,
}: {
  children: React.ReactNode;
  className?: string;
  'data-testid'?: string;
}) {
  return (
    <div data-testid={testId} className={cn('relative mx-auto w-full max-w-[80rem] space-y-6', className)}>
      <div
        aria-hidden
        className="pointer-events-none absolute -left-20 -top-12 -z-10 h-96 w-96 rounded-full bg-blue-500/10 blur-[100px]"
      />
      <div
        aria-hidden
        className="pointer-events-none absolute right-0 top-48 -z-10 h-[28rem] w-[28rem] rounded-full bg-violet-500/10 blur-[120px]"
      />
      <div
        aria-hidden
        className="pointer-events-none absolute left-1/3 top-96 -z-10 h-80 w-80 rounded-full bg-fuchsia-500/10 blur-[90px]"
      />
      <div className="relative space-y-6">{children}</div>
    </div>
  );
}

export function CollegeDemoContextStrip({
  screenLabel,
  className,
}: {
  screenLabel: string;
  className?: string;
}) {
  return (
    <div
      className={cn(
        'flex flex-col gap-3 rounded-xl border border-indigo-100/80 bg-indigo-50/40 px-4 py-2.5 shadow-sm backdrop-blur-md md:flex-row md:items-center md:justify-between',
        className,
      )}
    >
      <div className="flex flex-wrap items-center gap-2.5">
        <span className="inline-flex items-center gap-1.5 rounded-full bg-rose-100 px-2.5 py-0.5 font-mono text-[10px] font-bold uppercase tracking-wider text-rose-800">
          <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-rose-600" />
          DEMO VIEW • READ-ONLY
        </span>
        <span className="text-xs font-medium text-slate-600">CADM — {screenLabel}</span>
      </div>
      <div className="flex flex-wrap items-center gap-2 text-[10px] font-semibold uppercase tracking-wide text-slate-600">
        <span className="inline-flex items-center gap-1 rounded-full bg-white/90 px-2 py-0.5 shadow-sm">
          <Network className="h-3 w-3 text-blue-600" />
          {COLLEGE_DEMO_NODE}
        </span>
        <span className="inline-flex items-center gap-1 rounded-full bg-white/90 px-2 py-0.5 shadow-sm">
          <Shield className="h-3 w-3 text-violet-600" />
          R04 COLLEGE ADMIN (DEMO)
        </span>
        <span className="hidden items-center gap-1 rounded-full bg-white/90 px-2 py-0.5 shadow-sm sm:inline-flex">
          <Eye className="h-3 w-3 text-fuchsia-700" />
          DEMO ENVIRONMENT
        </span>
      </div>
    </div>
  );
}