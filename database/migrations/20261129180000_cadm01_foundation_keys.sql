-- Migration: 20261129180000_cadm01_foundation_keys.sql
-- Plain language: CADM-01 (College Profile & Configuration) additive permission keys and role-template grants (CADM-01-US-005).
-- Additive only. No wildcard. Existing grants/keys outside cadm01.* must remain unchanged (hash-proved separately).
-- Holding cadm01.*.manage never authorises an edit by itself — IADM college-delegation contract still required (fail closed).
-- Target: azulbaxszsqxymqmlwfe (DEV only)

BEGIN;

INSERT INTO iam.permissions (code, module, action, description)
SELECT v.code, v.module, v.action, v.description
FROM (VALUES
  ('cadm01.profile.view', 'cadm01', 'profile.view', 'View college profile fields (CADM-01)'),
  ('cadm01.profile.manage', 'cadm01', 'profile.manage', 'Manage delegated college profile fields (CADM-01); still requires valid IADM delegation'),
  ('cadm01.config.view', 'cadm01', 'config.view', 'View effective college configuration (CADM-01)'),
  ('cadm01.config.manage', 'cadm01', 'config.manage', 'Manage delegated college settings (CADM-01); still requires valid IADM delegation'),
  ('cadm01.history.view', 'cadm01', 'history.view', 'View college configuration change history (CADM-01); DEFAULT R04 only')
) AS v(code, module, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL
);

-- R04 College Admin: manage-within-delegation + view + history
-- R05 Principal / R31 Registrar / R03 Institution Admin: view only (no history, no manage)
-- R28 Auditor: none
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT x.role_code, x.permission_code
FROM (VALUES
  ('COLLEGE_ADMIN', 'cadm01.profile.view'),
  ('COLLEGE_ADMIN', 'cadm01.profile.manage'),
  ('COLLEGE_ADMIN', 'cadm01.config.view'),
  ('COLLEGE_ADMIN', 'cadm01.config.manage'),
  ('COLLEGE_ADMIN', 'cadm01.history.view'),
  ('PRINCIPAL', 'cadm01.profile.view'),
  ('PRINCIPAL', 'cadm01.config.view'),
  ('REGISTRAR', 'cadm01.profile.view'),
  ('REGISTRAR', 'cadm01.config.view'),
  ('INSTITUTION_ADMIN', 'cadm01.profile.view'),
  ('INSTITUTION_ADMIN', 'cadm01.config.view')
) AS x(role_code, permission_code)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = x.role_code
    AND rtp.permission_code = x.permission_code
    AND rtp.deleted_at IS NULL
);

-- Propagate into per-tenant role_permissions for matching role codes
INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.permissions p ON p.deleted_at IS NULL
JOIN iam.role_template_permissions rtp
  ON rtp.role_code = r.code AND rtp.permission_code = p.code AND rtp.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND r.code IN ('COLLEGE_ADMIN', 'PRINCIPAL', 'REGISTRAR', 'INSTITUTION_ADMIN')
  AND p.code LIKE 'cadm01.%'
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

COMMIT;
