-- Rollback: 20261201163000_cadm02_foundation_keys.sql
-- Removes ONLY the exact three CADM-02 keys and the six template pairs from that migration.
-- Does NOT use LIKE 'cadm02.%' (preserves any future / concurrent CADM-02 rows with other codes).
-- Does NOT touch iam.user_profiles, FORCE RLS, or non-cadm02 grants.
-- Target: azulbaxszsqxymqmlwfe (DEV only)
-- DO NOT RUN without explicit owner approval.

BEGIN;

DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id
  AND p.code IN (
    'cadm02.users.view',
    'cadm02.users.manage',
    'cadm02.history.view'
  );

DELETE FROM iam.role_template_permissions
WHERE (role_code, permission_code) IN (
  ('COLLEGE_ADMIN', 'cadm02.users.view'),
  ('COLLEGE_ADMIN', 'cadm02.users.manage'),
  ('COLLEGE_ADMIN', 'cadm02.history.view'),
  ('PRINCIPAL', 'cadm02.users.view'),
  ('HOD', 'cadm02.users.view'),
  ('REGISTRAR', 'cadm02.users.view')
);

DELETE FROM iam.permissions
WHERE code IN (
  'cadm02.users.view',
  'cadm02.users.manage',
  'cadm02.history.view'
)
AND deleted_at IS NULL;

COMMIT;

-- After rollback: non-cadm02 hashes must still match the before-state recorded in the forward migration.
