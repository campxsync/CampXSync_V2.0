-- Migration: 20261207193000_cadm08_principal_import_grant.sql
-- CADM-08 Prompt 7 Option A — Principal (R05) narrow cadm08.import only (not manage/connector).
-- Additive cadm08.* only. Rematerializes from role_template_permissions into iam.role_permissions.
-- Target: azulbaxszsqxymqmlwfe (DEV only).

BEGIN;

INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT 'PRINCIPAL', 'cadm08.import'
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = 'PRINCIPAL'
    AND rtp.permission_code = 'cadm08.import'
    AND rtp.deleted_at IS NULL
);

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.permissions p ON p.deleted_at IS NULL AND p.code = 'cadm08.import'
JOIN iam.role_template_permissions rtp
  ON rtp.role_code = upper(r.code)
 AND rtp.permission_code = p.code
 AND rtp.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND upper(r.code) = 'PRINCIPAL'
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id
      AND rp.role_id = r.id
      AND rp.permission_id = p.id
  );

COMMIT;
