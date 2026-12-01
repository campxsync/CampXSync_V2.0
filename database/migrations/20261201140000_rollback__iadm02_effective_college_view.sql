-- Rollback: 20261201140000_rollback__iadm02_effective_college_view.sql
BEGIN;

DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id
  AND p.code = 'cfg.effective.college.view';

UPDATE iam.role_template_permissions
SET deleted_at = now()
WHERE permission_code = 'cfg.effective.college.view'
  AND deleted_at IS NULL;

UPDATE iam.permissions
SET deleted_at = now()
WHERE code = 'cfg.effective.college.view'
  AND deleted_at IS NULL;

COMMIT;
