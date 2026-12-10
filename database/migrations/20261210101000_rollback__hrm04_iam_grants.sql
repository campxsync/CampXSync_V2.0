-- Rollback for 20261210101000_hrm04_iam_grants.sql
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.

BEGIN;

DELETE FROM iam.role_permissions rp
USING iam.roles r, iam.permissions p
WHERE rp.role_id = r.id
  AND rp.permission_id = p.id
  AND (
    (r.code IN ('FACULTY','DEAN','PROGRAM_COORDINATOR','REGISTRAR','HOD','PRINCIPAL','HR_MANAGER','HR_OFFICER','AUDITOR') AND p.code = 'hrm04.view.own')
    OR (r.code = 'REGISTRAR' AND p.code IN ('hrm04.view','hrm04.write.own'))
    OR (r.code = 'PRINCIPAL' AND p.code = 'hrm04.review')
  );

DELETE FROM iam.role_template_permissions
WHERE (role_code IN ('FACULTY','DEAN','PROGRAM_COORDINATOR','REGISTRAR','HOD','PRINCIPAL','HR_MANAGER','HR_OFFICER','AUDITOR') AND permission_code = 'hrm04.view.own')
   OR (role_code = 'REGISTRAR' AND permission_code IN ('hrm04.view','hrm04.write.own'))
   OR (role_code = 'PRINCIPAL' AND permission_code = 'hrm04.review');

COMMIT;
