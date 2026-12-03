-- Migration: 20261203180000_cadm04_foundation_keys_and_schema.sql
-- CADM-04-US-004 / D-2 / D-3 — Additive cadm04.* permission keys + cadm04 schema with FORCE RLS.
-- Additive only. Existing non-cadm04.* grants must remain unchanged (hash-proved separately).
-- Target: azulbaxszsqxymqmlwfe (DEV only). Rollback sibling included.

BEGIN;

-- 1. Additive cadm04.* permission keys (exact five codes)
INSERT INTO iam.permissions (code, module, action, description)
SELECT v.code, v.module, v.action, v.description
FROM (VALUES
  ('cadm04.directory.view', 'cadm04', 'directory.view', 'Search and view permitted directory lists (CADM-04)'),
  ('cadm04.detail.view', 'cadm04', 'detail.view', 'View permitted student/faculty directory detail (CADM-04)'),
  ('cadm04.quality.manage', 'cadm04', 'quality.manage', 'Raise and triage directory data-quality findings and referrals (CADM-04)'),
  ('cadm04.link.request', 'cadm04', 'link.request', 'Raise person-to-account link requests (CADM-04)'),
  ('cadm04.link.review', 'cadm04', 'link.review', 'Review person-to-account link requests with SoD (CADM-04)')
) AS v(code, module, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL
);

-- 2. Role template grants (V1 allowlist roles only)
-- R04 College Admin: all 5 keys
-- R05 Principal: directory.view + detail.view
-- R08 HOD: directory.view + detail.view + quality.manage (dept-scoped raise/view enforced in Java)
-- R31 Registrar: directory.view + detail.view
-- R10 Faculty: directory.view
-- R03 / R28 / R07 / R34 / R35 / R38 / R39: none
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT x.role_code, x.permission_code
FROM (VALUES
  ('COLLEGE_ADMIN', 'cadm04.directory.view'),
  ('COLLEGE_ADMIN', 'cadm04.detail.view'),
  ('COLLEGE_ADMIN', 'cadm04.quality.manage'),
  ('COLLEGE_ADMIN', 'cadm04.link.request'),
  ('COLLEGE_ADMIN', 'cadm04.link.review'),
  ('PRINCIPAL', 'cadm04.directory.view'),
  ('PRINCIPAL', 'cadm04.detail.view'),
  ('HOD', 'cadm04.directory.view'),
  ('HOD', 'cadm04.detail.view'),
  ('HOD', 'cadm04.quality.manage'),
  ('REGISTRAR', 'cadm04.directory.view'),
  ('REGISTRAR', 'cadm04.detail.view'),
  ('FACULTY', 'cadm04.directory.view')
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
  AND p.code IN (
    'cadm04.directory.view',
    'cadm04.detail.view',
    'cadm04.quality.manage',
    'cadm04.link.request',
    'cadm04.link.review'
  )
JOIN iam.role_template_permissions rtp
  ON rtp.role_code = r.code
 AND rtp.permission_code = p.code
 AND rtp.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND r.code IN ('COLLEGE_ADMIN', 'PRINCIPAL', 'HOD', 'REGISTRAR', 'FACULTY')
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

-- 4. CADM-04 owned schema (workflow/finding/referral records only — no person/student/faculty/credential master)
CREATE SCHEMA IF NOT EXISTS cadm04;

CREATE TABLE IF NOT EXISTS cadm04.directory_findings (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  department_id uuid NULL,
  subject_type text NOT NULL CHECK (subject_type IN ('STUDENT', 'FACULTY', 'ACCOUNT')),
  subject_ref_id text NOT NULL,
  subject_display_label text NOT NULL DEFAULT '',
  finding_type text NOT NULL CHECK (finding_type IN (
    'PERSON_WITHOUT_ACCOUNT',
    'ACCOUNT_WITHOUT_PERSON',
    'PERSON_ACCOUNT_MISMATCH',
    'UNCERTAIN_MATCH',
    'POSSIBLE_DUPLICATE_STUDENT',
    'POSSIBLE_DUPLICATE_FACULTY',
    'MISSING_REQUIRED_FIELD',
    'CONFLICTING_SOURCE_VALUES',
    'STALE_OR_UNAVAILABLE_SOURCE',
    'UNRESOLVED_DEPARTMENT_CAMPUS_REF',
    'REJECTED_CORRECTION'
  )),
  confidence text NOT NULL DEFAULT 'REVIEW_ONLY' CHECK (confidence IN ('HIGH', 'LOW', 'REVIEW_ONLY')),
  status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'UNDER_REVIEW', 'ROUTED', 'RESOLVED', 'DISMISSED')),
  routed_to text NULL,
  routing_mode text NULL CHECK (routing_mode IS NULL OR routing_mode IN ('CONTRACT', 'MANUAL_REFERRAL_NOT_SUBMITTED')),
  summary text NOT NULL DEFAULT '',
  dismiss_reason text NULL,
  created_by_user_id uuid NOT NULL,
  created_by_role text NOT NULL,
  updated_by_user_id uuid NULL,
  audit_event_id uuid NULL,
  correlation_id text NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS cadm04.correction_referrals (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  department_id uuid NULL,
  subject_type text NOT NULL CHECK (subject_type IN ('STUDENT', 'FACULTY')),
  source_record_ref text NOT NULL,
  source_owner text NOT NULL CHECK (source_owner IN ('STUDENT_MODULE', 'HRM_01')),
  field_category text NOT NULL,
  reason text NOT NULL,
  evidence_ref text NULL,
  status text NOT NULL DEFAULT 'REFERRAL_RECORDED' CHECK (status IN (
    'REFERRAL_RECORDED', 'GUIDED_HANDOFF', 'SOURCE_CONFIRMED', 'SOURCE_REJECTED', 'CONFLICT'
  )),
  source_request_ref text NULL,
  requested_by_user_id uuid NOT NULL,
  requested_by_role text NOT NULL,
  audit_event_id uuid NULL,
  correlation_id text NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS cadm04.account_link_requests (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  department_id uuid NULL,
  subject_type text NOT NULL CHECK (subject_type IN ('STUDENT', 'FACULTY')),
  person_record_ref text NOT NULL,
  target_account_ref text NULL,
  finding_id uuid NULL REFERENCES cadm04.directory_findings(id),
  reason text NOT NULL,
  status text NOT NULL DEFAULT 'PENDING_REVIEW' CHECK (status IN (
    'PENDING_REVIEW', 'APPROVED_FOR_LINK', 'LINKED_REF_RECORDED', 'REJECTED'
  )),
  requested_by_user_id uuid NOT NULL,
  reviewed_by_user_id uuid NULL,
  review_note text NULL,
  linked_account_ref text NULL,
  audit_event_id uuid NULL,
  correlation_id text NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT ck_cadm04_link_sod CHECK (reviewed_by_user_id IS NULL OR reviewed_by_user_id <> requested_by_user_id)
);

CREATE TABLE IF NOT EXISTS cadm04.finding_history (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  entity_kind text NOT NULL CHECK (entity_kind IN ('FINDING', 'CORRECTION_REFERRAL', 'LINK_REQUEST')),
  entity_id uuid NOT NULL,
  subject_ref_id text NOT NULL,
  from_status text NULL,
  to_status text NOT NULL,
  actor_user_id uuid NOT NULL,
  note text NULL,
  audit_event_id uuid NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_cadm04_findings_college_status
  ON cadm04.directory_findings (tenant_id, college_id, status);
CREATE INDEX IF NOT EXISTS idx_cadm04_referrals_college
  ON cadm04.correction_referrals (tenant_id, college_id, source_record_ref);
CREATE INDEX IF NOT EXISTS idx_cadm04_links_college_status
  ON cadm04.account_link_requests (tenant_id, college_id, status);
CREATE INDEX IF NOT EXISTS idx_cadm04_history_subject
  ON cadm04.finding_history (tenant_id, college_id, subject_ref_id, created_at DESC);

-- 5. FORCE RLS on every CADM-04 table
ALTER TABLE cadm04.directory_findings ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm04.directory_findings FORCE ROW LEVEL SECURITY;
ALTER TABLE cadm04.correction_referrals ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm04.correction_referrals FORCE ROW LEVEL SECURITY;
ALTER TABLE cadm04.account_link_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm04.account_link_requests FORCE ROW LEVEL SECURITY;
ALTER TABLE cadm04.finding_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm04.finding_history FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS cadm04_directory_findings_tenant ON cadm04.directory_findings;
CREATE POLICY cadm04_directory_findings_tenant ON cadm04.directory_findings
  FOR ALL
  USING (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  )
  WITH CHECK (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  );

DROP POLICY IF EXISTS cadm04_correction_referrals_tenant ON cadm04.correction_referrals;
CREATE POLICY cadm04_correction_referrals_tenant ON cadm04.correction_referrals
  FOR ALL
  USING (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  )
  WITH CHECK (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  );

DROP POLICY IF EXISTS cadm04_account_link_requests_tenant ON cadm04.account_link_requests;
CREATE POLICY cadm04_account_link_requests_tenant ON cadm04.account_link_requests
  FOR ALL
  USING (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  )
  WITH CHECK (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  );

DROP POLICY IF EXISTS cadm04_finding_history_tenant ON cadm04.finding_history;
CREATE POLICY cadm04_finding_history_tenant ON cadm04.finding_history
  FOR ALL
  USING (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  )
  WITH CHECK (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  );

GRANT USAGE ON SCHEMA cadm04 TO authenticated, service_role;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA cadm04 TO authenticated, service_role;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA cadm04 TO authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA cadm04
  GRANT SELECT, INSERT, UPDATE ON TABLES TO authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA cadm04
  GRANT USAGE, SELECT ON SEQUENCES TO authenticated, service_role;

COMMIT;
