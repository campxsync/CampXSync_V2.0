import { createServerClient } from '@supabase/ssr';
import { NextResponse, type NextRequest } from 'next/server';
import { isTestSessionAllowed } from '@/lib/auth/test-session-gate';
import { verifySupabaseJwtLocally, extractAccessTokenFromCookies } from '@/lib/auth/jwt-verifier';

export async function middleware(request: NextRequest) {
  const pathname = request.nextUrl.pathname;
  const requestHeaders = new Headers(request.headers);
  requestHeaders.set('x-pathname', pathname);

  let response = NextResponse.next({
    request: {
      headers: requestHeaders,
    },
  });

  // 1. Allow public routes
  if (
    pathname === '/login' ||
    pathname === '/reset-password' ||
    pathname.startsWith('/auth/callback') ||
    pathname.startsWith('/access-denied') ||
    pathname.startsWith('/_next') ||
    pathname.startsWith('/api/auth') ||
    (pathname.startsWith('/careers/') && !pathname.startsWith('/careers/my-applications')) ||
    pathname.startsWith('/api/hrm/06/public/') ||
    pathname.includes('.')
  ) {
    return response;
  }

  // 2. Initialize Supabase SSR Client with cookies
  const url = process.env.NEXT_PUBLIC_SUPABASE_URL || 'https://azulbaxszsqxymqmlwfe.supabase.co';
  const anonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY || 'placeholder_anon_key';

  const supabase = createServerClient(url, anonKey, {
    cookies: {
      getAll() {
        return request.cookies.getAll();
      },
      setAll(cookiesToSet: Array<{ name: string; value: string; options?: any }>) {
        cookiesToSet.forEach(({ name, value }) => request.cookies.set(name, value));
        const hdrs = new Headers(request.headers);
        hdrs.set('x-pathname', pathname);
        response = NextResponse.next({
          request: { headers: hdrs },
        });
        cookiesToSet.forEach(({ name, value, options }) =>
          response.cookies.set(name, value, options)
        );
      },
    },
  });

  // 3. Get session
  let user: any = null;

  // Fast-path test session cookie for local/dev and Vercel Preview
  if (isTestSessionAllowed()) {
    const testCookie = request.cookies.get('campx_test_session')?.value;
    if (testCookie) {
      try {
        user = JSON.parse(testCookie);
      } catch {}
    }
  }

  // Local cryptographic ES256 JWT verification via JWKS (Sprint Item 3)
  if (!user) {
    const rawToken = extractAccessTokenFromCookies(request.cookies);
    if (rawToken) {
      const verified = verifySupabaseJwtLocally(rawToken);
      if (verified.valid && verified.claims) {
        user = {
          id: verified.claims.sub,
          email: verified.claims.email || '',
          app_metadata: verified.claims.app_metadata || {},
          user_metadata: verified.claims.user_metadata || {},
          aud: 'authenticated',
        };
      }
    }
  }

  // Fallback to Supabase GoTrue if neither test cookie nor local JWT was verified
  if (!user) {
    const { data } = await supabase.auth.getUser();
    user = data?.user;
  }

  if (!user) {
    if (pathname.startsWith('/api/')) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/unauthorized',
          title: 'Unauthorized',
          status: 401,
          detail: 'Authentication required to access API endpoint.',
        },
        { status: 401 }
      );
    }

    // Preserve recovery parameters (code, error, error_code, type) if GoTrue redirected to Site URL
    const hasCode = request.nextUrl.searchParams.has('code');
    const isRecoveryType = request.nextUrl.searchParams.get('type') === 'recovery';
    const hasAuthError = request.nextUrl.searchParams.has('error') || request.nextUrl.searchParams.has('error_code');

    if (hasCode) {
      const callbackUrl = new URL('/auth/callback', request.url);
      callbackUrl.searchParams.set('next', '/reset-password');
      request.nextUrl.searchParams.forEach((val, key) => {
        if (key !== 'next') {
          callbackUrl.searchParams.set(key, val);
        }
      });
      return NextResponse.redirect(callbackUrl);
    }

    if (isRecoveryType || hasAuthError) {
      const resetUrl = new URL('/reset-password', request.url);
      request.nextUrl.searchParams.forEach((val, key) => {
        resetUrl.searchParams.set(key, val);
      });
      return NextResponse.redirect(resetUrl);
    }

    const loginUrl = new URL('/login', request.url);
    loginUrl.searchParams.set('returnTo', pathname);
    return NextResponse.redirect(loginUrl);
  }

  const email = (user.email || '').toLowerCase();
  const rawRole = (user.app_metadata?.role || '').toUpperCase();

  // Super Admin (R01) — full platform. System Admin (R02) is narrower (identity desks only).
  const isSystemAdminUser = rawRole === 'SYSTEM_ADMIN' || rawRole === 'R02';
  const isPlatformUser =
    rawRole === 'SUPER_ADMIN' ||
    rawRole === 'PLATFORM_ADMIN' ||
    isSystemAdminUser;
  // Institution Admin (R03) is NOT College Admin (R04) — US-005 / FINDING-IADM01-UI-01
  const isInstitutionAdminUser =
    (rawRole === 'INSTITUTION_ADMIN' || rawRole === 'R03') && !isPlatformUser;
  const isCollegeAdminUser =
    (rawRole === 'COLLEGE_ADMIN' || rawRole === 'ADMIN') && !isPlatformUser && !isInstitutionAdminUser;
  const isPrincipalUser =
    (rawRole === 'PRINCIPAL' || rawRole === 'R05') &&
    !isPlatformUser &&
    !isInstitutionAdminUser &&
    !isCollegeAdminUser;
  const isDeanUser =
    (rawRole === 'DEAN' || rawRole === 'R07') &&
    !isPlatformUser &&
    !isInstitutionAdminUser &&
    !isCollegeAdminUser &&
    !isPrincipalUser;
  const isHodUser =
    (rawRole === 'HOD' || rawRole === 'R08') &&
    !isPlatformUser &&
    !isInstitutionAdminUser &&
    !isCollegeAdminUser &&
    !isPrincipalUser &&
    !isDeanUser;
  const isCoordinatorUser =
    (rawRole === 'PROGRAM_COORDINATOR' || rawRole === 'R09' || rawRole === 'COORDINATOR') &&
    !isPlatformUser &&
    !isInstitutionAdminUser &&
    !isCollegeAdminUser &&
    !isPrincipalUser &&
    !isDeanUser &&
    !isHodUser;
  const isRegistrarUser =
    (rawRole === 'REGISTRAR' || rawRole === 'R31') &&
    !isPlatformUser &&
    !isCollegeAdminUser &&
    !isInstitutionAdminUser &&
    !isPrincipalUser &&
    !isDeanUser &&
    !isHodUser &&
    !isCoordinatorUser;
  // HOD/R08 and Dean/Coordinator are distinct — never inherit faculty route prefixes.
  const isFacultyUser =
    (rawRole === 'FACULTY' || rawRole === 'TEACHER') &&
    !isPlatformUser &&
    !isHodUser &&
    !isDeanUser &&
    !isCoordinatorUser;
  const isStudentUser = rawRole === 'STUDENT' && !isPlatformUser;
  // Auditor (R28) — IADM-02 read-only configuration history (US-028)
  const isAuditorUser =
    (rawRole === 'AUDITOR' || rawRole === 'R28') &&
    !isPlatformUser &&
    !isInstitutionAdminUser &&
    !isCollegeAdminUser;

  const registrarAllowedCollegePrefixes = [
    '/college/profile',
    '/college/users',
    '/college/lifecycle',
    '/college/enrollment',
    '/college/account-provisioning',
    '/college/documents',
    '/college/guardians',
    '/college/access',
  ];
  const registrarCanAccessCollegePath = (path: string) => {
    // Exact /college dashboard is College Admin only — bounce Registrar to lifecycle desk.
    if (path === '/college' || path === '/college/') return false;
    return registrarAllowedCollegePrefixes.some((p) => path === p || path.startsWith(`${p}/`));
  };
  // CADM-02 R05 — profile/users/access + G-R04-01 ACD academic desks (matrix domain admin; Java grants authoritative).
  const principalAllowedCollegePrefixes = [
    '/college/profile',
    '/college/users',
    '/college/access',
    '/college/batches',
    '/college/timetable',
    '/college/attendance',
    '/college/students',
  ];
  const principalCanAccessCollegePath = (path: string) => {
    if (path === '/college' || path === '/college/') return false;
    return principalAllowedCollegePrefixes.some((p) => path === p || path.startsWith(`${p}/`));
  };
  // CADM-02 R08 — user admin + G-R04-01 department ACD desks (batch/timetable M; attendance RV).
  const hodAllowedCollegePrefixes = [
    '/college/users',
    '/college/batches',
    '/college/timetable',
    '/college/attendance',
    '/college/students',
  ];
  const hodCanAccessCollegePath = (path: string) => {
    if (path === '/college' || path === '/college/') return false;
    return hodAllowedCollegePrefixes.some((p) => path === p || path.startsWith(`${p}/`));
  };
  // G-R04-01 R07 Dean — academic administration desks (distinct from R05 profile-first nav).
  const deanAllowedCollegePrefixes = [
    '/college/batches',
    '/college/timetable',
    '/college/attendance',
    '/college/students',
  ];
  const deanCanAccessCollegePath = (path: string) => {
    if (path === '/college' || path === '/college/') return false;
    return deanAllowedCollegePrefixes.some((p) => path === p || path.startsWith(`${p}/`));
  };
  // G-R04-01 R09 Program Coordinator — assigned-program academic ops desks.
  const coordinatorAllowedCollegePrefixes = [
    '/college/batches',
    '/college/timetable',
    '/college/attendance',
    '/college/students',
  ];
  const coordinatorCanAccessCollegePath = (path: string) => {
    if (path === '/college' || path === '/college/') return false;
    return coordinatorAllowedCollegePrefixes.some((p) => path === p || path.startsWith(`${p}/`));
  };

  // Enforce inactive membership guard
  const isInactive = user.membership_status === 'INACTIVE' || user.status === 'INACTIVE' || user.app_metadata?.membership_status === 'INACTIVE';
  if (isInactive && !pathname.startsWith('/access-denied') && !pathname.startsWith('/login') && !pathname.startsWith('/api/auth')) {
    if (pathname.startsWith('/api/')) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/forbidden',
          title: 'Account Membership Inactive',
          status: 403,
          detail: 'Your institutional membership has expired or has been deactivated.',
        },
        { status: 403 }
      );
    }
    return NextResponse.redirect(new URL('/access-denied?reason=inactive_membership', request.url));
  }

  // Enforce no-profile guard
  const isNoProfile = user.no_profile === true || user.app_metadata?.no_profile === true;
  if (isNoProfile && !pathname.startsWith('/access-denied') && !pathname.startsWith('/login') && !pathname.startsWith('/api/auth')) {
    if (pathname.startsWith('/api/')) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/forbidden',
          title: 'Institutional Profile Not Found',
          status: 403,
          detail: 'No active organizational profile is attached to this account.',
        },
        { status: 403 }
      );
    }
    return NextResponse.redirect(new URL('/access-denied?reason=no_profile', request.url));
  }

  // Enforce institutional tenant suspension guard (denies access with reason=tenant_suspended)
  const isSuspendedTenant = (user.app_metadata?.tenant_status === 'SUSPENDED' || user.tenantStatus === 'SUSPENDED' || user.tenant_status === 'SUSPENDED') && !isPlatformUser;
  if (isSuspendedTenant && !pathname.startsWith('/access-denied') && !pathname.startsWith('/login') && !pathname.startsWith('/api/auth')) {
    if (pathname.startsWith('/api/')) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/forbidden',
          title: 'Institution Workspace Suspended',
          status: 403,
          detail: 'Access for this educational institution is currently suspended.',
        },
        { status: 403 }
      );
    }
    return NextResponse.redirect(new URL('/access-denied?reason=tenant_suspended', request.url));
  }

  // 4. Role Guards and Root Routing
  // When an authoritative role claim is present in the JWT (e.g. via token hook or test session),
  // enforce fast Edge route guards.
  // When the JWT lacks an app_metadata.role claim (as on staging without token hooks),
  // allow requests to proceed to Server Components where resolveUserRole authoritatively queries PostgreSQL.
  if (rawRole) {
    // If visiting root '/', redirect based on user role (fail closed if unassigned)
    if (pathname === '/') {
      if (isSystemAdminUser) {
        return NextResponse.redirect(new URL('/platform/identity/technical', request.url));
      }
      if (isPlatformUser) {
        return NextResponse.redirect(new URL('/platform', request.url));
      }
      if (isAuditorUser) {
        return NextResponse.redirect(new URL('/platform/identity/evidence', request.url));
      }
      if (isInstitutionAdminUser) {
        return NextResponse.redirect(new URL('/institution', request.url));
      }
      if (isCollegeAdminUser) {
        return NextResponse.redirect(new URL('/college', request.url));
      }
      if (isPrincipalUser) {
        return NextResponse.redirect(new URL('/college/profile', request.url));
      }
      if (isHodUser) {
        return NextResponse.redirect(new URL('/college/users', request.url));
      }
      if (isRegistrarUser) {
        return NextResponse.redirect(new URL('/college/lifecycle', request.url));
      }
      if (isFacultyUser) {
        return NextResponse.redirect(new URL('/faculty', request.url));
      }
      if (isStudentUser) {
        return NextResponse.redirect(new URL('/student', request.url));
      }
      return NextResponse.redirect(new URL('/access-denied?reason=no_role_assigned', request.url));
    }

    // Server-side Route Guards for role prefixes (Fail Closed)
    if (pathname.startsWith('/platform')) {
      const auditorConfigOk =
        isAuditorUser &&
        (pathname === '/platform/configuration' ||
          pathname.startsWith('/platform/configuration/') ||
          pathname === '/platform/identity' ||
          pathname.startsWith('/platform/identity/') ||
          pathname === '/platform/governance' ||
          pathname.startsWith('/platform/governance/') ||
          pathname === '/platform/analytics' ||
          pathname.startsWith('/platform/analytics/') ||
          pathname === '/platform/security' ||
          pathname.startsWith('/platform/security/') ||
          pathname === '/platform/operations' ||
          pathname.startsWith('/platform/operations/'));
      const systemAdminOk =
        isSystemAdminUser &&
        (pathname === '/platform/identity' ||
          pathname.startsWith('/platform/identity/') ||
          pathname === '/platform/governance' ||
          pathname.startsWith('/platform/governance/') ||
          pathname === '/platform/analytics' ||
          pathname.startsWith('/platform/analytics/') ||
          pathname === '/platform/security' ||
          pathname.startsWith('/platform/security/') ||
          pathname === '/platform/operations' ||
          pathname.startsWith('/platform/operations/') ||
          pathname === '/platform/billing' ||
          pathname.startsWith('/platform/billing/'));
      if (isSystemAdminUser && !systemAdminOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      if (!isPlatformUser && !auditorConfigOk && !systemAdminOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
    }

    if (pathname.startsWith('/institution')) {
      if (!isInstitutionAdminUser && !isPlatformUser) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
    }

    if (pathname.startsWith('/college')) {
      if (isRegistrarUser && (pathname === '/college' || pathname === '/college/')) {
        return NextResponse.redirect(new URL('/college/lifecycle', request.url));
      }
      const facultyAdmissionsException =
        isFacultyUser && pathname.startsWith('/college/admissions/applications');
      const registrarOk = isRegistrarUser && registrarCanAccessCollegePath(pathname);
      const institutionProfileOk =
        isInstitutionAdminUser &&
        (pathname === '/college/profile' || pathname.startsWith('/college/profile/'));
      // CADM-01/CADM-02 R05 — Principal may open College Profile + User Administration (view-only).
      const principalOk = isPrincipalUser && principalCanAccessCollegePath(pathname);
      const deanOk = isDeanUser && deanCanAccessCollegePath(pathname);
      // CADM-02 R08 — HOD user admin + G-R04-01 ACD desks (Java enforces dept scope).
      const hodOk = isHodUser && hodCanAccessCollegePath(pathname);
      const coordinatorOk = isCoordinatorUser && coordinatorCanAccessCollegePath(pathname);
      // CADM-04 /college/directory — V1 allowlisted roles from CAMPX_CADM04_ALLOWLIST only (no second hard-coded list).
      const isCadm04DirectoryPath =
        pathname === '/college/directory' || pathname.startsWith('/college/directory/');
      const cadm04AllowlistRaw = (process.env.CAMPX_CADM04_ALLOWLIST || '').trim();
      const cadm04AllowedCodes = new Set(
        cadm04AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerCadm04Code = isPrincipalUser
        ? 'R05'
        : isHodUser
          ? 'R08'
          : isRegistrarUser
            ? 'R31'
            : isFacultyUser && rawRole !== 'DEAN'
              ? 'R10'
              : '';
      const cadm04DirectoryOk =
        isCadm04DirectoryPath &&
        !isInstitutionAdminUser &&
        !isAuditorUser &&
        callerCadm04Code !== '' &&
        (cadm04AllowedCodes.has(callerCadm04Code) ||
          cadm04AllowedCodes.has(rawRole));
      // CADM-05 /college/resources — V1 allowlisted roles from CAMPX_CADM05_ALLOWLIST only (empty = deny all, incl. R04).
      const isCadm05ResourcesPath =
        pathname === '/college/resources' || pathname.startsWith('/college/resources/');
      const cadm05AllowlistRaw = (process.env.CAMPX_CADM05_ALLOWLIST || '').trim();
      const cadm05AllowedCodes = new Set(
        cadm05AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerCadm05Code = isCollegeAdminUser
        ? 'R04'
        : isPrincipalUser
          ? 'R05'
          : isHodUser
            ? 'R08'
            : isRegistrarUser
              ? 'R31'
              : '';
      const cadm05ResourcesOk =
        isCadm05ResourcesPath &&
        !isInstitutionAdminUser &&
        !isAuditorUser &&
        callerCadm05Code !== '' &&
        (cadm05AllowedCodes.has(callerCadm05Code) ||
          cadm05AllowedCodes.has(rawRole));
      if (isCadm05ResourcesPath && !cadm05ResourcesOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // CADM-06 /college/reports — V1 allowlisted roles from CAMPX_CADM06_ALLOWLIST only (empty = deny all).
      const isCadm06ReportsPath =
        pathname === '/college/reports' || pathname.startsWith('/college/reports/');
      const cadm06AllowlistRaw = (process.env.CAMPX_CADM06_ALLOWLIST || '').trim();
      const cadm06AllowedCodes = new Set(
        cadm06AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerCadm06Code = isCollegeAdminUser
        ? 'R04'
        : isPrincipalUser
          ? 'R05'
          : isHodUser
            ? 'R08'
            : isRegistrarUser
              ? 'R31'
              : '';
      const cadm06ReportsOk =
        isCadm06ReportsPath &&
        !isInstitutionAdminUser &&
        !isAuditorUser &&
        callerCadm06Code !== '' &&
        (cadm06AllowedCodes.has(callerCadm06Code) ||
          cadm06AllowedCodes.has(rawRole));
      if (isCadm06ReportsPath && !cadm06ReportsOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // CADM-09 /college/timetable — V1 allowlisted roles from CAMPX_CADM09_ALLOWLIST only (empty = deny all).
      const isCadm09TimetablePath =
        pathname === '/college/timetable' || pathname.startsWith('/college/timetable/');
      const cadm09AllowlistRaw = (process.env.CAMPX_CADM09_ALLOWLIST || '').trim();
      const cadm09AllowedCodes = new Set(
        cadm09AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerCadm09Code = isCollegeAdminUser
        ? 'R04'
        : isPrincipalUser
          ? 'R05'
          : isHodUser
            ? 'R08'
            : isFacultyUser && rawRole !== 'DEAN'
              ? 'R10'
              : rawRole === 'DEAN'
                ? 'R07'
                : rawRole === 'PROGRAM_COORDINATOR'
                  ? 'R09'
                  : '';
      const cadm09TimetableOk =
        isCadm09TimetablePath &&
        !isInstitutionAdminUser &&
        !isAuditorUser &&
        callerCadm09Code !== '' &&
        (cadm09AllowedCodes.has(callerCadm09Code) ||
          cadm09AllowedCodes.has(rawRole));
      if (isCadm09TimetablePath && !cadm09TimetableOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // CADM-07 /college/audit-compliance — V1 allowlisted roles from CAMPX_CADM07_ALLOWLIST only (empty = deny all).
      const isCadm07AuditPath =
        pathname === '/college/audit-compliance' || pathname.startsWith('/college/audit-compliance/');
      const cadm07AllowlistRaw = (process.env.CAMPX_CADM07_ALLOWLIST || '').trim();
      const cadm07AllowedCodes = new Set(
        cadm07AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerCadm07Code = isCollegeAdminUser
        ? 'R04'
        : isPrincipalUser
          ? 'R05'
          : isHodUser
            ? 'R08'
            : isRegistrarUser
              ? 'R31'
              : isFacultyUser
                ? 'R10'
                : '';
      const cadm07AuditOk =
        isCadm07AuditPath &&
        !isInstitutionAdminUser &&
        !isAuditorUser &&
        callerCadm07Code !== '' &&
        (cadm07AllowedCodes.has(callerCadm07Code) ||
          cadm07AllowedCodes.has(rawRole));
      if (isCadm07AuditPath && !cadm07AuditOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // CADM-08 /college/integrations — V1 allowlisted roles from CAMPX_CADM08_ALLOWLIST only (empty = deny all).
      const isCadm08IntegrationsPath =
        pathname === '/college/integrations' || pathname.startsWith('/college/integrations/');
      const cadm08AllowlistRaw = (process.env.CAMPX_CADM08_ALLOWLIST || '').trim();
      const cadm08AllowedCodes = new Set(
        cadm08AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerCadm08Code = isCollegeAdminUser
        ? 'R04'
        : isPrincipalUser
          ? 'R05'
          : isRegistrarUser
            ? 'R31'
            : '';
      const cadm08IntegrationsOk =
        isCadm08IntegrationsPath &&
        !isInstitutionAdminUser &&
        !isAuditorUser &&
        callerCadm08Code !== '' &&
        (cadm08AllowedCodes.has(callerCadm08Code) ||
          cadm08AllowedCodes.has(rawRole));
      if (isCadm08IntegrationsPath && !cadm08IntegrationsOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // HRM-01 /college/hrm — allowlisted roles from CAMPX_HRM01_ALLOWLIST only (empty = deny all).
      const isHrm01Path =
        pathname === '/college/hrm' || pathname.startsWith('/college/hrm/');
      const hrm01AllowlistRaw = (process.env.CAMPX_HRM01_ALLOWLIST || '').trim();
      const hrm01AllowedCodes = new Set(
        hrm01AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerHrm01Code =
        rawRole === 'HR_MANAGER' || rawRole === 'R17'
          ? 'R17'
          : rawRole === 'HR_OFFICER' || rawRole === 'R18'
            ? 'R18'
            : isPrincipalUser
              ? 'R05'
              : isHodUser
                ? 'R08'
                : isCollegeAdminUser
                  ? 'R04'
                  : isAuditorUser
                    ? 'R28'
                    : '';
      const hrm01Ok =
        isHrm01Path &&
        callerHrm01Code !== '' &&
        (hrm01AllowedCodes.has(callerHrm01Code) || hrm01AllowedCodes.has(rawRole));
      if (isHrm01Path && !hrm01Ok) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // HRM-02 /college/leave — allowlisted roles from CAMPX_HRM02_ALLOWLIST only (empty = deny all).
      const isHrm02CollegePath =
        pathname === '/college/leave' || pathname.startsWith('/college/leave/');
      const hrm02AllowlistRaw = (process.env.CAMPX_HRM02_ALLOWLIST || '').trim();
      const hrm02AllowedCodes = new Set(
        hrm02AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerHrm02Code =
        rawRole === 'HR_MANAGER' || rawRole === 'R17'
          ? 'R17'
          : rawRole === 'HR_OFFICER' || rawRole === 'R18'
            ? 'R18'
            : isPrincipalUser
              ? 'R05'
              : isHodUser
                ? 'R08'
                : isCollegeAdminUser
                  ? 'R04'
                  : isAuditorUser
                    ? 'R28'
                    : '';
      const hrm02CollegeOk =
        isHrm02CollegePath &&
        callerHrm02Code !== '' &&
        (hrm02AllowedCodes.has(callerHrm02Code) || hrm02AllowedCodes.has(rawRole));
      if (isHrm02CollegePath && !hrm02CollegeOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // HRM-03 /college/attendance-hr — allowlisted roles from CAMPX_HRM03_ALLOWLIST only (empty = deny all).
      // Auditor (R28) is excluded from direct raw-punch/attendance-hr desk per HRM03-OPEN-20.
      const isHrm03CollegePath =
        pathname === '/college/attendance-hr' || pathname.startsWith('/college/attendance-hr/');
      const hrm03AllowlistRaw = (process.env.CAMPX_HRM03_ALLOWLIST || '').trim();
      const hrm03AllowedCodes = new Set(
        hrm03AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerHrm03Code =
        rawRole === 'HR_MANAGER' || rawRole === 'R17'
          ? 'R17'
          : rawRole === 'HR_OFFICER' || rawRole === 'R18'
            ? 'R18'
            : isPrincipalUser
              ? 'R05'
              : isHodUser
                ? 'R08'
                : isCollegeAdminUser
                  ? 'R04'
                  : '';
      const hrm03CollegeOk =
        isHrm03CollegePath &&
        callerHrm03Code !== '' &&
        (hrm03AllowedCodes.has(callerHrm03Code) || hrm03AllowedCodes.has(rawRole));
      if (isHrm03CollegePath && !hrm03CollegeOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // HRM-04 /college/performance — allowlisted roles from CAMPX_HRM04_ALLOWLIST only (empty = deny all).
      // College Admin (R04) is explicitly denied per D-RBAC-M12 & HRM04-OD-11.
      const isHrm04CollegePath =
        pathname === '/college/performance' || pathname.startsWith('/college/performance/');
      const hrm04AllowlistRaw = (process.env.CAMPX_HRM04_ALLOWLIST || '').trim();
      const hrm04AllowedCodes = new Set(
        hrm04AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerHrm04Code =
        rawRole === 'HR_MANAGER' || rawRole === 'R17'
          ? 'R17'
          : rawRole === 'HR_OFFICER' || rawRole === 'R18'
            ? 'R18'
            : isPrincipalUser
              ? 'R05'
              : isHodUser
                ? 'R08'
                : isAuditorUser
                  ? 'R28'
                  : '';
      const hrm04CollegeOk =
        isHrm04CollegePath &&
        callerHrm04Code !== '' &&
        (hrm04AllowedCodes.has(callerHrm04Code) || hrm04AllowedCodes.has(rawRole));
      if (isHrm04CollegePath && !hrm04CollegeOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // HRM-05 /college/payroll-fixation/* — allowlisted roles from CAMPX_HRM05_ALLOWLIST only (empty = deny all).
      // R04 (COLLEGE_ADMIN) & R08 (HOD) are explicitly denied per D-RBAC-M12 & HRM05-OD-09 (own-record /my/compensation ONLY).
      const isHrm05CollegePath =
        pathname === '/college/payroll-fixation' || pathname.startsWith('/college/payroll-fixation/');
      const hrm05AllowlistRaw = (process.env.CAMPX_HRM05_ALLOWLIST || '').trim();
      const hrm05AllowedCodes = new Set(
        hrm05AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerHrm05Code =
        rawRole === 'HR_MANAGER' || rawRole === 'R17'
          ? 'R17'
          : rawRole === 'HR_OFFICER' || rawRole === 'R18'
            ? 'R18'
            : isPrincipalUser
              ? 'R05'
              : isAuditorUser
                ? 'R28'
                : rawRole === 'FINANCE_MANAGER' || rawRole === 'R15'
                  ? 'R15'
                  : rawRole === 'ACCOUNTANT' || rawRole === 'R16'
                    ? 'R16'
                    : '';
      const hrm05CollegeOk =
        isHrm05CollegePath &&
        callerHrm05Code !== '' &&
        (hrm05AllowedCodes.has(callerHrm05Code) || hrm05AllowedCodes.has(rawRole));
      if (isHrm05CollegePath && !hrm05CollegeOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // HRM-06 /college/recruitment/* — allowlisted roles from CAMPX_HRM06_ALLOWLIST only (empty = deny all, US-006).
      // R04 (COLLEGE_ADMIN) is restricted to /college/recruitment/onboarding (read-only R2 campus readiness per OD-07).
      const isHrm06CollegePath =
        pathname === '/college/recruitment' || pathname.startsWith('/college/recruitment/');
      const hrm06AllowlistRaw = (process.env.CAMPX_HRM06_ALLOWLIST || '').trim();
      const hrm06AllowedCodes = new Set(
        hrm06AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerHrm06Code =
        rawRole === 'HR_MANAGER' || rawRole === 'R17'
          ? 'R17'
          : rawRole === 'HR_OFFICER' || rawRole === 'R18'
            ? 'R18'
            : rawRole === 'VICE_PRINCIPAL' || rawRole === 'R06'
              ? 'R06'
              : isPrincipalUser
                ? 'R05'
                : isHodUser
                  ? 'R08'
                  : isFacultyUser
                    ? 'R10'
                    : isAuditorUser
                      ? 'R28'
                      : rawRole === 'REGISTRAR' || rawRole === 'R31'
                        ? 'R31'
                        : rawRole === 'LIBRARIAN' || rawRole === 'R21'
                          ? 'R21'
                          : rawRole === 'FACILITY_MANAGER' || rawRole === 'R24'
                            ? 'R24'
                            : rawRole === 'IAM_OPERATOR' || rawRole === 'R38'
                              ? 'R38'
                              : isCollegeAdminUser
                                ? 'R04'
                                : '';
      const r04AllowedPath =
        callerHrm06Code !== 'R04' ||
        pathname === '/college/recruitment/onboarding' ||
        pathname.startsWith('/college/recruitment/onboarding/');
      const hrm06CollegeOk =
        isHrm06CollegePath &&
        r04AllowedPath &&
        callerHrm06Code !== '' &&
        (hrm06AllowedCodes.has(callerHrm06Code) || hrm06AllowedCodes.has(rawRole));
      if (isHrm06CollegePath && !hrm06CollegeOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // HRM-07 /college/exit-management/* — empty-default CAMPX_HRM07_ALLOWLIST (deny-all when unset; US-006)
      const isHrm07CollegePath =
        pathname === '/college/exit-management' || pathname.startsWith('/college/exit-management/');
      const hrm07AllowlistRaw = (process.env.CAMPX_HRM07_ALLOWLIST || '').trim();
      const hrm07AllowedCodes = new Set(
        hrm07AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerHrm07Code =
        rawRole === 'HR_MANAGER' || rawRole === 'R17'
          ? 'R17'
          : rawRole === 'HR_OFFICER' || rawRole === 'R18'
            ? 'R18'
            : rawRole === 'VICE_PRINCIPAL' || rawRole === 'R06'
              ? 'R06'
              : rawRole === 'DEAN' || rawRole === 'R07'
                ? 'R07'
                : isPrincipalUser
                  ? 'R05'
                  : isHodUser
                    ? 'R08'
                    : rawRole === 'FINANCE_MANAGER' || rawRole === 'R15'
                      ? 'R15'
                      : rawRole === 'ACCOUNTANT' || rawRole === 'R16'
                        ? 'R16'
                        : rawRole === 'LIBRARIAN' || rawRole === 'R21'
                          ? 'R21'
                          : rawRole === 'HOSTEL_WARDEN' || rawRole === 'R22'
                            ? 'R22'
                            : rawRole === 'FACILITY_MANAGER' || rawRole === 'R24'
                              ? 'R24'
                              : rawRole === 'IT_MANAGER' || rawRole === 'R41'
                                ? 'R41'
                                : rawRole === 'REGISTRAR' || rawRole === 'R31'
                                  ? 'R31'
                                  : isAuditorUser
                                    ? 'R28'
                                    : isCollegeAdminUser
                                      ? 'R04'
                                      : '';
      const hrm07PathOk =
        (callerHrm07Code !== 'R04' && callerHrm07Code !== 'R41' && callerHrm07Code !== 'R21' && callerHrm07Code !== 'R22' && callerHrm07Code !== 'R24') ||
        pathname === '/college/exit-management/clearances' ||
        pathname.startsWith('/college/exit-management/clearances/');
      const hrm07CollegeOk =
        isHrm07CollegePath &&
        hrm07PathOk &&
        callerHrm07Code !== '' &&
        (hrm07AllowedCodes.has(callerHrm07Code) || hrm07AllowedCodes.has(rawRole));
      if (isHrm07CollegePath && !hrm07CollegeOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // HRM-08 /college/hr-analytics/* — empty-default CAMPX_HRM08_ALLOWLIST (deny-all when unset; US-006)
      const isHrm08CollegePath =
        pathname === '/college/hr-analytics' || pathname.startsWith('/college/hr-analytics/');
      const hrm08AllowlistRaw = (process.env.CAMPX_HRM08_ALLOWLIST || '').trim();
      const hrm08AllowedCodes = new Set(
        hrm08AllowlistRaw
          .split(',')
          .map((s) => s.trim().toUpperCase())
          .filter(Boolean)
      );
      const callerHrm08Code =
        rawRole === 'HR_MANAGER' || rawRole === 'R17'
          ? 'R17'
          : rawRole === 'HR_OFFICER' || rawRole === 'R18'
            ? 'R18'
            : rawRole === 'PRINCIPAL' || rawRole === 'R05'
              ? 'R05'
              : rawRole === 'HOD' || rawRole === 'R08'
                ? 'R08'
                : rawRole === 'COLLEGE_ADMIN' || rawRole === 'R04'
                  ? 'R04'
                  : rawRole === 'REPORT_USER' || rawRole === 'REPORTING_USER' || rawRole === 'R29'
                    ? 'R29'
                    : rawRole === 'AUDITOR' || rawRole === 'R28'
                      ? 'R28'
                      : '';
      const hrm08AdminOnlyPath =
        pathname === '/college/hr-analytics/admin' || pathname.startsWith('/college/hr-analytics/admin/');
      const hrm08PathOk = !hrm08AdminOnlyPath || callerHrm08Code === 'R17' || callerHrm08Code === 'R05';
      const hrm08CollegeOk =
        isHrm08CollegePath &&
        hrm08PathOk &&
        callerHrm08Code !== '' &&
        (hrm08AllowedCodes.has(callerHrm08Code) || hrm08AllowedCodes.has(rawRole));
      if (isHrm08CollegePath && !hrm08CollegeOk) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
      // STM-07-US-003 / B3-D5 — R01 platform admin may open staff account-link desk
      const platformAccountDeskOk =
        isPlatformUser &&
        (pathname === '/college/account-provisioning' ||
          pathname.startsWith('/college/account-provisioning/'));
      if (
        !isCollegeAdminUser &&
        !facultyAdmissionsException &&
        !registrarOk &&
        !institutionProfileOk &&
        !principalOk &&
        !deanOk &&
        !hodOk &&
        !coordinatorOk &&
        !cadm04DirectoryOk &&
        !cadm05ResourcesOk &&
        !cadm06ReportsOk &&
        !cadm07AuditOk &&
        !cadm08IntegrationsOk &&
        !hrm01Ok &&
        !hrm02CollegeOk &&
        !hrm03CollegeOk &&
        !hrm04CollegeOk &&
        !hrm05CollegeOk &&
        !hrm06CollegeOk &&
        !hrm07CollegeOk &&
        !hrm08CollegeOk &&
        !platformAccountDeskOk
      ) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
    }

    if (pathname.startsWith('/faculty')) {
      if (pathname === '/faculty/performance' || pathname.startsWith('/faculty/performance/')) {
        const hrm04Allow = new Set(
          (process.env.CAMPX_HRM04_ALLOWLIST || '').trim().split(',').map((s) => s.trim().toUpperCase()).filter(Boolean)
        );
        const roleMap04: Record<string, string> = {
          FACULTY: 'R10',
          HR_MANAGER: 'R17',
          HR_OFFICER: 'R18',
          PRINCIPAL: 'R05',
          HOD: 'R08',
          DEAN: 'R07',
          COORDINATOR: 'R09',
          REGISTRAR: 'R31',
          AUDITOR: 'R28',
        };
        const cCode = roleMap04[rawRole.toUpperCase()] || '';
        if (!cCode || (!hrm04Allow.has(cCode) && !hrm04Allow.has(rawRole))) {
          return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
        }
        return NextResponse.next({ request: { headers: requestHeaders } });
      }
      if (pathname === '/faculty/attendance-hr' || pathname.startsWith('/faculty/attendance-hr/')) {
        const hrm03Allow = new Set(
          (process.env.CAMPX_HRM03_ALLOWLIST || '').trim().split(',').map((s) => s.trim().toUpperCase()).filter(Boolean)
        );
        const roleMap03: Record<string, string> = {
          FACULTY: 'R10',
          HR_MANAGER: 'R17',
          HR_OFFICER: 'R18',
          PRINCIPAL: 'R05',
          HOD: 'R08',
          DEAN: 'R07',
          COORDINATOR: 'R09',
          REGISTRAR: 'R31',
          COLLEGE_ADMIN: 'R04',
          AUDITOR: 'R28',
        };
        const cCode = roleMap03[rawRole.toUpperCase()] || rawRole.toUpperCase();
        if (!hrm03Allow.has(cCode) && !hrm03Allow.has(rawRole)) {
          return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
        }
        return NextResponse.next({ request: { headers: requestHeaders } });
      }
      if (pathname === '/faculty/leave' || pathname.startsWith('/faculty/leave/')) {
        const hrm02Allow = new Set(
          (process.env.CAMPX_HRM02_ALLOWLIST || '').trim().split(',').map((s) => s.trim().toUpperCase()).filter(Boolean)
        );
        const roleMap: Record<string, string> = {
          FACULTY: 'R10',
          HR_MANAGER: 'R17',
          HR_OFFICER: 'R18',
          PRINCIPAL: 'R05',
          HOD: 'R08',
          DEAN: 'R07',
          COORDINATOR: 'R09',
          REGISTRAR: 'R31',
          COLLEGE_ADMIN: 'R04',
          AUDITOR: 'R28',
        };
        const fCode = roleMap[rawRole] || (isFacultyUser ? 'R10' : rawRole);
        if (!hrm02Allow.has(fCode) && !hrm02Allow.has(rawRole)) {
          return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
        }
        return NextResponse.next();
      }
      // HOD / Dean / Coordinator must not inherit faculty desks.
      if (!isFacultyUser && !isCollegeAdminUser) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
    }

    if (pathname.startsWith('/my')) {
      // HRM-08 /my/analytics — employee self-service analytics summary protected by empty-default CAMPX_HRM08_ALLOWLIST (US-006)
      if (pathname === '/my/analytics' || pathname.startsWith('/my/analytics/')) {
        const hrm08Allow = new Set(
          (process.env.CAMPX_HRM08_ALLOWLIST || '').trim().split(',').map((s) => s.trim().toUpperCase()).filter(Boolean)
        );
        if (
          hrm08Allow.size === 0 ||
          rawRole === 'CANDIDATE' ||
          rawRole === 'STUDENT' ||
          rawRole === 'PARENT' ||
          rawRole === 'AUDITOR' ||
          rawRole === 'R28' ||
          rawRole === 'SYSTEM_ADMIN' ||
          rawRole === 'R02' ||
          rawRole === 'INSTITUTION_ADMIN' ||
          rawRole === 'R03'
        ) {
          return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
        }
        return NextResponse.next({ request: { headers: requestHeaders } });
      }
      // HRM-07 /my/exit — employee self-service exit workspace protected by empty-default CAMPX_HRM07_ALLOWLIST (US-006)
      if (pathname === '/my/exit' || pathname.startsWith('/my/exit/')) {
        const hrm07Allow = new Set(
          (process.env.CAMPX_HRM07_ALLOWLIST || '').trim().split(',').map((s) => s.trim().toUpperCase()).filter(Boolean)
        );
        if (
          hrm07Allow.size === 0 ||
          rawRole === 'CANDIDATE' ||
          rawRole === 'STUDENT' ||
          rawRole === 'PARENT' ||
          rawRole === 'AUDITOR' ||
          rawRole === 'R28'
        ) {
          return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
        }
        return NextResponse.next({ request: { headers: requestHeaders } });
      }
      // HRM-06 /my/careers — internal employee job board (OD-13)
      if (pathname === '/my/careers' || pathname.startsWith('/my/careers/')) {
        const hrm06Allow = new Set(
          (process.env.CAMPX_HRM06_ALLOWLIST || '').trim().split(',').map((s) => s.trim().toUpperCase()).filter(Boolean)
        );
        if (hrm06Allow.size === 0 || rawRole === 'CANDIDATE' || rawRole === 'STUDENT') {
          return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
        }
        return NextResponse.next({ request: { headers: requestHeaders } });
      }
      // HRM-05 /my/compensation — self-service for all employee-linked roles (incl. R04/R08 own record ONLY per HRM05-OD-09).
      // Protected by empty-default CAMPX_HRM05_ALLOWLIST (deny-all when unset).
      if (pathname === '/my/compensation' || pathname.startsWith('/my/compensation/')) {
        const hrm05Allow = new Set(
          (process.env.CAMPX_HRM05_ALLOWLIST || '').trim().split(',').map((s) => s.trim().toUpperCase()).filter(Boolean)
        );
        const roleMap05: Record<string, string> = {
          FACULTY: 'R10',
          HR_MANAGER: 'R17',
          HR_OFFICER: 'R18',
          PRINCIPAL: 'R05',
          HOD: 'R08',
          COLLEGE_ADMIN: 'R04',
          DEAN: 'R07',
          PROGRAM_COORDINATOR: 'R09',
          COORDINATOR: 'R09',
          REGISTRAR: 'R31',
          FINANCE_MANAGER: 'R15',
          ACCOUNTANT: 'R16',
          AUDITOR: 'R28',
        };
        const cCode = roleMap05[rawRole.toUpperCase()] || (isFacultyUser ? 'R10' : isCollegeAdminUser ? 'R04' : isHodUser ? 'R08' : '');
        if (!cCode || (!hrm05Allow.has(cCode) && !hrm05Allow.has(rawRole))) {
          return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
        }
        return NextResponse.next({ request: { headers: requestHeaders } });
      }
      return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
    }

    if (pathname.startsWith('/student')) {
      if (!isStudentUser) {
        return NextResponse.redirect(new URL('/access-denied?reason=forbidden', request.url));
      }
    }
  }

  return response;
}

export const config = {
  matcher: [
    /*
     * Match all request paths except:
     * - _next/static (static files)
     * - _next/image (image optimization files)
     * - favicon.ico (favicon file)
     * - images - .svg, .png, .jpg, .jpeg, .gif, .webp
     */
    '/((?!_next/static|_next/image|favicon.ico|.*\\.(?:svg|png|jpg|jpeg|gif|webp)$).*)',
  ],
};

