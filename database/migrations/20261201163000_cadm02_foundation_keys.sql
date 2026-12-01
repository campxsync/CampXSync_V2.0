-- Migration: 20261201163000_cadm02_foundation_keys.sql
-- CADM-02-US-009 additive permission keys and role-template grants.
-- Additive only. No wildcard. Existing non-cadm02.* grants must remain unchanged (hash-proved separately).
-- DO NOT APPLY without explicit owner approval (DDL gate).
-- Target: azulbaxszsqxymqmlwfe (DEV only)

BEGIN;

INSERT INTO iam.permissions (code, module, action, description)
SELECT v.code, v.module, v.action, v.description
FROM (VALUES
  ('cadm02.users.view', 'cadm02', 'users.view', 'View college-scoped user accounts (CADM-02)'),
  ('cadm02.users.manage', 'cadm02', 'users.manage', 'Invite / deactivate / reactivate college users (CADM-02)'),
  ('cadm02.history.view', 'cadm02', 'history.view', 'View user-administration audit history (CADM-02); DEFAULT R04 only')
) AS v(code, module, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL
);

-- R04: manage + view + history
-- R05 Principal / R08 HOD / R31 Registrar: view only (no history, no manage)
-- R03 / R28: none
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT x.role_code, x.permission_code
FROM (VALUES
  ('COLLEGE_ADMIN', 'cadm02.users.view'),
  ('COLLEGE_ADMIN', 'cadm02.users.manage'),
  ('COLLEGE_ADMIN', 'cadm02.history.view'),
  ('PRINCIPAL', 'cadm02.users.view'),
  ('HOD', 'cadm02.users.view'),
  ('REGISTRAR', 'cadm02.users.view')
) AS x(role_code, permission_code)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = x.role_code
    AND rtp.permission_code = x.permission_code
    AND rtp.deleted_at IS NULL
);

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.permissions p ON p.deleted_at IS NULL
JOIN iam.role_template_permissions rtp
  ON rtp.role_code = r.code AND rtp.permission_code = p.code AND rtp.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND r.code IN ('COLLEGE_ADMIN', 'PRINCIPAL', 'HOD', 'REGISTRAR')
  AND p.code LIKE 'cadm02.%'
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

COMMIT;

-- Rollback (owner-approved only):
-- DELETE FROM iam.role_permissions WHERE permission_id IN (SELECT id FROM iam.permissions WHERE code LIKE 'cadm02.%');
-- DELETE FROM iam.role_template_permissions WHERE permission_code LIKE 'cadm02.%';
-- DELETE FROM iam.permissions WHERE code LIKE 'cadm02.%';
