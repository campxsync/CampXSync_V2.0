-- Rollback: 20261129180000_cadm01_foundation_keys.sql
-- Plain language: remove only CADM-01 additive keys/grants. Does not touch other permissions.
-- Target: azulbaxszsqxymqmlwfe (DEV only)

BEGIN;

DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id
  AND p.code LIKE 'cadm01.%';

DELETE FROM iam.role_template_permissions
WHERE permission_code LIKE 'cadm01.%';

DELETE FROM iam.permissions
WHERE code LIKE 'cadm01.%'
  AND deleted_at IS NULL;

COMMIT;
