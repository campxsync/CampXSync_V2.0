-- CADM-03 US-027 — Shared IAM assign/revoke for college release-one allowlist (additive only).
-- Target: DEV azulbaxszsqxymqmlwfe. No changes to existing permission keys.

BEGIN;

-- 1) Release allowlist (DB-enforced; complements Java env for catalogue UX)
CREATE TABLE IF NOT EXISTS cadm03.release_allowlist (
  role_code text PRIMARY KEY
);

INSERT INTO cadm03.release_allowlist (role_code)
SELECT v.code
FROM (VALUES
  ('R08'), ('R09'), ('R10'), ('R11'), ('R33'), ('R34'), ('R35'), ('R36'), ('R39')
) AS v(code)
ON CONFLICT (role_code) DO NOTHING;

ALTER TABLE cadm03.release_allowlist ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm03.release_allowlist FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS cadm03_release_allowlist_read ON cadm03.release_allowlist;
CREATE POLICY cadm03_release_allowlist_read ON cadm03.release_allowlist
  FOR SELECT
  USING (auth.uid() IS NOT NULL);

DROP POLICY IF EXISTS cadm03_release_allowlist_write ON cadm03.release_allowlist;
CREATE POLICY cadm03_release_allowlist_write ON cadm03.release_allowlist
  FOR ALL
  USING (false)
  WITH CHECK (false);

-- 2) Link workflow row to shared IAM assignment
ALTER TABLE cadm03.assignment_requests
  ADD COLUMN IF NOT EXISTS iam_assignment_id uuid NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_cadm03_open_request_scope
  ON cadm03.assignment_requests (tenant_id, college_id, subject_user_id, upper(target_role_code))
  WHERE status NOT IN ('REJECTED', 'CANCELLED', 'EXPIRED', 'REVOKED', 'FAILED');

-- 3) Catalogue id normalizer (R08..R39 + name aliases)
CREATE OR REPLACE FUNCTION cadm03.normalize_release_role(p_role text)
RETURNS text
LANGUAGE sql
IMMUTABLE
SET search_path = ''
AS $$
  SELECT CASE upper(trim(coalesce(p_role, '')))
    WHEN 'HOD' THEN 'R08'
    WHEN 'PROGRAM_COORDINATOR' THEN 'R09'
    WHEN 'FACULTY' THEN 'R10'
    WHEN 'SECTION_COORDINATOR' THEN 'R11'
    WHEN 'ADMISSIONS_OFFICER' THEN 'R33'
    WHEN 'DEPARTMENT_STAFF' THEN 'R34'
    WHEN 'ACADEMIC_RECORDS_OFFICER' THEN 'R35'
    WHEN 'DOCUMENT_VERIFIER' THEN 'R36'
    WHEN 'FACULTY_ADVISOR' THEN 'R39'
    WHEN 'SUPER_ADMIN' THEN 'R01'
    WHEN 'SYSTEM_ADMIN' THEN 'R02'
    WHEN 'INSTITUTION_ADMIN' THEN 'R03'
    WHEN 'COLLEGE_ADMIN' THEN 'R04'
    WHEN 'PRINCIPAL' THEN 'R05'
    WHEN 'VICE_PRINCIPAL' THEN 'R06'
    WHEN 'DEAN' THEN 'R07'
    WHEN 'API_CLIENT' THEN 'R27'
    WHEN 'AUDITOR' THEN 'R28'
    WHEN 'EXTERNAL_VERIFIER' THEN 'R37'
    WHEN 'IAM_OPERATOR' THEN 'R38'
    ELSE upper(trim(p_role))
  END;
$$;

CREATE OR REPLACE FUNCTION cadm03.is_prohibited_cadm03_target(p_role text)
RETURNS boolean
LANGUAGE sql
IMMUTABLE
SET search_path = ''
AS $$
  SELECT cadm03.normalize_release_role(p_role) IN (
    'R01','R02','R03','R04','R05','R06','R07','R27','R28','R37','R38',
    'SUPER_ADMIN','SYSTEM_ADMIN','INSTITUTION_ADMIN','COLLEGE_ADMIN','PRINCIPAL',
    'VICE_PRINCIPAL','DEAN','API_CLIENT','AUDITOR','EXTERNAL_VERIFIER','IAM_OPERATOR'
  );
$$;

CREATE OR REPLACE FUNCTION plat.cadm03_assign_role(
  p_subject_user_id uuid,
  p_role_code text,
  p_tenant_id uuid,
  p_college_id uuid,
  p_department_id uuid DEFAULT NULL,
  p_valid_from timestamptz DEFAULT now(),
  p_valid_to timestamptz DEFAULT NULL,
  p_idempotency_key text DEFAULT NULL
)
RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_caller uuid := auth.uid();
  v_claims json;
  v_claim_tenant uuid;
  v_claim_college text;
  v_norm_role text;
  v_role_id uuid;
  v_assignment_id uuid;
  v_valid_from date;
  v_valid_to date;
BEGIN
  v_claims := nullif(current_setting('request.jwt.claims', true), '')::json;
  IF v_caller IS NULL THEN
    RAISE EXCEPTION 'Access Denied: missing authenticated caller identity (auth.uid())';
  END IF;
  IF v_claims IS NULL OR coalesce(v_claims->>'tenant_id', '') = '' THEN
    RAISE EXCEPTION 'Access Denied: missing tenant in JWT claims';
  END IF;
  v_claim_tenant := (v_claims->>'tenant_id')::uuid;
  IF v_claim_tenant IS DISTINCT FROM p_tenant_id THEN
    RAISE EXCEPTION 'Access Denied: tenant mismatch';
  END IF;
  v_claim_college := coalesce(v_claims->>'college_id', '');
  IF v_claim_college <> '' AND v_claim_college::uuid IS DISTINCT FROM p_college_id THEN
    RAISE EXCEPTION 'Access Denied: college scope mismatch';
  END IF;
  IF NOT (SELECT iam.has_permission('cadm03.assign.apply')) THEN
    RAISE EXCEPTION 'Access Denied: missing permission cadm03.assign.apply';
  END IF;

  v_norm_role := cadm03.normalize_release_role(p_role_code);
  IF cadm03.is_prohibited_cadm03_target(p_role_code) THEN
    RAISE EXCEPTION 'Access Denied: role % is above college-admin ceiling', p_role_code;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM cadm03.release_allowlist a WHERE a.role_code = v_norm_role) THEN
    RAISE EXCEPTION 'Access Denied: role % is not in CADM-03 release allowlist', p_role_code;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM core.colleges c
    WHERE c.id = p_college_id AND c.tenant_id = p_tenant_id AND c.deleted_at IS NULL
  ) THEN
    RAISE EXCEPTION 'College % not found in tenant %', p_college_id, p_tenant_id;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM iam.user_profiles up
    WHERE up.tenant_id = p_tenant_id AND up.id = p_subject_user_id AND up.deleted_at IS NULL
  ) THEN
    RAISE EXCEPTION 'User % not found in tenant %', p_subject_user_id, p_tenant_id;
  END IF;

  SELECT r.id INTO v_role_id
  FROM iam.roles r
  WHERE r.tenant_id = p_tenant_id
    AND r.deleted_at IS NULL
    AND r.status = 'ACTIVE'
    AND (
      upper(r.code) = upper(trim(p_role_code))
      OR upper(r.code) IN (
        SELECT rt.code FROM iam.role_templates rt
        WHERE upper(rt.catalogue_id) = v_norm_role
      )
    )
  ORDER BY CASE WHEN upper(r.code) = upper(trim(p_role_code)) THEN 0 ELSE 1 END
  LIMIT 1;

  IF v_role_id IS NULL THEN
    RAISE EXCEPTION 'Role % not found for tenant %', p_role_code, p_tenant_id;
  END IF;

  v_valid_from := CASE WHEN p_valid_from IS NULL THEN current_date ELSE p_valid_from::date END;
  v_valid_to := CASE WHEN p_valid_to IS NULL THEN NULL ELSE p_valid_to::date END;

  SELECT ra.id INTO v_assignment_id
  FROM iam.role_assignments ra
  WHERE ra.tenant_id = p_tenant_id
    AND ra.user_id = p_subject_user_id
    AND ra.role_id = v_role_id
    AND ra.college_id = p_college_id
    AND ra.deleted_at IS NULL
    AND (p_department_id IS NULL OR ra.department_id IS NOT DISTINCT FROM p_department_id)
    AND (p_idempotency_key IS NULL OR p_idempotency_key = '')
  LIMIT 1;

  IF v_assignment_id IS NULL THEN
    INSERT INTO iam.role_assignments (
      tenant_id, user_id, role_id, college_id, department_id,
      valid_from, valid_to, granted_by, created_by
    ) VALUES (
      p_tenant_id, p_subject_user_id, v_role_id, p_college_id, p_department_id,
      v_valid_from, v_valid_to, v_caller, v_caller
    )
    RETURNING id INTO v_assignment_id;
  END IF;

  RETURN v_assignment_id;
END;
$$;

CREATE OR REPLACE FUNCTION plat.cadm03_revoke_role(
  p_assignment_id uuid,
  p_tenant_id uuid,
  p_college_id uuid
)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_caller uuid := auth.uid();
  v_claims json;
  v_claim_tenant uuid;
  v_claim_college text;
  v_role_code text;
  v_subject uuid;
  v_admin_count int;
BEGIN
  v_claims := nullif(current_setting('request.jwt.claims', true), '')::json;
  IF v_caller IS NULL THEN
    RAISE EXCEPTION 'Access Denied: missing authenticated caller identity (auth.uid())';
  END IF;
  IF v_claims IS NULL OR coalesce(v_claims->>'tenant_id', '') = '' THEN
    RAISE EXCEPTION 'Access Denied: missing tenant in JWT claims';
  END IF;
  v_claim_tenant := (v_claims->>'tenant_id')::uuid;
  IF v_claim_tenant IS DISTINCT FROM p_tenant_id THEN
    RAISE EXCEPTION 'Access Denied: tenant mismatch';
  END IF;
  v_claim_college := coalesce(v_claims->>'college_id', '');
  IF v_claim_college <> '' AND v_claim_college::uuid IS DISTINCT FROM p_college_id THEN
    RAISE EXCEPTION 'Access Denied: college scope mismatch';
  END IF;
  IF NOT (SELECT iam.has_permission('cadm03.assign.revoke')) THEN
    RAISE EXCEPTION 'Access Denied: missing permission cadm03.assign.revoke';
  END IF;

  SELECT upper(r.code), ra.user_id
  INTO v_role_code, v_subject
  FROM iam.role_assignments ra
  JOIN iam.roles r ON r.id = ra.role_id AND r.deleted_at IS NULL
  WHERE ra.id = p_assignment_id
    AND ra.tenant_id = p_tenant_id
    AND ra.college_id = p_college_id
    AND ra.deleted_at IS NULL
  LIMIT 1;

  IF v_role_code IS NULL THEN
    RAISE EXCEPTION 'Assignment % not found', p_assignment_id;
  END IF;

  IF v_role_code IN ('COLLEGE_ADMIN', 'R04') THEN
    SELECT count(*)::int INTO v_admin_count
    FROM iam.role_assignments ra
    JOIN iam.roles r ON r.id = ra.role_id AND r.deleted_at IS NULL
    WHERE ra.tenant_id = p_tenant_id
      AND ra.college_id = p_college_id
      AND ra.deleted_at IS NULL
      AND upper(r.code) IN ('COLLEGE_ADMIN', 'R04');

    IF v_admin_count <= 1 THEN
      RAISE EXCEPTION 'Access Denied: cannot revoke the last active College Admin';
    END IF;
  END IF;

  UPDATE iam.role_assignments
  SET deleted_at = now(), updated_at = now(), updated_by = v_caller
  WHERE id = p_assignment_id
    AND tenant_id = p_tenant_id
    AND college_id = p_college_id
    AND deleted_at IS NULL;

  IF NOT FOUND THEN
    RETURN false;
  END IF;
  RETURN true;
END;
$$;

-- EXECUTE only for CADM-03 service path (SET LOCAL ROLE service_role). Not for authenticated.
REVOKE ALL ON FUNCTION plat.cadm03_assign_role(uuid, text, uuid, uuid, uuid, timestamptz, timestamptz, text)
  FROM PUBLIC, authenticated, anon;
GRANT EXECUTE ON FUNCTION plat.cadm03_assign_role(uuid, text, uuid, uuid, uuid, timestamptz, timestamptz, text)
  TO service_role;

REVOKE ALL ON FUNCTION plat.cadm03_revoke_role(uuid, uuid, uuid)
  FROM PUBLIC, authenticated, anon;
GRANT EXECUTE ON FUNCTION plat.cadm03_revoke_role(uuid, uuid, uuid) TO service_role;

-- Ensure CADM-03 schema remains usable under SET LOCAL ROLE authenticated (RLS still applies).
GRANT USAGE ON SCHEMA cadm03 TO authenticated, service_role;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA cadm03 TO authenticated, service_role;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA cadm03 TO authenticated, service_role;

COMMIT;