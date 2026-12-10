-- Rollback: HRM-03 IAM Additive Grant (hrm03.write.own for COLLEGE_ADMIN and AUDITOR)
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.

BEGIN;

DELETE FROM iam.role_permissions rp
USING iam.roles r, iam.permissions p
WHERE rp.role_id = r.id
  AND rp.permission_id = p.id
  AND r.code IN ('COLLEGE_ADMIN', 'AUDITOR')
  AND p.code = 'hrm03.write.own';

DELETE FROM iam.role_template_permissions
WHERE role_code IN ('COLLEGE_ADMIN', 'AUDITOR')
  AND permission_code = 'hrm03.write.own';

COMMIT;
