-- ============================================================================
-- Migration: 20261214124000_hrm08_foundation_schema_and_force_rls.sql
-- Service:   HRM-08 HR Analytics & Reports Service (:8122, /api/v1/hrm/08/*)
-- Baseline:  Blueprint V1.1.1 + Owner Gate G0 Locked Decisions (2026-12-14)
-- Target:    DEV Supabase PostgreSQL (azulbaxszsqxymqmlwfe) ONLY.
-- Scope:
--   1. Null-safe JWT + SECURITY DEFINER RLS helpers with pinned
--      SET search_path = hrm, core, iam, pg_temp (fail closed on absent claims).
--   2. All 11 hrm.analytics_* tables (100% ENABLE + FORCE ROW LEVEL SECURITY):
--        (1)  hrm.analytics_policies
--        (2)  hrm.analytics_kpi_definitions
--        (3)  hrm.analytics_purpose_codes
--        (4)  hrm.analytics_workforce_snapshots  (SERVICE-ONLY; 0 interactive user SELECT)
--        (5)  hrm.analytics_dept_aggregates      (R04=college A1, R08=dept A1/A2,
--                                                 R29=A1/A2 excl appraisals, R28=0 rows)
--        (6)  hrm.analytics_self_summaries       (own employee_id ONLY)
--        (7)  hrm.analytics_report_definitions
--        (8)  hrm.analytics_scheduled_reports
--        (9)  hrm.analytics_export_jobs          (durable append-only filing record)
--        (10) hrm.analytics_sync_runs
--        (11) hrm.analytics_intelligence_projections (R27 INTELLIGENCE scope only)
--      Reuses shared sys.outbox_events (ZERO analytics_intelligence_outbox table)
--      and audit.events.
--   3. BEFORE UPDATE OR DELETE trigger (SQLState 42501) on hrm.analytics_export_jobs:
--        - DELETE unconditionally forbidden (SQLState 42501).
--        - Once filing_finalized_at IS NOT NULL, immutable filing columns
--          (template_code, as_of_date, purpose_code, requester_id,
--          second_approver_id, file_sha256_hash, row_count, executed_at,
--          filing_finalized_at, is_statutory, sensitivity_tier, stm06_document_id)
--          cannot be mutated (SQLState 42501), while mutable lifecycle columns
--          (status -> EXPIRED, download_count, updated_at) remain updatable.
--   4. Flagged placeholder default seeds (is_placeholder_default = true) for
--      active DEV tenants: analytics_policies, baseline KPI definitions,
--      managed purpose codes, and statutory report definitions (PF/ESI/PT
--      restricted strictly to HR_MANAGER R17 + always_dual_approval = true).
-- ============================================================================

BEGIN;

-- ----------------------------------------------------------------------------
-- 1. Null-Safe JWT & SECURITY DEFINER RLS Helpers
--    All SECURITY DEFINER functions pin SET search_path = hrm, core, iam, pg_temp
--    and fail closed (NULL / '' / false) when request.jwt.claims is absent.
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION hrm.hrm08_jwt_claims()
RETURNS jsonb
LANGUAGE sql
STABLE
AS $$
  SELECT CASE
    WHEN NULLIF(current_setting('request.jwt.claims', true), '') IS NULL THEN NULL::jsonb
    ELSE NULLIF(current_setting('request.jwt.claims', true), '')::jsonb
  END;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_jwt_role()
RETURNS text
LANGUAGE sql
STABLE
AS $$
  SELECT UPPER(COALESCE(
    NULLIF(hrm.hrm08_jwt_claims() ->> 'user_role', ''),
    NULLIF(hrm.hrm08_jwt_claims() ->> 'role_code', ''),
    NULLIF(hrm.hrm08_jwt_claims() -> 'app_metadata' ->> 'role', ''),
    NULLIF(hrm.hrm08_jwt_claims() ->> 'app_role', ''),
    CASE
      WHEN UPPER(COALESCE(NULLIF(hrm.hrm08_jwt_claims() ->> 'role', ''), '')) NOT IN ('', 'AUTHENTICATED', 'ANON', 'SERVICE_ROLE')
      THEN UPPER(hrm.hrm08_jwt_claims() ->> 'role')
      ELSE ''
    END,
    ''
  ));
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_jwt_sub()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
  SELECT COALESCE(
    auth.uid(),
    CASE
      WHEN NULLIF(hrm.hrm08_jwt_claims() ->> 'sub', '') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
      THEN (hrm.hrm08_jwt_claims() ->> 'sub')::uuid
      ELSE NULL
    END
  );
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_jwt_tenant_id()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
  SELECT COALESCE(
    core.current_tenant_id(),
    CASE
      WHEN NULLIF(hrm.hrm08_jwt_claims() ->> 'tenant_id', '') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
      THEN (hrm.hrm08_jwt_claims() ->> 'tenant_id')::uuid
      ELSE NULL
    END
  );
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_jwt_college_id()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
  SELECT CASE
    WHEN COALESCE(
      NULLIF(hrm.hrm08_jwt_claims() ->> 'college_id', ''),
      NULLIF(hrm.hrm08_jwt_claims() -> 'app_metadata' ->> 'college_id', '')
    ) ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
    THEN COALESCE(
      NULLIF(hrm.hrm08_jwt_claims() ->> 'college_id', ''),
      NULLIF(hrm.hrm08_jwt_claims() -> 'app_metadata' ->> 'college_id', '')
    )::uuid
    ELSE NULL
  END;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_jwt_department_id()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
  SELECT CASE
    WHEN COALESCE(
      NULLIF(hrm.hrm08_jwt_claims() ->> 'department_id', ''),
      NULLIF(hrm.hrm08_jwt_claims() -> 'app_metadata' ->> 'department_id', '')
    ) ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
    THEN COALESCE(
      NULLIF(hrm.hrm08_jwt_claims() ->> 'department_id', ''),
      NULLIF(hrm.hrm08_jwt_claims() -> 'app_metadata' ->> 'department_id', '')
    )::uuid
    ELSE NULL
  END;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_jwt_client_scope()
RETURNS text
LANGUAGE sql
STABLE
AS $$
  SELECT UPPER(COALESCE(
    NULLIF(hrm.hrm08_jwt_claims() ->> 'client_scope', ''),
    NULLIF(hrm.hrm08_jwt_claims() -> 'app_metadata' ->> 'client_scope', ''),
    ''
  ));
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_current_employee_id()
RETURNS uuid
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = hrm, core, iam, pg_temp
AS $$
DECLARE
  v_sub uuid := hrm.hrm08_jwt_sub();
  v_tenant uuid := hrm.hrm08_jwt_tenant_id();
  v_emp_claim text := NULLIF(hrm.hrm08_jwt_claims() ->> 'employee_id', '');
  v_emp_id uuid;
BEGIN
  IF v_tenant IS NULL OR v_sub IS NULL THEN
    RETURN NULL;
  END IF;

  IF v_emp_claim IS NOT NULL AND v_emp_claim ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' THEN
    SELECT e.id INTO v_emp_id
    FROM hrm.employees e
    WHERE e.id = v_emp_claim::uuid
      AND e.tenant_id = v_tenant
      AND e.deleted_at IS NULL
    LIMIT 1;
    IF v_emp_id IS NOT NULL THEN
      RETURN v_emp_id;
    END IF;
  END IF;

  RETURN core.current_employee_id();
END;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_is_service_client()
RETURNS boolean
LANGUAGE sql
STABLE
AS $$
  SELECT hrm.hrm08_jwt_tenant_id() IS NOT NULL
     AND hrm.hrm08_jwt_role() IN ('SERVICE_CLIENT', 'API_CLIENT', 'R27');
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_is_hr_manager()
RETURNS boolean
LANGUAGE sql
STABLE
AS $$
  SELECT hrm.hrm08_jwt_tenant_id() IS NOT NULL
     AND hrm.hrm08_jwt_role() IN ('HR_MANAGER', 'R17');
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_is_hr_staff()
RETURNS boolean
LANGUAGE sql
STABLE
AS $$
  SELECT hrm.hrm08_jwt_tenant_id() IS NOT NULL
     AND hrm.hrm08_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18');
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_is_principal()
RETURNS boolean
LANGUAGE sql
STABLE
AS $$
  SELECT hrm.hrm08_jwt_tenant_id() IS NOT NULL
     AND hrm.hrm08_jwt_role() IN ('PRINCIPAL', 'R05');
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_is_institution_principal()
RETURNS boolean
LANGUAGE sql
STABLE
AS $$
  SELECT hrm.hrm08_is_principal()
     AND hrm.hrm08_jwt_college_id() IS NULL;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_is_college_admin()
RETURNS boolean
LANGUAGE sql
STABLE
AS $$
  SELECT hrm.hrm08_jwt_tenant_id() IS NOT NULL
     AND hrm.hrm08_jwt_role() IN ('COLLEGE_ADMIN', 'R04')
     AND hrm.hrm08_jwt_college_id() IS NOT NULL;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_is_hod()
RETURNS boolean
LANGUAGE sql
STABLE
AS $$
  SELECT hrm.hrm08_jwt_tenant_id() IS NOT NULL
     AND hrm.hrm08_jwt_role() IN ('HOD', 'R08')
     AND hrm.hrm08_jwt_department_id() IS NOT NULL;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_is_report_user()
RETURNS boolean
LANGUAGE sql
STABLE
AS $$
  SELECT hrm.hrm08_jwt_tenant_id() IS NOT NULL
     AND hrm.hrm08_jwt_role() IN ('REPORT_USER', 'REPORTING_USER', 'R29');
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_is_auditor()
RETURNS boolean
LANGUAGE sql
STABLE
AS $$
  SELECT hrm.hrm08_jwt_tenant_id() IS NOT NULL
     AND hrm.hrm08_jwt_role() IN ('AUDITOR', 'R28');
$$;

CREATE OR REPLACE FUNCTION hrm.hrm08_has_client_grant(p_perm_code text, p_expected_scope text)
RETURNS boolean
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = hrm, core, iam, pg_temp
AS $$
DECLARE
  v_tenant uuid := hrm.hrm08_jwt_tenant_id();
  v_sub uuid := hrm.hrm08_jwt_sub();
  v_scope text := hrm.hrm08_jwt_client_scope();
  v_grant_exists boolean := false;
BEGIN
  IF NOT hrm.hrm08_is_service_client() OR v_tenant IS NULL THEN
    RETURN false;
  END IF;

  -- Explicit JWT client_scope match (per-client isolation for INTELLIGENCE vs CADM_06)
  IF v_scope <> '' AND v_scope = UPPER(p_expected_scope) THEN
    RETURN true;
  END IF;

  -- Verify live iam.api_clients + iam.api_client_grants binding if user_id is registered
  IF v_sub IS NOT NULL THEN
    SELECT EXISTS (
      SELECT 1
      FROM iam.api_clients ac
      JOIN iam.api_client_grants acg
        ON acg.client_id = ac.id
       AND acg.tenant_id = ac.tenant_id
       AND acg.deleted_at IS NULL
       AND (acg.valid_to IS NULL OR acg.valid_to > now())
      JOIN iam.permissions p
        ON p.id = acg.permission_id
       AND p.deleted_at IS NULL
      WHERE ac.tenant_id = v_tenant
        AND ac.user_id = v_sub
        AND ac.status = 'ACTIVE'
        AND ac.deleted_at IS NULL
        AND (ac.expires_at IS NULL OR ac.expires_at > now())
        AND p.code = p_perm_code
    ) INTO v_grant_exists;
    RETURN v_grant_exists;
  END IF;

  RETURN false;
END;
$$;

-- ----------------------------------------------------------------------------
-- 2. Table (1/11): hrm.analytics_policies (US-008, US-048, US-050)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hrm.analytics_policies (
  id                              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id                       uuid NOT NULL UNIQUE REFERENCES core.tenants(id),
  k_anonymity_min_cohort          integer NOT NULL DEFAULT 5
    CONSTRAINT chk_analytics_pol_k_floor CHECK (k_anonymity_min_cohort >= 5),
  exit_reason_l_min               integer NOT NULL DEFAULT 2
    CONSTRAINT chk_analytics_pol_l_min CHECK (exit_reason_l_min >= 2),
  exit_reason_max_share_pct       integer NOT NULL DEFAULT 90
    CONSTRAINT chk_analytics_pol_max_share CHECK (exit_reason_max_share_pct > 0 AND exit_reason_max_share_pct <= 90),
  ay_start_mmdd                   text NOT NULL DEFAULT '06-01'
    CONSTRAINT chk_analytics_pol_ay_start CHECK (ay_start_mmdd ~ '^(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$'),
  ay_end_mmdd                     text NOT NULL DEFAULT '05-31'
    CONSTRAINT chk_analytics_pol_ay_end CHECK (ay_end_mmdd ~ '^(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$'),
  fy_start_mmdd                   text NOT NULL DEFAULT '04-01'
    CONSTRAINT chk_analytics_pol_fy_start CHECK (fy_start_mmdd ~ '^(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$'),
  fy_end_mmdd                     text NOT NULL DEFAULT '03-31'
    CONSTRAINT chk_analytics_pol_fy_end CHECK (fy_end_mmdd ~ '^(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$'),
  snapshot_refresh_cadence        text NOT NULL DEFAULT 'NIGHTLY'
    CONSTRAINT chk_analytics_pol_cadence CHECK (snapshot_refresh_cadence IN ('NIGHTLY', 'HOURLY', 'TWICE_DAILY', 'MANUAL')),
  stale_data_threshold_hours      integer NOT NULL DEFAULT 36
    CONSTRAINT chk_analytics_pol_stale_hrs CHECK (stale_data_threshold_hours >= 1 AND stale_data_threshold_hours <= 168),
  export_retention_ttl_days       integer NOT NULL DEFAULT 7
    CONSTRAINT chk_analytics_pol_ttl CHECK (export_retention_ttl_days >= 1 AND export_retention_ttl_days <= 90),
  a4_export_retention_ttl_days    integer NOT NULL DEFAULT 1
    CONSTRAINT chk_analytics_pol_a4_ttl CHECK (a4_export_retention_ttl_days >= 1 AND a4_export_retention_ttl_days <= export_retention_ttl_days),
  a4_dual_approval_row_threshold  integer NULL
    CONSTRAINT chk_analytics_pol_a4_thresh CHECK (a4_dual_approval_row_threshold IS NULL OR a4_dual_approval_row_threshold >= 1),
  export_row_cap                  integer NOT NULL DEFAULT 50000
    CONSTRAINT chk_analytics_pol_row_cap CHECK (export_row_cap >= 100 AND export_row_cap <= 200000),
  export_timeout_seconds          integer NOT NULL DEFAULT 120
    CONSTRAINT chk_analytics_pol_timeout CHECK (export_timeout_seconds >= 10 AND export_timeout_seconds <= 600),
  dashboard_page_cap              integer NOT NULL DEFAULT 100
    CONSTRAINT chk_analytics_pol_page_cap CHECK (dashboard_page_cap >= 10 AND dashboard_page_cap <= 500),
  max_date_span_months            integer NOT NULL DEFAULT 24
    CONSTRAINT chk_analytics_pol_date_span CHECK (max_date_span_months >= 1 AND max_date_span_months <= 60),
  max_query_dimensions            integer NOT NULL DEFAULT 3
    CONSTRAINT chk_analytics_pol_dims CHECK (max_query_dimensions >= 1 AND max_query_dimensions <= 5),
  excluded_leave_type_codes       jsonb NOT NULL DEFAULT '["LWP","LOP","OD","DUTY","MATERNITY","PATERNITY","STUDY","SABBATICAL"]'::jsonb,
  is_placeholder_default          boolean NOT NULL DEFAULT true,
  pending_governance_change       jsonb NULL,
  row_version                     integer NOT NULL DEFAULT 1,
  created_at                      timestamptz NOT NULL DEFAULT now(),
  updated_at                      timestamptz NOT NULL DEFAULT now(),
  created_by                      uuid NULL,
  updated_by                      uuid NULL
);

-- ----------------------------------------------------------------------------
-- 3. Table (2/11): hrm.analytics_kpi_definitions (US-007, US-045)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hrm.analytics_kpi_definitions (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id           uuid NOT NULL REFERENCES core.tenants(id),
  kpi_code            text NOT NULL,
  formula_version     integer NOT NULL DEFAULT 1 CHECK (formula_version >= 1),
  name                text NOT NULL,
  description         text NULL,
  domain_source       text NOT NULL
    CONSTRAINT chk_kpi_domain_source CHECK (domain_source IN ('HRM-01','HRM-02','HRM-03','HRM-04','HRM-05','HRM-06','HRM-07','HRM-09','COMPOSITE')),
  sensitivity_tier    text NOT NULL
    CONSTRAINT chk_kpi_tier CHECK (sensitivity_tier IN ('A1','A2','A3')),
  formula_expression  text NOT NULL,
  unit                text NOT NULL
    CONSTRAINT chk_kpi_unit CHECK (unit IN ('COUNT','PERCENT','DAYS','CURRENCY_BAND','RATIO')),
  period_calendar     text NOT NULL DEFAULT 'AY'
    CONSTRAINT chk_kpi_calendar CHECK (period_calendar IN ('AY','FY','CALENDAR')),
  effective_from      date NOT NULL DEFAULT CURRENT_DATE,
  effective_to        date NULL,
  is_active           boolean NOT NULL DEFAULT true,
  row_version         integer NOT NULL DEFAULT 1,
  created_at          timestamptz NOT NULL DEFAULT now(),
  updated_at          timestamptz NOT NULL DEFAULT now(),
  created_by          uuid NULL,
  updated_by          uuid NULL,
  CONSTRAINT uq_analytics_kpi_ver UNIQUE (tenant_id, kpi_code, formula_version)
);

CREATE INDEX IF NOT EXISTS idx_analytics_kpi_tenant_active
  ON hrm.analytics_kpi_definitions (tenant_id, is_active, sensitivity_tier);

-- ----------------------------------------------------------------------------
-- 4. Table (3/11): hrm.analytics_purpose_codes (US-048, US-049)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hrm.analytics_purpose_codes (
  id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id               uuid NOT NULL REFERENCES core.tenants(id),
  code                    text NOT NULL,
  label                   text NOT NULL,
  category                text NOT NULL
    CONSTRAINT chk_purpose_cat CHECK (category IN ('STATUTORY_FILING','REGULATORY_AUDIT','EXECUTIVE_GOVERNANCE','LEGAL_COMPLIANCE')),
  requires_dual_approval  boolean NOT NULL DEFAULT true,
  is_active               boolean NOT NULL DEFAULT true,
  created_at              timestamptz NOT NULL DEFAULT now(),
  updated_at              timestamptz NOT NULL DEFAULT now(),
  created_by              uuid NULL,
  updated_by              uuid NULL,
  CONSTRAINT uq_analytics_purpose_code UNIQUE (tenant_id, code)
);

-- ----------------------------------------------------------------------------
-- 5. Table (4/11): hrm.analytics_workforce_snapshots (US-010..013, US-046)
--    STRICTLY SERVICE-ONLY (R27). ZERO interactive user SELECT/write.
--    Keyed HMAC-SHA256 subject_token only; ZERO national IDs, PAN, UAN, bank,
--    individual salary amounts, E3 text, or appraisal comment text.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hrm.analytics_workforce_snapshots (
  id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id               uuid NOT NULL REFERENCES core.tenants(id),
  college_id              uuid NULL,
  campus_id               uuid NULL,
  department_id           uuid NULL,
  as_of_date              date NOT NULL,
  subject_token           text NOT NULL,
  cadre                   text NULL,
  designation_name        text NULL,
  highest_qualification   text NULL,
  gender_bucket           text NULL,
  employment_status       text NOT NULL,
  tenure_band             text NULL,
  attendance_pct          numeric(5,2) NULL,
  leave_utilized_days     numeric(6,2) NULL,
  leave_entitled_days     numeric(6,2) NULL,
  appraisal_completed     boolean NULL,
  appraisal_rating_band   text NULL,
  compensation_band       text NULL,
  exit_separation_type    text NULL,
  exit_reason_category    text NULL,
  is_active_headcount     boolean NOT NULL DEFAULT true,
  source_sync_run_id      uuid NULL,
  created_at              timestamptz NOT NULL DEFAULT now(),
  updated_at              timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_analytics_ws_token UNIQUE (tenant_id, as_of_date, subject_token)
);

CREATE INDEX IF NOT EXISTS idx_analytics_ws_scope
  ON hrm.analytics_workforce_snapshots (tenant_id, as_of_date, college_id, department_id);

-- ----------------------------------------------------------------------------
-- 6. Table (5/11): hrm.analytics_dept_aggregates (US-010, US-015, US-018..023)
--    Interactive dashboards read pre-aggregated k-anonymized rows ONLY.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hrm.analytics_dept_aggregates (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id           uuid NOT NULL REFERENCES core.tenants(id),
  college_id          uuid NULL,
  campus_id           uuid NULL,
  department_id       uuid NULL,
  scope_level         text NOT NULL
    CONSTRAINT chk_dept_agg_scope CHECK (scope_level IN ('INSTITUTION','COLLEGE','CAMPUS','DEPARTMENT')),
  period_type         text NOT NULL
    CONSTRAINT chk_dept_agg_period CHECK (period_type IN ('MONTHLY','QUARTERLY','AY','FY')),
  period_key          text NOT NULL,
  as_of_date          date NOT NULL,
  kpi_code            text NOT NULL,
  formula_version     integer NOT NULL DEFAULT 1 CHECK (formula_version >= 1),
  sensitivity_tier    text NOT NULL
    CONSTRAINT chk_dept_agg_tier CHECK (sensitivity_tier IN ('A1','A2','A3')),
  dimension_key       text NOT NULL DEFAULT 'ALL',
  dimension_value     text NOT NULL DEFAULT 'ALL',
  cohort_size         integer NOT NULL DEFAULT 0 CHECK (cohort_size >= 0),
  metric_value        numeric(18,4) NULL,
  metric_payload      jsonb NOT NULL DEFAULT '{}'::jsonb,
  suppression_status  text NOT NULL DEFAULT 'VISIBLE'
    CONSTRAINT chk_dept_agg_supp CHECK (suppression_status IN ('VISIBLE','K_SUPPRESSED','L_SUPPRESSED','COMPLEMENTARY_SUPPRESSED','PARENT_TOTAL_FALLBACK')),
  source_sync_run_id  uuid NULL,
  created_at          timestamptz NOT NULL DEFAULT now(),
  updated_at          timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_analytics_dept_agg_natural
  ON hrm.analytics_dept_aggregates (
    tenant_id, period_type, period_key, as_of_date, scope_level,
    COALESCE(college_id, '00000000-0000-0000-0000-000000000000'::uuid),
    COALESCE(campus_id, '00000000-0000-0000-0000-000000000000'::uuid),
    COALESCE(department_id, '00000000-0000-0000-0000-000000000000'::uuid),
    kpi_code, dimension_key, dimension_value
  );

CREATE INDEX IF NOT EXISTS idx_analytics_dept_agg_query
  ON hrm.analytics_dept_aggregates (tenant_id, sensitivity_tier, scope_level, period_key, kpi_code);

-- ----------------------------------------------------------------------------
-- 7. Table (6/11): hrm.analytics_self_summaries (US-010, US-021)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hrm.analytics_self_summaries (
  id                          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id                   uuid NOT NULL REFERENCES core.tenants(id),
  employee_id                 uuid NOT NULL,
  college_id                  uuid NULL,
  department_id               uuid NULL,
  period_key                  text NOT NULL,
  as_of_date                  date NOT NULL,
  attendance_pct              numeric(5,2) NULL,
  leave_entitled_days         numeric(6,2) NULL,
  leave_utilized_days         numeric(6,2) NULL,
  leave_remaining_days        numeric(6,2) NULL,
  appraisal_cycle_status      text NULL,
  appraisal_last_rating_band  text NULL,
  tenure_years                numeric(5,2) NULL,
  summary_payload             jsonb NOT NULL DEFAULT '{}'::jsonb,
  created_at                  timestamptz NOT NULL DEFAULT now(),
  updated_at                  timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_analytics_self_emp_period UNIQUE (tenant_id, employee_id, period_key)
);

-- ----------------------------------------------------------------------------
-- 8. Table (7/11): hrm.analytics_report_definitions (US-009, US-024, US-025, US-048)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hrm.analytics_report_definitions (
  id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id             uuid NOT NULL REFERENCES core.tenants(id),
  report_code           text NOT NULL,
  name                  text NOT NULL,
  category              text NOT NULL
    CONSTRAINT chk_rep_def_cat CHECK (category IN ('STATUTORY','OPERATIONAL','EXECUTIVE','CUSTOM')),
  sensitivity_tier      text NOT NULL
    CONSTRAINT chk_rep_def_tier CHECK (sensitivity_tier IN ('A1','A2','A3','A4')),
  allowed_roles         jsonb NOT NULL DEFAULT '[]'::jsonb,
  allowed_fields        jsonb NOT NULL DEFAULT '[]'::jsonb,
  allowed_dimensions    jsonb NOT NULL DEFAULT '[]'::jsonb,
  requires_purpose_code boolean NOT NULL DEFAULT false,
  always_dual_approval  boolean NOT NULL DEFAULT false,
  is_active             boolean NOT NULL DEFAULT true,
  pending_field_change  jsonb NULL,
  row_version           integer NOT NULL DEFAULT 1,
  created_at            timestamptz NOT NULL DEFAULT now(),
  updated_at            timestamptz NOT NULL DEFAULT now(),
  created_by            uuid NULL,
  updated_by            uuid NULL,
  CONSTRAINT uq_analytics_rep_def UNIQUE (tenant_id, report_code)
);

-- ----------------------------------------------------------------------------
-- 9. Table (8/11): hrm.analytics_scheduled_reports (US-027)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hrm.analytics_scheduled_reports (
  id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id             uuid NOT NULL REFERENCES core.tenants(id),
  report_definition_id  uuid NOT NULL REFERENCES hrm.analytics_report_definitions(id),
  name                  text NOT NULL,
  cron_expression       text NOT NULL,
  output_format         text NOT NULL DEFAULT 'CSV'
    CONSTRAINT chk_sched_fmt CHECK (output_format IN ('CSV','XLSX','PDF')),
  filter_payload        jsonb NOT NULL DEFAULT '{}'::jsonb,
  recipient_user_ids    jsonb NOT NULL DEFAULT '[]'::jsonb,
  is_active             boolean NOT NULL DEFAULT true,
  last_run_at           timestamptz NULL,
  next_run_at           timestamptz NULL,
  last_status           text NULL,
  created_at            timestamptz NOT NULL DEFAULT now(),
  updated_at            timestamptz NOT NULL DEFAULT now(),
  created_by            uuid NULL,
  updated_by            uuid NULL
);

-- ----------------------------------------------------------------------------
-- 10. Table (9/11): hrm.analytics_export_jobs (US-024, US-026, US-028, US-049)
--     Contains BOTH mutable job lifecycle columns AND durable append-only
--     filing-record columns guarded by trg_analytics_export_jobs_filing_immutable.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hrm.analytics_export_jobs (
  id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id             uuid NOT NULL REFERENCES core.tenants(id),
  college_id            uuid NULL,
  department_id         uuid NULL,
  report_definition_id  uuid NULL REFERENCES hrm.analytics_report_definitions(id),
  template_code         text NOT NULL,
  as_of_date            date NOT NULL,
  sensitivity_tier      text NOT NULL
    CONSTRAINT chk_exp_job_tier CHECK (sensitivity_tier IN ('A1','A2','A3','A4')),
  output_format         text NOT NULL
    CONSTRAINT chk_exp_job_fmt CHECK (output_format IN ('CSV','XLSX','PDF')),
  filter_payload        jsonb NOT NULL DEFAULT '{}'::jsonb,
  purpose_code          text NULL,
  is_statutory          boolean NOT NULL DEFAULT false,
  requires_dual_approval boolean NOT NULL DEFAULT false,
  approval_scope        text NOT NULL DEFAULT 'INSTITUTION'
    CONSTRAINT chk_exp_job_scope CHECK (approval_scope IN ('INSTITUTION','COLLEGE')),
  requester_id          uuid NOT NULL,
  second_approver_id    uuid NULL,
  approved_at           timestamptz NULL,
  status                text NOT NULL DEFAULT 'QUEUED'
    CONSTRAINT chk_exp_job_status CHECK (status IN ('PENDING_APPROVAL','QUEUED','PROCESSING','COMPLETED','EXPIRED','FAILED','REJECTED')),
  stm06_document_id     uuid NULL,
  file_sha256_hash      text NULL,
  row_count             integer NULL CHECK (row_count IS NULL OR row_count >= 0),
  executed_at           timestamptz NULL,
  filing_finalized_at   timestamptz NULL,
  expires_at            timestamptz NULL,
  download_count        integer NOT NULL DEFAULT 0 CHECK (download_count >= 0),
  failure_reason        text NULL,
  idempotency_key       text NULL,
  created_at            timestamptz NOT NULL DEFAULT now(),
  updated_at            timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_exp_job_sod CHECK (second_approver_id IS NULL OR second_approver_id <> requester_id)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_analytics_exp_job_idem
  ON hrm.analytics_export_jobs (tenant_id, requester_id, idempotency_key)
  WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_analytics_exp_job_owner
  ON hrm.analytics_export_jobs (tenant_id, requester_id, created_at DESC);

-- Append-only filing-record protection trigger (SQLState 42501)
CREATE OR REPLACE FUNCTION hrm.hrm08_guard_export_job_filing()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = hrm, core, iam, pg_temp
AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'hrm.analytics_export_jobs rows are append-only compliance records and cannot be deleted'
      USING ERRCODE = '42501';
  END IF;

  IF TG_OP = 'UPDATE' AND OLD.filing_finalized_at IS NOT NULL THEN
    IF NEW.template_code       IS DISTINCT FROM OLD.template_code
    OR NEW.as_of_date          IS DISTINCT FROM OLD.as_of_date
    OR NEW.purpose_code        IS DISTINCT FROM OLD.purpose_code
    OR NEW.requester_id        IS DISTINCT FROM OLD.requester_id
    OR NEW.second_approver_id  IS DISTINCT FROM OLD.second_approver_id
    OR NEW.file_sha256_hash    IS DISTINCT FROM OLD.file_sha256_hash
    OR NEW.row_count           IS DISTINCT FROM OLD.row_count
    OR NEW.executed_at         IS DISTINCT FROM OLD.executed_at
    OR NEW.filing_finalized_at IS DISTINCT FROM OLD.filing_finalized_at
    OR NEW.is_statutory        IS DISTINCT FROM OLD.is_statutory
    OR NEW.sensitivity_tier    IS DISTINCT FROM OLD.sensitivity_tier
    OR NEW.stm06_document_id   IS DISTINCT FROM OLD.stm06_document_id
    THEN
      RAISE EXCEPTION 'Finalized filing-record columns on hrm.analytics_export_jobs are immutable (append-only)'
        USING ERRCODE = '42501';
    END IF;
    IF NEW.status IS DISTINCT FROM OLD.status AND NEW.status <> 'EXPIRED' THEN
      RAISE EXCEPTION 'Finalized hrm.analytics_export_jobs status may only transition to EXPIRED'
        USING ERRCODE = '42501';
    END IF;
  END IF;

  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_analytics_export_jobs_filing_immutable ON hrm.analytics_export_jobs;
CREATE TRIGGER trg_analytics_export_jobs_filing_immutable
  BEFORE UPDATE OR DELETE ON hrm.analytics_export_jobs
  FOR EACH ROW
  EXECUTE FUNCTION hrm.hrm08_guard_export_job_filing();

-- ----------------------------------------------------------------------------
-- 11. Table (10/11): hrm.analytics_sync_runs (US-011..014, US-046, US-047)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hrm.analytics_sync_runs (
  id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id             uuid NOT NULL REFERENCES core.tenants(id),
  run_type              text NOT NULL
    CONSTRAINT chk_sync_run_type CHECK (run_type IN ('SCHEDULED','MANUAL','BACKFILL')),
  as_of_date            date NOT NULL,
  status                text NOT NULL DEFAULT 'RUNNING'
    CONSTRAINT chk_sync_run_status CHECK (status IN ('RUNNING','COMPLETED','DEGRADED','FAILED')),
  source_statuses       jsonb NOT NULL DEFAULT '{}'::jsonb,
  hrm01_headcount       integer NULL,
  snapshot_headcount    integer NULL,
  reconciliation_delta  integer NULL,
  records_processed     integer NOT NULL DEFAULT 0,
  error_summary         text NULL,
  started_at            timestamptz NOT NULL DEFAULT now(),
  completed_at          timestamptz NULL,
  triggered_by          uuid NULL
);

CREATE INDEX IF NOT EXISTS idx_analytics_sync_runs_tenant
  ON hrm.analytics_sync_runs (tenant_id, started_at DESC);

-- ----------------------------------------------------------------------------
-- 12. Table (11/11): hrm.analytics_intelligence_projections (US-029..031)
--     De-identified A1/A2 projections; cohort_size >= 5 enforced in DB.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hrm.analytics_intelligence_projections (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id         uuid NOT NULL REFERENCES core.tenants(id),
  college_id        uuid NULL,
  campus_id         uuid NULL,
  projection_type   text NOT NULL
    CONSTRAINT chk_intel_proj_type CHECK (projection_type IN ('WORKFORCE_TREND','ATTRITION_RISK_COHORT','LEAVE_PATTERN','ATTENDANCE_TREND')),
  period_key        text NOT NULL,
  as_of_date        date NOT NULL,
  cohort_size       integer NOT NULL CHECK (cohort_size >= 5),
  payload           jsonb NOT NULL DEFAULT '{}'::jsonb,
  emitted_outbox_id uuid NULL,
  created_at        timestamptz NOT NULL DEFAULT now(),
  updated_at        timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_analytics_intel_proj_nat
  ON hrm.analytics_intelligence_projections (
    tenant_id, projection_type, period_key,
    COALESCE(campus_id, '00000000-0000-0000-0000-000000000000'::uuid)
  );

-- ----------------------------------------------------------------------------
-- 13. Grants & 100% ENABLE + FORCE ROW LEVEL SECURITY Across All 11 Tables
-- ----------------------------------------------------------------------------
REVOKE ALL ON
  hrm.analytics_policies,
  hrm.analytics_kpi_definitions,
  hrm.analytics_purpose_codes,
  hrm.analytics_workforce_snapshots,
  hrm.analytics_dept_aggregates,
  hrm.analytics_self_summaries,
  hrm.analytics_report_definitions,
  hrm.analytics_scheduled_reports,
  hrm.analytics_export_jobs,
  hrm.analytics_sync_runs,
  hrm.analytics_intelligence_projections
FROM anon;

GRANT SELECT, INSERT, UPDATE, DELETE ON
  hrm.analytics_policies,
  hrm.analytics_kpi_definitions,
  hrm.analytics_purpose_codes,
  hrm.analytics_workforce_snapshots,
  hrm.analytics_dept_aggregates,
  hrm.analytics_self_summaries,
  hrm.analytics_report_definitions,
  hrm.analytics_scheduled_reports,
  hrm.analytics_export_jobs,
  hrm.analytics_sync_runs,
  hrm.analytics_intelligence_projections
TO authenticated;

ALTER TABLE hrm.analytics_policies                 ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_policies                 FORCE  ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_kpi_definitions          ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_kpi_definitions          FORCE  ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_purpose_codes            ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_purpose_codes            FORCE  ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_workforce_snapshots      ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_workforce_snapshots      FORCE  ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_dept_aggregates          ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_dept_aggregates          FORCE  ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_self_summaries           ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_self_summaries           FORCE  ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_report_definitions       ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_report_definitions       FORCE  ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_scheduled_reports        ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_scheduled_reports        FORCE  ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_export_jobs              ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_export_jobs              FORCE  ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_sync_runs                ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_sync_runs                FORCE  ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_intelligence_projections ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.analytics_intelligence_projections FORCE  ROW LEVEL SECURITY;

-- (1) hrm.analytics_policies RLS
DROP POLICY IF EXISTS p_analytics_policies_sel ON hrm.analytics_policies;
CREATE POLICY p_analytics_policies_sel ON hrm.analytics_policies FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (
    hrm.hrm08_is_hr_staff() OR hrm.hrm08_is_principal() OR hrm.hrm08_is_college_admin()
    OR hrm.hrm08_is_hod() OR hrm.hrm08_is_report_user() OR hrm.hrm08_is_auditor()
    OR hrm.hrm08_is_service_client()
  )
);

DROP POLICY IF EXISTS p_analytics_policies_ins ON hrm.analytics_policies;
CREATE POLICY p_analytics_policies_ins ON hrm.analytics_policies FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (hrm.hrm08_is_hr_manager() OR hrm.hrm08_is_service_client())
);

DROP POLICY IF EXISTS p_analytics_policies_upd ON hrm.analytics_policies;
CREATE POLICY p_analytics_policies_upd ON hrm.analytics_policies FOR UPDATE TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (hrm.hrm08_is_hr_manager() OR hrm.hrm08_is_institution_principal())
)
WITH CHECK (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (hrm.hrm08_is_hr_manager() OR hrm.hrm08_is_institution_principal())
);

-- (2) hrm.analytics_kpi_definitions RLS
DROP POLICY IF EXISTS p_analytics_kpi_sel ON hrm.analytics_kpi_definitions;
CREATE POLICY p_analytics_kpi_sel ON hrm.analytics_kpi_definitions FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (
    hrm.hrm08_is_hr_staff() OR hrm.hrm08_is_principal() OR hrm.hrm08_is_college_admin()
    OR hrm.hrm08_is_hod() OR hrm.hrm08_is_report_user() OR hrm.hrm08_is_auditor()
    OR hrm.hrm08_is_service_client()
  )
);

DROP POLICY IF EXISTS p_analytics_kpi_mut ON hrm.analytics_kpi_definitions;
CREATE POLICY p_analytics_kpi_mut ON hrm.analytics_kpi_definitions FOR ALL TO authenticated
USING (tenant_id = hrm.hrm08_jwt_tenant_id() AND hrm.hrm08_is_hr_manager())
WITH CHECK (tenant_id = hrm.hrm08_jwt_tenant_id() AND hrm.hrm08_is_hr_manager());

-- (3) hrm.analytics_purpose_codes RLS
DROP POLICY IF EXISTS p_analytics_purpose_sel ON hrm.analytics_purpose_codes;
CREATE POLICY p_analytics_purpose_sel ON hrm.analytics_purpose_codes FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (
    hrm.hrm08_is_hr_staff() OR hrm.hrm08_is_principal() OR hrm.hrm08_is_auditor()
    OR hrm.hrm08_is_service_client()
  )
);

DROP POLICY IF EXISTS p_analytics_purpose_mut ON hrm.analytics_purpose_codes;
CREATE POLICY p_analytics_purpose_mut ON hrm.analytics_purpose_codes FOR ALL TO authenticated
USING (tenant_id = hrm.hrm08_jwt_tenant_id() AND hrm.hrm08_is_hr_manager())
WITH CHECK (tenant_id = hrm.hrm08_jwt_tenant_id() AND hrm.hrm08_is_hr_manager());

-- (4) hrm.analytics_workforce_snapshots RLS — STRICTLY SERVICE-ONLY (ZERO interactive user access)
DROP POLICY IF EXISTS p_analytics_ws_service_only ON hrm.analytics_workforce_snapshots;
CREATE POLICY p_analytics_ws_service_only ON hrm.analytics_workforce_snapshots FOR ALL TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND hrm.hrm08_is_service_client()
)
WITH CHECK (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND hrm.hrm08_is_service_client()
);

-- (5) hrm.analytics_dept_aggregates RLS
DROP POLICY IF EXISTS p_analytics_dept_agg_sel ON hrm.analytics_dept_aggregates;
CREATE POLICY p_analytics_dept_agg_sel ON hrm.analytics_dept_aggregates FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (
    -- HR Manager / HR Officer / Institution-level Principal: tenant-wide A1-A3
    hrm.hrm08_is_hr_staff()
    OR hrm.hrm08_is_institution_principal()
    -- Single-college Principal: own college_id A1-A3 (HRM08-OD-14)
    OR (hrm.hrm08_is_principal() AND hrm.hrm08_jwt_college_id() IS NOT NULL AND college_id = hrm.hrm08_jwt_college_id())
    -- College Admin (R04): strictly own college_id + A1 ONLY (D-RBAC-M12)
    OR (hrm.hrm08_is_college_admin() AND college_id = hrm.hrm08_jwt_college_id() AND sensitivity_tier = 'A1')
    -- HOD (R08): strictly own department_id + A1/A2 ONLY
    OR (hrm.hrm08_is_hod() AND department_id = hrm.hrm08_jwt_department_id() AND sensitivity_tier IN ('A1','A2'))
    -- Reporting/Analytics User (R29): A1/A2 operational ONLY, ZERO appraisal metrics at any level;
    -- honor college_id / department_id JWT claims when present
    OR (
      hrm.hrm08_is_report_user()
      AND sensitivity_tier IN ('A1','A2')
      AND kpi_code NOT ILIKE 'APPRAISAL%'
      AND (hrm.hrm08_jwt_college_id() IS NULL OR college_id = hrm.hrm08_jwt_college_id())
      AND (hrm.hrm08_jwt_department_id() IS NULL OR department_id = hrm.hrm08_jwt_department_id())
    )
    -- Service client (R27): sync scheduler OR CADM_06 institutional reporting (strictly A1 ONLY,
    -- honoring college_id scope if present on JWT)
    OR (hrm.hrm08_is_service_client() AND (
          hrm.hrm08_jwt_client_scope() = 'SYNC_SCHEDULER'
          OR (
            sensitivity_tier = 'A1'
            AND hrm.hrm08_has_client_grant('hrm08.institutional_reporting.consume', 'CADM_06')
            AND (hrm.hrm08_jwt_college_id() IS NULL OR college_id = hrm.hrm08_jwt_college_id())
          )
       ))
  )
);

DROP POLICY IF EXISTS p_analytics_dept_agg_write ON hrm.analytics_dept_aggregates;
CREATE POLICY p_analytics_dept_agg_write ON hrm.analytics_dept_aggregates FOR ALL TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (hrm.hrm08_is_service_client() OR hrm.hrm08_is_hr_manager())
)
WITH CHECK (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (hrm.hrm08_is_service_client() OR hrm.hrm08_is_hr_manager())
);

-- (6) hrm.analytics_self_summaries RLS — own employee_id ONLY
DROP POLICY IF EXISTS p_analytics_self_sel ON hrm.analytics_self_summaries;
CREATE POLICY p_analytics_self_sel ON hrm.analytics_self_summaries FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (
    (hrm.hrm08_current_employee_id() IS NOT NULL AND employee_id = hrm.hrm08_current_employee_id())
    OR hrm.hrm08_is_service_client()
  )
);

DROP POLICY IF EXISTS p_analytics_self_write ON hrm.analytics_self_summaries;
CREATE POLICY p_analytics_self_write ON hrm.analytics_self_summaries FOR ALL TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (hrm.hrm08_is_service_client() OR hrm.hrm08_is_hr_manager())
)
WITH CHECK (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (hrm.hrm08_is_service_client() OR hrm.hrm08_is_hr_manager())
);

-- (7) hrm.analytics_report_definitions RLS
DROP POLICY IF EXISTS p_analytics_rep_def_sel ON hrm.analytics_report_definitions;
CREATE POLICY p_analytics_rep_def_sel ON hrm.analytics_report_definitions FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (
    hrm.hrm08_is_hr_staff() OR hrm.hrm08_is_principal() OR hrm.hrm08_is_college_admin()
    OR hrm.hrm08_is_hod() OR hrm.hrm08_is_report_user() OR hrm.hrm08_is_auditor()
    OR hrm.hrm08_is_service_client()
  )
);

DROP POLICY IF EXISTS p_analytics_rep_def_ins ON hrm.analytics_report_definitions;
CREATE POLICY p_analytics_rep_def_ins ON hrm.analytics_report_definitions FOR INSERT TO authenticated
WITH CHECK (tenant_id = hrm.hrm08_jwt_tenant_id() AND hrm.hrm08_is_hr_manager());

DROP POLICY IF EXISTS p_analytics_rep_def_upd ON hrm.analytics_report_definitions;
CREATE POLICY p_analytics_rep_def_upd ON hrm.analytics_report_definitions FOR UPDATE TO authenticated
USING (tenant_id = hrm.hrm08_jwt_tenant_id() AND (hrm.hrm08_is_hr_manager() OR hrm.hrm08_is_institution_principal()))
WITH CHECK (tenant_id = hrm.hrm08_jwt_tenant_id() AND (hrm.hrm08_is_hr_manager() OR hrm.hrm08_is_institution_principal()));

-- (8) hrm.analytics_scheduled_reports RLS
DROP POLICY IF EXISTS p_analytics_sched_sel ON hrm.analytics_scheduled_reports;
CREATE POLICY p_analytics_sched_sel ON hrm.analytics_scheduled_reports FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (hrm.hrm08_is_hr_manager() OR hrm.hrm08_is_principal() OR hrm.hrm08_is_auditor() OR hrm.hrm08_is_service_client())
);

DROP POLICY IF EXISTS p_analytics_sched_mut ON hrm.analytics_scheduled_reports;
CREATE POLICY p_analytics_sched_mut ON hrm.analytics_scheduled_reports FOR ALL TO authenticated
USING (tenant_id = hrm.hrm08_jwt_tenant_id() AND (hrm.hrm08_is_hr_manager() OR hrm.hrm08_is_service_client()))
WITH CHECK (tenant_id = hrm.hrm08_jwt_tenant_id() AND (hrm.hrm08_is_hr_manager() OR hrm.hrm08_is_service_client()));

-- (9) hrm.analytics_export_jobs RLS
DROP POLICY IF EXISTS p_analytics_exp_job_sel ON hrm.analytics_export_jobs;
CREATE POLICY p_analytics_exp_job_sel ON hrm.analytics_export_jobs FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (
    requester_id = hrm.hrm08_jwt_sub()
    OR hrm.hrm08_is_hr_manager()
    OR hrm.hrm08_is_institution_principal()
    OR (hrm.hrm08_is_principal() AND hrm.hrm08_jwt_college_id() IS NOT NULL AND college_id = hrm.hrm08_jwt_college_id())
    OR hrm.hrm08_is_auditor()
    OR hrm.hrm08_is_service_client()
  )
);

DROP POLICY IF EXISTS p_analytics_exp_job_ins ON hrm.analytics_export_jobs;
CREATE POLICY p_analytics_exp_job_ins ON hrm.analytics_export_jobs FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND NOT hrm.hrm08_is_auditor()
  AND (
    requester_id = hrm.hrm08_jwt_sub()
    OR hrm.hrm08_is_service_client()
  )
  AND (
    hrm.hrm08_is_hr_staff() OR hrm.hrm08_is_principal()
    OR hrm.hrm08_is_college_admin() OR hrm.hrm08_is_hod()
    OR hrm.hrm08_is_report_user() OR hrm.hrm08_is_service_client()
  )
);

DROP POLICY IF EXISTS p_analytics_exp_job_upd ON hrm.analytics_export_jobs;
CREATE POLICY p_analytics_exp_job_upd ON hrm.analytics_export_jobs FOR UPDATE TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND NOT hrm.hrm08_is_auditor()
  AND (
    requester_id = hrm.hrm08_jwt_sub()
    OR hrm.hrm08_is_hr_manager()
    OR hrm.hrm08_is_institution_principal()
    OR (hrm.hrm08_is_principal() AND hrm.hrm08_jwt_college_id() IS NOT NULL AND college_id = hrm.hrm08_jwt_college_id())
    OR hrm.hrm08_is_service_client()
  )
)
WITH CHECK (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND NOT hrm.hrm08_is_auditor()
);

-- (10) hrm.analytics_sync_runs RLS
DROP POLICY IF EXISTS p_analytics_sync_sel ON hrm.analytics_sync_runs;
CREATE POLICY p_analytics_sync_sel ON hrm.analytics_sync_runs FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (
    hrm.hrm08_is_hr_staff() OR hrm.hrm08_is_principal() OR hrm.hrm08_is_college_admin()
    OR hrm.hrm08_is_hod() OR hrm.hrm08_is_report_user() OR hrm.hrm08_is_auditor()
    OR hrm.hrm08_is_service_client()
  )
);

DROP POLICY IF EXISTS p_analytics_sync_mut ON hrm.analytics_sync_runs;
CREATE POLICY p_analytics_sync_mut ON hrm.analytics_sync_runs FOR ALL TO authenticated
USING (tenant_id = hrm.hrm08_jwt_tenant_id() AND (hrm.hrm08_is_hr_manager() OR hrm.hrm08_is_service_client()))
WITH CHECK (tenant_id = hrm.hrm08_jwt_tenant_id() AND (hrm.hrm08_is_hr_manager() OR hrm.hrm08_is_service_client()));

-- (11) hrm.analytics_intelligence_projections RLS — per-client INTELLIGENCE scope only (zero CADM_06)
DROP POLICY IF EXISTS p_analytics_intel_sel ON hrm.analytics_intelligence_projections;
CREATE POLICY p_analytics_intel_sel ON hrm.analytics_intelligence_projections FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (
    hrm.hrm08_is_hr_manager()
    OR hrm.hrm08_has_client_grant('hrm08.intelligence.consume', 'INTELLIGENCE')
    OR (hrm.hrm08_is_service_client() AND hrm.hrm08_jwt_client_scope() = 'SYNC_SCHEDULER')
  )
);

DROP POLICY IF EXISTS p_analytics_intel_write ON hrm.analytics_intelligence_projections;
CREATE POLICY p_analytics_intel_write ON hrm.analytics_intelligence_projections FOR ALL TO authenticated
USING (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (hrm.hrm08_is_hr_manager() OR (hrm.hrm08_is_service_client() AND hrm.hrm08_jwt_client_scope() = 'SYNC_SCHEDULER'))
)
WITH CHECK (
  tenant_id = hrm.hrm08_jwt_tenant_id()
  AND (hrm.hrm08_is_hr_manager() OR (hrm.hrm08_is_service_client() AND hrm.hrm08_jwt_client_scope() = 'SYNC_SCHEDULER'))
);

-- Lock down EXECUTE privileges on all HRM-08 helper functions (REVOKE PUBLIC; GRANT authenticated)
REVOKE ALL ON FUNCTION hrm.hrm08_jwt_claims() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_jwt_role() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_jwt_sub() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_jwt_tenant_id() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_jwt_college_id() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_jwt_department_id() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_jwt_client_scope() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_current_employee_id() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_is_service_client() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_is_hr_manager() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_is_hr_staff() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_is_principal() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_is_institution_principal() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_is_college_admin() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_is_hod() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_is_report_user() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_is_auditor() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm08_has_client_grant(text, text) FROM PUBLIC;

GRANT EXECUTE ON FUNCTION hrm.hrm08_jwt_claims() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_jwt_role() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_jwt_sub() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_jwt_tenant_id() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_jwt_college_id() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_jwt_department_id() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_jwt_client_scope() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_current_employee_id() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_is_service_client() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_is_hr_manager() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_is_hr_staff() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_is_principal() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_is_institution_principal() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_is_college_admin() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_is_hod() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_is_report_user() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_is_auditor() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm08_has_client_grant(text, text) TO authenticated;

-- ----------------------------------------------------------------------------
-- 14. Flagged Placeholder Default Seeds for Active DEV Tenants
--     Zero hard-coded policy numbers in Java; R17 may tune via API.
-- ----------------------------------------------------------------------------
INSERT INTO hrm.analytics_policies (
  tenant_id, k_anonymity_min_cohort, exit_reason_l_min, exit_reason_max_share_pct,
  ay_start_mmdd, ay_end_mmdd, fy_start_mmdd, fy_end_mmdd,
  snapshot_refresh_cadence, stale_data_threshold_hours,
  export_retention_ttl_days, a4_export_retention_ttl_days, a4_dual_approval_row_threshold,
  export_row_cap, export_timeout_seconds, dashboard_page_cap, max_date_span_months,
  max_query_dimensions, excluded_leave_type_codes, is_placeholder_default
)
SELECT
  t.id, 5, 2, 90,
  '06-01', '05-31', '04-01', '03-31',
  'NIGHTLY', 36,
  7, 1, NULL,
  50000, 120, 100, 24,
  3, '["LWP","LOP","OD","DUTY","MATERNITY","PATERNITY","STUDY","SABBATICAL"]'::jsonb, true
FROM core.tenants t
WHERE t.deleted_at IS NULL
ON CONFLICT (tenant_id) DO NOTHING;

-- Baseline Managed Purpose Codes (US-048, US-049)
INSERT INTO hrm.analytics_purpose_codes (tenant_id, code, label, category, requires_dual_approval)
SELECT t.id, v.code, v.label, v.category, v.requires_dual_approval
FROM core.tenants t
CROSS JOIN (VALUES
  ('STATUTORY_AISHE',      'AISHE Annual Higher Education Survey Filing',    'STATUTORY_FILING',     true),
  ('STATUTORY_NIRF',       'NIRF National Ranking Faculty Data Filing',      'STATUTORY_FILING',     true),
  ('STATUTORY_NAAC',       'NAAC Accreditation Criterion 2/6 Filing',        'STATUTORY_FILING',     true),
  ('STATUTORY_PF_ESI_PT',  'EPF / ESIC / Professional Tax Statutory Filing', 'STATUTORY_FILING',     true),
  ('REGULATORY_AUDIT',     'External Statutory / Regulatory Audit Request',  'REGULATORY_AUDIT',     true),
  ('EXECUTIVE_GOVERNANCE', 'Board / Trust Executive Governance Review',      'EXECUTIVE_GOVERNANCE', true)
) AS v(code, label, category, requires_dual_approval)
WHERE t.deleted_at IS NULL
ON CONFLICT (tenant_id, code) DO NOTHING;

-- All 14 Canonical Appendix A KPI Definitions (US-007, US-045)
INSERT INTO hrm.analytics_kpi_definitions (
  tenant_id, kpi_code, formula_version, name, description, domain_source,
  sensitivity_tier, formula_expression, unit, period_calendar
)
SELECT t.id, v.kpi_code, 1, v.name, v.description, v.domain_source, v.tier, v.formula, v.unit, v.cal
FROM core.tenants t
CROSS JOIN (VALUES
  ('HEADCOUNT_ACTIVE',         'Active Workforce Headcount',           'Active employees as of period date (HRM-01)',                              'HRM-01', 'A1', 'COUNT(active_employees)',                            'COUNT',         'AY'),
  ('CADRE_RATIO',              'Teaching vs Non-Teaching Cadre Ratio', 'Ratio of teaching faculty to non-teaching staff (HRM-01)',                 'HRM-01', 'A1', 'teaching_count / NULLIF(non_teaching_count, 0)',     'RATIO',         'AY'),
  ('GENDER_DIVERSITY_PCT',     'Workforce Gender Diversity %',         'k-anonymized gender representation % across active staff (HRM-01)',        'HRM-01', 'A1', '(cohort_gender_count / total_active_count) * 100',   'PERCENT',       'AY'),
  ('ATTENDANCE_COMPLIANCE_PCT','Attendance Compliance %',              'Present working days / scheduled working days (HRM-03)',                   'HRM-03', 'A1', '(present_days / scheduled_days) * 100',              'PERCENT',       'AY'),
  ('ABSENTEEISM_RATE_PCT',     'Workforce Absenteeism Rate %',         'Unplanned absence days / scheduled working days (HRM-03)',                 'HRM-03', 'A2', '(unplanned_absent_days / scheduled_days) * 100',     'PERCENT',       'AY'),
  ('LEAVE_UTILIZATION_PCT',    'Accruing Leave Utilization %',         'Utilized / entitled days excluding non-accruing leave types (HRM-02)',     'HRM-02', 'A2', '(accruing_used / accruing_entitled) * 100',          'PERCENT',       'AY'),
  ('APPRAISAL_COMPLETION_PCT', 'Appraisal Completion %',               'Completed appraisals / eligible staff (R08 own-dept A2; 0 R29; HRM-04)',   'HRM-04', 'A2', '(completed_appraisals / eligible_employees) * 100',  'PERCENT',       'AY'),
  ('APPRAISAL_RATING_DIST',    'Appraisal Rating Distribution',        'k-anonymized rating band distribution (R08 own-dept A2; 0 R29; HRM-04)',   'HRM-04', 'A2', 'DIST(rating_band, k>=5)',                            'PERCENT',       'AY'),
  ('COMPENSATION_COST_BAND',   'Compensation Cost Band Distribution',  'Anonymized CTC band distribution (A3 sensitive; HRM-05)',                  'HRM-05', 'A3', 'DIST(compensation_band, k>=5)',                      'CURRENCY_BAND', 'FY'),
  ('TIME_TO_HIRE_DAYS',        'Average Time to Hire (Days)',          'Mean days from requisition approval to offer acceptance (HRM-06)',         'HRM-06', 'A1', 'AVG(offer_accepted_date - req_approved_date)',       'DAYS',          'FY'),
  ('OFFER_ACCEPTANCE_PCT',     'Offer Acceptance Rate %',              'Accepted offers / extended offers (HRM-06)',                               'HRM-06', 'A1', '(accepted_offers / extended_offers) * 100',          'PERCENT',       'FY'),
  ('ATTRITION_RATE_ANNUAL',    'Annualized Attrition Rate %',          'Exits / avg headcount (overall=A1 per OD-16; dept=A3; HRM-07)',            'HRM-07', 'A1', '(exits / avg_active_headcount) * 100',               'PERCENT',       'AY'),
  ('EXIT_REASON_DIST',         'Exit Reason Category Distribution',    'l-diverse exit reason distribution (l>=2, max<90%, A3; HRM-07)',           'HRM-07', 'A3', 'DIST(exit_reason_category, k>=5, l>=2, max<90%)',    'PERCENT',       'AY'),
  ('TRAINING_COMPLETION_PCT',  'Training Completion %',                'HRM-09 training completion (graceful UNAVAILABLE until deployed)',         'HRM-09', 'A1', '(completed_trainings / assigned_trainings) * 100',   'PERCENT',       'AY')
) AS v(kpi_code, name, description, domain_source, tier, formula, unit, cal)
WHERE t.deleted_at IS NULL
ON CONFLICT (tenant_id, kpi_code, formula_version) DO NOTHING;

-- Baseline Allowlisted Statutory & Operational Report Definitions (US-009, US-024)
INSERT INTO hrm.analytics_report_definitions (
  tenant_id, report_code, name, category, sensitivity_tier,
  allowed_roles, allowed_fields, allowed_dimensions,
  requires_purpose_code, always_dual_approval
)
SELECT t.id, v.code, v.name, v.cat, v.tier, v.roles::jsonb, v.fields::jsonb, v.dims::jsonb, v.req_p, v.dual
FROM core.tenants t
CROSS JOIN (VALUES
  ('STATUTORY_AISHE_FACULTY',     'AISHE Faculty Roster & Qualification Pack', 'STATUTORY',   'A4', '["HR_MANAGER","HR_OFFICER","PRINCIPAL"]', '["employeeNo","displayName","designation","highestQualification","gender","cadre","department","joinDate"]', '["collegeId","departmentId","cadre","gender"]', true, true),
  ('STATUTORY_NIRF_FACULTY',      'NIRF Faculty Profile & Experience Pack',    'STATUTORY',   'A4', '["HR_MANAGER","HR_OFFICER","PRINCIPAL"]', '["employeeNo","displayName","designation","highestQualification","experienceYears","department","joinDate"]', '["collegeId","departmentId","cadre"]', true, true),
  ('STATUTORY_NAAC_CRITERION_2_6','NAAC Criterion 2 & 6 Staff Quality Pack',   'STATUTORY',   'A4', '["HR_MANAGER","HR_OFFICER","PRINCIPAL"]', '["employeeNo","displayName","designation","highestQualification","department","status","joinDate"]', '["collegeId","departmentId","cadre"]', true, true),
  ('STATUTORY_PF_ESI_PT_SUMMARY', 'PF / ESI / PT Statutory Wage Summary',      'STATUTORY',   'A4', '["HR_MANAGER"]',                          '["employeeNo","displayName","epfApplicable","esiApplicable","ptStateCode","wageBand","department"]', '["collegeId","departmentId"]', true, true),
  ('OPERATIONAL_WORKFORCE_KPI',   'Operational Workforce KPI Summary',         'OPERATIONAL', 'A1', '["HR_MANAGER","HR_OFFICER","PRINCIPAL","COLLEGE_ADMIN","HOD","REPORT_USER"]', '["periodKey","kpiCode","scopeLevel","cohortSize","metricValue","suppressionStatus"]', '["collegeId","campusId","departmentId","cadre"]', false, false),
  ('EXECUTIVE_HR_SCORECARD',      'Executive HR Scorecard (A1-A3)',            'EXECUTIVE',   'A3', '["HR_MANAGER","HR_OFFICER","PRINCIPAL"]', '["periodKey","kpiCode","scopeLevel","cohortSize","metricValue","suppressionStatus"]', '["collegeId","campusId","departmentId","cadre"]', false, false)
) AS v(code, name, cat, tier, roles, fields, dims, req_p, dual)
WHERE t.deleted_at IS NULL
ON CONFLICT (tenant_id, report_code) DO NOTHING;

COMMIT;
