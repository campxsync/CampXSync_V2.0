-- Migration: 20261207180000_cadm07_held_foundations.sql
-- CADM-07 HELD foundations (owner IMPLEMENT authorisation 2026-12-07).
-- Additive: extended keys, cadm07 metadata schema + RLS, Shared Audit college READ functions,
-- IADM-07 college control applicability, authority grants.
-- Does NOT modify 20261207120000_cadm07_foundation_keys.sql.
-- Target: azulbaxszsqxymqmlwfe (DEV only).

BEGIN;

-- ---------------------------------------------------------------------------
-- 1. Extended cadm07.* permission keys (catalogue — owner IAM design)
-- ---------------------------------------------------------------------------
INSERT INTO iam.permissions (code, module, action, description)
SELECT v.code, v.module, v.action, v.description
FROM (VALUES
  ('cadm07.evidence.submit', 'cadm07', 'evidence.submit', 'Submit compliance evidence metadata (CADM-07)'),
  ('cadm07.evidence.review', 'cadm07', 'evidence.review', 'Review assigned compliance evidence (CADM-07)'),
  ('cadm07.evidence.approve', 'cadm07', 'evidence.approve', 'Approve/reject compliance evidence (CADM-07)'),
  ('cadm07.evidence.download', 'cadm07', 'evidence.download', 'Download compliance evidence (CADM-07)'),
  ('cadm07.evidence.export', 'cadm07', 'evidence.export', 'Export compliance evidence ZIP (CADM-07)'),
  ('cadm07.remediation.create', 'cadm07', 'remediation.create', 'Create remediation records (CADM-07)'),
  ('cadm07.remediation.assign', 'cadm07', 'remediation.assign', 'Assign remediation (CADM-07)'),
  ('cadm07.remediation.close', 'cadm07', 'remediation.close', 'Close remediation (CADM-07)'),
  ('cadm07.notes.read', 'cadm07', 'notes.read', 'Read investigation notes (CADM-07)'),
  ('cadm07.notes.write', 'cadm07', 'notes.write', 'Create/correct investigation notes (CADM-07)'),
  ('cadm07.authority.manage', 'cadm07', 'authority.manage', 'Manage CADM-07 reviewer/approver grants (CADM-07)')
) AS v(code, module, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL
);

INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT x.role_code, x.permission_code
FROM (VALUES
  ('COLLEGE_ADMIN', 'cadm07.evidence.submit'),
  ('COLLEGE_ADMIN', 'cadm07.evidence.review'),
  ('COLLEGE_ADMIN', 'cadm07.evidence.approve'),
  ('COLLEGE_ADMIN', 'cadm07.evidence.download'),
  ('COLLEGE_ADMIN', 'cadm07.evidence.export'),
  ('COLLEGE_ADMIN', 'cadm07.remediation.create'),
  ('COLLEGE_ADMIN', 'cadm07.remediation.assign'),
  ('COLLEGE_ADMIN', 'cadm07.remediation.close'),
  ('COLLEGE_ADMIN', 'cadm07.notes.read'),
  ('COLLEGE_ADMIN', 'cadm07.notes.write'),
  ('COLLEGE_ADMIN', 'cadm07.authority.manage'),
  ('REGISTRAR', 'cadm07.evidence.submit'),
  ('REGISTRAR', 'cadm07.evidence.review'),
  ('REGISTRAR', 'cadm07.evidence.approve'),
  ('REGISTRAR', 'cadm07.evidence.download'),
  ('REGISTRAR', 'cadm07.evidence.export'),
  ('REGISTRAR', 'cadm07.remediation.create'),
  ('REGISTRAR', 'cadm07.remediation.assign'),
  ('REGISTRAR', 'cadm07.remediation.close'),
  ('REGISTRAR', 'cadm07.notes.read'),
  ('REGISTRAR', 'cadm07.notes.write'),
  ('REGISTRAR', 'cadm07.authority.manage'),
  -- R10 Faculty: assignment-gated features need base keys; service enforces assignment
  ('FACULTY', 'cadm07.view'),
  ('FACULTY', 'cadm07.history.view-own'),
  ('FACULTY', 'cadm07.evidence.review'),
  ('FACULTY', 'cadm07.evidence.download'),
  ('FACULTY', 'cadm07.notes.read'),
  ('FACULTY', 'cadm07.notes.write'),
  -- R08 HOD: own history + dept-scoped export/download (service enforces dept)
  ('HOD', 'cadm07.history.view-own'),
  ('HOD', 'cadm07.evidence.download'),
  ('HOD', 'cadm07.evidence.export')
) AS x(role_code, permission_code)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = x.role_code AND rtp.permission_code = x.permission_code AND rtp.deleted_at IS NULL
);

-- Realign history grants: R31 college-wide; R05 Principal loses history.view-own (excluded from US-028)
DELETE FROM iam.role_template_permissions
WHERE role_code = 'PRINCIPAL' AND permission_code = 'cadm07.history.view-own' AND deleted_at IS NULL;

INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT 'REGISTRAR', 'cadm07.history.view-all'
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions
  WHERE role_code = 'REGISTRAR' AND permission_code = 'cadm07.history.view-all' AND deleted_at IS NULL
);

-- Remove Principal search/checklist template grants for real-source features (US-031/032)
-- Keep cadm07.view for desk shell if allowlisted.
DELETE FROM iam.role_template_permissions
WHERE role_code IN ('PRINCIPAL', 'HOD')
  AND permission_code IN ('cadm07.search', 'cadm07.checklist.view')
  AND deleted_at IS NULL;

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.permissions p ON p.deleted_at IS NULL
JOIN iam.role_template_permissions rtp
  ON rtp.role_code = upper(r.code) AND rtp.permission_code = p.code AND rtp.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND p.code LIKE 'cadm07.%'
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

-- Remove Principal history.view-own / search / checklist from materialized grants
DELETE FROM iam.role_permissions rp
USING iam.roles r, iam.permissions p
WHERE rp.role_id = r.id AND rp.permission_id = p.id
  AND upper(r.code) = 'PRINCIPAL'
  AND p.code IN ('cadm07.history.view-own', 'cadm07.search', 'cadm07.checklist.view');

DELETE FROM iam.role_permissions rp
USING iam.roles r, iam.permissions p
WHERE rp.role_id = r.id AND rp.permission_id = p.id
  AND upper(r.code) = 'HOD'
  AND p.code IN ('cadm07.search', 'cadm07.checklist.view');

-- ---------------------------------------------------------------------------
-- 2. Shared Audit college-scoped READ (published functions — not CADM-07 direct table SQL)
-- ---------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION audit.search_events_for_college(
  p_tenant uuid,
  p_college uuid,
  p_from timestamptz,
  p_to timestamptz,
  p_principal uuid DEFAULT NULL,
  p_action text DEFAULT NULL,
  p_resource_type text DEFAULT NULL,
  p_resource_id uuid DEFAULT NULL,
  p_status text DEFAULT NULL,
  p_limit int DEFAULT 25,
  p_offset int DEFAULT 0
) RETURNS TABLE (
  id uuid,
  event_time timestamptz,
  principal_id uuid,
  action text,
  resource_type text,
  resource_id uuid,
  status text,
  correlation_id text,
  tenant_id uuid,
  college_id uuid
) LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  IF p_tenant IS NULL OR p_college IS NULL OR p_from IS NULL OR p_to IS NULL THEN
    RAISE EXCEPTION 'CADM07_AUDIT_SCOPE_REQUIRED' USING ERRCODE = '22023';
  END IF;
  p_limit := GREATEST(1, LEAST(COALESCE(p_limit, 25), 100));
  p_offset := GREATEST(0, COALESCE(p_offset, 0));
  RETURN QUERY
  SELECT e.id, e.event_time, e.principal_id, e.action, e.resource_type, e.resource_id,
         e.status, e.correlation_id, e.tenant_id, e.college_id
  FROM audit.events e
  WHERE e.tenant_id = p_tenant
    AND e.college_id = p_college
    AND e.event_time >= p_from AND e.event_time < p_to
    AND (p_principal IS NULL OR e.principal_id = p_principal)
    AND (p_action IS NULL OR e.action ILIKE '%' || p_action || '%')
    AND (p_resource_type IS NULL OR e.resource_type = p_resource_type)
    AND (p_resource_id IS NULL OR e.resource_id = p_resource_id)
    AND (p_status IS NULL OR e.status = p_status)
  ORDER BY e.event_time DESC
  LIMIT p_limit OFFSET p_offset;
END;
$$;

CREATE OR REPLACE FUNCTION audit.get_event_for_college(
  p_tenant uuid,
  p_college uuid,
  p_event_id uuid
) RETURNS TABLE (
  id uuid,
  event_time timestamptz,
  principal_id uuid,
  action text,
  resource_type text,
  resource_id uuid,
  status text,
  correlation_id text,
  tenant_id uuid,
  college_id uuid
) LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  RETURN QUERY
  SELECT e.id, e.event_time, e.principal_id, e.action, e.resource_type, e.resource_id,
         e.status, e.correlation_id, e.tenant_id, e.college_id
  FROM audit.events e
  WHERE e.id = p_event_id AND e.tenant_id = p_tenant AND e.college_id = p_college;
END;
$$;

GRANT EXECUTE ON FUNCTION audit.search_events_for_college(uuid,uuid,timestamptz,timestamptz,uuid,text,text,uuid,text,int,int) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION audit.get_event_for_college(uuid,uuid,uuid) TO authenticated, service_role;

-- ---------------------------------------------------------------------------
-- 3. IADM-07 college control applicability (IADM-07 owned table)
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sec.college_control_applicability (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  institute_id uuid NOT NULL,
  college_id uuid NOT NULL,
  control_id uuid NOT NULL REFERENCES sec.controls(id),
  control_version text NOT NULL DEFAULT '1',
  publication_status text NOT NULL DEFAULT 'PUBLISHED'
    CHECK (publication_status IN ('PUBLISHED', 'WITHDRAWN', 'SUPERSEDED')),
  applicable_area text NULL,
  mandatory_optional text NULL CHECK (mandatory_optional IS NULL OR mandatory_optional IN ('MANDATORY', 'OPTIONAL')),
  effective_at timestamptz NULL,
  due_at timestamptz NULL,
  published_at timestamptz NOT NULL DEFAULT now(),
  withdrawn_at timestamptz NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_sec_cca_college_control_ver UNIQUE (tenant_id, college_id, control_id, control_version)
);

CREATE INDEX IF NOT EXISTS idx_sec_cca_college_status
  ON sec.college_control_applicability (tenant_id, college_id, publication_status);

ALTER TABLE sec.college_control_applicability ENABLE ROW LEVEL SECURITY;
ALTER TABLE sec.college_control_applicability FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS sec_cca_scope ON sec.college_control_applicability;
CREATE POLICY sec_cca_scope ON sec.college_control_applicability
  FOR ALL
  USING (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  )
  WITH CHECK (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  );

GRANT SELECT, INSERT, UPDATE ON sec.college_control_applicability TO authenticated, service_role;

-- IADM-07 published READ functions (college applicability + control catalogue)
CREATE OR REPLACE FUNCTION sec.list_published_controls_for_college(
  p_tenant uuid,
  p_college uuid,
  p_limit int DEFAULT 25,
  p_offset int DEFAULT 0
) RETURNS TABLE (
  applicability_id uuid,
  control_id uuid,
  control_code text,
  control_title text,
  framework_text text,
  control_version text,
  publication_status text,
  applicable_area text,
  mandatory_optional text,
  effective_at timestamptz,
  due_at timestamptz,
  published_at timestamptz,
  withdrawn_at timestamptz
) LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  IF p_tenant IS NULL OR p_college IS NULL THEN
    RAISE EXCEPTION 'CADM07_CONTROL_SCOPE_REQUIRED' USING ERRCODE = '22023';
  END IF;
  p_limit := GREATEST(1, LEAST(COALESCE(p_limit, 25), 100));
  p_offset := GREATEST(0, COALESCE(p_offset, 0));
  RETURN QUERY
  SELECT a.id, c.id, c.code, c.title, c.framework_text, a.control_version,
         a.publication_status, a.applicable_area, a.mandatory_optional,
         a.effective_at, a.due_at, a.published_at, a.withdrawn_at
  FROM sec.college_control_applicability a
  JOIN sec.controls c ON c.id = a.control_id
  WHERE a.tenant_id = p_tenant
    AND a.college_id = p_college
    AND a.publication_status = 'PUBLISHED'
    AND a.withdrawn_at IS NULL
  ORDER BY c.code, a.control_version
  LIMIT p_limit OFFSET p_offset;
END;
$$;

CREATE OR REPLACE FUNCTION sec.get_published_control_for_college(
  p_tenant uuid,
  p_college uuid,
  p_control_id uuid
) RETURNS TABLE (
  applicability_id uuid,
  control_id uuid,
  control_code text,
  control_title text,
  framework_text text,
  control_version text,
  publication_status text,
  applicable_area text,
  mandatory_optional text,
  effective_at timestamptz,
  due_at timestamptz,
  published_at timestamptz,
  withdrawn_at timestamptz
) LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  RETURN QUERY
  SELECT a.id, c.id, c.code, c.title, c.framework_text, a.control_version,
         a.publication_status, a.applicable_area, a.mandatory_optional,
         a.effective_at, a.due_at, a.published_at, a.withdrawn_at
  FROM sec.college_control_applicability a
  JOIN sec.controls c ON c.id = a.control_id
  WHERE a.tenant_id = p_tenant
    AND a.college_id = p_college
    AND a.control_id = p_control_id
  ORDER BY a.published_at DESC
  LIMIT 1;
END;
$$;

GRANT EXECUTE ON FUNCTION sec.list_published_controls_for_college(uuid,uuid,int,int) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION sec.get_published_control_for_college(uuid,uuid,uuid) TO authenticated, service_role;

-- ---------------------------------------------------------------------------
-- 4. CADM-07 metadata schema
-- ---------------------------------------------------------------------------
CREATE SCHEMA IF NOT EXISTS cadm07;

CREATE TABLE IF NOT EXISTS cadm07.authority_grant (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  grantee_user_id uuid NOT NULL,
  purpose text NOT NULL CHECK (purpose IN (
    'EVIDENCE_REVIEWER', 'EVIDENCE_APPROVER', 'NOTES', 'DOWNLOAD', 'REMEDIATION_REVIEWER')),
  department_id uuid NULL,
  investigation_ref text NULL,
  valid_from timestamptz NOT NULL DEFAULT now(),
  valid_to timestamptz NULL,
  revoked_at timestamptz NULL,
  created_by uuid NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  row_version int NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS cadm07.compliance_activity (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  actor_user_id uuid NOT NULL,
  actor_role_code text NOT NULL,
  activity_code text NOT NULL,
  activity_at timestamptz NOT NULL DEFAULT now(),
  module_ref text NULL,
  record_ref text NULL,
  outcome_code text NULL,
  audit_event_id uuid NULL,
  control_ref text NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_cadm07_activity_audit
  ON cadm07.compliance_activity (college_id, audit_event_id) WHERE audit_event_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_cadm07_activity_college_at
  ON cadm07.compliance_activity (tenant_id, college_id, activity_at DESC);
CREATE INDEX IF NOT EXISTS idx_cadm07_activity_actor
  ON cadm07.compliance_activity (tenant_id, college_id, actor_user_id, activity_at DESC);

CREATE TABLE IF NOT EXISTS cadm07.evidence_submission (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  department_id uuid NULL,
  submission_ref text NOT NULL,
  control_ref text NOT NULL,
  control_version text NULL,
  document_id uuid NOT NULL,
  submitter_user_id uuid NOT NULL,
  submitter_role text NOT NULL,
  submitted_at timestamptz NOT NULL DEFAULT now(),
  file_name text NOT NULL,
  file_type text NOT NULL,
  file_size_bytes bigint NOT NULL,
  status text NOT NULL DEFAULT 'SUBMITTED'
    CHECK (status IN ('SUBMITTED', 'IN_REVIEW', 'ACCEPTED', 'REJECTED', 'MORE_INFO_REQUIRED', 'LOCKED')),
  locked_at timestamptz NULL,
  locked_reason text NULL,
  row_version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_cadm07_submission_ref UNIQUE (tenant_id, college_id, submission_ref)
);

CREATE TABLE IF NOT EXISTS cadm07.evidence_review (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  submission_id uuid NOT NULL REFERENCES cadm07.evidence_submission(id),
  reviewer_user_id uuid NOT NULL,
  reviewer_role text NOT NULL,
  decision text NOT NULL CHECK (decision IN ('ACCEPTED', 'REJECTED', 'MORE_INFO_REQUIRED')),
  reason text NOT NULL,
  reviewed_at timestamptz NOT NULL DEFAULT now(),
  approver_user_id uuid NULL,
  approver_role text NULL,
  approved_at timestamptz NULL,
  final_outcome text NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS cadm07.remediation (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  remediation_ref text NOT NULL,
  control_ref text NOT NULL,
  control_version text NULL,
  evidence_submission_id uuid NULL REFERENCES cadm07.evidence_submission(id),
  issue_description text NOT NULL,
  assignee_user_id uuid NULL,
  created_by uuid NOT NULL,
  status text NOT NULL DEFAULT 'OPEN'
    CHECK (status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'SUBMITTED_FOR_REVIEW', 'CLOSED', 'RETURNED_FOR_CORRECTION', 'REOPENED')),
  due_at timestamptz NULL,
  resolution_details text NULL,
  closed_by uuid NULL,
  closed_at timestamptz NULL,
  row_version int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_cadm07_remediation_ref UNIQUE (tenant_id, college_id, remediation_ref)
);

CREATE TABLE IF NOT EXISTS cadm07.remediation_transition (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  remediation_id uuid NOT NULL REFERENCES cadm07.remediation(id),
  from_status text NULL,
  to_status text NOT NULL,
  actor_user_id uuid NOT NULL,
  actor_role text NOT NULL,
  comment_text text NULL,
  transitioned_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS cadm07.investigation_note (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  note_ref text NOT NULL,
  investigation_ref text NOT NULL,
  control_ref text NULL,
  author_user_id uuid NOT NULL,
  author_role text NOT NULL,
  body text NOT NULL,
  status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'IMMUTABLE')),
  supersedes_note_id uuid NULL REFERENCES cadm07.investigation_note(id),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_cadm07_note_ref UNIQUE (tenant_id, college_id, note_ref)
);

-- RLS helper: apply college+tenant scope to all cadm07 tables
DO $$
DECLARE t text;
BEGIN
  FOREACH t IN ARRAY ARRAY[
    'authority_grant', 'compliance_activity', 'evidence_submission', 'evidence_review',
    'remediation', 'remediation_transition', 'investigation_note'
  ]
  LOOP
    EXECUTE format('ALTER TABLE cadm07.%I ENABLE ROW LEVEL SECURITY', t);
    EXECUTE format('ALTER TABLE cadm07.%I FORCE ROW LEVEL SECURITY', t);
    EXECUTE format('DROP POLICY IF EXISTS cadm07_%I_scope ON cadm07.%I', t, t);
    EXECUTE format(
      'CREATE POLICY cadm07_%I_scope ON cadm07.%I FOR ALL USING (
         tenant_id::text = coalesce(current_setting(''request.jwt.claims'', true)::json->>''tenant_id'', '''')
         AND college_id::text = coalesce(current_setting(''request.jwt.claims'', true)::json->>''college_id'', '''')
       ) WITH CHECK (
         tenant_id::text = coalesce(current_setting(''request.jwt.claims'', true)::json->>''tenant_id'', '''')
         AND college_id::text = coalesce(current_setting(''request.jwt.claims'', true)::json->>''college_id'', '''')
       )', t, t);
  END LOOP;
END $$;

GRANT USAGE ON SCHEMA cadm07 TO authenticated, service_role;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA cadm07 TO authenticated, service_role;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA cadm07 TO authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA cadm07
  GRANT SELECT, INSERT, UPDATE ON TABLES TO authenticated, service_role;

COMMIT;
