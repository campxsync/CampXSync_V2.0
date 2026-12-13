import {
  LayoutDashboard,
  Building2,
  Calendar,
  Users,
  GraduationCap,
  ClipboardCheck,
  History,
  Clock,
  Layers,
  BookOpen,
  FileText,
  Link2,
  BarChart3,
  LucideIcon,
} from 'lucide-react';
import { UserRole } from './auth/resolve-role';

export interface NavItem {
  title: string;
  href: string;
  icon: LucideIcon;
  badge?: string;
}

export const navConfigs: Record<UserRole, NavItem[]> = {
  platform_admin: [
    { title: 'Dashboard', href: '/platform', icon: LayoutDashboard },
    { title: 'Institutes & Tenancies', href: '/platform/institutes', icon: Building2 },
    { title: 'Onboard Institute', href: '/platform/institutes/new', icon: BookOpen },
    { title: 'Platform configuration', href: '/platform/configuration', icon: Layers },
    { title: 'Identity & access', href: '/platform/identity', icon: Users },
    { title: 'Billing & subscriptions', href: '/platform/billing', icon: Layers },
    { title: 'Security & compliance', href: '/platform/security', icon: ClipboardCheck },
    { title: 'Operations oversight', href: '/platform/operations', icon: Clock },
    { title: 'Account Provisioning', href: '/college/account-provisioning', icon: Link2 },
    { title: 'Platform Audit', href: '/platform/audit', icon: History },
  ],
  /** System Admin (R02) — operational identity desks only; no commercial config. */
  system_admin: [
    { title: 'Identity & access', href: '/platform/identity', icon: Users },
    { title: 'Technical identities', href: '/platform/identity/technical', icon: Link2 },
    { title: 'Billing (operational)', href: '/platform/billing', icon: Layers },
    { title: 'Security & compliance', href: '/platform/security', icon: ClipboardCheck },
    { title: 'Operations oversight', href: '/platform/operations', icon: Clock },
  ],
  /** Auditor (R28) — IADM-02 configuration history + IADM-03 evidence + IADM-04 billing evidence. */
  auditor: [
    { title: 'Configuration versions', href: '/platform/configuration/versions', icon: History },
    { title: 'Platform catalogue', href: '/platform/configuration', icon: Layers },
    { title: 'Identity & access', href: '/platform/identity', icon: Users },
    { title: 'Access evidence', href: '/platform/identity/evidence', icon: History },
    { title: 'Billing evidence', href: '/platform/billing/audit', icon: History },
    { title: 'Security evidence', href: '/platform/security/audit', icon: History },
    { title: 'Operations oversight', href: '/platform/operations', icon: Clock },
    { title: 'Leave Management (HRM-02)', href: '/college/leave', icon: Calendar },
    { title: 'Attendance (HRM-03)', href: '/college/attendance-hr', icon: Clock },
    { title: 'Performance (HRM-04)', href: '/college/performance', icon: BarChart3 },
    { title: 'My Leave', href: '/faculty/leave', icon: Calendar },
    { title: 'My Attendance (HRM-03)', href: '/faculty/attendance-hr', icon: Clock },
    { title: 'My Performance (HRM-04)', href: '/faculty/performance', icon: BarChart3 },
    { title: 'My Compensation (HRM-05)', href: '/my/compensation', icon: FileText },
    { title: 'Internal Careers', href: '/my/careers', icon: FileText },
  ],
  /** Institution Admin (R03) — IADM-01 desk; colleges & handover live here (not Platform wizard). */
  institution_admin: [
    { title: 'Home', href: '/institution', icon: LayoutDashboard },
    { title: 'Institute profile', href: '/institution/profile', icon: Building2 },
    { title: 'Colleges', href: '/institution/colleges', icon: GraduationCap },
    { title: 'Institute access', href: '/institution/access', icon: Users },
    { title: 'Subscription', href: '/institution/billing', icon: Layers },
    { title: 'Security posture', href: '/institution/security', icon: ClipboardCheck },
    { title: 'Institute activity', href: '/institution/operations', icon: History },
  ],
  college_admin: [
    { title: 'Dashboard', href: '/college', icon: LayoutDashboard },
    { title: 'College Profile', href: '/college/profile', icon: Building2 },
    { title: 'User Administration', href: '/college/users', icon: Users },
    { title: 'Security summary', href: '/college/security', icon: ClipboardCheck },
    { title: 'Admissions & Applications', href: '/college/admissions', icon: FileText },
    { title: 'Course Registration Desk', href: '/college/enrollment', icon: BookOpen },
    { title: 'Lifecycle Desk', href: '/college/lifecycle', icon: GraduationCap },
    { title: 'Account Provisioning', href: '/college/account-provisioning', icon: Link2 },
    { title: 'Documents Catalog', href: '/college/documents', icon: FileText },
    { title: 'Guardians', href: '/college/guardians', icon: Users },
    { title: 'Departments & Programs', href: '/college/departments', icon: Building2 },
    { title: 'Employee Info (HRM-01)', href: '/college/hrm', icon: Users },
    { title: 'Leave Management (HRM-02)', href: '/college/leave', icon: Calendar },
    { title: 'Attendance (HRM-03)', href: '/college/attendance-hr', icon: Clock },
    { title: 'Performance (HRM-04)', href: '/college/performance', icon: BarChart3 },
    { title: 'Payroll Fixation (HRM-05)', href: '/college/payroll-fixation/catalog', icon: FileText },
    { title: 'Recruitment & Onboarding (HRM-06)', href: '/college/recruitment/requisitions', icon: Users },
    { title: 'Exit Management Cases (HRM-07)', href: '/college/exit-management/cases', icon: FileText },
    { title: 'Exit Clearances (HRM-07)', href: '/college/exit-management/clearances', icon: ClipboardCheck },
    { title: 'Exit Closure (HRM-07)', href: '/college/exit-management/closure', icon: FileText },
    { title: 'My Exit (HRM-07)', href: '/my/exit', icon: FileText },
    { title: 'Internal Careers', href: '/my/careers', icon: FileText },
    { title: 'My Leave', href: '/faculty/leave', icon: Calendar },
    { title: 'My Attendance (HRM-03)', href: '/faculty/attendance-hr', icon: Clock },
    { title: 'My Performance (HRM-04)', href: '/faculty/performance', icon: BarChart3 },
    { title: 'My Compensation (HRM-05)', href: '/my/compensation', icon: FileText },
    { title: 'Internal Careers', href: '/my/careers', icon: FileText },
    { title: 'Faculty Roster', href: '/college/faculty', icon: Users },
    { title: 'Student Roster', href: '/college/students', icon: GraduationCap },
    { title: 'Timetable', href: '/college/timetable', icon: Calendar },
    { title: 'Courses', href: '/college/courses', icon: BookOpen },
    { title: 'Subjects', href: '/college/subjects', icon: GraduationCap },
    { title: 'Curricula', href: '/college/curricula', icon: BookOpen },
    { title: 'Assessments', href: '/college/assessments', icon: GraduationCap },
    { title: 'Batches & Subjects', href: '/college/batches', icon: Layers },
    { title: 'Attendance', href: '/college/attendance', icon: ClipboardCheck },
    { title: 'Academic Analytics', href: '/college/academic-analytics', icon: BarChart3 },
    { title: 'Integrations', href: '/college/integrations', icon: Link2 },
    { title: 'Audit & Compliance', href: '/college/audit-compliance', icon: ClipboardCheck },
    { title: 'Audit Log', href: '/college/audit', icon: History },
  ],
  /** R31 Registrar — STM operational desks + CADM-02 view-only User Administration (D10/D12d). */
  registrar: [
    { title: 'Lifecycle Desk', href: '/college/lifecycle', icon: GraduationCap },
    { title: 'Course Registration Desk', href: '/college/enrollment', icon: BookOpen },
    { title: 'User Administration', href: '/college/users', icon: Users },
    { title: 'Account Provisioning', href: '/college/account-provisioning', icon: Link2 },
    { title: 'Document Verification', href: '/college/documents', icon: FileText },
    { title: 'Guardians', href: '/college/guardians', icon: Users },
    { title: 'Integrations', href: '/college/integrations', icon: Link2 },
    { title: 'Audit & Compliance', href: '/college/audit-compliance', icon: ClipboardCheck },
    { title: 'My Leave', href: '/faculty/leave', icon: Calendar },
    { title: 'My Attendance (HRM-03)', href: '/faculty/attendance-hr', icon: Clock },
    { title: 'My Performance (HRM-04)', href: '/faculty/performance', icon: BarChart3 },
  ],
  /** R05 Principal — CADM desks + G-R04-01 ACD academic administration desks. */
  principal: [
    { title: 'College Profile', href: '/college/profile', icon: Building2 },
    { title: 'User Administration', href: '/college/users', icon: Users },
    { title: 'Employee Info (HRM-01)', href: '/college/hrm', icon: Users },
    { title: 'Leave Management (HRM-02)', href: '/college/leave', icon: Calendar },
    { title: 'Attendance (HRM-03)', href: '/college/attendance-hr', icon: Clock },
    { title: 'Performance (HRM-04)', href: '/college/performance', icon: BarChart3 },
    { title: 'My Leave', href: '/faculty/leave', icon: Calendar },
    { title: 'My Attendance (HRM-03)', href: '/faculty/attendance-hr', icon: Clock },
    { title: 'My Performance (HRM-04)', href: '/faculty/performance', icon: BarChart3 },
    { title: 'Batches & Subjects', href: '/college/batches', icon: Layers },
    { title: 'Student Roster', href: '/college/students', icon: GraduationCap },
    { title: 'Timetable', href: '/college/timetable', icon: Calendar },
    { title: 'Attendance', href: '/college/attendance', icon: ClipboardCheck },
    { title: 'Integrations', href: '/college/integrations', icon: Link2 },
    { title: 'Audit & Compliance', href: '/college/audit-compliance', icon: ClipboardCheck },
  ],
  /** R07 Dean — academic administration (attendance/batch/timetable; distinct from R05 profile-first). */
  dean: [
    { title: 'Attendance', href: '/college/attendance', icon: ClipboardCheck },
    { title: 'Batches & Subjects', href: '/college/batches', icon: Layers },
    { title: 'Student Roster', href: '/college/students', icon: GraduationCap },
    { title: 'Timetable', href: '/college/timetable', icon: Calendar },
    { title: 'My Leave', href: '/faculty/leave', icon: Calendar },
    { title: 'My Attendance (HRM-03)', href: '/faculty/attendance-hr', icon: Clock },
    { title: 'My Performance (HRM-04)', href: '/faculty/performance', icon: BarChart3 },
  ],
  /** R08 HOD — CADM-02 user admin + G-R04-01 department ACD desks (no faculty route inheritance). */
  hod: [
    { title: 'User Administration', href: '/college/users', icon: Users },
    { title: 'Employee Info (HRM-01)', href: '/college/hrm', icon: Users },
    { title: 'Leave Management (HRM-02)', href: '/college/leave', icon: Calendar },
    { title: 'Attendance (HRM-03)', href: '/college/attendance-hr', icon: Clock },
    { title: 'Performance (HRM-04)', href: '/college/performance', icon: BarChart3 },
    { title: 'My Leave', href: '/faculty/leave', icon: Calendar },
    { title: 'My Attendance (HRM-03)', href: '/faculty/attendance-hr', icon: Clock },
    { title: 'My Performance (HRM-04)', href: '/faculty/performance', icon: BarChart3 },
    { title: 'Batches & Subjects', href: '/college/batches', icon: Layers },
    { title: 'Student Roster', href: '/college/students', icon: GraduationCap },
    { title: 'Timetable', href: '/college/timetable', icon: Calendar },
    { title: 'Attendance', href: '/college/attendance', icon: ClipboardCheck },
    { title: 'Audit & Compliance', href: '/college/audit-compliance', icon: ClipboardCheck },
  ],
  /** R09 Program Coordinator — assigned-program academic ops. */
  coordinator: [
    { title: 'Batches & Subjects', href: '/college/batches', icon: Layers },
    { title: 'Student Roster', href: '/college/students', icon: GraduationCap },
    { title: 'Attendance', href: '/college/attendance', icon: ClipboardCheck },
    { title: 'Timetable', href: '/college/timetable', icon: Calendar },
    { title: 'My Leave', href: '/faculty/leave', icon: Calendar },
    { title: 'My Attendance (HRM-03)', href: '/faculty/attendance-hr', icon: Clock },
    { title: 'My Performance (HRM-04)', href: '/faculty/performance', icon: BarChart3 },
  ],
  faculty: [
    { title: 'Today', href: '/faculty', icon: Clock },
    { title: 'My Profile', href: '/faculty/profile', icon: Users },
    { title: 'My Leave', href: '/faculty/leave', icon: Calendar },
    { title: 'My Attendance (HRM-03)', href: '/faculty/attendance-hr', icon: Clock },
    { title: 'My Performance (HRM-04)', href: '/faculty/performance', icon: BarChart3 },
    { title: 'My Compensation (HRM-05)', href: '/my/compensation', icon: FileText },
    { title: 'Internal Careers', href: '/my/careers', icon: FileText },
    { title: 'My Exit (HRM-07)', href: '/my/exit', icon: FileText },
    { title: 'Take Attendance', href: '/faculty/attendance', icon: ClipboardCheck },
    { title: 'My Sessions', href: '/faculty/sessions', icon: History },
    { title: 'My Timetable', href: '/faculty/timetable', icon: Calendar },
    { title: 'My Advisees', href: '/faculty/advisees', icon: GraduationCap },
    { title: 'Section Rosters', href: '/faculty/roster', icon: Users },
  ],
  student: [
    { title: 'My Attendance', href: '/student', icon: ClipboardCheck },
    { title: 'My Timetable', href: '/student/timetable', icon: Calendar },
    { title: 'Admissions & Applications', href: '/student/admissions', icon: FileText },
    { title: 'Course Registration', href: '/student/enrollment', icon: BookOpen },
    { title: 'Lifecycle Status', href: '/student/lifecycle', icon: GraduationCap },
    { title: 'Guardians & Consent', href: '/student/guardians', icon: Users },
    { title: 'Documents', href: '/student/documents', icon: FileText },
    { title: 'Contact & Address', href: '/student/address', icon: Building2 },
    { title: 'Profile Corrections', href: '/student/corrections', icon: History },
  ],
  candidate: [
    { title: 'My Job Applications', href: '/careers/my-applications', icon: FileText },
  ],
};

/**
 * Filters nav items by iamRoleCode so R04 (COLLEGE_ADMIN) & R08 (HOD) never see
 * /college/payroll-fixation/* admin links while retaining /my/compensation self-service (HRM05-OD-09).
 */
export function getFilteredNavConfig(role: UserRole, iamRoleCode?: string | null): NavItem[] {
  const items = navConfigs[role] || [];
  const code = (iamRoleCode || '').toUpperCase();
  if (code === 'COLLEGE_ADMIN' || code === 'R04') {
    return items
      .filter(
        (item) =>
          !item.href.startsWith('/college/payroll-fixation') &&
          item.href !== '/college/exit-management/cases' &&
          item.href !== '/college/exit-management/closure'
      )
      .map((item) => {
        if (item.href === '/college/recruitment/requisitions') {
          return { ...item, title: 'Campus Readiness (HRM-06)', href: '/college/recruitment/onboarding' };
        }
        if (item.href === '/college/exit-management/clearances') {
          return { ...item, title: 'Campus Offboarding Readiness (HRM-07)' };
        }
        return item;
      });
  }
  if (code === 'IT_MANAGER' || code === 'R41') {
    return items.filter(
      (item) => item.href === '/college/exit-management/clearances' || item.href === '/my/exit'
    );
  }
  if (code === 'HOD' || code === 'R08') {
    return items.filter((item) => !item.href.startsWith('/college/payroll-fixation'));
  }
  return items;
}
