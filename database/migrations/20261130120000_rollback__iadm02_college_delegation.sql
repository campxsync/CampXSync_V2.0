-- Rollback: 20261130120000_rollback__iadm02_college_delegation.sql
-- DEV only. Removes college-delegation extension objects added by the forward migration.
-- Does not restore row data. Does not touch core.colleges FORCE RLS.

BEGIN;

DROP POLICY IF EXISTS college_delegations_update ON cfg.college_delegations;
DROP POLICY IF EXISTS college_delegations_insert ON cfg.college_delegations;
DROP POLICY IF EXISTS college_delegations_select ON cfg.college_delegations;
DROP TABLE IF EXISTS cfg.college_delegations CASCADE;

DROP POLICY IF EXISTS delegable_catalogue_write ON cfg.delegable_catalogue;
DROP POLICY IF EXISTS delegable_catalogue_select ON cfg.delegable_catalogue;
DROP TABLE IF EXISTS cfg.delegable_catalogue CASCADE;

ALTER TABLE cfg.setting_definitions
  DROP COLUMN IF EXISTS locked_against_college_change;

DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id
  AND p.code IN (
    'cfg.delegation.view',
    'cfg.delegation.grant',
    'cfg.delegation.revoke',
    'cfg.delegation.catalogue'
  );

DELETE FROM iam.role_template_permissions
WHERE permission_code IN (
  'cfg.delegation.view',
  'cfg.delegation.grant',
  'cfg.delegation.revoke',
  'cfg.delegation.catalogue'
)
AND deleted_at IS NULL;

UPDATE iam.permissions
SET deleted_at = now(), updated_at = now()
WHERE code IN (
  'cfg.delegation.view',
  'cfg.delegation.grant',
  'cfg.delegation.revoke',
  'cfg.delegation.catalogue'
)
AND deleted_at IS NULL;

COMMIT;
