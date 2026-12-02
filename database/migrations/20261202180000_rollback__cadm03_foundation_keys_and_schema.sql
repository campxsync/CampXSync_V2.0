-- Rollback: 20261202180000_rollback__cadm03_foundation_keys_and_schema.sql
-- Exact cadm03.* codes only. DEV only.

BEGIN;

DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id
  AND p.code IN (
    'cadm03.access.view',
    'cadm03.request.submit',
    'cadm03.request.approve',
    'cadm03.assign.apply',
    'cadm03.assign.revoke',
    'cadm03.delegate.manage'
  );

DELETE FROM iam.role_template_permissions
WHERE permission_code IN (
  'cadm03.access.view',
  'cadm03.request.submit',
  'cadm03.request.approve',
  'cadm03.assign.apply',
  'cadm03.assign.revoke',
  'cadm03.delegate.manage'
)
AND deleted_at IS NULL;

UPDATE iam.permissions
SET deleted_at = now(), updated_at = now()
WHERE code IN (
  'cadm03.access.view',
  'cadm03.request.submit',
  'cadm03.request.approve',
  'cadm03.assign.apply',
  'cadm03.assign.revoke',
  'cadm03.delegate.manage'
)
AND deleted_at IS NULL;

DROP TABLE IF EXISTS cadm03.status_history CASCADE;
DROP TABLE IF EXISTS cadm03.delegations CASCADE;
DROP TABLE IF EXISTS cadm03.assignment_decisions CASCADE;
DROP TABLE IF EXISTS cadm03.assignment_requests CASCADE;
DROP SCHEMA IF EXISTS cadm03 CASCADE;

COMMIT;
