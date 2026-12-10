-- HRM-03 IAM Additive Grant: hrm03.write.own for COLLEGE_ADMIN (R04) and AUDITOR (R28) (own employee record only)
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. No new permission keys.

BEGIN;

INSERT INTO iam.role_template_permissions (role_code, permission_code)
VALUES
  ('COLLEGE_ADMIN', 'hrm03.write.own'),
  ('AUDITOR', 'hrm03.write.own')
ON CONFLICT DO NOTHING;

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.permissions p ON p.code = 'hrm03.write.own'
WHERE r.code IN ('COLLEGE_ADMIN', 'AUDITOR')
  AND r.deleted_at IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

COMMIT;
