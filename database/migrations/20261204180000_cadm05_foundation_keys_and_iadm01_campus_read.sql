-- Migration: 20261204180000_cadm05_foundation_keys_and_iadm01_campus_read.sql
-- CADM-05 S0 (D-2, D-5) — Additive read-only cadm05.* permission keys + IADM-01 SECURITY DEFINER campus read helpers.
-- Zero CADM-05 tables. Zero write keys. Existing non-cadm05.* grants remain unchanged.
-- Target: azulbaxszsqxymqmlwfe (DEV only). Rollback sibling included.

BEGIN;

-- 1. Additive read-only cadm05.* permission keys (2 keys, zero write keys)
INSERT INTO iam.permissions (code, module, action, description)
SELECT v.code, v.module, v.action, v.description
FROM (VALUES
  ('cadm05.resources.view', 'cadm05', 'resources.view', 'Browse and search permitted campus and resource lists (CADM-05)'),
  ('cadm05.detail.view', 'cadm05', 'detail.view', 'View permitted campus and resource detail (CADM-05)')
) AS v(code, module, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL
);

-- 2. Role template grants (V1 eligible roles only: R04, R05, R08, R31; all read-only)
-- R03 / R28 / R07 / R10 / R24 / R34 / R35 / R38 / R39: none
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT x.role_code, x.permission_code
FROM (VALUES
  ('COLLEGE_ADMIN', 'cadm05.resources.view'),
  ('COLLEGE_ADMIN', 'cadm05.detail.view'),
  ('PRINCIPAL', 'cadm05.resources.view'),
  ('PRINCIPAL', 'cadm05.detail.view'),
  ('HOD', 'cadm05.resources.view'),
  ('HOD', 'cadm05.detail.view'),
  ('REGISTRAR', 'cadm05.resources.view'),
  ('REGISTRAR', 'cadm05.detail.view')
) AS x(role_code, permission_code)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = x.role_code
    AND rtp.permission_code = x.permission_code
    AND rtp.deleted_at IS NULL
);

-- 3. Materialize grants for matching tenant roles
INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.permissions p ON p.deleted_at IS NULL
  AND p.code IN ('cadm05.resources.view', 'cadm05.detail.view')
JOIN iam.role_template_permissions rtp
  ON rtp.role_code = upper(r.code)
  AND rtp.permission_code = p.code
  AND rtp.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id
      AND rp.role_id = r.id
      AND rp.permission_id = p.id
  );

-- 4. IADM-01 additive read-only campus helpers (SECURITY DEFINER; core.campuses RLS requires adm02.view)
CREATE OR REPLACE FUNCTION plat.iadm01_list_campuses(
  p_tenant_id uuid,
  p_college_id uuid,
  p_status text DEFAULT 'ACTIVE',
  p_search text DEFAULT NULL,
  p_limit int DEFAULT 25,
  p_offset int DEFAULT 0
)
RETURNS TABLE (
  id uuid,
  tenant_id uuid,
  college_id uuid,
  code text,
  name text,
  address_id uuid,
  is_primary boolean,
  status text,
  created_at timestamptz,
  updated_at timestamptz
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_allowed boolean;
  v_limit int;
  v_offset int;
BEGIN
  IF p_tenant_id IS NULL OR p_college_id IS NULL THEN
    RAISE EXCEPTION 'IADM01_CAMPUS_SCOPE_REQUIRED: tenant_id and college_id are required';
  END IF;

  v_allowed := iam.is_platform_admin()
    OR iam.has_permission('cadm05.resources.view', p_college_id)
    OR iam.has_permission('adm02.view', p_college_id)
    OR EXISTS (
      SELECT 1 FROM iam.role_assignments ra
      JOIN iam.roles r ON r.id = ra.role_id AND r.deleted_at IS NULL
      WHERE ra.user_id = auth.uid()
        AND ra.tenant_id = p_tenant_id
        AND ra.deleted_at IS NULL
        AND upper(r.code) IN ('INSTITUTION_ADMIN', 'COLLEGE_ADMIN', 'PRINCIPAL', 'HOD', 'REGISTRAR')
        AND (ra.college_id IS NULL OR ra.college_id = p_college_id)
    );

  IF NOT coalesce(v_allowed, false) THEN
    RAISE EXCEPTION 'IADM01_FORBIDDEN: not authorized to list campuses';
  END IF;

  v_limit := GREATEST(1, LEAST(coalesce(p_limit, 25), 100));
  v_offset := GREATEST(0, coalesce(p_offset, 0));

  RETURN QUERY
  SELECT c.id, c.tenant_id, c.college_id, c.code, c.name, c.address_id,
         c.is_primary, c.status, c.created_at, c.updated_at
  FROM core.campuses c
  WHERE c.tenant_id = p_tenant_id
    AND c.college_id = p_college_id
    AND c.deleted_at IS NULL
    AND (p_status IS NULL OR p_status = '' OR upper(p_status) = 'ALL' OR upper(c.status) = upper(p_status))
    AND (
      p_search IS NULL OR btrim(p_search) = ''
      OR lower(c.code) LIKE '%' || lower(btrim(p_search)) || '%'
      OR lower(c.name) LIKE '%' || lower(btrim(p_search)) || '%'
    )
  ORDER BY c.is_primary DESC, c.code ASC
  LIMIT v_limit
  OFFSET v_offset;
END;
$$;

CREATE OR REPLACE FUNCTION plat.iadm01_get_campus(
  p_tenant_id uuid,
  p_college_id uuid,
  p_campus_id uuid
)
RETURNS TABLE (
  id uuid,
  tenant_id uuid,
  college_id uuid,
  code text,
  name text,
  address_id uuid,
  is_primary boolean,
  status text,
  created_at timestamptz,
  updated_at timestamptz
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_allowed boolean;
BEGIN
  IF p_tenant_id IS NULL OR p_college_id IS NULL OR p_campus_id IS NULL THEN
    RAISE EXCEPTION 'IADM01_CAMPUS_SCOPE_REQUIRED: tenant_id, college_id, and campus_id are required';
  END IF;

  v_allowed := iam.is_platform_admin()
    OR iam.has_permission('cadm05.detail.view', p_college_id)
    OR iam.has_permission('adm02.view', p_college_id)
    OR EXISTS (
      SELECT 1 FROM iam.role_assignments ra
      JOIN iam.roles r ON r.id = ra.role_id AND r.deleted_at IS NULL
      WHERE ra.user_id = auth.uid()
        AND ra.tenant_id = p_tenant_id
        AND ra.deleted_at IS NULL
        AND upper(r.code) IN ('INSTITUTION_ADMIN', 'COLLEGE_ADMIN', 'PRINCIPAL', 'HOD', 'REGISTRAR')
        AND (ra.college_id IS NULL OR ra.college_id = p_college_id)
    );

  IF NOT coalesce(v_allowed, false) THEN
    RAISE EXCEPTION 'IADM01_FORBIDDEN: not authorized to view campus';
  END IF;

  RETURN QUERY
  SELECT c.id, c.tenant_id, c.college_id, c.code, c.name, c.address_id,
         c.is_primary, c.status, c.created_at, c.updated_at
  FROM core.campuses c
  WHERE c.id = p_campus_id
    AND c.tenant_id = p_tenant_id
    AND c.college_id = p_college_id
    AND c.deleted_at IS NULL;
END;
$$;

REVOKE ALL ON FUNCTION plat.iadm01_list_campuses(uuid, uuid, text, text, int, int) FROM PUBLIC;
REVOKE ALL ON FUNCTION plat.iadm01_get_campus(uuid, uuid, uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION plat.iadm01_list_campuses(uuid, uuid, text, text, int, int) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION plat.iadm01_get_campus(uuid, uuid, uuid) TO authenticated, service_role;

COMMIT;
