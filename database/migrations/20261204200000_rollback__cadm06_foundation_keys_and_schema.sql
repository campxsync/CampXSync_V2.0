-- Rollback: 20261204200000_rollback__cadm06_foundation_keys_and_schema.sql
-- Reverses 20261204200000_cadm06_foundation_keys_and_schema.sql on DEV (azulbaxszsqxymqmlwfe).

BEGIN;

DROP POLICY IF EXISTS cadm06_report_run_history_scope ON cadm06.report_run_history;
DROP POLICY IF EXISTS cadm06_college_report_settings_scope ON cadm06.college_report_settings;
DROP TABLE IF EXISTS cadm06.report_run_history;
DROP TABLE IF EXISTS cadm06.college_report_settings;
DROP SCHEMA IF EXISTS cadm06;

DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id
  AND p.code LIKE 'cadm06.%';

DELETE FROM iam.role_template_permissions
WHERE permission_code LIKE 'cadm06.%';

DELETE FROM iam.permissions
WHERE code LIKE 'cadm06.%';

COMMIT;
