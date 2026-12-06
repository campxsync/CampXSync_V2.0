-- ROLLBACK for ACD-G-R04-01 cutover rehearsal / DEV restore
-- Restores ONLY the pre-cutover snapshot state for R04 acd09.write + acd09.manage
-- on the demo tenant (a0000000-0000-0000-0000-000000000001) where they existed.
-- No new bypass. No undocumented permissions.
-- DEV only: azulbaxszsqxymqmlwfe

BEGIN;

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
CROSS JOIN iam.permissions p
WHERE r.code = 'COLLEGE_ADMIN'
  AND r.tenant_id = 'a0000000-0000-0000-0000-000000000001'
  AND p.code IN ('acd09.write', 'acd09.manage')
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id
      AND rp.role_id = r.id
      AND rp.permission_id = p.id
  );

COMMIT;

-- Also restore Java Decision-6 temporary R04 write deviation + BFF college_admin write
-- helpers from scripts/dev/acd_g_r04_01_cutover/pre/ (see PREPARED_JAVA_BFF_PATCH.md).
