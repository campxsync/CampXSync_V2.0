-- Rollback: HRM-03 IAM Additive Grants
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.

BEGIN;

DELETE FROM iam.role_permissions rp
USING iam.roles r, iam.permissions p
WHERE rp.role_id = r.id
  AND rp.permission_id = p.id
  AND (
    (r.code IN ('FACULTY','DEAN','PROGRAM_COORDINATOR','REGISTRAR','HOD','PRINCIPAL','HR_MANAGER','HR_OFFICER','COLLEGE_ADMIN','AUDITOR') AND p.code = 'hrm03.view.own')
    OR (r.code = 'REGISTRAR' AND p.code = 'hrm03.write.own')
    OR (r.code = 'PRINCIPAL' AND p.code = 'hrm03.review')
  );

DELETE FROM iam.role_template_permissions
WHERE (role_code IN ('FACULTY','DEAN','PROGRAM_COORDINATOR','REGISTRAR','HOD','PRINCIPAL','HR_MANAGER','HR_OFFICER','COLLEGE_ADMIN','AUDITOR') AND permission_code = 'hrm03.view.own')
   OR (role_code = 'REGISTRAR' AND permission_code = 'hrm03.write.own')
   OR (role_code = 'PRINCIPAL' AND permission_code = 'hrm03.review');

COMMIT;
