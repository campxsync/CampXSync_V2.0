/**
 * Frontend R31 Registrar role policy (queue 1c).
 * UI routing / coarse BFF gates only — backend Path C + IAM remain authoritative.
 * Registrar does NOT inherit College Admin / Academic Admin surfaces.
 */

import type { UserRole } from '@/lib/auth/resolve-role';

/** Default desk after login for Registrar (R31). */
export const REGISTRAR_HOME = '/college/lifecycle';

/**
 * STM operational desks allowed for Registrar UI (D10 / D12d).
 * Catalogue / org / admissions-admin / attendance admin remain College Admin only.
 */
export const REGISTRAR_ALLOWED_COLLEGE_PREFIXES = [
  '/college/profile',
  '/college/users',
  '/college/lifecycle',
  '/college/enrollment',
  '/college/account-provisioning',
  '/college/documents',
  '/college/guardians',
] as const;

export function isRegistrarUiRole(role: string | null | undefined): boolean {
  return role === 'registrar';
}

export function isRegistrarJwtClaim(rawRole: string | null | undefined): boolean {
  if (!rawRole) return false;
  const code = rawRole.trim().toUpperCase();
  return code === 'REGISTRAR' || code === 'R31';
}

export function canRegistrarAccessCollegePath(pathname: string): boolean {
  if (pathname === '/college' || pathname === '/college/') {
    // College Admin analytics dashboard is out of scope for R31 (redirect to REGISTRAR_HOME).
    return false;
  }
  return REGISTRAR_ALLOWED_COLLEGE_PREFIXES.some(
    (prefix) => pathname === prefix || pathname.startsWith(`${prefix}/`)
  );
}

/** College Admin + Registrar + Platform for STM operational BFF (lifecycle, enrollment, verify, guardians). */
export function canAccessCollegeOperationalBff(role: UserRole | string | null | undefined): boolean {
  return role === 'college_admin' || role === 'platform_admin' || role === 'registrar';
}

/**
 * G-R04-01 ACD academic desk prefixes for R05 Principal / R08 HOD replacement access.
 * Matrix §11.1 + Owner Decisions V1.1 responsibility boundaries (not automatic grants —
 * Java `iam.has_permission` remains authoritative). R04 college_admin retained until cutover.
 */
export const ACD_ACADEMIC_DESK_PREFIXES = [
  '/college/batches',
  '/college/timetable',
  '/college/attendance',
  '/college/students',
] as const;

/** R05 domain-admin academic desks (timetable A; batch/attendance via DEV grants + domain admin). */
export function canPrincipalAccessAcdDesk(pathname: string): boolean {
  return ACD_ACADEMIC_DESK_PREFIXES.some(
    (prefix) => pathname === prefix || pathname.startsWith(`${prefix}/`)
  );
}

/**
 * R08 department ops: batch M + timetable M; attendance RV (view/report only at UI —
 * write BFFs must not elevate HOD beyond acd08.review/view grants).
 */
export function canHodAccessAcdDesk(pathname: string): boolean {
  return ACD_ACADEMIC_DESK_PREFIXES.some(
    (prefix) => pathname === prefix || pathname.startsWith(`${prefix}/`)
  );
}

/** Roles allowed to view college batch / timetable / attendance / students desks. */
export function canAccessAcdAcademicDesk(role: UserRole | string | null | undefined): boolean {
  return (
    role === 'college_admin' ||
    role === 'principal' ||
    role === 'dean' ||
    role === 'hod' ||
    role === 'coordinator' ||
    role === 'platform_admin'
  );
}

/** Timetable slot write (matrix ACD-09: R05 A / R08 M / R09 W / R07 domain admin; R04 temporary deviation). */
export function canWriteTimetableSlots(role: UserRole | string | null | undefined): boolean {
  return (
    role === 'college_admin' ||
    role === 'principal' ||
    role === 'dean' ||
    role === 'hod' ||
    role === 'coordinator' ||
    role === 'platform_admin'
  );
}

/** Batch master create/update (matrix ACD-07 M for R08/R09; R05/R07 domain admin; R04 temp). */
export function canWriteBatchMaster(role: UserRole | string | null | undefined): boolean {
  return (
    role === 'college_admin' ||
    role === 'principal' ||
    role === 'dean' ||
    role === 'hod' ||
    role === 'coordinator' ||
    role === 'platform_admin'
  );
}

/** Batch assign / section ops write (matrix ACD-07: R08 M / R09 M; R05/R07 domain admin; R04 temp). */
export function canWriteBatchAssignments(role: UserRole | string | null | undefined): boolean {
  return canWriteBatchMaster(role);
}

/** Attendance capture/correct write (matrix ACD-08: R10 W; R09 W; R05/R07; not R08 — RV only). */
export function canWriteAttendanceCapture(role: UserRole | string | null | undefined): boolean {
  return (
    role === 'college_admin' ||
    role === 'principal' ||
    role === 'dean' ||
    role === 'coordinator' ||
    role === 'faculty' ||
    role === 'platform_admin'
  );
}

/** Attendance report / session view (includes R08 RV). */
export function canViewAttendanceDesk(role: UserRole | string | null | undefined): boolean {
  return (
    role === 'college_admin' ||
    role === 'principal' ||
    role === 'dean' ||
    role === 'hod' ||
    role === 'coordinator' ||
    role === 'faculty' ||
    role === 'platform_admin'
  );
}

/** College Admin / Platform only — document types, requirements, org structure, admissions pipeline. */
export function canAccessCollegeAdminOnlyBff(role: UserRole | string | null | undefined): boolean {
  return role === 'college_admin' || role === 'platform_admin';
}

/**
 * Optional gateway role hint for legacy callers. Channel-A gateway-auth ignores this and uses JWT.
 * Never map Registrar → COLLEGE_ADMIN.
 */
export function gatewayActorRoleHint(uiRole: UserRole | string | null | undefined): string {
  switch (uiRole) {
    case 'platform_admin':
      return 'PLATFORM_ADMIN';
    case 'system_admin':
      return 'SYSTEM_ADMIN';
    case 'auditor':
      return 'AUDITOR';
    case 'institution_admin':
      return 'INSTITUTION_ADMIN';
    case 'registrar':
      return 'REGISTRAR';
    case 'principal':
      return 'PRINCIPAL';
    case 'dean':
      return 'DEAN';
    case 'hod':
      return 'HOD';
    case 'coordinator':
      return 'PROGRAM_COORDINATOR';
    case 'faculty':
      return 'FACULTY';
    case 'student':
      return 'STUDENT';
    case 'college_admin':
    default:
      return 'COLLEGE_ADMIN';
  }
}

export function defaultDashboardForRole(role: UserRole): string {
  switch (role) {
    case 'platform_admin':
      return '/platform';
    case 'system_admin':
      return '/platform/identity/technical';
    case 'auditor':
      return '/platform/identity/evidence';
    case 'institution_admin':
      return '/institution';
    case 'college_admin':
      return '/college';
    case 'principal':
      return '/college/profile';
    case 'dean':
      return '/college/attendance';
    case 'hod':
      return '/college/batches';
    case 'coordinator':
      return '/college/batches';
    case 'registrar':
      return REGISTRAR_HOME;
    case 'faculty':
      return '/faculty';
    case 'student':
      return '/student';
    default:
      return '/';
  }
}

export function isReturnToAuthorizedForRole(role: UserRole, returnTo: string): boolean {
  if (
    role === 'platform_admin' &&
    (returnTo.startsWith('/platform') || returnTo.startsWith('/college/account-provisioning'))
  ) {
    return true;
  }
  if (
    role === 'system_admin' &&
    (returnTo === '/platform/identity' ||
      returnTo.startsWith('/platform/identity/') ||
      returnTo === '/platform/governance' ||
      returnTo.startsWith('/platform/governance/') ||
      returnTo === '/platform/analytics' ||
      returnTo.startsWith('/platform/analytics/') ||
      returnTo === '/platform/security' ||
      returnTo.startsWith('/platform/security/') ||
      returnTo === '/platform/operations' ||
      returnTo.startsWith('/platform/operations/') ||
      returnTo === '/platform/billing' ||
      returnTo.startsWith('/platform/billing/'))
  ) {
    return true;
  }
  if (
    role === 'auditor' &&
    (returnTo.startsWith('/platform/configuration') ||
      returnTo === '/platform/identity' ||
      returnTo.startsWith('/platform/identity/') ||
      returnTo === '/platform/governance' ||
      returnTo.startsWith('/platform/governance/') ||
      returnTo === '/platform/analytics' ||
      returnTo.startsWith('/platform/analytics/') ||
      returnTo === '/platform/security' ||
      returnTo.startsWith('/platform/security/') ||
      returnTo === '/platform/operations' ||
      returnTo.startsWith('/platform/operations/'))
  ) {
    return true;
  }
  if (role === 'institution_admin' && returnTo.startsWith('/institution')) return true;
  if (role === 'college_admin' && returnTo.startsWith('/college')) return true;
  if (
    role === 'principal' &&
    (returnTo === '/college/profile' ||
      returnTo.startsWith('/college/profile/') ||
      returnTo === '/college/users' ||
      returnTo.startsWith('/college/users/') ||
      returnTo === '/college/access' ||
      returnTo.startsWith('/college/access/') ||
      canPrincipalAccessAcdDesk(returnTo))
  ) {
    return true;
  }
  if (role === 'dean' && canPrincipalAccessAcdDesk(returnTo)) {
    return true;
  }
  if (
    role === 'hod' &&
    (returnTo === '/college/users' ||
      returnTo.startsWith('/college/users/') ||
      canHodAccessAcdDesk(returnTo))
  ) {
    // CADM-02 R08 user admin + G-R04-01 ACD department desks (batch/timetable/attendance view).
    return true;
  }
  if (role === 'coordinator' && canHodAccessAcdDesk(returnTo)) {
    return true;
  }
  if (role === 'registrar' && canRegistrarAccessCollegePath(returnTo)) return true;
  if (
    role === 'faculty' &&
    (returnTo.startsWith('/faculty') || returnTo.startsWith('/college/admissions/applications'))
  ) {
    return true;
  }
  if (role === 'student' && returnTo.startsWith('/student')) return true;
  return false;
}
