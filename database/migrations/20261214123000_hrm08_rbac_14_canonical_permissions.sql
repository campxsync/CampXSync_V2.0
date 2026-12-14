-- ============================================================================
-- Migration: 20261214123000_hrm08_rbac_14_canonical_permissions.sql
-- Service:   HRM-08 HR Analytics & Reports Service (:8122, /api/v1/hrm/08/*)
-- Baseline:  Blueprint V1.1.1 §5.5 + Owner Gate G0 Locked Decisions (2026-12-14)
-- Purpose:
--   1. Seed all 14 canonical hrm08.* permission keys into iam.permissions while
--      preserving the 6 pre-existing legacy hrm08.* keys untouched (strictly
--      ignored by HRM-08 Java guards and FORCE RLS).
--   2. Bind exact Blueprint V1.1.1 §5.5 role mappings in
--      iam.role_template_permissions:
--        - hrm08.kpi.manage                    -> R17
--        - hrm08.policy.manage                 -> R17
--        - hrm08.report_def.manage             -> R17
--        - hrm08.governance.approve            -> R17, R05 ONLY (no R03)
--        - hrm08.dashboard.read                -> R17, R18, R05, R08, R04, R29 ONLY
--        - hrm08.dashboard.read_sensitive      -> R17, R18, R05 ONLY
--        - hrm08.self.read                     -> employee-linked staff roles
--                                                 (matching hrm07.self.exit set;
--                                                 0 on R02/R03/R27/R28/R37/R40)
--        - hrm08.report.statutory              -> R17, R18, R05 ONLY
--                                                 (PF/ESI/PT gated to R17 in service/policy)
--        - hrm08.report.export                 -> R17, R18, R05, R08, R04, R29 ONLY
--                                                 (no R28, no Self)
--        - hrm08.schedule.manage               -> R17 ONLY
--        - hrm08.sync.trigger                  -> R17, R27
--        - hrm08.intelligence.consume          -> R27 (per-client INTELLIGENCE scope)
--        - hrm08.institutional_reporting.consume -> R27 (per-client CADM_06 scope)
--        - hrm08.audit.read                    -> R28, R17
--   3. Propagate all 14 canonical bindings to iam.role_permissions across all
--      active DEV tenants.
-- Target:    DEV Supabase PostgreSQL (azulbaxszsqxymqmlwfe) ONLY — strictly
--            additive and idempotent.
-- ============================================================================

BEGIN;

-- ----------------------------------------------------------------------------
-- 1. Seed 14 Canonical hrm08.* Permission Keys (Blueprint V1.1.1 §5.5)
-- ----------------------------------------------------------------------------
INSERT INTO iam.permissions (code, module, resource, action, description)
SELECT v.code, v.module, v.resource, v.action, v.description
FROM (VALUES
  ('hrm08.kpi.manage',                      'hrm08', 'kpi',                     'manage',  'Create and version KPI definitions, formulas, and calendar mappings (R17 HR Manager)'),
  ('hrm08.policy.manage',                   'hrm08', 'policy',                  'manage',  'Manage tenant analytics privacy k/l thresholds, export TTLs, calendars, and NFR limits (R17 HR Manager; directional dual-approval applies)'),
  ('hrm08.report_def.manage',               'hrm08', 'report_def',              'manage',  'Manage allowlisted statutory and custom report definitions and field allowlists (R17 HR Manager; directional dual-approval applies)'),
  ('hrm08.governance.approve',              'hrm08', 'governance',              'approve', 'Second-approver sign-off for directional privacy/allowlist changes and dual-approved A4 exports (R17, R05; approver != requester; institution-level R05 required for tenant-wide changes)'),
  ('hrm08.dashboard.read',                  'hrm08', 'dashboard',               'read',    'Read k-anonymized operational/executive HR dashboards within role tier & org scope (R17, R18, R05, R08 dept A1/A2, R04 college A1, R29 operational A1/A2 excluding appraisals)'),
  ('hrm08.dashboard.read_sensitive',        'hrm08', 'dashboard',               'read_sensitive', 'Read A3 sensitive HR analytics: compensation bands, institutional appraisals, departmental attrition, and l-diverse exit reasons (R17, R18, R05 ONLY)'),
  ('hrm08.self.read',                       'hrm08', 'self',                    'read',    'Read personal analytics self-summary from hrm.analytics_self_summaries on own employee record only (all employee-linked staff roles)'),
  ('hrm08.report.statutory',                'hrm08', 'report',                  'statutory', 'Generate reproducible statutory packs (AISHE, NIRF, NAAC for R17/R18/R05; PF/ESI/PT strictly R17 ONLY; mandatory second approver and durable filing record)'),
  ('hrm08.report.export',                   'hrm08', 'report',                  'export',  'Request and download own async CSV/XLSX/PDF exports within role tier & org scope (R17, R18, R05, R08, R04, R29 ONLY; zero R28, zero Self)'),
  ('hrm08.schedule.manage',                 'hrm08', 'schedule',                'manage',  'Create and manage link-only scheduled report subscriptions with per-run recipient re-verification (R17 HR Manager ONLY)'),
  ('hrm08.sync.trigger',                    'hrm08', 'sync',                    'trigger', 'Trigger manual/backfill snapshot refresh and inspect upstream sync health & headcount reconciliation (R17 HR Manager, R27 System Scheduler)'),
  ('hrm08.intelligence.consume',            'hrm08', 'intelligence',            'consume', 'Consume de-identified A1/A2 workforce intelligence projections and outbox feed (R27 SERVICE_CLIENT with INTELLIGENCE api_client_grant ONLY)'),
  ('hrm08.institutional_reporting.consume', 'hrm08', 'institutional_reporting', 'consume', 'Consume A1/A2 institutional HR aggregates for CADM-06 reporting (R27 SERVICE_CLIENT with CADM_06 api_client_grant ONLY)'),
  ('hrm08.audit.read',                      'hrm08', 'audit',                   'read',    'Read-only HRM-08 compliance audit trail, filing records, and governance history (R28 Auditor, R17 HR Manager; zero export/write for R28)')
) AS v(code, module, resource, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p
  WHERE p.code = v.code AND p.deleted_at IS NULL
)
ON CONFLICT (code) WHERE deleted_at IS NULL DO NOTHING;

-- ----------------------------------------------------------------------------
-- 2. Bind Exact Blueprint V1.1.1 §5.5 Role-Template Mappings
-- ----------------------------------------------------------------------------
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT v.role_code, v.permission_code
FROM (VALUES
  -- 1. hrm08.kpi.manage -> R17
  ('HR_MANAGER',               'hrm08.kpi.manage'),

  -- 2. hrm08.policy.manage -> R17
  ('HR_MANAGER',               'hrm08.policy.manage'),

  -- 3. hrm08.report_def.manage -> R17
  ('HR_MANAGER',               'hrm08.report_def.manage'),

  -- 4. hrm08.governance.approve -> R17, R05 ONLY
  ('HR_MANAGER',               'hrm08.governance.approve'),
  ('PRINCIPAL',                'hrm08.governance.approve'),

  -- 5. hrm08.dashboard.read -> R17, R18, R05, R08, R04, R29 ONLY
  ('HR_MANAGER',               'hrm08.dashboard.read'),
  ('HR_OFFICER',               'hrm08.dashboard.read'),
  ('PRINCIPAL',                'hrm08.dashboard.read'),
  ('HOD',                      'hrm08.dashboard.read'),
  ('COLLEGE_ADMIN',            'hrm08.dashboard.read'),
  ('REPORT_USER',              'hrm08.dashboard.read'),

  -- 6. hrm08.dashboard.read_sensitive -> R17, R18, R05 ONLY
  ('HR_MANAGER',               'hrm08.dashboard.read_sensitive'),
  ('HR_OFFICER',               'hrm08.dashboard.read_sensitive'),
  ('PRINCIPAL',                'hrm08.dashboard.read_sensitive'),

  -- 7. hrm08.report.statutory -> R17, R18, R05 ONLY (PF/ESI/PT restricted to R17 in service/policy)
  ('HR_MANAGER',               'hrm08.report.statutory'),
  ('HR_OFFICER',               'hrm08.report.statutory'),
  ('PRINCIPAL',                'hrm08.report.statutory'),

  -- 8. hrm08.report.export -> R17, R18, R05, R08, R04, R29 ONLY (NO R28, NO Self)
  ('HR_MANAGER',               'hrm08.report.export'),
  ('HR_OFFICER',               'hrm08.report.export'),
  ('PRINCIPAL',                'hrm08.report.export'),
  ('HOD',                      'hrm08.report.export'),
  ('COLLEGE_ADMIN',            'hrm08.report.export'),
  ('REPORT_USER',              'hrm08.report.export'),

  -- 9. hrm08.schedule.manage -> R17 ONLY
  ('HR_MANAGER',               'hrm08.schedule.manage'),

  -- 10. hrm08.sync.trigger -> R17, R27
  ('HR_MANAGER',               'hrm08.sync.trigger'),
  ('SERVICE_CLIENT',           'hrm08.sync.trigger'),

  -- 11. hrm08.intelligence.consume -> R27 (per-client INTELLIGENCE scope)
  ('SERVICE_CLIENT',           'hrm08.intelligence.consume'),

  -- 12. hrm08.institutional_reporting.consume -> R27 (per-client CADM_06 scope)
  ('SERVICE_CLIENT',           'hrm08.institutional_reporting.consume'),

  -- 13. hrm08.audit.read -> R28, R17
  ('AUDITOR',                  'hrm08.audit.read'),
  ('HR_MANAGER',               'hrm08.audit.read'),

  -- 14. hrm08.self.read -> all employee-linked roles (exact hrm07.self.exit staff set;
  --     0 on R02/R03/R27/R28/R37/R40)
  ('EMPLOYEE',                 'hrm08.self.read'),
  ('ACADEMIC_ADMIN',           'hrm08.self.read'),
  ('COLLEGE_ADMIN',            'hrm08.self.read'),
  ('PRINCIPAL',                'hrm08.self.read'),
  ('VICE_PRINCIPAL',           'hrm08.self.read'),
  ('DEAN',                     'hrm08.self.read'),
  ('HOD',                      'hrm08.self.read'),
  ('PROGRAM_COORDINATOR',      'hrm08.self.read'),
  ('FACULTY',                  'hrm08.self.read'),
  ('SECTION_COORDINATOR',      'hrm08.self.read'),
  ('EXAM_CONTROLLER',          'hrm08.self.read'),
  ('EXAM_CELL',                'hrm08.self.read'),
  ('VALUATOR',                 'hrm08.self.read'),
  ('FINANCE_MANAGER',          'hrm08.self.read'),
  ('ACCOUNTANT',               'hrm08.self.read'),
  ('HR_MANAGER',               'hrm08.self.read'),
  ('HR_OFFICER',               'hrm08.self.read'),
  ('COMM_MANAGER',             'hrm08.self.read'),
  ('PLACEMENT_OFFICER',        'hrm08.self.read'),
  ('LIBRARIAN',                'hrm08.self.read'),
  ('HOSTEL_WARDEN',            'hrm08.self.read'),
  ('TRANSPORT_MANAGER',        'hrm08.self.read'),
  ('FACILITY_MANAGER',         'hrm08.self.read'),
  ('REGISTRAR',                'hrm08.self.read'),
  ('ADMISSIONS_OFFICER',       'hrm08.self.read'),
  ('DEPARTMENT_STAFF',         'hrm08.self.read'),
  ('ACADEMIC_RECORDS_OFFICER', 'hrm08.self.read'),
  ('DOCUMENT_VERIFIER',        'hrm08.self.read'),
  ('IAM_OPERATOR',             'hrm08.self.read'),
  ('FACULTY_ADVISOR',          'hrm08.self.read'),
  ('IT_MANAGER',               'hrm08.self.read')
) AS v(role_code, permission_code)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = v.role_code
    AND rtp.permission_code = v.permission_code
    AND rtp.deleted_at IS NULL
)
ON CONFLICT (role_code, permission_code) WHERE deleted_at IS NULL DO NOTHING;

-- ----------------------------------------------------------------------------
-- 3. Propagate 14 Canonical hrm08.* Bindings to iam.role_permissions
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
    'hrm08.kpi.manage',
    'hrm08.policy.manage',
    'hrm08.report_def.manage',
    'hrm08.governance.approve',
    'hrm08.dashboard.read',
    'hrm08.dashboard.read_sensitive',
    'hrm08.self.read',
    'hrm08.report.statutory',
    'hrm08.report.export',
    'hrm08.schedule.manage',
    'hrm08.sync.trigger',
    'hrm08.intelligence.consume',
    'hrm08.institutional_reporting.consume',
    'hrm08.audit.read'
  )
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id
      AND rp.role_id = r.id
      AND rp.permission_id = p.id
  )
ON CONFLICT (tenant_id, role_id, permission_id) DO NOTHING;

COMMIT;
