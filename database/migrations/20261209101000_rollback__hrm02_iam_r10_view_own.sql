-- Rollback for 20261209101000_hrm02_iam_r10_view_own.sql
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.

BEGIN;

DELETE FROM iam.role_permissions rp
USING iam.roles r, iam.permissions p
WHERE rp.role_id = r.id
  AND rp.permission_id = p.id
  AND r.code = 'FACULTY'
  AND p.code = 'hrm02.view.own';

DELETE FROM iam.role_template_permissions
WHERE role_code = 'FACULTY' AND permission_code = 'hrm02.view.own';

COMMIT;
