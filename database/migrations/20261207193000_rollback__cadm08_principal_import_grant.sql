-- Rollback: 20261207193000_rollback__cadm08_principal_import_grant.sql
-- Removes only Principal (R05) cadm08.import materialization / template grant added in Prompt 7.

BEGIN;

DELETE FROM iam.role_permissions rp
USING iam.roles r, iam.permissions p
WHERE rp.role_id = r.id
  AND rp.permission_id = p.id
  AND upper(r.code) = 'PRINCIPAL'
  AND p.code = 'cadm08.import';

DELETE FROM iam.role_template_permissions
WHERE role_code = 'PRINCIPAL'
  AND permission_code = 'cadm08.import'
  AND deleted_at IS NULL;

COMMIT;
