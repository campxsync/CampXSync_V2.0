-- Rollback: 20261207120000_rollback__cadm07_foundation_keys.sql
-- Reverses 20261207120000_cadm07_foundation_keys.sql on DEV (azulbaxszsqxymqmlwfe).

BEGIN;

DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id
  AND p.code LIKE 'cadm07.%';

DELETE FROM iam.role_template_permissions
WHERE permission_code LIKE 'cadm07.%';

DELETE FROM iam.permissions
WHERE code LIKE 'cadm07.%';

COMMIT;
