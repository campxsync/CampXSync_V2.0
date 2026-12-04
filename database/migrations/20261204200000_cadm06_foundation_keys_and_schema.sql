-- Migration: 20261204200000_cadm06_foundation_keys_and_schema.sql
-- CADM-06 S0 (D-01, D-05) — Additive cadm06.* permission keys + metadata-only cadm06 schema with FORCE RLS.
-- Additive only. Existing non-cadm06.* grants must remain unchanged (hash-proved separately).
-- Target: azulbaxszsqxymqmlwfe (DEV only). Rollback sibling included.

BEGIN;

-- 1. Additive cadm06.* permission keys (6 keys)
INSERT INTO iam.permissions (code, module, action, description)
SELECT v.code, v.module, v.action, v.description
FROM (VALUES
  ('cadm06.view', 'cadm06', 'view', 'View permitted college reports and dashboard (CADM-06)'),
  ('cadm06.run', 'cadm06', 'run', 'Execute permitted college reports synchronously (CADM-06)'),
  ('cadm06.export', 'cadm06', 'export', 'Request governed report export when policy permits (CADM-06)'),
  ('cadm06.manage-college-settings', 'cadm06', 'manage-college-settings', 'Enable/disable published reports and arrange college dashboard cards (CADM-06)'),
  ('cadm06.view-history-all', 'cadm06', 'view-history-all', 'View all college report execution history metadata (CADM-06)'),
  ('cadm06.view-history-own', 'cadm06', 'view-history-own', 'View own report execution history metadata (CADM-06)')
) AS v(code, module, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL
);

-- 2. Role template grants (V1 matrix roles only: R04, R05, R08, R31)
-- R04 College Admin: manage + export (all 6 keys)
-- R05 Principal, R08 HOD, R31 Registrar: view + run + export + view-history-own
-- R01, R02, R03, R07, R10, R24, R28, R34, R35, R38, R39: none
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT x.role_code, x.permission_code
FROM (VALUES
  ('COLLEGE_ADMIN', 'cadm06.view'),
  ('COLLEGE_ADMIN', 'cadm06.run'),
  ('COLLEGE_ADMIN', 'cadm06.export'),
  ('COLLEGE_ADMIN', 'cadm06.manage-college-settings'),
  ('COLLEGE_ADMIN', 'cadm06.view-history-all'),
  ('COLLEGE_ADMIN', 'cadm06.view-history-own'),
  ('PRINCIPAL', 'cadm06.view'),
  ('PRINCIPAL', 'cadm06.run'),
  ('PRINCIPAL', 'cadm06.export'),
  ('PRINCIPAL', 'cadm06.view-history-own'),
  ('HOD', 'cadm06.view'),
  ('HOD', 'cadm06.run'),
  ('HOD', 'cadm06.export'),
  ('HOD', 'cadm06.view-history-own'),
  ('REGISTRAR', 'cadm06.view'),
  ('REGISTRAR', 'cadm06.run'),
  ('REGISTRAR', 'cadm06.export'),
  ('REGISTRAR', 'cadm06.view-history-own')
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
    'cadm06.view',
    'cadm06.run',
    'cadm06.export',
    'cadm06.manage-college-settings',
    'cadm06.view-history-all',
    'cadm06.view-history-own'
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

-- 4. CADM-06 owned metadata-only schema (D-01: exactly 2 tables, zero result rows or payloads)
CREATE SCHEMA IF NOT EXISTS cadm06;

CREATE TABLE IF NOT EXISTS cadm06.college_report_settings (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  report_code text NOT NULL,
  enabled boolean NOT NULL DEFAULT false,
  card_position integer NOT NULL DEFAULT 0,
  updated_by_user_id uuid NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_cadm06_settings_college_report UNIQUE (tenant_id, college_id, report_code)
);

CREATE TABLE IF NOT EXISTS cadm06.report_run_history (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  department_id uuid NULL,
  report_code text NOT NULL,
  definition_version text NOT NULL DEFAULT '1.0',
  actor_user_id uuid NOT NULL,
  actor_role text NOT NULL,
  scope_type text NOT NULL CHECK (scope_type IN ('COLLEGE', 'DEPARTMENT')),
  run_state text NOT NULL CHECK (run_state IN ('STARTED', 'COMPLETED', 'FAILED', 'TIMED_OUT')),
  source_status text NULL,
  row_count integer NULL,
  duration_ms bigint NULL,
  correlation_id text NULL,
  error_code text NULL,
  started_at timestamptz NOT NULL DEFAULT now(),
  completed_at timestamptz NULL
);

CREATE INDEX IF NOT EXISTS idx_cadm06_settings_college
  ON cadm06.college_report_settings (tenant_id, college_id, card_position);
CREATE INDEX IF NOT EXISTS idx_cadm06_history_college_started
  ON cadm06.report_run_history (tenant_id, college_id, started_at DESC);
CREATE INDEX IF NOT EXISTS idx_cadm06_history_actor
  ON cadm06.report_run_history (tenant_id, college_id, actor_user_id, started_at DESC);

-- 5. FORCE RLS by tenant_id and college_id on both tables
ALTER TABLE cadm06.college_report_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm06.college_report_settings FORCE ROW LEVEL SECURITY;
ALTER TABLE cadm06.report_run_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE cadm06.report_run_history FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS cadm06_college_report_settings_scope ON cadm06.college_report_settings;
CREATE POLICY cadm06_college_report_settings_scope ON cadm06.college_report_settings
  FOR ALL
  USING (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND college_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '')
  )
  WITH CHECK (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND college_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '')
  );

DROP POLICY IF EXISTS cadm06_report_run_history_scope ON cadm06.report_run_history;
CREATE POLICY cadm06_report_run_history_scope ON cadm06.report_run_history
  FOR ALL
  USING (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND college_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '')
  )
  WITH CHECK (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND college_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '')
  );

GRANT USAGE ON SCHEMA cadm06 TO authenticated, service_role;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA cadm06 TO authenticated, service_role;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA cadm06 TO authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA cadm06
  GRANT SELECT, INSERT, UPDATE ON TABLES TO authenticated, service_role;
ALTER DEFAULT PRIVILEGES IN SCHEMA cadm06
  GRANT USAGE, SELECT ON SEQUENCES TO authenticated, service_role;

COMMIT;
