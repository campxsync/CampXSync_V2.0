-- Rollback for 20261208110000_cadm09_remove_faculty_write_own.sql (DEV only)
-- Restores acd09.write.own to FACULTY (R10) role template and role_permissions if needed.

BEGIN;

INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT 'FACULTY', 'acd09.write.own'
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions
  WHERE role_code = 'FACULTY' AND permission_code = 'acd09.write.own'
);

INSERT INTO iam.role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM iam.roles r
CROSS JOIN iam.permissions p
WHERE r.code = 'FACULTY'
  AND p.code = 'acd09.write.own'
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

COMMIT;
