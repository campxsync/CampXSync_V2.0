-- Migration: 20261201163000_cadm02_foundation_keys.sql
-- CADM-02-US-009 additive permission keys and role-template grants.
-- Additive only. Exact three codes only (no LIKE cadm02.%).
-- Existing non-cadm02.* grants must remain unchanged (hash-proved separately).
-- DO NOT APPLY without explicit owner approval (DDL gate).
-- Target: azulbaxszsqxymqmlwfe (DEV only)
--
-- Attribution / concurrent-write safety:
--   * Keys and template pairs are enumerated exactly (not prefix-matched).
--   * INSERT ... WHERE NOT EXISTS on active rows — safe to re-run.
--   * role_permissions anti-join on (tenant_id, role_id, permission_id) unique key.
--   * Soft-deleted twins: partial unique allows a new active row; this script does not
--     resurrect soft-deleted rows (none exist as of 2026-12-01 review).
--   * Apply window: re-run checks 2–3 of US009_DDL_REVIEW_HOLD.md immediately before apply.
--
-- Before-state hashes (DEV 2026-12-01, method documented in US009_DDL_REVIEW_HOLD.md):
--   permissions_active_non_cadm02              count=685    md5=a610253a767dc7400f27be9fbe231b75
--   role_template_permissions_active_non_cadm02 count=2260   md5=ba0fe4b0b8094b31be4a3ab7cada7135
--   role_permissions_joined_non_cadm02_perm     count=286894 md5=9416522375e9f733a7f637e39215d9a5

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
  AND p.code IN (
    'cadm02.users.view',
    'cadm02.users.manage',
    'cadm02.history.view'
  )
JOIN iam.role_template_permissions rtp
  ON rtp.role_code = r.code
 AND rtp.permission_code = p.code
 AND rtp.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND r.code IN ('COLLEGE_ADMIN', 'PRINCIPAL', 'HOD', 'REGISTRAR')
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

COMMIT;

-- After-apply verification (run read-only; do not skip):
-- 1) Non-cadm02 hashes MUST match before-state above.
-- 2) Cadm02 catalog counts:
--      SELECT COUNT(*) FROM iam.permissions
--      WHERE deleted_at IS NULL AND code IN ('cadm02.users.view','cadm02.users.manage','cadm02.history.view');
--      -- expect 3
--      SELECT COUNT(*) FROM iam.role_template_permissions
--      WHERE deleted_at IS NULL AND permission_code IN ('cadm02.users.view','cadm02.users.manage','cadm02.history.view');
--      -- expect 6
--      SELECT COUNT(*) FROM iam.role_permissions rp
--      JOIN iam.permissions p ON p.id = rp.permission_id
--      WHERE p.code IN ('cadm02.users.view','cadm02.users.manage','cadm02.history.view');
--      -- expect 762 on DEV snapshot used in review (127 tenants × 6 template pairs)
-- 3) Re-run persona iam.has_permission probes (see US009_RUNTIME_AUTH_AND_MIGRATION.md).
--
-- Rollback: use sibling file 20261201163000_rollback__cadm02_foundation_keys.sql (exact codes only).
