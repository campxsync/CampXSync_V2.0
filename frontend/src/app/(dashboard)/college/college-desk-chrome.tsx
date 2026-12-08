import React from 'react';
import { cn } from '@/lib/utils';

export type CadmDeskKey =
  | 'dashboard'
  | 'profile'
  | 'documents'
  | 'lifecycle'
  | 'governance'
  | 'security'
  | 'guardians'
  | 'students'
  | 'faculty'
  | 'departments'
  | 'batches'
  | 'courses'
  | 'subjects'
  | 'curricula'
  | 'assessments'
  | 'academic-calendar'
  | 'learning-resources'
  | 'academic-analytics'
  | 'enrollment'
  | 'timetable'
  | 'attendance'
  | 'audit'
  | 'account-provisioning'
  | 'admissions'
  | 'admissions-approvals'
  | 'admissions-intakes'
  | 'admissions-offers'
  | 'application-detail'
  | 'users'
  | 'users-list'
  | 'users-invite'
  | 'users-detail'
  | 'users-action'
  | 'users-roles'
  | 'users-history'
  | 'access'
  | 'access-catalogue'
  | 'access-assignments'
  | 'access-assignment-detail'
  | 'access-effective'
  | 'access-request'
  | 'access-approvals'
  | 'access-review'
  | 'access-audit'
  | 'reports'
  | 'audit-compliance';

export interface CadmDeskMeta {
  eyebrow: string;
  title: string;
  description: string;
  badge?: string;
}

export const CADM_DESK_META: Record<CadmDeskKey, CadmDeskMeta> = {
  dashboard: {
    eyebrow: '',
    title: 'College Operations Dashboard',
    description:
      'Operational overview with attendance metrics, roster governance, and timetable compliance for your college.',
  },
  profile: {
    eyebrow: '',
    title: 'College Profile & Configuration',
    description:
      'Read-only college identity, effective configuration, and scope context while CADM-01 waits for an IADM delegation contract.',
  },
  documents: {
    eyebrow: '',
    title: 'Student Document Governance',
    description:
      'Institutional document catalog, stage-wise mandatory requirements, and compliance rules.',
  },
  lifecycle: {
    eyebrow: '',
    title: 'Student Lifecycle & Leave Review Desk',
    description:
      'Review, approve, and reject formal student leave-of-absence, program transfer, and status transition requests.',
  },
  governance: {
    eyebrow: '',
    title: 'College policy view',
    description:
      'Applicable published policy and informational domain-workflow entry points. IADM-05 does not trigger domain execution from this screen.',
  },
  security: {
    eyebrow: '',
    title: 'College Security Summary',
    description: 'Published standards and institute posture counts only — no finding detail.',
  },
  guardians: {
    eyebrow: '',
    title: 'Guardians',
    description: 'Add a parent or guardian for a student. Students cannot create this link themselves.',
  },
  students: {
    eyebrow: '',
    title: 'Student Body Roster',
    description: 'Enrolled undergraduate, graduate, and research scholars across all degree tracks.',
  },
  faculty: {
    eyebrow: '',
    title: 'Faculty & Academic Staff Roster',
    description: 'Appointed teaching professors, lecturers, and departmental instructors.',
  },
  departments: {
    eyebrow: '',
    title: 'Academic Departments & Programs',
    description: 'Organize academic faculty departments, degree curricula, and program tracks for your institution.',
  },
  batches: {
    eyebrow: '',
    title: 'Academic Batches & Curriculum Subjects',
    description: 'Institutional batches, cohort sections, and registered curriculum subjects.',
  },
  courses: {
    eyebrow: 'ACD-01',
    title: 'Courses',
    description: 'Define and maintain institutional courses, versions, and prerequisites.',
  },
  subjects: {
    eyebrow: 'ACD-03',
    title: 'Subjects',
    description: 'Maintain subject catalogue, versions, prerequisites, and equivalences.',
  },
  curricula: {
    eyebrow: 'ACD-02',
    title: 'Curricula',
    description: 'Define program curricula, versions, subject mappings, and publication lifecycle.',
  },
  assessments: {
    eyebrow: 'ACD-09',
    title: 'Assessment Mapping',
    description: 'Define assessment structures, components, and weightages (not exam execution).',
  },
  'academic-calendar': {
    eyebrow: 'ACD-07',
    title: 'Academic Calendar',
    description:
      'Govern academic calendars, working days, events (acd01), and term planning (acd09) for the college year.',
  },
  'learning-resources': {
    eyebrow: 'ACD-08 / LMS-07',
    title: 'Learning Resources',
    description:
      'Publish and manage course learning resources (lms07) — files, links, and media — without using Campus Resources.',
  },
  'academic-analytics': {
    eyebrow: 'ACD-10',
    title: 'Academic Analytics',
    description:
      'College-scoped academic KPIs from attendance, timetable, and courses (acd10.view). Export remains fail-closed (G-EXP-01).',
  },
  enrollment: {
    eyebrow: '',
    title: 'Course registration desk',
    description:
      'Open the term, publish courses and sections, then hand the student an enrolment they can register against.',
  },
  timetable: {
    eyebrow: '',
    title: 'Academic Timetable Master',
    description: 'Weekly course schedules, section allocations, and instructional faculty slot governance.',
  },
  attendance: {
    eyebrow: '',
    title: 'Institutional Attendance Oversight',
    description:
      'Monitor class attendance submissions, track shortage metrics, and inspect audited attendance records.',
  },
  audit: {
    eyebrow: '',
    title: 'Institutional Audit & Governance Log',
    description:
      'Immutable, tamper-evident audit ledger tracking administrative, roster, timetable, and attendance events.',
  },
  'account-provisioning': {
    eyebrow: '',
    title: 'Account provisioning desk',
    description:
      'Staff view of login link status, past login requests, failed-setup retry, and account/role audit.',
  },
  admissions: {
    eyebrow: '',
    title: 'Admissions & Application Management',
    description:
      'Manage admission intakes, review applicant submissions, score rubrics, and orchestrate student handover.',
  },
  'admissions-approvals': {
    eyebrow: '',
    title: 'Admissions Approver Workspace',
    description:
      'Review faculty rubric recommendations, verify separation-of-duties boundaries, and record binding admission decisions.',
  },
  'admissions-intakes': {
    eyebrow: '',
    title: 'Admission Intakes & Eligibility',
    description:
      'Configure academic intake cycles, program capacities, application windows, and automated eligibility criteria.',
  },
  'admissions-offers': {
    eyebrow: '',
    title: 'Admission Offers & STM-01 Handover',
    description:
      'Track issued offers, accepted admissions, and trigger idempotent student identity creation in STM-01.',
  },
  'application-detail': {
    eyebrow: '',
    title: 'Application',
    description: 'Applicant dossier review, document checklist, departmental scoring, and admission decision actions.',
  },
  users: {
    eyebrow: 'CADM-02',
    title: 'User Administration',
    description:
      'College-scoped staff and faculty account overview. Role assignment is not available yet.',
  },
  'users-list': {
    eyebrow: 'CADM-02',
    title: 'College User List',
    description: 'Staff and faculty accounts in your college scope. No pending status is shown.',
  },
  'users-invite': {
    eyebrow: 'CADM-02',
    title: 'Invite User',
    description: 'Invite by name, email, and category only. No password field.',
  },
  'users-detail': {
    eyebrow: 'CADM-02',
    title: 'User Account Details',
    description: 'Account, directory, and role sections for a single college-scoped user.',
  },
  'users-action': {
    eyebrow: 'CADM-02',
    title: 'Account Action',
    description: 'Deactivate or reactivate with real timing (next token refresh).',
  },
  'users-roles': {
    eyebrow: 'CADM-02',
    title: 'Role Assignment Request',
    description: 'Release 2 shell. Role assignment is not available yet.',
  },
  'users-history': {
    eyebrow: 'CADM-02',
    title: 'User Administration History',
    description: 'R04 only. Audit references and field names — no personal values.',
  },
  access: {
    eyebrow: 'CADM-03',
    title: 'Roles & Access',
    description: 'College-scoped catalogue, requests, approvals, assign/revoke, and audit — via API Gateway.',
  },
  'access-catalogue': {
    eyebrow: 'CADM-03',
    title: 'Role Catalogue',
    description: 'Roles that can be requested or assigned within college ceiling and allowlist rules.',
  },
  'access-assignments': {
    eyebrow: 'CADM-03',
    title: 'Role Assignments',
    description: 'Recorded assignments with pending vs active status.',
  },
  'access-assignment-detail': {
    eyebrow: 'CADM-03',
    title: 'Assignment Detail',
    description: 'Single assignment record and validity window.',
  },
  'access-effective': {
    eyebrow: 'CADM-03',
    title: 'Effective Access',
    description: 'Active roles for a subject user after apply rules.',
  },
  'access-request': {
    eyebrow: 'CADM-03',
    title: 'New Role Request',
    description: 'Submit a college role assignment request for a subject user.',
  },
  'access-approvals': {
    eyebrow: 'CADM-03',
    title: 'Approval Queue',
    description: 'Principal review for ceiling-marked assignment requests.',
  },
  'access-review': {
    eyebrow: 'CADM-03',
    title: 'Access Review',
    description: 'Filter active and expired assignments; revoke from the list.',
  },
  'access-audit': {
    eyebrow: 'CADM-03',
    title: 'Audit Trail',
    description: 'College-scoped CADM03_* events from shared audit.',
  },
  reports: {
    eyebrow: 'CADM-06',
    title: 'College Reporting & Analytics',
    description:
      'Constrained college-scoped reporting framework. Real catalogue ships empty until owner-approved report definitions and source contracts are published.',
  },
  'audit-compliance': {
    eyebrow: 'CADM-07',
    title: 'College Audit & Compliance',
    description:
      'Constrained college-scoped audit search and published-control checklist framework. Real shared-audit and IADM-07 contracts remain parked until owner-approved.',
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

/** Stitch-only demo strip — removed from production college desks. */
export function CollegeDemoContextStrip(_props: { screenLabel: string; className?: string }) {
  return null;
}