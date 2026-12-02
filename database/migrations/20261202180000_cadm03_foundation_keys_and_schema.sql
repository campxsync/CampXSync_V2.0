-- Migration: 20261202180000_cadm03_foundation_keys_and_schema.sql
-- CADM-03-US-003 + US-005 — Additive cadm03.* permission keys + cadm03 schema with FORCE RLS.
-- Additive only. Existing non-cadm03.* grants must remain unchanged (hash-proved separately).
-- Target: azulbaxszsqxymqmlwfe (DEV only). Rollback sibling included.
--
-- Before-state hashes (DEV 2026-12-02, capture via execute_sql):
--   permissions_active_non_cadm03              count=688    md5=a2863e07c2637a5592664044775dc7eb
--   role_template_permissions_active_non_cadm03 count=2266   md5=a75d7e8619eb979571053e9954c318ef
--   role_permissions_joined_non_cadm03_perm     count=287656 md5=3b8756a464dfa7e94ed1f4f7604390a1

BEGIN;

-- 1. Additive cadm03.* permission keys (exact six codes)
INSERT INTO iam.permissions (code, module, action, description)
SELECT v.code, v.module, v.action, v.description
FROM (VALUES
  ('cadm03.access.view', 'cadm03', 'access.view', 'View college roles and access desks (CADM-03)'),
  ('cadm03.request.submit', 'cadm03', 'request.submit', 'Submit college role assignment requests (CADM-03)'),
  ('cadm03.request.approve', 'cadm03', 'request.approve', 'Approve ceiling-marked role requests (CADM-03 Principal)'),
  ('cadm03.assign.apply', 'cadm03', 'assign.apply', 'Apply confirmed role assignments via shared IAM (CADM-03)'),
  ('cadm03.assign.revoke', 'cadm03', 'assign.revoke', 'Revoke college role assignments within ceiling (CADM-03)'),
  ('cadm03.delegate.manage', 'cadm03', 'delegate.manage', 'Issue or revoke Registrar delegations (CADM-03; HOLD B1)')
) AS v(code, module, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL
);

-- 2. Role template grants
-- R04: view + submit + apply + revoke + delegate
-- R05: view + approve
-- R31: view only until B1 delegation stories
-- R08 / R03 / R28: none
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT x.role_code, x.permission_code
FROM (VALUES
  ('COLLEGE_ADMIN', 'cadm03.access.view'),
  ('COLLEGE_ADMIN', 'cadm03.request.submit'),
  ('COLLEGE_ADMIN', 'cadm03.assign.apply'),
  ('COLLEGE_ADMIN', 'cadm03.assign.revoke'),
  ('COLLEGE_ADMIN', 'cadm03.delegate.manage'),
  ('PRINCIPAL', 'cadm03.access.view'),
  ('PRINCIPAL', 'cadm03.request.approve'),
  ('REGISTRAR', 'cadm03.access.view')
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
    'cadm03.access.view',
    'cadm03.request.submit',
    'cadm03.request.approve',
    'cadm03.assign.apply',
    'cadm03.assign.revoke',
    'cadm03.delegate.manage'
  )
JOIN iam.role_template_permissions rtp
  ON rtp.role_code = r.code
 AND rtp.permission_code = p.code
 AND rtp.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND r.code IN ('COLLEGE_ADMIN', 'PRINCIPAL', 'REGISTRAR')
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

-- 4. CADM-03 owned schema (workflow records only — no role/permission/credential tables)
CREATE SCHEMA IF NOT EXISTS cadm03;

CREATE TABLE IF NOT EXISTS cadm03.assignment_requests (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  requester_user_id uuid NOT NULL,
  subject_user_id uuid NOT NULL,
  target_role_code text NOT NULL,
  department_id uuid NULL,
  scope_type text NOT NULL DEFAULT 'COLLEGE' CHECK (scope_type IN ('COLLEGE', 'DEPARTMENT')),
  reason text NOT NULL DEFAULT '',
  status text NOT NULL DEFAULT 'SUBMITTED'
    CHECK (status IN (
      'SUBMITTED', 'VALIDATED', 'AWAITING_APPROVAL', 'APPROVED', 'APPLYING',
      'ACTIVE', 'REJECTED', 'CANCELLED', 'EXPIRED', 'FAILED', 'UNCONFIRMED', 'REVOKED'
    )),
  approval_required boolean NOT NULL DEFAULT false,
  valid_from timestamptz NULL,
  valid_to timestamptz NULL,
  row_version integer NOT NULL DEFAULT 1,
  idempotency_key text NULL,
  correlation_id text NULL,
  audit_event_id uuid NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_cadm03_request_idempotency UNIQUE (idempotency_key)
);

CREATE TABLE IF NOT EXISTS cadm03.assignment_decisions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  request_id uuid NOT NULL REFERENCES cadm03.assignment_requests(id),
  decider_user_id uuid NOT NULL,
  decision text NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED')),
  reason text NOT NULL DEFAULT '',
  audit_event_id uuid NULL,
  correlation_id text NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS cadm03.delegations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  issuer_user_id uuid NOT NULL,
  delegate_user_id uuid NOT NULL,
  role_subset jsonb NOT NULL DEFAULT '[]'::jsonb,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'REVOKED', 'EXPIRED')),
  valid_from timestamptz NOT NULL DEFAULT now(),
  valid_to timestamptz NOT NULL,
  revoked_at timestamptz NULL,
  revoked_by uuid NULL,
  audit_event_id uuid NULL,
  correlation_id text NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS cadm03.status_history (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  request_id uuid NOT NULL REFERENCES cadm03.assignment_requests(id),
  from_status text NULL,
  to_status text NOT NULL,
  actor_user_id uuid NULL,
  note text NULL,
  audit_event_id uuid NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_cadm03_requests_college_status
  ON cadm03.assignment_requests (tenant_id, college_id, status);
CREATE INDEX IF NOT EXISTS idx_cadm03_requests_subject
  ON cadm03.assignment_requests (tenant_id, college_id, subject_user_id);
CREATE INDEX IF NOT EXISTS idx_cadm03_history_request
  ON cadm03.status_history (request_id, created_at);

-- 5. FORCE RLS on every CADM-03 table
ALTER TABLE cadm03.assignment_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm03.assignment_requests FORCE ROW LEVEL SECURITY;
ALTER TABLE cadm03.assignment_decisions ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm03.assignment_decisions FORCE ROW LEVEL SECURITY;
ALTER TABLE cadm03.delegations ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm03.delegations FORCE ROW LEVEL SECURITY;
ALTER TABLE cadm03.status_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm03.status_history FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS cadm03_assignment_requests_tenant ON cadm03.assignment_requests;
CREATE POLICY cadm03_assignment_requests_tenant ON cadm03.assignment_requests
  FOR ALL
  USING (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  )
  WITH CHECK (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  );

DROP POLICY IF EXISTS cadm03_assignment_decisions_tenant ON cadm03.assignment_decisions;
CREATE POLICY cadm03_assignment_decisions_tenant ON cadm03.assignment_decisions
  FOR ALL
  USING (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  )
  WITH CHECK (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  );

DROP POLICY IF EXISTS cadm03_delegations_tenant ON cadm03.delegations;
CREATE POLICY cadm03_delegations_tenant ON cadm03.delegations
  FOR ALL
  USING (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  )
  WITH CHECK (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  );

DROP POLICY IF EXISTS cadm03_status_history_tenant ON cadm03.status_history;
CREATE POLICY cadm03_status_history_tenant ON cadm03.status_history
  FOR ALL
  USING (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  )
  WITH CHECK (
    iam.is_platform_admin()
    OR tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  );

-- Authenticated path (Java SET LOCAL ROLE authenticated) needs schema/table grants; RLS still enforces tenant.
GRANT USAGE ON SCHEMA cadm03 TO authenticated, service_role;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA cadm03 TO authenticated, service_role;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA cadm03 TO authenticated, service_role;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA cadm03 TO authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA cadm03
  GRANT SELECT, INSERT, UPDATE ON TABLES TO authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA cadm03
  GRANT USAGE, SELECT ON SEQUENCES TO authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA cadm03
  GRANT EXECUTE ON FUNCTIONS TO authenticated, service_role;

COMMIT;
