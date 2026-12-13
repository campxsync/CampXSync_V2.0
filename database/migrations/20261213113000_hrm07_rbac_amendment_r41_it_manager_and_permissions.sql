-- ============================================================================
-- Migration: 20261213113000_hrm07_rbac_amendment_r41_it_manager_and_permissions.sql
-- Document:  CXS-RBAC-AMD-HRM07-01 (Owner Decisions HRM07-OD-12, OD-13, OD-18;
--            OWNER-CONFIRMED 2026-12-12; Step 0 INVENTORY-VERIFY ratified R41
--            because R40 is already occupied by CANDIDATE per 4ea3a276).
-- Purpose:
--   1. Seed canonical role IT_MANAGER (R41 — IT Manager, campus-scoped) in
--      iam.role_templates and iam.roles across all active tenants.
--   2. Configure role-assignment grant rules & anti-escalation guards matching
--      R37 (EXTERNAL_VERIFIER) and R38 (IAM_OPERATOR):
--        - INSTITUTION_ADMIN (R03) -> IT_MANAGER (R41) allowed
--        - COLLEGE_ADMIN (R04) explicitly prohibited in iam.role_grant_rules,
--          cadm03.normalize_release_role, cadm03.is_prohibited_cadm03_target,
--          and plat.cadm03_revoke_role.
--        - IT_MANAGER (R41) holds zero role-assignment authority.
--   3. Seed all 19 canonical hrm07.* permission keys (Blueprint V1.1.1 §4.2)
--      while preserving the 7 pre-existing legacy hrm07.* keys untouched and
--      excluding superseded keys (hrm07.self.write, hrm07.case.coordinate,
--      hrm07.case.manage, hrm07.case.close).
--   4. Bind exact role-permission mappings in iam.role_template_permissions and
--      propagate to iam.role_permissions across all active tenants:
--        - IT_MANAGER (R41): ONLY hrm07.clearance.sign (unit IT_ASSETS, campus
--          scoped, actor != subject) + own-record hrm07.self.exit.
--        - REGISTRAR (R31): hrm07.interview.read_escalated (sole holder;
--          escalateToBoardOmbuds = true only, E3_READ audited) + R05 delegate
--          posture (hrm07.case.read, hrm07.case.approve, hrm07.closure.execute)
--          + own-record hrm07.self.exit.
--        - IAM_OPERATOR (R38): ZERO hrm07.clearance.sign binding.
--        - FACILITY_MANAGER (R24): retains hrm07.clearance.sign permanently.
-- Target:    DEV Supabase PostgreSQL (azulbaxszsqxymqmlwfe) ONLY — strictly
--            additive and idempotent.
-- ============================================================================

BEGIN;

-- ----------------------------------------------------------------------------
-- 1. Canonical Role Template: IT_MANAGER (R41)
-- ----------------------------------------------------------------------------
INSERT INTO iam.role_templates (code, name, catalogue_id, kind, scope_note)
SELECT
  'IT_MANAGER',
  'IT Manager',
  'R41',
  'staff',
  'Assigned campus — HRM-07 IT_ASSETS No-Due clearance signatory only (assigned by R01/R03; prohibited for R04 College Admin)'
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_templates rt
  WHERE rt.code = 'IT_MANAGER' AND rt.deleted_at IS NULL
)
ON CONFLICT (code) WHERE deleted_at IS NULL DO NOTHING;

-- ----------------------------------------------------------------------------
-- 2. Seed IT_MANAGER system role across all active tenants (college_id IS NULL)
-- ----------------------------------------------------------------------------
INSERT INTO iam.roles (tenant_id, code, name, description, is_system, status)
SELECT
  t.id,
  'IT_MANAGER',
  'IT Manager',
  'Campus-scoped HRM-07 IT_ASSETS No-Due clearance signatory (R41; CXS-RBAC-AMD-HRM07-01)',
  true,
  'ACTIVE'
FROM core.tenants t
WHERE t.deleted_at IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM iam.roles r
    WHERE r.tenant_id = t.id
      AND r.code = 'IT_MANAGER'
      AND r.college_id IS NULL
      AND r.deleted_at IS NULL
  )
ON CONFLICT (tenant_id, code) WHERE deleted_at IS NULL AND college_id IS NULL DO NOTHING;

-- ----------------------------------------------------------------------------
-- 3. Role-Assignment Grant Table & CADM-03 Anti-Escalation Guards
--    Matches R37 (EXTERNAL_VERIFIER) and R38 (IAM_OPERATOR):
--      - INSTITUTION_ADMIN (R03) may assign IT_MANAGER (R41)
--      - COLLEGE_ADMIN (R04) has NO grant row and is hard-blocked in CADM-03
--      - IT_MANAGER (R41) has NO grantor rows
-- ----------------------------------------------------------------------------
INSERT INTO iam.role_grant_rules (grantor_role, grantable_role)
SELECT 'INSTITUTION_ADMIN', 'IT_MANAGER'
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_grant_rules rgr
  WHERE rgr.grantor_role = 'INSTITUTION_ADMIN'
    AND rgr.grantable_role = 'IT_MANAGER'
    AND rgr.deleted_at IS NULL
)
ON CONFLICT (grantor_role, grantable_role) WHERE deleted_at IS NULL DO NOTHING;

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
    WHEN 'CANDIDATE' THEN 'R40'
    WHEN 'IT_MANAGER' THEN 'R41'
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
    'R01','R02','R03','R04','R05','R06','R07','R27','R28','R37','R38','R41',
    'SUPER_ADMIN','SYSTEM_ADMIN','INSTITUTION_ADMIN','COLLEGE_ADMIN','PRINCIPAL',
    'VICE_PRINCIPAL','DEAN','API_CLIENT','AUDITOR','EXTERNAL_VERIFIER','IAM_OPERATOR','IT_MANAGER'
  );
$function$;

-- Ensure plat.cadm03_revoke_role also enforces cadm03.is_prohibited_cadm03_target
-- so College Admin (R04) cannot revoke IT_MANAGER (R41) or any other above-ceiling role.
CREATE OR REPLACE FUNCTION plat.cadm03_revoke_role(p_assignment_id uuid, p_tenant_id uuid, p_college_id uuid)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_caller uuid := auth.uid();
  v_claims json;
  v_claim_tenant uuid;
  v_claim_college text;
  v_role_code text;
  v_subject uuid;
  v_admin_count int;
BEGIN
  v_claims := nullif(current_setting('request.jwt.claims', true), '')::json;
  IF v_caller IS NULL THEN
    RAISE EXCEPTION 'Access Denied: missing authenticated caller identity (auth.uid())';
  END IF;
  IF v_claims IS NULL OR coalesce(v_claims->>'tenant_id', '') = '' THEN
    RAISE EXCEPTION 'Access Denied: missing tenant in JWT claims';
  END IF;
  v_claim_tenant := (v_claims->>'tenant_id')::uuid;
  IF v_claim_tenant IS DISTINCT FROM p_tenant_id THEN
    RAISE EXCEPTION 'Access Denied: tenant mismatch';
  END IF;
  v_claim_college := coalesce(v_claims->>'college_id', '');
  IF v_claim_college <> '' AND v_claim_college::uuid IS DISTINCT FROM p_college_id THEN
    RAISE EXCEPTION 'Access Denied: college scope mismatch';
  END IF;
  IF NOT (SELECT iam.has_permission('cadm03.assign.revoke')) THEN
    RAISE EXCEPTION 'Access Denied: missing permission cadm03.assign.revoke';
  END IF;

  SELECT upper(r.code), ra.user_id
  INTO v_role_code, v_subject
  FROM iam.role_assignments ra
  JOIN iam.roles r ON r.id = ra.role_id AND r.deleted_at IS NULL
  WHERE ra.id = p_assignment_id
    AND ra.tenant_id = p_tenant_id
    AND ra.college_id = p_college_id
    AND ra.deleted_at IS NULL
  LIMIT 1;

  IF v_role_code IS NULL THEN
    RAISE EXCEPTION 'Assignment % not found', p_assignment_id;
  END IF;

  IF v_role_code NOT IN ('COLLEGE_ADMIN', 'R04') AND cadm03.is_prohibited_cadm03_target(v_role_code) THEN
    RAISE EXCEPTION 'Access Denied: role % is above college-admin ceiling', v_role_code;
  END IF;

  IF v_role_code IN ('COLLEGE_ADMIN', 'R04') THEN
    SELECT count(*)::int INTO v_admin_count
    FROM iam.role_assignments ra
    JOIN iam.roles r ON r.id = ra.role_id AND r.deleted_at IS NULL
    WHERE ra.tenant_id = p_tenant_id
      AND ra.college_id = p_college_id
      AND ra.deleted_at IS NULL
      AND upper(r.code) IN ('COLLEGE_ADMIN', 'R04');

    IF v_admin_count <= 1 THEN
      RAISE EXCEPTION 'Access Denied: cannot revoke the last active College Admin';
    END IF;
  END IF;

  UPDATE iam.role_assignments
  SET deleted_at = now(), updated_at = now(), updated_by = v_caller
  WHERE id = p_assignment_id
    AND tenant_id = p_tenant_id
    AND college_id = p_college_id
    AND deleted_at IS NULL;

  IF NOT FOUND THEN
    RETURN false;
  END IF;
  RETURN true;
END;
$function$;

-- ----------------------------------------------------------------------------
-- 4. Canonical 19-Key hrm07.* Permission Catalogue (Blueprint V1.1.1 §4.2)
-- ----------------------------------------------------------------------------
INSERT INTO iam.permissions (code, module, resource, action, description)
SELECT v.code, v.module, v.resource, v.action, v.description
FROM (VALUES
  ('hrm07.policy.manage',            'hrm07', 'policy',      'manage',          'Configure tenant exit policies, cadre notice days, clearance units, and templates (R17 HR Manager; Tier E1)'),
  ('hrm07.case.intake',              'hrm07', 'case',        'intake',          'Initiate on-behalf paper resignation (R18) or HR/Principal separation intake across all 10 separation types (R18, R17, R05; actor != subject; Tier E2)'),
  ('hrm07.case.read',                'hrm07', 'case',        'read',            'Read separation case metadata in tiers E1/E2 within tenant/campus scope (R17, R18, R05, and valid R05 delegates R06/R31/R07)'),
  ('hrm07.case.review',              'hrm07', 'case',        'review',          'Departmental resignation review and KT handover attestation within campus + department (R08 HOD; actor != subject; Tier E2)'),
  ('hrm07.case.approve',             'hrm07', 'case',        'approve',         'Approve/reject separations, LWD changes, waivers/buyouts, and withdrawals (R05, valid R05 delegates R06/R31/R07, R17; TERMINATION & ABSCONDING restricted to R05 or delegate ONLY; Tier E2)'),
  ('hrm07.delegation.manage',        'hrm07', 'delegation',  'manage',          'Configure time-bound or one-case Principal exit approval/closure delegations to R06, R31, or R07 only (R05 Principal; Tier E1/E2)'),
  ('hrm07.clearance.coordinate',     'hrm07', 'clearance',   'coordinate',      'Track and coordinate multi-unit No-Due clearances and reminders (R18 HR Officer, R17 HR Manager; Tier E1)'),
  ('hrm07.clearance.sign',           'hrm07', 'clearance',   'sign',            'Attest No-Due clearance strictly for assigned campus + unit under actor != subject (R08, R15, R16, R21, R22, R24, R41 IT Manager; zero R38; Tier E1)'),
  ('hrm07.clearance.fallback',       'hrm07', 'clearance',   'fallback',        'Issue audited no-available-signatory fallback clearance attestation under actor != subject and fallbackAttestor != closer (R17, R05; Tier E1)'),
  ('hrm07.recovery.approve',         'hrm07', 'recovery',    'approve',         'Dual sign-off on DUES_FLAGGED financial recovery for FnF settlement (R17 HR Manager, R15 Finance Manager, R05 Principal deadlock substitute; Tier E1/E2)'),
  ('hrm07.interview.schedule',       'hrm07', 'interview',   'schedule',        'Schedule and track exit interview status metadata only with zero E3 content access for R18 (R18 HR Officer, R17 HR Manager; Tier E1)'),
  ('hrm07.interview.read_e3',        'hrm07', 'interview',   'read_e3',         'Read confidential E3 exit-interview responses when not named in namedConflictRoles, with mandatory E3_READ audit (R17 HR Manager, R05 Principal; Tier E3)'),
  ('hrm07.interview.read_escalated', 'hrm07', 'interview',   'read_escalated',  'Read confidential E3 exit interviews strictly where escalateToBoardOmbuds = true with mandatory E3_READ audit (R31 Registrar ONLY; Tier E3)'),
  ('hrm07.closure.execute',          'hrm07', 'closure',     'execute',         'Execute LWD-guarded exit closure and retry partial downstream handoffs under closer != subject/approver/fallbackAttestor (R17, R05, valid R05 delegates R06/R31/R07; Tier E2)'),
  ('hrm07.readiness.read',           'hrm07', 'readiness',   'read',            'Read campus E1 offboarding readiness summary only with zero E2/E3 access for R04 (R04 College Admin, R17, R18, R05; Tier E1)'),
  ('hrm07.analytics.read',           'hrm07', 'analytics',   'read',            'Consume k-anonymized attrition analytics with group < 3 suppressed (R27 SERVICE_CLIENT for HRM-08, R17 HR Manager; Tier E1)'),
  ('hrm07.outbox.consume',           'hrm07', 'outbox',      'consume',         'Poll and acknowledge HRM-07 IAM revocation, access-restore, work-reassignment, and closure outbox events (R27 SERVICE_CLIENT for CADM-02 / HRM-06; Platform)'),
  ('hrm07.audit.read',               'hrm07', 'audit',       'read',            'Read compliance audit trail, approvals, and clearance attestations with E3 narratives masked for R28 (R28 Auditor, R17 HR Manager; Tier E1/Audit)'),
  ('hrm07.self.exit',                'hrm07', 'self',        'exit',            'Employee self-service separation initiation, OTP email verification, KT handover, clearance tracking, withdrawal, and exit interview submission on own record only')
) AS v(code, module, resource, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p
  WHERE p.code = v.code AND p.deleted_at IS NULL
)
ON CONFLICT (code) WHERE deleted_at IS NULL DO NOTHING;

-- ----------------------------------------------------------------------------
-- 5. Canonical Role-Template Permission Bindings (Blueprint V1.1.1 §4.2)
-- ----------------------------------------------------------------------------
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT v.role_code, v.permission_code
FROM (VALUES
  -- 1. hrm07.policy.manage -> R17
  ('HR_MANAGER',               'hrm07.policy.manage'),

  -- 2. hrm07.case.intake -> R18, R17, R05
  ('HR_OFFICER',               'hrm07.case.intake'),
  ('HR_MANAGER',               'hrm07.case.intake'),
  ('PRINCIPAL',                'hrm07.case.intake'),

  -- 3. hrm07.case.read -> R17, R18, R05, valid R05 delegates (R06, R31, R07)
  ('HR_MANAGER',               'hrm07.case.read'),
  ('HR_OFFICER',               'hrm07.case.read'),
  ('PRINCIPAL',                'hrm07.case.read'),
  ('VICE_PRINCIPAL',           'hrm07.case.read'),
  ('REGISTRAR',                'hrm07.case.read'),
  ('DEAN',                     'hrm07.case.read'),

  -- 4. hrm07.case.review -> R08
  ('HOD',                      'hrm07.case.review'),

  -- 5. hrm07.case.approve -> R05, valid R05 delegates (R06, R31, R07), R17
  ('PRINCIPAL',                'hrm07.case.approve'),
  ('VICE_PRINCIPAL',           'hrm07.case.approve'),
  ('REGISTRAR',                'hrm07.case.approve'),
  ('DEAN',                     'hrm07.case.approve'),
  ('HR_MANAGER',               'hrm07.case.approve'),

  -- 6. hrm07.delegation.manage -> R05
  ('PRINCIPAL',                'hrm07.delegation.manage'),

  -- 7. hrm07.clearance.coordinate -> R18, R17
  ('HR_OFFICER',               'hrm07.clearance.coordinate'),
  ('HR_MANAGER',               'hrm07.clearance.coordinate'),

  -- 8. hrm07.clearance.sign -> R08, R15, R16, R21, R22, R24, R41 (IT_MANAGER); ZERO R38
  ('HOD',                      'hrm07.clearance.sign'),
  ('FINANCE_MANAGER',          'hrm07.clearance.sign'),
  ('ACCOUNTANT',               'hrm07.clearance.sign'),
  ('LIBRARIAN',                'hrm07.clearance.sign'),
  ('HOSTEL_WARDEN',            'hrm07.clearance.sign'),
  ('FACILITY_MANAGER',         'hrm07.clearance.sign'),
  ('IT_MANAGER',               'hrm07.clearance.sign'),

  -- 9. hrm07.clearance.fallback -> R17, R05
  ('HR_MANAGER',               'hrm07.clearance.fallback'),
  ('PRINCIPAL',                'hrm07.clearance.fallback'),

  -- 10. hrm07.recovery.approve -> R17, R15, R05
  ('HR_MANAGER',               'hrm07.recovery.approve'),
  ('FINANCE_MANAGER',          'hrm07.recovery.approve'),
  ('PRINCIPAL',                'hrm07.recovery.approve'),

  -- 11. hrm07.interview.schedule -> R18, R17
  ('HR_OFFICER',               'hrm07.interview.schedule'),
  ('HR_MANAGER',               'hrm07.interview.schedule'),

  -- 12. hrm07.interview.read_e3 -> R17, R05
  ('HR_MANAGER',               'hrm07.interview.read_e3'),
  ('PRINCIPAL',                'hrm07.interview.read_e3'),

  -- 13. hrm07.interview.read_escalated -> R31 ONLY
  ('REGISTRAR',                'hrm07.interview.read_escalated'),

  -- 14. hrm07.closure.execute -> R17, R05, valid R05 delegates (R06, R31, R07)
  ('HR_MANAGER',               'hrm07.closure.execute'),
  ('PRINCIPAL',                'hrm07.closure.execute'),
  ('VICE_PRINCIPAL',           'hrm07.closure.execute'),
  ('REGISTRAR',                'hrm07.closure.execute'),
  ('DEAN',                     'hrm07.closure.execute'),

  -- 15. hrm07.readiness.read -> R04 (E1-only), R17, R18, R05
  ('COLLEGE_ADMIN',            'hrm07.readiness.read'),
  ('HR_MANAGER',               'hrm07.readiness.read'),
  ('HR_OFFICER',               'hrm07.readiness.read'),
  ('PRINCIPAL',                'hrm07.readiness.read'),

  -- 16. hrm07.analytics.read -> R27 (HRM-08), R17
  ('SERVICE_CLIENT',           'hrm07.analytics.read'),
  ('HR_MANAGER',               'hrm07.analytics.read'),

  -- 17. hrm07.outbox.consume -> R27 (CADM-02 / HRM-06)
  ('SERVICE_CLIENT',           'hrm07.outbox.consume'),

  -- 18. hrm07.audit.read -> R28, R17
  ('AUDITOR',                  'hrm07.audit.read'),
  ('HR_MANAGER',               'hrm07.audit.read'),

  -- 19. hrm07.self.exit -> all employee-linked roles (own record only)
  ('EMPLOYEE',                 'hrm07.self.exit'),
  ('ACADEMIC_ADMIN',           'hrm07.self.exit'),
  ('COLLEGE_ADMIN',            'hrm07.self.exit'),
  ('PRINCIPAL',                'hrm07.self.exit'),
  ('VICE_PRINCIPAL',           'hrm07.self.exit'),
  ('DEAN',                     'hrm07.self.exit'),
  ('HOD',                      'hrm07.self.exit'),
  ('PROGRAM_COORDINATOR',      'hrm07.self.exit'),
  ('FACULTY',                  'hrm07.self.exit'),
  ('SECTION_COORDINATOR',      'hrm07.self.exit'),
  ('EXAM_CONTROLLER',          'hrm07.self.exit'),
  ('EXAM_CELL',                'hrm07.self.exit'),
  ('VALUATOR',                 'hrm07.self.exit'),
  ('FINANCE_MANAGER',          'hrm07.self.exit'),
  ('ACCOUNTANT',               'hrm07.self.exit'),
  ('HR_MANAGER',               'hrm07.self.exit'),
  ('HR_OFFICER',               'hrm07.self.exit'),
  ('COMM_MANAGER',             'hrm07.self.exit'),
  ('PLACEMENT_OFFICER',        'hrm07.self.exit'),
  ('LIBRARIAN',                'hrm07.self.exit'),
  ('HOSTEL_WARDEN',            'hrm07.self.exit'),
  ('TRANSPORT_MANAGER',        'hrm07.self.exit'),
  ('FACILITY_MANAGER',         'hrm07.self.exit'),
  ('REGISTRAR',                'hrm07.self.exit'),
  ('ADMISSIONS_OFFICER',       'hrm07.self.exit'),
  ('DEPARTMENT_STAFF',         'hrm07.self.exit'),
  ('ACADEMIC_RECORDS_OFFICER', 'hrm07.self.exit'),
  ('DOCUMENT_VERIFIER',        'hrm07.self.exit'),
  ('IAM_OPERATOR',             'hrm07.self.exit'),
  ('FACULTY_ADVISOR',          'hrm07.self.exit'),
  ('IT_MANAGER',               'hrm07.self.exit')
) AS v(role_code, permission_code)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = v.role_code
    AND rtp.permission_code = v.permission_code
    AND rtp.deleted_at IS NULL
)
ON CONFLICT (role_code, permission_code) WHERE deleted_at IS NULL DO NOTHING;

-- ----------------------------------------------------------------------------
-- 6. Propagate Canonical hrm07.* Bindings to iam.role_permissions Across Tenants
-- ----------------------------------------------------------------------------
INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.role_template_permissions rtp
  ON rtp.role_code = r.code
 AND rtp.deleted_at IS NULL
JOIN iam.permissions p
  ON p.code = rtp.permission_code
 AND p.deleted_at IS NULL
WHERE r.deleted_at IS NULL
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
  )
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id
      AND rp.role_id = r.id
      AND rp.permission_id = p.id
  )
ON CONFLICT (tenant_id, role_id, permission_id) DO NOTHING;

COMMIT;
