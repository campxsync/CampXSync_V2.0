-- HRM-04 IAM Additive Grants (HRM04-OD-06, US-007, US-015)
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.
-- Grants:
--   1. hrm04.view.own -> 9 employee-linked roles (FACULTY, DEAN, PROGRAM_COORDINATOR, REGISTRAR, HOD, PRINCIPAL, HR_MANAGER, HR_OFFICER, AUDITOR)
--   2. hrm04.view + hrm04.write.own -> REGISTRAR (R31)
--   3. hrm04.review -> PRINCIPAL (R05)
--   4. COLLEGE_ADMIN (R04) remains at 0 grants (D-RBAC-M12, HRM04-OD-11)

BEGIN;

INSERT INTO iam.role_template_permissions (role_code, permission_code)
VALUES
  ('FACULTY', 'hrm04.view.own'),
  ('DEAN', 'hrm04.view.own'),
  ('PROGRAM_COORDINATOR', 'hrm04.view.own'),
  ('REGISTRAR', 'hrm04.view.own'),
  ('REGISTRAR', 'hrm04.view'),
  ('REGISTRAR', 'hrm04.write.own'),
  ('HOD', 'hrm04.view.own'),
  ('PRINCIPAL', 'hrm04.view.own'),
  ('PRINCIPAL', 'hrm04.review'),
  ('HR_MANAGER', 'hrm04.view.own'),
  ('HR_OFFICER', 'hrm04.view.own'),
  ('AUDITOR', 'hrm04.view.own')
ON CONFLICT DO NOTHING;

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN (VALUES
  ('FACULTY', 'hrm04.view.own'),
  ('DEAN', 'hrm04.view.own'),
  ('PROGRAM_COORDINATOR', 'hrm04.view.own'),
  ('REGISTRAR', 'hrm04.view.own'),
  ('REGISTRAR', 'hrm04.view'),
  ('REGISTRAR', 'hrm04.write.own'),
  ('HOD', 'hrm04.view.own'),
  ('PRINCIPAL', 'hrm04.view.own'),
  ('PRINCIPAL', 'hrm04.review'),
  ('HR_MANAGER', 'hrm04.view.own'),
  ('HR_OFFICER', 'hrm04.view.own'),
  ('AUDITOR', 'hrm04.view.own')
) AS g(role_code, perm_code) ON r.code = g.role_code
JOIN iam.permissions p ON p.code = g.perm_code
WHERE r.deleted_at IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

COMMIT;
