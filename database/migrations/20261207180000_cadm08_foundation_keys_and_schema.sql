-- Migration: 20261207180000_cadm08_foundation_keys_and_schema.sql
-- CADM-08 S0/S2 — Additive cadm08.* permission keys + SWITCH-OFF metadata-only cadm08.operation_history with FORCE RLS.
-- Additive only. Existing non-cadm08.* grants must remain unchanged (hash-proved separately).
-- Target: azulbaxszsqxymqmlwfe (DEV only). No payloads, secrets, or destination business records.

BEGIN;

-- 1. Additive cadm08.* permission keys
INSERT INTO iam.permissions (code, module, action, description)
SELECT v.code, v.module, v.action, v.description
FROM (VALUES
  ('cadm08.view', 'cadm08', 'view', 'View college integration catalogue and status (CADM-08)'),
  ('cadm08.import', 'cadm08', 'import', 'Submit permitted integration imports (CADM-08)'),
  ('cadm08.export', 'cadm08', 'export', 'Request governed export when policy permits (CADM-08)'),
  ('cadm08.manage', 'cadm08', 'manage', 'Manage college integration settings (CADM-08)'),
  ('cadm08.history.view.all', 'cadm08', 'history-view-all', 'View all college integration operation history metadata (CADM-08)'),
  ('cadm08.history.view.own', 'cadm08', 'history-view-own', 'View own integration operation history metadata (CADM-08)'),
  ('cadm08.connector.manage', 'cadm08', 'connector-manage', 'Manage connector endpoint tests under allowlist (CADM-08)')
) AS v(code, module, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL
);

-- 2. Role template grants (V1 eligible: R04 College Admin, R05 Principal, R31 Registrar; no R08)
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT x.role_code, x.permission_code
FROM (VALUES
  ('COLLEGE_ADMIN', 'cadm08.view'),
  ('COLLEGE_ADMIN', 'cadm08.import'),
  ('COLLEGE_ADMIN', 'cadm08.export'),
  ('COLLEGE_ADMIN', 'cadm08.manage'),
  ('COLLEGE_ADMIN', 'cadm08.history.view.all'),
  ('COLLEGE_ADMIN', 'cadm08.history.view.own'),
  ('COLLEGE_ADMIN', 'cadm08.connector.manage'),
  ('PRINCIPAL', 'cadm08.view'),
  ('PRINCIPAL', 'cadm08.history.view.own'),
  ('REGISTRAR', 'cadm08.view'),
  ('REGISTRAR', 'cadm08.import'),
  ('REGISTRAR', 'cadm08.history.view.own')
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
    'cadm08.view',
    'cadm08.import',
    'cadm08.export',
    'cadm08.manage',
    'cadm08.history.view.all',
    'cadm08.history.view.own',
    'cadm08.connector.manage'
  )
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

-- 4. SWITCH-OFF metadata-only operation history (CADM-08 CO-17); writing gated by CAMPX_CADM08_HISTORY_SAVE
CREATE SCHEMA IF NOT EXISTS cadm08;

CREATE TABLE IF NOT EXISTS cadm08.operation_history (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  actor_user_id uuid NOT NULL,
  actor_role text NOT NULL,
  operation_kind text NOT NULL,
  contract_code text NOT NULL,
  outcome text NOT NULL,
  correlation_id text NULL,
  error_code text NULL,
  started_at timestamptz NOT NULL DEFAULT now(),
  completed_at timestamptz NULL
);

CREATE INDEX IF NOT EXISTS idx_cadm08_history_college_started
  ON cadm08.operation_history (tenant_id, college_id, started_at DESC);
CREATE INDEX IF NOT EXISTS idx_cadm08_history_actor
  ON cadm08.operation_history (tenant_id, college_id, actor_user_id, started_at DESC);

-- 5. FORCE RLS by tenant_id and college_id
ALTER TABLE cadm08.operation_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm08.operation_history FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS cadm08_operation_history_scope ON cadm08.operation_history;
CREATE POLICY cadm08_operation_history_scope ON cadm08.operation_history
  FOR ALL
  USING (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND college_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '')
  )
  WITH CHECK (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND college_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '')
  );

GRANT USAGE ON SCHEMA cadm08 TO authenticated, service_role;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA cadm08 TO authenticated, service_role;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA cadm08 TO authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA cadm08
  GRANT SELECT, INSERT, UPDATE ON TABLES TO authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA cadm08
  GRANT USAGE, SELECT ON SEQUENCES TO authenticated, service_role;

COMMIT;
