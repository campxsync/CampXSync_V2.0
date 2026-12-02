-- CADM-03 B1 — Registrar needs submit/apply/revoke under active delegation (additive cadm03.* only).
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT x.role_code, x.permission_code
FROM (VALUES
  ('REGISTRAR', 'cadm03.request.submit'),
  ('REGISTRAR', 'cadm03.assign.apply'),
  ('REGISTRAR', 'cadm03.assign.revoke')
) AS x(role_code, permission_code)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = x.role_code AND rtp.permission_code = x.permission_code AND rtp.deleted_at IS NULL
);

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.permissions p ON p.code IN ('cadm03.request.submit','cadm03.assign.apply','cadm03.assign.revoke')
  AND p.deleted_at IS NULL
WHERE r.deleted_at IS NULL AND upper(r.code) IN ('REGISTRAR','R31')
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );
