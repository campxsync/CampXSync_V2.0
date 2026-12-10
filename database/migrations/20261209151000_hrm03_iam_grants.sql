-- HRM-03 IAM Additive Grants (HRM03-OPEN-02, HRM03-OPEN-20)
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.
-- Grants:
--   1. hrm03.view.own -> 10 employee-linked roles (FACULTY, DEAN, PROGRAM_COORDINATOR, REGISTRAR, HOD, PRINCIPAL, HR_MANAGER, HR_OFFICER, COLLEGE_ADMIN, AUDITOR)
--   2. hrm03.write.own -> REGISTRAR (R31)
--   3. hrm03.review -> PRINCIPAL (R05)

BEGIN;

INSERT INTO iam.role_template_permissions (role_code, permission_code)
VALUES
  ('FACULTY', 'hrm03.view.own'),
  ('DEAN', 'hrm03.view.own'),
  ('PROGRAM_COORDINATOR', 'hrm03.view.own'),
  ('REGISTRAR', 'hrm03.view.own'),
  ('REGISTRAR', 'hrm03.write.own'),
  ('HOD', 'hrm03.view.own'),
  ('PRINCIPAL', 'hrm03.view.own'),
  ('PRINCIPAL', 'hrm03.review'),
  ('HR_MANAGER', 'hrm03.view.own'),
  ('HR_OFFICER', 'hrm03.view.own'),
  ('COLLEGE_ADMIN', 'hrm03.view.own'),
  ('AUDITOR', 'hrm03.view.own')
ON CONFLICT DO NOTHING;

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN (VALUES
  ('FACULTY', 'hrm03.view.own'),
  ('DEAN', 'hrm03.view.own'),
  ('PROGRAM_COORDINATOR', 'hrm03.view.own'),
  ('REGISTRAR', 'hrm03.view.own'),
  ('REGISTRAR', 'hrm03.write.own'),
  ('HOD', 'hrm03.view.own'),
  ('PRINCIPAL', 'hrm03.view.own'),
  ('PRINCIPAL', 'hrm03.review'),
  ('HR_MANAGER', 'hrm03.view.own'),
  ('HR_OFFICER', 'hrm03.view.own'),
  ('COLLEGE_ADMIN', 'hrm03.view.own'),
  ('AUDITOR', 'hrm03.view.own')
) AS g(role_code, perm_code) ON r.code = g.role_code
JOIN iam.permissions p ON p.code = g.perm_code
WHERE r.deleted_at IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

COMMIT;
