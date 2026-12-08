-- Migration: 20261207120000_cadm07_foundation_keys.sql
-- CADM-07 S0 (US-004) — Additive cadm07.* permission keys only.
-- Constrained V1: NO durable cadm07 schema / audit-event / evidence / history tables (US-006).
-- Additive only. Existing non-cadm07.* grants must remain unchanged (hash-proved separately).
-- Target: azulbaxszsqxymqmlwfe (DEV only). Rollback sibling included.

BEGIN;

-- 1. Additive cadm07.* permission keys (5 keys; no write/export/evidence/remediation/approve)
INSERT INTO iam.permissions (code, module, action, description)
SELECT v.code, v.module, v.action, v.description
FROM (VALUES
  ('cadm07.view', 'cadm07', 'view', 'View College Audit & Compliance overview and gated desks (CADM-07)'),
  ('cadm07.search', 'cadm07', 'search', 'Search college-scoped audit events when source contract permits (CADM-07)'),
  ('cadm07.checklist.view', 'cadm07', 'checklist.view', 'View published-control checklist/detail when source contract permits (CADM-07)'),
  ('cadm07.history.view-all', 'cadm07', 'history.view-all', 'View all college compliance activity history metadata when enabled (CADM-07 HELD)'),
  ('cadm07.history.view-own', 'cadm07', 'history.view-own', 'View own compliance activity history metadata when enabled (CADM-07 HELD)')
) AS v(code, module, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL
);

-- 2. Role template grants (V1 matrix roles only: R04, R05, R08, R31)
-- Constrained V1: view + search + checklist.view for all four.
-- history.* keys exist for future US-028 but are not activated in UI/API until HELD gates pass.
-- R01, R02, R03, R07, R10, R24, R28, R34, R35, R36, R37, R38, R39: none
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT x.role_code, x.permission_code
FROM (VALUES
  ('COLLEGE_ADMIN', 'cadm07.view'),
  ('COLLEGE_ADMIN', 'cadm07.search'),
  ('COLLEGE_ADMIN', 'cadm07.checklist.view'),
  ('COLLEGE_ADMIN', 'cadm07.history.view-all'),
  ('COLLEGE_ADMIN', 'cadm07.history.view-own'),
  ('PRINCIPAL', 'cadm07.view'),
  ('PRINCIPAL', 'cadm07.search'),
  ('PRINCIPAL', 'cadm07.checklist.view'),
  ('PRINCIPAL', 'cadm07.history.view-own'),
  ('HOD', 'cadm07.view'),
  ('HOD', 'cadm07.search'),
  ('HOD', 'cadm07.checklist.view'),
  ('HOD', 'cadm07.history.view-own'),
  ('REGISTRAR', 'cadm07.view'),
  ('REGISTRAR', 'cadm07.search'),
  ('REGISTRAR', 'cadm07.checklist.view'),
  ('REGISTRAR', 'cadm07.history.view-own')
) AS x(role_code, permission_code)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = x.role_code
    AND rtp.permission_code = x.permission_code
    AND rtp.deleted_at IS NULL
);

-- 3. Materialize grants for matching tenant roles
INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.permissions p ON p.deleted_at IS NULL
  AND p.code IN (
    'cadm07.view',
    'cadm07.search',
    'cadm07.checklist.view',
    'cadm07.history.view-all',
    'cadm07.history.view-own'
  )
JOIN iam.role_template_permissions rtp
  ON rtp.role_code = upper(r.code)
 AND rtp.permission_code = p.code
 AND rtp.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id
      AND rp.role_id = r.id
      AND rp.permission_id = p.id
  );

COMMIT;
