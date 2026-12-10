-- HRM-02 IAM Additive Grant (hrm02.view.own for R10 FACULTY)
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.

BEGIN;

INSERT INTO iam.role_template_permissions (role_code, permission_code)
VALUES ('FACULTY', 'hrm02.view.own')
ON CONFLICT DO NOTHING;

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
CROSS JOIN iam.permissions p
WHERE r.code = 'FACULTY'
  AND r.deleted_at IS NULL
  AND p.code = 'hrm02.view.own'
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

COMMIT;
