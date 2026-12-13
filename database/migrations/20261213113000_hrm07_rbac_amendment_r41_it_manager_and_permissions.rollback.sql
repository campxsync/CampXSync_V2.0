-- ============================================================================
-- Rollback:  20261213113000_hrm07_rbac_amendment_r41_it_manager_and_permissions.rollback.sql
-- Purpose:   Reversible rollback for CXS-RBAC-AMD-HRM07-01 (IT_MANAGER R41 +
--            19 canonical hrm07.* permissions). Preserves all 7 pre-existing
--            legacy hrm07.* permission keys and R01-R40 roles untouched.
-- Target:    DEV Supabase PostgreSQL (azulbaxszsqxymqmlwfe) ONLY
-- ============================================================================

BEGIN;

-- 1. Remove role_permissions rows for the 19 canonical hrm07.* keys
DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id
  AND p.code IN (
    'hrm07.policy.manage',
    'hrm07.case.intake',
    'hrm07.case.read',
    'hrm07.case.review',
    'hrm07.case.approve',
    'hrm07.delegation.manage',
    'hrm07.clearance.coordinate',
    'hrm07.clearance.sign',
    'hrm07.clearance.fallback',
    'hrm07.recovery.approve',
    'hrm07.interview.schedule',
    'hrm07.interview.read_e3',
    'hrm07.interview.read_escalated',
    'hrm07.closure.execute',
    'hrm07.readiness.read',
    'hrm07.analytics.read',
    'hrm07.outbox.consume',
    'hrm07.audit.read',
    'hrm07.self.exit'
  );

-- 2. Remove role_template_permissions rows for the 19 canonical hrm07.* keys
DELETE FROM iam.role_template_permissions
WHERE permission_code IN (
  'hrm07.policy.manage',
  'hrm07.case.intake',
  'hrm07.case.read',
  'hrm07.case.review',
  'hrm07.case.approve',
  'hrm07.delegation.manage',
  'hrm07.clearance.coordinate',
  'hrm07.clearance.sign',
  'hrm07.clearance.fallback',
  'hrm07.recovery.approve',
  'hrm07.interview.schedule',
  'hrm07.interview.read_e3',
  'hrm07.interview.read_escalated',
  'hrm07.closure.execute',
  'hrm07.readiness.read',
  'hrm07.analytics.read',
  'hrm07.outbox.consume',
  'hrm07.audit.read',
  'hrm07.self.exit'
);

-- 3. Remove the 19 canonical hrm07.* permission rows (preserving legacy hrm07.* rows)
DELETE FROM iam.permissions
WHERE code IN (
  'hrm07.policy.manage',
  'hrm07.case.intake',
  'hrm07.case.read',
  'hrm07.case.review',
  'hrm07.case.approve',
  'hrm07.delegation.manage',
  'hrm07.clearance.coordinate',
  'hrm07.clearance.sign',
  'hrm07.clearance.fallback',
  'hrm07.recovery.approve',
  'hrm07.interview.schedule',
  'hrm07.interview.read_e3',
  'hrm07.interview.read_escalated',
  'hrm07.closure.execute',
  'hrm07.readiness.read',
  'hrm07.analytics.read',
  'hrm07.outbox.consume',
  'hrm07.audit.read',
  'hrm07.self.exit'
);

-- 4. Remove role_grant_rules entry for IT_MANAGER
DELETE FROM iam.role_grant_rules
WHERE grantor_role = 'INSTITUTION_ADMIN'
  AND grantable_role = 'IT_MANAGER';

-- 5. Remove IT_MANAGER tenant roles (only if no active assignments exist) and role_template
DELETE FROM iam.roles
WHERE code = 'IT_MANAGER'
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_assignments ra
    WHERE ra.role_id = iam.roles.id AND ra.deleted_at IS NULL
  );

DELETE FROM iam.role_templates
WHERE code = 'IT_MANAGER';

-- 6. Restore prior cadm03 helper definitions
CREATE OR REPLACE FUNCTION cadm03.normalize_release_role(p_role text)
 RETURNS text
 LANGUAGE sql
 IMMUTABLE
 SET search_path TO ''
AS $function$
  SELECT CASE upper(trim(coalesce(p_role, '')))
    WHEN 'HOD' THEN 'R08'
    WHEN 'PROGRAM_COORDINATOR' THEN 'R09'
    WHEN 'FACULTY' THEN 'R10'
    WHEN 'SECTION_COORDINATOR' THEN 'R11'
    WHEN 'ADMISSIONS_OFFICER' THEN 'R33'
    WHEN 'DEPARTMENT_STAFF' THEN 'R34'
    WHEN 'ACADEMIC_RECORDS_OFFICER' THEN 'R35'
    WHEN 'DOCUMENT_VERIFIER' THEN 'R36'
    WHEN 'FACULTY_ADVISOR' THEN 'R39'
    WHEN 'SUPER_ADMIN' THEN 'R01'
    WHEN 'SYSTEM_ADMIN' THEN 'R02'
    WHEN 'INSTITUTION_ADMIN' THEN 'R03'
    WHEN 'COLLEGE_ADMIN' THEN 'R04'
    WHEN 'PRINCIPAL' THEN 'R05'
    WHEN 'VICE_PRINCIPAL' THEN 'R06'
    WHEN 'DEAN' THEN 'R07'
    WHEN 'API_CLIENT' THEN 'R27'
    WHEN 'AUDITOR' THEN 'R28'
    WHEN 'EXTERNAL_VERIFIER' THEN 'R37'
    WHEN 'IAM_OPERATOR' THEN 'R38'
    ELSE upper(trim(p_role))
  END;
$function$;

CREATE OR REPLACE FUNCTION cadm03.is_prohibited_cadm03_target(p_role text)
 RETURNS boolean
 LANGUAGE sql
 IMMUTABLE
 SET search_path TO ''
AS $function$
  SELECT cadm03.normalize_release_role(p_role) IN (
    'R01','R02','R03','R04','R05','R06','R07','R27','R28','R37','R38',
    'SUPER_ADMIN','SYSTEM_ADMIN','INSTITUTION_ADMIN','COLLEGE_ADMIN','PRINCIPAL',
    'VICE_PRINCIPAL','DEAN','API_CLIENT','AUDITOR','EXTERNAL_VERIFIER','IAM_OPERATOR'
  );
$function$;

COMMIT;
