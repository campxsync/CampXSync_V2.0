-- Migration: 20261201140000_iadm02_effective_college_view.sql
-- Plain language: Additive cfg.effective.college.view so College Admin / Principal / Registrar
-- can read IADM-02 college effective configuration (view-only). No wildcards. No FORCE RLS.
-- Authorized by owner CHANGES CADM-01 item 2 (2026-12-01).
-- Rollback: 20261201140000_rollback__iadm02_effective_college_view.sql
--
-- BEFORE hashes (DEV azulbaxszsqxymqmlwfe, captured 2026-12-01):
--   cfg_perm_hash:  2f72e2481016c0920faec1ecf3ce5919
--   cfg_grant_hash: 11c1589650f3349ed175df57e16c5a06
--   college_delegations_policy_hash: 6cf720ce6e5dcfc7dfaf2685243adc14  (UNCHANGED — no policy DDL)

BEGIN;

INSERT INTO iam.permissions (code, module, resource, action, description)
SELECT v.code, v.module, v.resource, v.action, v.description
FROM (VALUES
  ('cfg.effective.college.view', 'cfg', 'effective', 'view',
   'View college effective configuration values (IADM-02; view-only; own college via verified identity)')
) AS v(code, module, resource, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL
);

-- R04 College Admin, R05 Principal, R31 Registrar — view only (no delegation controls)
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT v.role_code, v.permission_code
FROM (VALUES
  ('COLLEGE_ADMIN', 'cfg.effective.college.view'),
  ('PRINCIPAL', 'cfg.effective.college.view'),
  ('REGISTRAR', 'cfg.effective.college.view')
) AS v(role_code, permission_code)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = v.role_code
    AND rtp.permission_code = v.permission_code
    AND rtp.deleted_at IS NULL
);

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.permissions p ON p.deleted_at IS NULL AND p.code = 'cfg.effective.college.view'
WHERE r.deleted_at IS NULL
  AND r.code IN ('COLLEGE_ADMIN', 'PRINCIPAL', 'REGISTRAR')
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.role_id = r.id AND rp.permission_id = p.id AND rp.tenant_id = r.tenant_id
  );

COMMIT;
