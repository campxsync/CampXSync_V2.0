-- Rollback sibling for 20261207180000_cadm08_foundation_keys_and_schema.sql
-- DEV only (azulbaxszsqxymqmlwfe). Does not touch non-cadm08.* permission rows.

BEGIN;

DROP POLICY IF EXISTS cadm08_operation_history_scope ON cadm08.operation_history;
DROP TABLE IF EXISTS cadm08.operation_history;
DROP SCHEMA IF EXISTS cadm08 CASCADE;

DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id
  AND p.code LIKE 'cadm08.%';

DELETE FROM iam.role_template_permissions
WHERE permission_code LIKE 'cadm08.%';

DELETE FROM iam.permissions
WHERE code LIKE 'cadm08.%'
  AND deleted_at IS NULL;

COMMIT;
