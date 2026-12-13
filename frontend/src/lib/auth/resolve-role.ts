import { cache } from 'react';
import { SupabaseClient } from '@supabase/supabase-js';
import { isTestSessionAllowed } from '@/lib/auth/test-session-gate';
import { query } from '@/lib/db';
import { verifySupabaseJwtLocally, extractAccessTokenFromCookies } from '@/lib/auth/jwt-verifier';

export type UserRole =
  | 'platform_admin'
  | 'system_admin'
  | 'auditor'
  | 'institution_admin'
  | 'college_admin'
  | 'principal'
  | 'dean'
  | 'hod'
  | 'coordinator'
  | 'registrar'
  | 'faculty'
  | 'student'
  | 'candidate';

export interface ResolvedUserSession {
  userId: string;
  email: string;
  role: UserRole;
  /** IAM catalogue code that won the UI mapping (e.g. REGISTRAR, COLLEGE_ADMIN). */
  iamRoleCode?: string | null;
  tenantId: string | null;
  tenantName: string | null;
  tenantStatus: string | null;
  collegeId: string | null;
  departmentId: string | null;
  displayName: string;
  isPlatformAdmin: boolean;
  /**
   * IADM-04 dual access gate. False when institute is ACTIVE but subscription is not TRIAL|ACTIVE.
   * Institution Admin (R03) may still reach subscription desk, own profile, and sign-out.
   */
  subscriptionAllowsAccess?: boolean;
}

export type RoleResolutionResult =
  | { success: true; session: ResolvedUserSession }
  | { success: false; reason: 'unauthenticated' | 'no_profile' | 'inactive_membership' | 'tenant_suspended' | 'subscription_inactive' | 'no_role_assigned' | 'db_error' };

interface RoleCacheEntry {
  result: RoleResolutionResult;
  expiresAt: number;
}

// Global cross-request cache with 5-minute TTL bound to user ID (Sprint Item 3)
const globalForAuth = globalThis as unknown as { __campx_role_cache: Map<string, RoleCacheEntry> | undefined };
if (!globalForAuth.__campx_role_cache) {
  globalForAuth.__campx_role_cache = new Map<string, RoleCacheEntry>();
}
const ROLE_RESOLUTION_CACHE = globalForAuth.__campx_role_cache;
const CACHE_TTL_MS = 300000; // 5 minutes

export function invalidateRoleCache(userId?: string) {
  if (userId) {
    ROLE_RESOLUTION_CACHE.delete(userId);
  } else {
    ROLE_RESOLUTION_CACHE.clear();
  }
}

function returnAndCache(userId: string, result: RoleResolutionResult): RoleResolutionResult {
  if (result.success) {
    ROLE_RESOLUTION_CACHE.set(userId, { result, expiresAt: Date.now() + CACHE_TTL_MS });
  }
  return result;
}

  export const resolveUserRole = cache(async function resolveUserRole(
    supabase: SupabaseClient,
    options?: { bypassCache?: boolean }
  ): Promise<RoleResolutionResult> {
    // 1. Get authenticated user from test session cookie or Supabase session
    let user: any = null;
    let isTestUser = false;

    if (isTestSessionAllowed()) {
      try {
        const { cookies } = await import('next/headers');
        const cookieStore = await cookies();
        const testCookie = cookieStore.get('campx_test_session')?.value;
        if (testCookie) {
          user = JSON.parse(testCookie);
          isTestUser = true;
        }
      } catch { }
    }

    if (!user) {
      try {
        const { cookies } = await import('next/headers');
        const cookieStore = await cookies();
        const rawToken = extractAccessTokenFromCookies(cookieStore);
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
      } catch {}
    }

    if (!user) {
      const { data } = await supabase.auth.getUser();
      user = data?.user;
    }

    if (!user) {
      return { success: false, reason: 'unauthenticated' };
    }

    const userId = user.id;
    if (options?.bypassCache) {
      ROLE_RESOLUTION_CACHE.delete(userId);
    }

    // Check in-memory fast-cache to eliminate redundant PostgreSQL roundtrips.
    // Always re-check the subscription gate for institute sessions so PENDING ↔ ACTIVE
    // flips are visible immediately (IADM-04 S5 evidence 4a).
    const cached = ROLE_RESOLUTION_CACHE.get(userId);
    if (cached && Date.now() < cached.expiresAt) {
      const cachedResult = cached.result;
      if (
        cachedResult.success &&
        cachedResult.session.tenantId &&
        !cachedResult.session.isPlatformAdmin
      ) {
        try {
          const gateRes = await query(
            'SELECT plat.subscription_allows_access($1::uuid) AS allowed',
            [cachedResult.session.tenantId]
          );
          const allowed = gateRes.rows[0]?.allowed === true;
          if (!allowed && cachedResult.session.role !== 'institution_admin') {
            return { success: false, reason: 'subscription_inactive' };
          }
          return {
            success: true,
            session: {
              ...cachedResult.session,
              subscriptionAllowsAccess: allowed,
            },
          };
        } catch {
          if (cachedResult.session.role !== 'institution_admin') {
            return { success: false, reason: 'subscription_inactive' };
          }
          return {
            success: true,
            session: {
              ...cachedResult.session,
              subscriptionAllowsAccess: false,
            },
          };
        }
      }
      return cachedResult;
    }

    // Fast-fail on explicit inactive membership, missing profile, or suspended tenant
    if (user.status === 'INACTIVE' || user.membership_status === 'INACTIVE' || user.app_metadata?.membership_status === 'INACTIVE') {
      return { success: false, reason: 'inactive_membership' };
    }

    if (user.no_profile === true || user.app_metadata?.no_profile === true) {
      return { success: false, reason: 'no_profile' };
    }

    if (user.tenantStatus === 'SUSPENDED' || user.app_metadata?.tenant_status === 'SUSPENDED') {
      return { success: false, reason: 'tenant_suspended' };
    }

    const userEmail = user.email || '';
    let dbConnectionError: string | null = null;

    // 2. Check if user is Platform Admin (authoritative check against plat.platform_admins via direct PostgreSQL query)
    let platAdmin: any = null;
    try {
      // R01 Super Admin and R02 System Admin both live in plat.platform_admins (IADM-02).
      const paRes = await query(
        `SELECT id, status, role_code FROM plat.platform_admins
         WHERE user_id = $1
           AND role_code IN ('SUPER_ADMIN', 'SYSTEM_ADMIN')
           AND status = $2
           AND deleted_at IS NULL
         LIMIT 1`,
        [userId, 'ACTIVE']
      );
      if (paRes.rows.length > 0) {
        platAdmin = paRes.rows[0];
      }
    } catch (err: any) {
      const msg = err?.message || String(err);
      console.error('[resolveUserRole] Platform admin lookup query error:', msg);
      dbConnectionError = msg;
    }

    if (platAdmin) {
      // IADM-03 US-018 — distinguish System Admin (R02) from Super Admin (R01).
      const roleCode = String(platAdmin.role_code || '').toUpperCase();
      const isSystemAdmin = roleCode === 'SYSTEM_ADMIN';
      return {
        success: true,
        session: {
          userId,
          email: userEmail,
          role: isSystemAdmin ? 'system_admin' : 'platform_admin',
          iamRoleCode: roleCode || null,
          tenantId: null,
          tenantName: 'CampSync Platform',
          tenantStatus: 'ACTIVE',
          collegeId: null,
          departmentId: null,
          displayName: user.user_metadata?.full_name || userEmail.split('@')[0],
          isPlatformAdmin: !isSystemAdmin,
        },
      };
    }

    // Allow mock platform admin only when explicitly in allowed test session mode
    if (isTestUser && isTestSessionAllowed() && user.app_metadata?.role === 'SUPER_ADMIN') {
      return {
        success: true,
        session: {
          userId,
          email: userEmail,
          role: 'platform_admin',
          tenantId: null,
          tenantName: 'CampSync Platform',
          tenantStatus: 'ACTIVE',
          collegeId: null,
          departmentId: null,
          displayName: user.user_metadata?.full_name || 'Platform Admin',
          isPlatformAdmin: true,
        },
      };
    }

    // 3. Resolve tenant profile and role assignments directly via authoritative PostgreSQL queries
    let profile: any = null;
    let assignments: any = null;

    try {
      const [pRes, aRes] = await Promise.all([
        query(
          'SELECT id, tenant_id, status, deleted_at FROM iam.user_profiles WHERE id = $1 AND deleted_at IS NULL LIMIT 1',
          [userId]
        ),
        query(
          `SELECT ra.id, ra.college_id, ra.department_id, ra.valid_from, ra.valid_to,
                r.code as role_code, r.name as role_name
         FROM iam.role_assignments ra
         JOIN iam.roles r ON ra.role_id = r.id
         WHERE ra.user_id = $1
           AND ra.deleted_at IS NULL AND r.deleted_at IS NULL`,
          [userId]
        ),
      ]);

      if (pRes.rows.length > 0) {
        profile = pRes.rows[0];
      }
      if (aRes.rows.length > 0) {
        assignments = aRes.rows.map((r: any) => ({
          id: r.id,
          college_id: r.college_id,
          department_id: r.department_id,
          valid_from: r.valid_from,
          valid_to: r.valid_to,
          roles: { code: r.role_code, name: r.role_name },
        }));
      }
    } catch (err: any) {
      const msg = err?.message || String(err);
      console.error('[resolveUserRole] Profile/assignments query error:', msg);
      dbConnectionError = msg;
    }

    // If a database connectivity error occurred, fail closed with a distinct diagnostic reason
    // NEVER misclassify database connection errors as a missing profile
    if (dbConnectionError) {
      return { success: false, reason: 'db_error' };
    }

    if (!profile || profile.deleted_at !== null) {
      // Only in gated test session mode: allow mock session with test cookie
      if (isTestUser && isTestSessionAllowed() && user.app_metadata?.role && user.app_metadata?.tenant_id) {
        const rawRole = String(user.app_metadata.role || '').toUpperCase();
        let effectiveRole: UserRole = 'student';
        let iamRoleCode: string | null = rawRole || null;
        if (rawRole === 'REGISTRAR' || rawRole === 'R31') {
          effectiveRole = 'registrar';
          iamRoleCode = 'REGISTRAR';
        } else if (rawRole === 'INSTITUTION_ADMIN' || rawRole === 'R03') {
          effectiveRole = 'institution_admin';
          iamRoleCode = 'INSTITUTION_ADMIN';
        } else if (rawRole === 'PRINCIPAL' || rawRole === 'R05') {
          // CADM-02 R05 — distinct view-only bucket; never fold into college_admin manage.
          effectiveRole = 'principal';
          iamRoleCode = 'PRINCIPAL';
        } else if (rawRole === 'HOD' || rawRole === 'R08') {
          // CADM-02 R08 — distinct limited-view bucket; never inherit general faculty desks.
          effectiveRole = 'hod';
          iamRoleCode = 'HOD';
        } else if (rawRole === 'DEAN' || rawRole === 'R07') {
          effectiveRole = 'dean';
          iamRoleCode = 'DEAN';
        } else if (
          rawRole === 'PROGRAM_COORDINATOR' ||
          rawRole === 'R09' ||
          rawRole === 'COORDINATOR'
        ) {
          effectiveRole = 'coordinator';
          iamRoleCode = 'PROGRAM_COORDINATOR';
        } else if (rawRole === 'HR_MANAGER' || rawRole === 'R17' || rawRole === 'HR_OFFICER' || rawRole === 'R18') {
          effectiveRole = 'college_admin';
          iamRoleCode = rawRole === 'R17' ? 'HR_MANAGER' : rawRole === 'R18' ? 'HR_OFFICER' : rawRole;
        } else if (rawRole === 'FINANCE_MANAGER' || rawRole === 'R15' || rawRole === 'ACCOUNTANT' || rawRole === 'R16') {
          effectiveRole = 'college_admin';
          iamRoleCode = rawRole === 'R15' ? 'FINANCE_MANAGER' : rawRole === 'R16' ? 'ACCOUNTANT' : rawRole;
        } else if (rawRole === 'VICE_PRINCIPAL' || rawRole === 'R06') {
          effectiveRole = 'principal';
          iamRoleCode = 'VICE_PRINCIPAL';
        } else if (rawRole === 'LIBRARIAN' || rawRole === 'R21' || rawRole === 'HOSTEL_WARDEN' || rawRole === 'R22' || rawRole === 'FACILITY_MANAGER' || rawRole === 'R24' || rawRole === 'IAM_OPERATOR' || rawRole === 'R38' || rawRole === 'IT_MANAGER' || rawRole === 'R41') {
          effectiveRole = 'college_admin';
          iamRoleCode = rawRole === 'R21' ? 'LIBRARIAN' : rawRole === 'R22' ? 'HOSTEL_WARDEN' : rawRole === 'R24' ? 'FACILITY_MANAGER' : rawRole === 'R38' ? 'IAM_OPERATOR' : rawRole === 'R41' ? 'IT_MANAGER' : rawRole;
        } else if (rawRole === 'CANDIDATE' || rawRole === 'R40') {
          effectiveRole = 'candidate';
          iamRoleCode = 'CANDIDATE';
        } else if (rawRole.includes('ADMIN') && rawRole !== 'SUPER_ADMIN') {
          effectiveRole = 'college_admin';
        } else if (rawRole.includes('FACULTY') || rawRole === 'TEACHER') {
          effectiveRole = 'faculty';
        }

        let tenantName = 'Institutional Workspace';
        let collegeId: string | null =
          typeof user.app_metadata.college_id === 'string' ? user.app_metadata.college_id : null;
        try {
          const tRes = await query('SELECT name FROM core.tenants WHERE id = $1 AND deleted_at IS NULL LIMIT 1', [user.app_metadata.tenant_id]);
          if (tRes.rows.length > 0) {
            tenantName = tRes.rows[0].name;
          }
          if (!collegeId) {
            const cRes = await query('SELECT id FROM core.colleges WHERE tenant_id = $1 AND deleted_at IS NULL LIMIT 1', [user.app_metadata.tenant_id]);
            if (cRes.rows.length > 0) {
              collegeId = cRes.rows[0].id;
            }
          }
        } catch { }

        return {
          success: true,
          session: {
            userId,
            email: userEmail,
            role: effectiveRole,
            iamRoleCode,
            tenantId: user.app_metadata.tenant_id,
            tenantName,
            tenantStatus: 'ACTIVE',
            collegeId,
            departmentId: null,
            displayName: user.user_metadata?.full_name || userEmail.split('@')[0],
            isPlatformAdmin: false,
          },
        };
      }
      // Fail closed: real authenticated users without an authoritative iam.user_profiles record are denied
      return { success: false, reason: 'no_profile' };
    }

    if (profile.status !== 'ACTIVE') {
      return { success: false, reason: 'inactive_membership' };
    }

    const tenantId = profile.tenant_id;
    if (!tenantId) {
      return { success: false, reason: 'no_profile' };
    }

    // 4. Verify Tenant Status in core.tenants via authoritative PostgreSQL query
    let tenant: any = null;
    try {
      const tRes = await query(
        'SELECT id, name, code, status, deleted_at FROM core.tenants WHERE id = $1 LIMIT 1',
        [tenantId]
      );
      if (tRes.rows.length > 0) {
        tenant = tRes.rows[0];
      } else {
        return { success: false, reason: 'tenant_suspended' };
      }
    } catch (err: any) {
      console.error('[resolveUserRole] Tenant lookup query error:', err?.message || err);
      return { success: false, reason: 'db_error' };
    }

    if (tenant.deleted_at !== null || tenant.status === 'SUSPENDED') {
      return { success: false, reason: 'tenant_suspended' };
    }

    // IADM-04 dual access gate (addition A): institute ACTIVE ∧ subscription TRIAL|ACTIVE.
    // Institute-scoped users only; platform admins skip earlier.
    // S5: Institution Admin (R03) keeps limited desk access when gate fails; other roles fail closed.
    let subscriptionAllowsAccess = true;
    try {
      const gateRes = await query(
        'SELECT plat.subscription_allows_access($1::uuid) AS allowed',
        [tenantId]
      );
      subscriptionAllowsAccess = gateRes.rows[0]?.allowed === true;
    } catch (err: any) {
      console.error('[resolveUserRole] Subscription access gate error:', err?.message || err);
      subscriptionAllowsAccess = false;
    }

    const tenantName = tenant?.name || 'Institutional Workspace';

    // 5. Fail closed if no authoritative role assignments found.
    // User-editable metadata (user_metadata.role) or unverified app_metadata must NEVER grant roles here.
    if (!assignments || assignments.length === 0) {
      return { success: false, reason: 'no_role_assigned' };
    }

    // Filter valid dates (normalize Date or ISO timestamp to YYYY-MM-DD to match Gateway LocalDate.now())
    const toDateOnly = (v: unknown): string | null => {
      if (!v) return null;
      if (v instanceof Date) return Number.isNaN(v.getTime()) ? null : v.toISOString().split('T')[0];
      const s = String(v).trim();
      return s.length >= 10 ? s.slice(0, 10) : null;
    };
    const today = new Date().toISOString().split('T')[0];
    const activeAssignments = assignments.filter((a: any) => {
      const vf = toDateOnly(a.valid_from);
      const vt = toDateOnly(a.valid_to);
      if (vf && vf > today) return false;
      if (vt && vt < today) return false;
      return true;
    });

    if (activeAssignments.length === 0) {
      return { success: false, reason: 'inactive_membership' };
    }

    // Priority: auditor (R28) > institution_admin (R03) > principal > college_admin > hod >
    // registrar > faculty > student.
    // REGISTRAR/R31 is a distinct UI bucket (D10/D12d) — never fold into college_admin.
    // INSTITUTION_ADMIN must not fold into college_admin (IADM-01 US-005 / FINDING-IADM01-UI-01).
    // HOD/R08 is a distinct CADM-02 limited-view bucket — never fold into faculty desks.
    let resolvedRole: UserRole | null = null;
    let matchedIamRoleCode: string | null = null;
    let matchedCollegeId: string | null = null;
    let matchedDeptId: string | null = null;

    for (const assign of activeAssignments) {
      const roleObj = Array.isArray(assign.roles) ? assign.roles[0] : assign.roles;
      const code = (roleObj?.code || '').toUpperCase();

      matchedCollegeId = assign.college_id || matchedCollegeId;
      matchedDeptId = assign.department_id || matchedDeptId;

      if (code === 'AUDITOR' || code === 'R28') {
        resolvedRole = 'auditor';
        matchedIamRoleCode = 'AUDITOR';
        break;
      } else if (code === 'INSTITUTION_ADMIN' || code === 'R03') {
        resolvedRole = 'institution_admin';
        matchedIamRoleCode = 'INSTITUTION_ADMIN';
        break;
      } else if (code === 'PRINCIPAL' || code === 'R05' || code === 'VICE_PRINCIPAL' || code === 'R06') {
        // CADM-02 R05 / HRM-06 R06 fallback — distinct principal posture.
        resolvedRole = 'principal';
        matchedIamRoleCode = (code === 'VICE_PRINCIPAL' || code === 'R06') ? 'VICE_PRINCIPAL' : 'PRINCIPAL';
        break;
      } else if (code === 'DEAN' || code === 'R07') {
        // G-R04-01 R07 — distinct academic-administration desk (not faculty fold).
        resolvedRole = 'dean';
        matchedIamRoleCode = 'DEAN';
        break;
      } else if (
        code === 'COLLEGE_ADMIN' ||
        code === 'ACADEMIC_ADMIN' ||
        code === 'HR_MANAGER' ||
        code === 'R17' ||
        code === 'HR_OFFICER' ||
        code === 'R18' ||
        code === 'FINANCE_MANAGER' ||
        code === 'R15' ||
        code === 'ACCOUNTANT' ||
        code === 'R16' ||
        code === 'LIBRARIAN' ||
        code === 'R21' ||
        code === 'HOSTEL_WARDEN' ||
        code === 'R22' ||
        code === 'FACILITY_MANAGER' ||
        code === 'R24' ||
        code === 'IAM_OPERATOR' ||
        code === 'R38' ||
        code === 'IT_MANAGER' ||
        code === 'R41'
      ) {
        resolvedRole = 'college_admin';
        matchedIamRoleCode = code === 'R15' ? 'FINANCE_MANAGER' : code === 'R16' ? 'ACCOUNTANT' : code === 'R21' ? 'LIBRARIAN' : code === 'R22' ? 'HOSTEL_WARDEN' : code === 'R24' ? 'FACILITY_MANAGER' : code === 'R38' ? 'IAM_OPERATOR' : code === 'R41' ? 'IT_MANAGER' : code;
        break;
      } else if (code === 'HOD' || code === 'R08') {
        // CADM-02 R08 — limited department view; do not inherit faculty attendance/roster desks.
        if (
          !resolvedRole ||
          resolvedRole === 'student' ||
          resolvedRole === 'faculty' ||
          resolvedRole === 'registrar' ||
          resolvedRole === 'coordinator'
        ) {
          resolvedRole = 'hod';
          matchedIamRoleCode = 'HOD';
          if (assign.college_id) {
            matchedCollegeId = assign.college_id;
          }
          if (assign.department_id) {
            matchedDeptId = assign.department_id;
          }
        }
      } else if (code === 'PROGRAM_COORDINATOR' || code === 'R09') {
        if (
          !resolvedRole ||
          resolvedRole === 'student' ||
          resolvedRole === 'faculty' ||
          resolvedRole === 'registrar'
        ) {
          resolvedRole = 'coordinator';
          matchedIamRoleCode = 'PROGRAM_COORDINATOR';
          if (assign.college_id) {
            matchedCollegeId = assign.college_id;
          }
          if (assign.department_id) {
            matchedDeptId = assign.department_id;
          }
        }
      } else if (code === 'REGISTRAR' || code === 'R31') {
        // college_admin already broke above; only upgrade student/faculty → registrar
        if (!resolvedRole || resolvedRole === 'student' || resolvedRole === 'faculty') {
          resolvedRole = 'registrar';
          matchedIamRoleCode = 'REGISTRAR';
          // Prefer campus-scoped registrar assignment college_id
          if (assign.college_id) {
            matchedCollegeId = assign.college_id;
          }
        }
      } else if (
        code === 'FACULTY' ||
        code === 'TEACHER' ||
        code === 'SECTION_COORDINATOR'
      ) {
        if (!resolvedRole || resolvedRole === 'student') {
          resolvedRole = 'faculty';
          matchedIamRoleCode = code;
        }
      } else if (code === 'STUDENT') {
        if (!resolvedRole) {
          resolvedRole = 'student';
          matchedIamRoleCode = code;
        }
      } else if (code === 'CANDIDATE' || code === 'R40') {
        if (!resolvedRole) {
          resolvedRole = 'candidate';
          matchedIamRoleCode = 'CANDIDATE';
        }
      }
    }


    // Fallback college lookup by tenant if not assigned at user/employee level
    if (!matchedCollegeId && tenantId) {
      try {
        const cRes = await query('SELECT id FROM core.colleges WHERE tenant_id = $1 AND deleted_at IS NULL LIMIT 1', [tenantId]);
        if (cRes.rows.length > 0) {
          matchedCollegeId = cRes.rows[0].id;
        }
      } catch { }
    }

    // Fail closed if active assignments do not match any recognized system role
    if (!resolvedRole) {
      return { success: false, reason: 'no_role_assigned' };
    }

    // PENDING / inactive subscription: only Institution Admin keeps a limited workspace.
    if (!subscriptionAllowsAccess && resolvedRole !== 'institution_admin') {
      return { success: false, reason: 'subscription_inactive' };
    }

    const sessionResult: RoleResolutionResult = {
      success: true,
      session: {
        userId,
        email: userEmail,
        role: resolvedRole,
        iamRoleCode: matchedIamRoleCode,
        tenantId,
        tenantName,
        tenantStatus: tenant?.status || 'ACTIVE',
        collegeId: matchedCollegeId,
        departmentId: matchedDeptId,
        displayName: user.user_metadata?.full_name || userEmail.split('@')[0],
        isPlatformAdmin: false,
        subscriptionAllowsAccess,
      },
    };
    // Do not cache limited/denied subscription sessions so payment restore is visible immediately.
    if (!subscriptionAllowsAccess) {
      return sessionResult;
    }
    return returnAndCache(userId, sessionResult);
});
