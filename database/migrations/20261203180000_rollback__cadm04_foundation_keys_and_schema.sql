-- Rollback: 20261203180000_rollback__cadm04_foundation_keys_and_schema.sql
-- Reverts cadm04 schema and exact cadm04.* permission keys/grants.

BEGIN;

DROP SCHEMA IF EXISTS cadm04 CASCADE;

DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id
  AND p.code IN (
    'cadm04.directory.view',
    'cadm04.detail.view',
    'cadm04.quality.manage',
    'cadm04.link.request',
    'cadm04.link.review'
  );

UPDATE iam.role_template_permissions
SET deleted_at = now()
WHERE deleted_at IS NULL
  AND permission_code IN (
    'cadm04.directory.view',
    'cadm04.detail.view',
    'cadm04.quality.manage',
    'cadm04.link.request',
    'cadm04.link.review'
  );

UPDATE iam.permissions
SET deleted_at = now()
WHERE deleted_at IS NULL
  AND code IN (
    'cadm04.directory.view',
    'cadm04.detail.view',
    'cadm04.quality.manage',
    'cadm04.link.request',
    'cadm04.link.review'
  );

COMMIT;
