-- Rollback: 20261204180000_rollback__cadm05_foundation_keys_and_iadm01_campus_read.sql
BEGIN;

DROP FUNCTION IF EXISTS plat.iadm01_get_campus(uuid, uuid, uuid);
DROP FUNCTION IF EXISTS plat.iadm01_list_campuses(uuid, uuid, text, text, int, int);

DELETE FROM iam.role_permissions
WHERE permission_id IN (
  SELECT id FROM iam.permissions WHERE code IN ('cadm05.resources.view', 'cadm05.detail.view')
);

DELETE FROM iam.role_template_permissions
WHERE permission_code IN ('cadm05.resources.view', 'cadm05.detail.view');

DELETE FROM iam.permissions
WHERE code IN ('cadm05.resources.view', 'cadm05.detail.view');

COMMIT;
