-- ============================================================================
-- Migration: 20261213180000_hrm07_foundation_schema_and_force_rls.sql
-- Service:   HRM-07 Exit Management Service (:8121, /api/v1/hrm/07/*)
-- Baseline:  Blueprint V1.1.1 + Prompt 1 RBAC Amendment (CXS-RBAC-AMD-HRM07-01)
--            + Owner Step 0 Locked Decisions (APPROVED STEP 0, 2026-12-13)
-- Target:    DEV Supabase PostgreSQL (azulbaxszsqxymqmlwfe) ONLY.
-- Scope:
--   0. Additive column hrm.employees.expected_exit_date (Option A: zero status
--      CHECK change; ON_NOTICE->NOTICE_PERIOD, SEPARATED/TERMINATED->EXITED).
--   1. Null-safe JWT + SECURITY DEFINER RLS/delegation helpers with pinned
--      SET search_path = hrm, core, iam, pg_temp (fail closed on absent claims).
--   2. All 13 hrm.exit_* tables (100% ENABLE + FORCE ROW LEVEL SECURITY).
--      - IT_ASSETS mapped directly to IT_MANAGER (R41); IAM_OPERATOR (R38)
--        explicitly prohibited by CHECK constraint.
--      - Static R06/R07/R31 bindings gated by active hrm.exit_approval_delegations.
--      - Closer SoD (closer != subject, approver, fallback_attestor) enforced in DB.
--   3. BEFORE UPDATE OR DELETE append-only triggers (SQLState 42501) on:
--      - hrm.exit_stage_history
--      - hrm.exit_closure_snapshots
--      - hrm.exit_post_closure_addenda
--   4. Narrow SECURITY DEFINER public verify-letter lookup (tier E1 only).
--   5. Flagged UNCONFIRMED_PLACEHOLDER default policy & 6-unit clearance seeds
--      for active DEV tenants (zero hard-coded policy numbers in Java).
-- ============================================================================

BEGIN;

-- ----------------------------------------------------------------------------
-- 0. Additive HRM-01 Column (Owner Decision #1 / #4: Option A)
--    No change to hrm.employees.ck_employees_status (NOTICE_PERIOD/EXITED/RETIRED/DECEASED reused).
-- ----------------------------------------------------------------------------
ALTER TABLE hrm.employees
  ADD COLUMN IF NOT EXISTS expected_exit_date date;

COMMENT ON COLUMN hrm.employees.expected_exit_date IS
  'HRM-07 additive expected last working day while employee is in NOTICE_PERIOD (Blueprint V1.1.1 §7, Step 0 Option A).';

-- ----------------------------------------------------------------------------
-- 1. Null-Safe JWT & SECURITY DEFINER RLS Helpers
--    All SECURITY DEFINER functions pin SET search_path = hrm, core, iam, pg_temp
--    and fail closed (NULL / '' / false) when request.jwt.claims is absent.
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION hrm.hrm07_jwt_claims()
RETURNS jsonb
LANGUAGE sql
STABLE
AS $$
  SELECT CASE
    WHEN NULLIF(current_setting('request.jwt.claims', true), '') IS NULL THEN NULL::jsonb
    ELSE NULLIF(current_setting('request.jwt.claims', true), '')::jsonb
  END;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm07_jwt_role()
RETURNS text
LANGUAGE sql
STABLE
AS $$
  SELECT UPPER(COALESCE(
    NULLIF(hrm.hrm07_jwt_claims() ->> 'user_role', ''),
    NULLIF(hrm.hrm07_jwt_claims() ->> 'role_code', ''),
    NULLIF(hrm.hrm07_jwt_claims() -> 'app_metadata' ->> 'role', ''),
    NULLIF(hrm.hrm07_jwt_claims() ->> 'app_role', ''),
    CASE
      WHEN UPPER(COALESCE(NULLIF(hrm.hrm07_jwt_claims() ->> 'role', ''), '')) NOT IN ('', 'AUTHENTICATED', 'ANON', 'SERVICE_ROLE')
      THEN UPPER(hrm.hrm07_jwt_claims() ->> 'role')
      ELSE ''
    END,
    ''
  ));
$$;

CREATE OR REPLACE FUNCTION hrm.hrm07_jwt_sub()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
  SELECT COALESCE(
    auth.uid(),
    CASE
      WHEN NULLIF(hrm.hrm07_jwt_claims() ->> 'sub', '') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
      THEN (hrm.hrm07_jwt_claims() ->> 'sub')::uuid
      ELSE NULL
    END
  );
$$;

CREATE OR REPLACE FUNCTION hrm.hrm07_jwt_tenant_id()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
  SELECT COALESCE(
    core.current_tenant_id(),
    CASE
      WHEN NULLIF(hrm.hrm07_jwt_claims() ->> 'tenant_id', '') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
      THEN (hrm.hrm07_jwt_claims() ->> 'tenant_id')::uuid
      ELSE NULL
    END
  );
$$;

CREATE OR REPLACE FUNCTION hrm.hrm07_jwt_college_id()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
  SELECT CASE
    WHEN COALESCE(
      NULLIF(hrm.hrm07_jwt_claims() ->> 'college_id', ''),
      NULLIF(hrm.hrm07_jwt_claims() -> 'app_metadata' ->> 'college_id', ''),
      NULLIF(hrm.hrm07_jwt_claims() ->> 'campus_id', '')
    ) ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
    THEN COALESCE(
      NULLIF(hrm.hrm07_jwt_claims() ->> 'college_id', ''),
      NULLIF(hrm.hrm07_jwt_claims() -> 'app_metadata' ->> 'college_id', ''),
      NULLIF(hrm.hrm07_jwt_claims() ->> 'campus_id', '')
    )::uuid
    ELSE NULL
  END;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm07_jwt_department_id()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
  SELECT CASE
    WHEN COALESCE(
      NULLIF(hrm.hrm07_jwt_claims() ->> 'department_id', ''),
      NULLIF(hrm.hrm07_jwt_claims() -> 'app_metadata' ->> 'department_id', '')
    ) ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
    THEN COALESCE(
      NULLIF(hrm.hrm07_jwt_claims() ->> 'department_id', ''),
      NULLIF(hrm.hrm07_jwt_claims() -> 'app_metadata' ->> 'department_id', '')
    )::uuid
    ELSE NULL
  END;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm07_current_employee_id()
RETURNS uuid
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = hrm, core, iam, pg_temp
AS $$
  SELECT CASE
    WHEN hrm.hrm07_jwt_claims() IS NULL THEN NULL::uuid
    WHEN NULLIF(hrm.hrm07_jwt_claims() ->> 'employee_id', '') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
      THEN (hrm.hrm07_jwt_claims() ->> 'employee_id')::uuid
    ELSE core.current_employee_id()
  END;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm07_is_unit_signatory(p_role text, p_unit_code text, p_owning_role text)
RETURNS boolean
LANGUAGE sql
IMMUTABLE
AS $$
  SELECT CASE
    WHEN COALESCE(p_role, '') = '' OR UPPER(p_role) IN ('IAM_OPERATOR', 'R38') THEN false
    WHEN UPPER(p_unit_code) = 'ACADEMIC_DEPT' AND UPPER(p_role) IN ('HOD', 'R08') THEN true
    WHEN UPPER(p_unit_code) = 'LIBRARY'       AND UPPER(p_role) IN ('LIBRARIAN', 'R21') THEN true
    WHEN UPPER(p_unit_code) = 'HOSTEL'        AND UPPER(p_role) IN ('HOSTEL_WARDEN', 'R22') THEN true
    WHEN UPPER(p_unit_code) = 'FACILITIES'    AND UPPER(p_role) IN ('FACILITY_MANAGER', 'R24') THEN true
    WHEN UPPER(p_unit_code) = 'IT_ASSETS'     AND UPPER(p_role) IN ('IT_MANAGER', 'R41') THEN true
    WHEN UPPER(p_unit_code) = 'FINANCE'       AND UPPER(p_role) IN ('FINANCE_MANAGER', 'R15', 'ACCOUNTANT', 'R16') THEN true
    WHEN COALESCE(p_owning_role, '') <> ''    AND UPPER(p_role) = UPPER(p_owning_role) THEN true
    ELSE false
  END;
$$;

-- ----------------------------------------------------------------------------
-- 2. All 13 hrm.exit_* Tables
-- ----------------------------------------------------------------------------

-- 2.1 hrm.exit_policies (Tenant-configurable policy; zero hard-coded policy numbers in Java)
CREATE TABLE IF NOT EXISTS hrm.exit_policies (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  version_no integer NOT NULL DEFAULT 1 CHECK (version_no >= 1),
  effective_from date NOT NULL DEFAULT CURRENT_DATE,
  effective_to date,
  cadre_notice_days_json jsonb NOT NULL DEFAULT '{"TEACHING":90,"NON_TEACHING":60,"ADMIN":60,"SUPPORT":30,"PROBATION":15}'::jsonb,
  notice_clock_start_mode text NOT NULL DEFAULT 'DAY_AFTER_SUBMISSION'
    CHECK (notice_clock_start_mode IN ('DAY_AFTER_SUBMISSION', 'DAY_AFTER_ACCEPTANCE')),
  timezone_id text NOT NULL DEFAULT 'Asia/Kolkata' CHECK (timezone_id = 'Asia/Kolkata'),
  leave_extends_lwd boolean NOT NULL DEFAULT false,
  withdrawal_cutoff_days integer NOT NULL DEFAULT 3 CHECK (withdrawal_cutoff_days >= 0),
  approver_sla_working_days integer NOT NULL DEFAULT 5 CHECK (approver_sla_working_days >= 1),
  clearance_reminder_offsets_json jsonb NOT NULL DEFAULT '[14,7,3]'::jsonb,
  revocation_hour_ist smallint NOT NULL DEFAULT 18 CHECK (revocation_hour_ist BETWEEN 0 AND 23),
  revocation_unacked_alert_hours integer NOT NULL DEFAULT 2 CHECK (revocation_unacked_alert_hours >= 1),
  fallback_grace_days_after_lwd integer NOT NULL DEFAULT 2 CHECK (fallback_grace_days_after_lwd >= 0),
  allow_r17_death_in_service_confirm boolean NOT NULL DEFAULT true,
  working_day_calendar_mode text NOT NULL DEFAULT 'MON_SAT_CONFIGURABLE'
    CHECK (working_day_calendar_mode IN ('MON_FRI_CONFIGURABLE', 'MON_SAT_CONFIGURABLE', 'HOLIDAY_CALENDAR_TABLE')),
  weekly_off_days_json jsonb NOT NULL DEFAULT '["SUNDAY"]'::jsonb,
  is_unconfirmed_placeholder boolean NOT NULL DEFAULT true,
  placeholder_flags_json jsonb NOT NULL DEFAULT '{"OD-01":"UNCONFIRMED_PLACEHOLDER","OD-02":"UNCONFIRMED_PLACEHOLDER","OD-10":"UNCONFIRMED_PLACEHOLDER","OD-14":"UNCONFIRMED_PLACEHOLDER"}'::jsonb,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUPERSEDED', 'INACTIVE')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, version_no),
  CONSTRAINT chk_exit_pol_window CHECK (effective_to IS NULL OR effective_to >= effective_from)
);

-- 2.2 hrm.exit_clearance_units (Data-driven clearance units; IT_ASSETS -> R41 IT_MANAGER; zero R38)
CREATE TABLE IF NOT EXISTS hrm.exit_clearance_units (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  unit_code text NOT NULL,
  unit_name text NOT NULL,
  owning_role_code text NOT NULL,
  owning_role_id text NOT NULL,
  secondary_role_code text,
  scope_level text NOT NULL CHECK (scope_level IN ('CAMPUS', 'DEPT')),
  applicability_rule_json jsonb NOT NULL DEFAULT '{"allCadres":true}'::jsonb,
  is_mandatory boolean NOT NULL DEFAULT true,
  display_order integer NOT NULL DEFAULT 10,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, unit_code),
  CONSTRAINT chk_exit_unit_no_r38 CHECK (
    UPPER(owning_role_code) NOT IN ('IAM_OPERATOR', 'R38')
    AND UPPER(owning_role_id) <> 'R38'
    AND (secondary_role_code IS NULL OR UPPER(secondary_role_code) NOT IN ('IAM_OPERATOR', 'R38'))
  )
);

-- 2.3 hrm.exit_templates (Interview schemas, letter templates, cadre applicability, reason codes)
CREATE TABLE IF NOT EXISTS hrm.exit_templates (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  template_type text NOT NULL CHECK (template_type IN (
    'EXIT_INTERVIEW_SCHEMA',
    'LETTER_RELIEVING',
    'LETTER_EXPERIENCE',
    'LETTER_TERMINATION_NOTICE',
    'LETTER_ABSCONDING_NOTICE',
    'LETTER_SERVICE_STATUTORY_CERTIFICATE',
    'CADRE_APPLICABILITY',
    'ATTRITION_REASON_CATALOGUE'
  )),
  code text NOT NULL,
  name text NOT NULL,
  separation_types_json jsonb NOT NULL DEFAULT '[]'::jsonb,
  version_no integer NOT NULL DEFAULT 1 CHECK (version_no >= 1),
  schema_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, template_type, code, version_no)
);

-- 2.4 hrm.exit_cases (14-state separation header, 10 separation types, OTP hash, delivery/token tracking)
CREATE TABLE IF NOT EXISTS hrm.exit_cases (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  case_number text NOT NULL,
  employee_id uuid NOT NULL,
  employee_user_id uuid,
  employee_no text,
  college_id uuid NOT NULL,
  department_id uuid,
  staff_category text NOT NULL DEFAULT 'NON_TEACHING',
  date_of_joining date,
  separation_type text NOT NULL CHECK (separation_type IN (
    'RESIGNATION',
    'RETIREMENT',
    'EARLY_RETIREMENT',
    'CONTRACT_END',
    'PROBATION_NON_CONFIRMATION',
    'MUTUAL_SEPARATION',
    'DEPUTATION_END',
    'TERMINATION',
    'ABSCONDING',
    'DEATH_IN_SERVICE'
  )),
  initiation_channel text NOT NULL CHECK (initiation_channel IN ('SELF_SERVICE', 'HR_ON_BEHALF_PAPER', 'HR_INITIATED', 'PRINCIPAL_INITIATED')),
  initiator_user_id uuid NOT NULL,
  initiator_role text NOT NULL,
  status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN (
    'DRAFT',
    'SUBMITTED',
    'HOD_REVIEWED',
    'PENDING_PRINCIPAL_APPROVAL',
    'APPROVED_ON_NOTICE',
    'WITHDRAWAL_REQUESTED',
    'CLEARANCE_IN_PROGRESS',
    'READY_FOR_CLOSURE',
    'CLOSURE_PARTIAL_FAILED',
    'CLOSED_SEPARATED',
    'WITHDRAWN',
    'REJECTED',
    'CANCELLED',
    'REVERSED'
  )),
  prior_active_state text CHECK (prior_active_state IS NULL OR prior_active_state IN ('APPROVED_ON_NOTICE', 'CLEARANCE_IN_PROGRESS')),
  rehire_eligible text NOT NULL DEFAULT 'YES' CHECK (rehire_eligible IN ('YES', 'NO', 'CONDITIONAL')),
  reason_code text,
  reason_summary text,
  resignation_letter_doc_ref uuid,
  due_process_doc_ref uuid,
  due_process_doc_date date,
  hrm03_absence_ref text,
  personal_contact_email text,
  personal_email_otp_hash text,
  personal_email_otp_expires_at timestamptz,
  personal_email_otp_verified boolean NOT NULL DEFAULT false,
  nominee_name text,
  nominee_email text,
  nominee_verified_by uuid,
  policy_id uuid,
  policy_notice_days integer NOT NULL DEFAULT 0 CHECK (policy_notice_days >= 0),
  submitted_date_ist date,
  proposed_lwd date,
  standard_lwd date,
  approved_lwd date,
  waived_days integer NOT NULL DEFAULT 0 CHECK (waived_days >= 0),
  buyout_recovery_days integer NOT NULL DEFAULT 0 CHECK (buyout_recovery_days >= 0),
  leave_extension_days integer NOT NULL DEFAULT 0 CHECK (leave_extension_days >= 0),
  hod_reviewed_by uuid,
  hod_reviewed_at timestamptz,
  hod_sla_due_at timestamptz,
  hod_escalated_at timestamptz,
  hod_escalation_reason text,
  approved_by uuid,
  approved_by_role text,
  approved_at timestamptz,
  external_board_ref text,
  external_board_resolution_date date,
  external_board_doc_ref uuid,
  external_approval_recorded_by uuid,
  interview_scheduling_status text NOT NULL DEFAULT 'NOT_SCHEDULED'
    CHECK (interview_scheduling_status IN ('NOT_SCHEDULED', 'SCHEDULED', 'COMPLETED', 'DECLINED')),
  interview_scheduled_at timestamptz,
  interview_scheduled_by uuid,
  revocation_due_at timestamptz,
  revocation_emitted_at timestamptz,
  revocation_acked_at timestamptz,
  revocation_acked_by uuid,
  revocation_unacked_alert_sent_at timestamptz,
  revocation_override_by uuid,
  revocation_override_reason text,
  restore_emitted_at timestamptz,
  restore_acked_at timestamptz,
  restore_acked_by uuid,
  handoff_status text NOT NULL DEFAULT 'NOT_STARTED'
    CHECK (handoff_status IN ('NOT_STARTED', 'IN_PROGRESS', 'PARTIAL_FAILED', 'COMPLETED')),
  hrm01_handoff_status text NOT NULL DEFAULT 'PENDING'
    CHECK (hrm01_handoff_status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
  hrm05_handoff_status text NOT NULL DEFAULT 'PENDING'
    CHECK (hrm05_handoff_status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
  stm06_handoff_status text NOT NULL DEFAULT 'PENDING'
    CHECK (stm06_handoff_status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
  last_handoff_error_code text,
  closure_idempotency_key text,
  letter_token_hash text,
  letter_token_expires_at timestamptz,
  letter_download_count integer NOT NULL DEFAULT 0 CHECK (letter_download_count >= 0),
  letter_max_downloads integer NOT NULL DEFAULT 5 CHECK (letter_max_downloads >= 1),
  letter_reissue_count integer NOT NULL DEFAULT 0 CHECK (letter_reissue_count >= 0),
  closed_at timestamptz,
  closed_by uuid,
  idempotency_key text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, case_number),
  CONSTRAINT fk_exit_case_policy FOREIGN KEY (tenant_id, policy_id) REFERENCES hrm.exit_policies(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT chk_exit_case_due_process CHECK (
    separation_type NOT IN ('TERMINATION', 'ABSCONDING')
    OR status = 'DRAFT'
    OR (due_process_doc_ref IS NOT NULL AND due_process_doc_date IS NOT NULL)
  ),
  CONSTRAINT chk_exit_case_no_self_approve CHECK (
    approved_by IS NULL OR employee_user_id IS NULL OR approved_by <> employee_user_id
  ),
  CONSTRAINT chk_exit_case_no_self_close CHECK (
    closed_by IS NULL OR employee_user_id IS NULL OR closed_by <> employee_user_id
  ),
  CONSTRAINT chk_exit_case_closer_ne_approver CHECK (
    closed_by IS NULL OR approved_by IS NULL OR closed_by <> approved_by
  )
);

-- Prevent duplicate active exit cases per employee within a tenant (409 ACTIVE_EXIT_EXISTS)
CREATE UNIQUE INDEX IF NOT EXISTS uq_exit_cases_one_active_per_employee
  ON hrm.exit_cases (tenant_id, employee_id)
  WHERE status NOT IN ('CLOSED_SEPARATED', 'WITHDRAWN', 'REJECTED', 'CANCELLED', 'REVERSED');

-- 2.5 hrm.exit_stage_history (Append-only trigger-locked transition audit)
CREATE TABLE IF NOT EXISTS hrm.exit_stage_history (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  exit_case_id uuid NOT NULL,
  from_status text,
  to_status text NOT NULL,
  actor_id uuid NOT NULL,
  actor_role text NOT NULL,
  action_code text NOT NULL,
  reason_redacted text,
  correlation_id text,
  changed_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  CONSTRAINT fk_exit_hist_case FOREIGN KEY (tenant_id, exit_case_id) REFERENCES hrm.exit_cases(tenant_id, id) ON DELETE RESTRICT
);

-- 2.6 hrm.exit_approvals (Reviews, approvals, LWD modifications, waivers/buyouts, withdrawals, reversals)
CREATE TABLE IF NOT EXISTS hrm.exit_approvals (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  exit_case_id uuid NOT NULL,
  approval_stage text NOT NULL CHECK (approval_stage IN (
    'HOD_REVIEW',
    'SEPARATION_APPROVAL',
    'LWD_MODIFICATION',
    'WAIVER_BUYOUT',
    'WITHDRAWAL_DECISION',
    'TERMINATION_REVERSAL',
    'DEATH_CONFIRMATION',
    'EXTERNAL_BOARD_RECORD'
  )),
  decision text NOT NULL CHECK (decision IN ('RECOMMENDED', 'APPROVED', 'MODIFIED_LWD', 'REJECTED', 'REVERSED', 'ESCALATED')),
  actor_id uuid NOT NULL,
  actor_role text NOT NULL,
  delegation_id uuid,
  previous_lwd date,
  new_lwd date,
  waived_days integer CHECK (waived_days IS NULL OR waived_days >= 0),
  buyout_recovery_days integer CHECK (buyout_recovery_days IS NULL OR buyout_recovery_days >= 0),
  reason text,
  external_approval_ref text,
  external_resolution_date date,
  external_doc_ref uuid,
  decided_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT fk_exit_appr_case FOREIGN KEY (tenant_id, exit_case_id) REFERENCES hrm.exit_cases(tenant_id, id) ON DELETE RESTRICT
);

-- 2.7 hrm.exit_approval_delegations (R05-only time-bound & ONE_CASE delegations to R06/R31/R07 ONLY)
CREATE TABLE IF NOT EXISTS hrm.exit_approval_delegations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  delegator_user_id uuid NOT NULL,
  delegator_role text NOT NULL CHECK (UPPER(delegator_role) IN ('PRINCIPAL', 'R05')),
  delegate_user_id uuid NOT NULL,
  delegate_role text NOT NULL CHECK (UPPER(delegate_role) IN ('VICE_PRINCIPAL', 'R06', 'REGISTRAR', 'R31', 'DEAN', 'R07')),
  delegation_type text NOT NULL CHECK (delegation_type IN ('TIME_BOUND', 'ONE_CASE')),
  case_id uuid,
  scopes_json jsonb NOT NULL DEFAULT '["CASE_READ","CASE_APPROVE","CLOSURE_EXECUTE"]'::jsonb,
  reason text NOT NULL,
  starts_at timestamptz NOT NULL,
  ends_at timestamptz NOT NULL,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'REVOKED', 'EXPIRED', 'CONSUMED')),
  revoked_at timestamptz,
  revoked_by uuid,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  CONSTRAINT chk_exit_del_window CHECK (ends_at >= starts_at),
  CONSTRAINT chk_exit_del_not_self CHECK (delegate_user_id <> delegator_user_id),
  CONSTRAINT chk_exit_del_one_case CHECK (
    (delegation_type = 'ONE_CASE' AND case_id IS NOT NULL)
    OR (delegation_type = 'TIME_BOUND' AND case_id IS NULL)
  ),
  CONSTRAINT fk_exit_del_case FOREIGN KEY (tenant_id, case_id) REFERENCES hrm.exit_cases(tenant_id, id) ON DELETE RESTRICT
);

-- 2.8 hrm.exit_clearances (Campus/dept/unit-scoped No-Due clearances, 6 statuses incl. VOIDED)
CREATE TABLE IF NOT EXISTS hrm.exit_clearances (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  exit_case_id uuid NOT NULL,
  unit_id uuid,
  unit_code text NOT NULL,
  unit_name text NOT NULL,
  owning_role_code text NOT NULL,
  scope_level text NOT NULL CHECK (scope_level IN ('CAMPUS', 'DEPT')),
  college_id uuid NOT NULL,
  department_id uuid,
  status text NOT NULL DEFAULT 'PENDING' CHECK (status IN (
    'PENDING',
    'NOT_APPLICABLE',
    'DUES_FLAGGED',
    'CLEARED',
    'CLEARED_WITH_RECOVERY',
    'VOIDED'
  )),
  applicability_trace text,
  dues_amount numeric(14,2) CHECK (dues_amount IS NULL OR dues_amount >= 0),
  dues_description text,
  payment_receipt_ref text,
  signed_by uuid,
  signed_by_role text,
  signed_at timestamptz,
  remarks text,
  fallback_attestor_id uuid,
  fallback_attestor_role text,
  fallback_reason text CHECK (fallback_reason IS NULL OR fallback_reason IN (
    'SOLE_SIGNATORY_EXIT',
    'SIGNATORY_ON_LEAVE',
    'POST_VACANT',
    'UNRESPONSIVE_PAST_LWD_GRACE'
  )),
  fallback_at timestamptz,
  recovery_approver_1_id uuid,
  recovery_approver_1_role text,
  recovery_approver_1_at timestamptz,
  recovery_approver_2_id uuid,
  recovery_approver_2_role text,
  recovery_approver_2_at timestamptz,
  reopen_count integer NOT NULL DEFAULT 0 CHECK (reopen_count >= 0),
  last_reopen_reason text,
  reopen_history_json jsonb NOT NULL DEFAULT '[]'::jsonb,
  reminder_t14_sent_at timestamptz,
  reminder_t7_sent_at timestamptz,
  reminder_t3_sent_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, exit_case_id, unit_code),
  CONSTRAINT fk_exit_clr_case FOREIGN KEY (tenant_id, exit_case_id) REFERENCES hrm.exit_cases(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_exit_clr_unit FOREIGN KEY (tenant_id, unit_id) REFERENCES hrm.exit_clearance_units(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT chk_exit_clr_dual_recovery_sod CHECK (
    recovery_approver_2_id IS NULL OR recovery_approver_1_id IS NULL OR recovery_approver_2_id <> recovery_approver_1_id
  )
);

-- 2.9 hrm.exit_handovers (Academic course-ref attestation & KT handover checklist)
CREATE TABLE IF NOT EXISTS hrm.exit_handovers (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  exit_case_id uuid NOT NULL,
  college_id uuid NOT NULL,
  department_id uuid,
  handover_type text NOT NULL CHECK (handover_type IN ('ACADEMIC_COURSE', 'ADMINISTRATIVE_KT', 'ASSET_CREDENTIALS')),
  title text NOT NULL,
  course_ref text,
  description text,
  successor_employee_id uuid,
  successor_employee_ref text,
  status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'SUBMITTED', 'ATTESTED', 'WAIVED')),
  submitted_at timestamptz,
  attested_by uuid,
  attested_by_role text,
  attested_at timestamptz,
  attestation_remarks text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  CONSTRAINT fk_exit_ho_case FOREIGN KEY (tenant_id, exit_case_id) REFERENCES hrm.exit_cases(tenant_id, id) ON DELETE RESTRICT
);

-- 2.10 hrm.exit_interviews (Tier E3 confidential exit interview; strictly isolated by FORCE RLS)
CREATE TABLE IF NOT EXISTS hrm.exit_interviews (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  exit_case_id uuid NOT NULL,
  template_id uuid,
  scheduling_status text NOT NULL DEFAULT 'COMPLETED' CHECK (scheduling_status IN ('SCHEDULED', 'COMPLETED', 'DECLINED')),
  attrition_reason_code text,
  responses_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  escalate_to_board_ombuds boolean NOT NULL DEFAULT false,
  named_conflict_roles text[] NOT NULL DEFAULT '{}'::text[],
  submitted_by uuid NOT NULL,
  submitted_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, exit_case_id),
  CONSTRAINT fk_exit_int_case FOREIGN KEY (tenant_id, exit_case_id) REFERENCES hrm.exit_cases(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_exit_int_tpl FOREIGN KEY (tenant_id, template_id) REFERENCES hrm.exit_templates(tenant_id, id) ON DELETE RESTRICT
);

-- 2.11 hrm.exit_settlement_inputs (Raw FnF inputs for HRM-05; ZERO gratuity eligibility/math)
CREATE TABLE IF NOT EXISTS hrm.exit_settlement_inputs (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  exit_case_id uuid NOT NULL,
  employee_id uuid NOT NULL,
  join_date date,
  approved_lwd date NOT NULL,
  waived_days integer NOT NULL DEFAULT 0 CHECK (waived_days >= 0),
  buyout_recovery_days integer NOT NULL DEFAULT 0 CHECK (buyout_recovery_days >= 0),
  approved_recoveries_json jsonb NOT NULL DEFAULT '[]'::jsonb,
  hrm02_leave_ref text,
  hrm02_leave_summary_json jsonb DEFAULT '{}'::jsonb,
  hrm03_attendance_ref text,
  hrm03_attendance_summary_json jsonb DEFAULT '{}'::jsonb,
  provisional_status text NOT NULL DEFAULT 'NOT_SENT' CHECK (provisional_status IN ('NOT_SENT', 'SENT', 'UPDATED', 'CANCELLED')),
  provisional_sent_at timestamptz,
  provisional_cancelled_at timestamptz,
  final_fnf_status text NOT NULL DEFAULT 'NOT_SENT' CHECK (final_fnf_status IN ('NOT_SENT', 'SENT', 'FAILED')),
  final_sent_at timestamptz,
  hrm05_intake_ref text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, exit_case_id),
  CONSTRAINT fk_exit_fnf_case FOREIGN KEY (tenant_id, exit_case_id) REFERENCES hrm.exit_cases(tenant_id, id) ON DELETE RESTRICT
);

-- 2.12 hrm.exit_closure_snapshots (Append-only trigger-locked finalized closure record + DB SoD guards)
CREATE TABLE IF NOT EXISTS hrm.exit_closure_snapshots (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  exit_case_id uuid NOT NULL,
  attempt_no integer NOT NULL DEFAULT 1 CHECK (attempt_no >= 1),
  employee_id uuid NOT NULL,
  employee_user_id uuid,
  employee_no text,
  separation_type text NOT NULL,
  approved_lwd date NOT NULL,
  hrm01_final_status text NOT NULL CHECK (hrm01_final_status IN ('EXITED', 'RETIRED', 'DECEASED')),
  hrm01_exit_reason text,
  clearance_summary_status text NOT NULL,
  letter_type text NOT NULL,
  letter_document_ref uuid,
  verification_code text NOT NULL UNIQUE,
  cadm02_revocation_ack_at timestamptz,
  revocation_override_reason text,
  handoff_status text NOT NULL CHECK (handoff_status IN ('COMPLETED', 'PARTIAL_FAILED')),
  closer_actor_id uuid NOT NULL,
  closer_role text NOT NULL,
  approver_actor_id uuid,
  external_approval_ref text,
  external_approval_recorded_by uuid,
  fallback_attestor_ids uuid[] NOT NULL DEFAULT '{}'::uuid[],
  snapshot_payload_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  closed_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, exit_case_id, attempt_no),
  CONSTRAINT fk_exit_snap_case FOREIGN KEY (tenant_id, exit_case_id) REFERENCES hrm.exit_cases(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT chk_exit_snap_verif_len CHECK (char_length(verification_code) >= 32),
  CONSTRAINT chk_exit_snap_sod_subject CHECK (employee_user_id IS NULL OR closer_actor_id <> employee_user_id),
  CONSTRAINT chk_exit_snap_sod_approver CHECK (approver_actor_id IS NULL OR closer_actor_id <> approver_actor_id),
  CONSTRAINT chk_exit_snap_sod_fallback CHECK (NOT (closer_actor_id = ANY(fallback_attestor_ids)))
);

-- 2.13 hrm.exit_post_closure_addenda (Append-only trigger-locked late-dues addenda; never mutates snapshot)
CREATE TABLE IF NOT EXISTS hrm.exit_post_closure_addenda (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT hrm.hrm07_jwt_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  exit_case_id uuid NOT NULL,
  closure_snapshot_id uuid NOT NULL,
  addendum_no integer NOT NULL DEFAULT 1 CHECK (addendum_no >= 1),
  unit_code text NOT NULL,
  recovery_amount numeric(14,2) NOT NULL CHECK (recovery_amount > 0),
  reason text NOT NULL,
  approver_1_id uuid NOT NULL,
  approver_1_role text NOT NULL,
  approver_2_id uuid NOT NULL,
  approver_2_role text NOT NULL,
  hrm05_addendum_ref text,
  hrm05_dispatched_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT hrm.hrm07_jwt_sub(),
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, exit_case_id, addendum_no),
  CONSTRAINT fk_exit_add_case FOREIGN KEY (tenant_id, exit_case_id) REFERENCES hrm.exit_cases(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_exit_add_snap FOREIGN KEY (tenant_id, closure_snapshot_id) REFERENCES hrm.exit_closure_snapshots(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT chk_exit_add_dual_sod CHECK (approver_2_id <> approver_1_id)
);

-- ----------------------------------------------------------------------------
-- 3. Indexes
-- ----------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_exit_cases_tenant_status_lwd ON hrm.exit_cases (tenant_id, status, approved_lwd);
CREATE INDEX IF NOT EXISTS idx_exit_cases_tenant_college_dept ON hrm.exit_cases (tenant_id, college_id, department_id, status);
CREATE INDEX IF NOT EXISTS idx_exit_cases_employee ON hrm.exit_cases (tenant_id, employee_id);
CREATE INDEX IF NOT EXISTS idx_exit_cases_revocation_due ON hrm.exit_cases (tenant_id, revocation_due_at) WHERE revocation_emitted_at IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_exit_cases_idem ON hrm.exit_cases (tenant_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_exit_hist_case_time ON hrm.exit_stage_history (tenant_id, exit_case_id, changed_at);
CREATE INDEX IF NOT EXISTS idx_exit_appr_case ON hrm.exit_approvals (tenant_id, exit_case_id, decided_at);
CREATE INDEX IF NOT EXISTS idx_exit_del_active ON hrm.exit_approval_delegations (tenant_id, delegate_user_id, status, starts_at, ends_at);
CREATE INDEX IF NOT EXISTS idx_exit_clr_unit_scope ON hrm.exit_clearances (tenant_id, college_id, unit_code, status);
CREATE INDEX IF NOT EXISTS idx_exit_clr_case ON hrm.exit_clearances (tenant_id, exit_case_id);
CREATE INDEX IF NOT EXISTS idx_exit_ho_case ON hrm.exit_handovers (tenant_id, exit_case_id);
CREATE INDEX IF NOT EXISTS idx_exit_int_escalated ON hrm.exit_interviews (tenant_id, escalate_to_board_ombuds);
CREATE INDEX IF NOT EXISTS idx_exit_snap_case ON hrm.exit_closure_snapshots (tenant_id, exit_case_id);
CREATE INDEX IF NOT EXISTS idx_exit_add_case ON hrm.exit_post_closure_addenda (tenant_id, exit_case_id);

-- ----------------------------------------------------------------------------
-- 4. SECURITY DEFINER Cross-Table RLS & Delegation Helpers (Zero RLS Recursion)
--    Pinned SET search_path = hrm, core, iam, pg_temp; fail closed when claims absent.
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION hrm.hrm07_has_active_delegation(p_tenant_id uuid, p_case_id uuid DEFAULT NULL)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = hrm, core, iam, pg_temp
AS $$
  SELECT CASE
    WHEN hrm.hrm07_jwt_claims() IS NULL
      OR hrm.hrm07_jwt_sub() IS NULL
      OR hrm.hrm07_jwt_tenant_id() IS DISTINCT FROM p_tenant_id
      OR hrm.hrm07_jwt_role() NOT IN ('VICE_PRINCIPAL', 'R06', 'DEAN', 'R07', 'REGISTRAR', 'R31')
    THEN false
    ELSE EXISTS (
      SELECT 1
      FROM hrm.exit_approval_delegations d
      WHERE d.tenant_id = p_tenant_id
        AND d.delegate_user_id = hrm.hrm07_jwt_sub()
        AND d.status = 'ACTIVE'
        AND d.revoked_at IS NULL
        AND now() BETWEEN d.starts_at AND d.ends_at
        AND (
          d.delegation_type = 'TIME_BOUND'
          OR (d.delegation_type = 'ONE_CASE' AND p_case_id IS NOT NULL AND d.case_id = p_case_id)
        )
    )
  END;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm07_is_own_case(p_tenant_id uuid, p_case_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = hrm, core, iam, pg_temp
AS $$
  SELECT CASE
    WHEN hrm.hrm07_jwt_claims() IS NULL
      OR hrm.hrm07_jwt_tenant_id() IS DISTINCT FROM p_tenant_id
    THEN false
    ELSE EXISTS (
      SELECT 1
      FROM hrm.exit_cases c
      WHERE c.tenant_id = p_tenant_id
        AND c.id = p_case_id
        AND (
          (hrm.hrm07_current_employee_id() IS NOT NULL AND c.employee_id = hrm.hrm07_current_employee_id())
          OR (hrm.hrm07_jwt_sub() IS NOT NULL AND c.employee_user_id = hrm.hrm07_jwt_sub())
        )
    )
  END;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm07_case_in_hod_dept(p_tenant_id uuid, p_case_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = hrm, core, iam, pg_temp
AS $$
  SELECT CASE
    WHEN hrm.hrm07_jwt_claims() IS NULL
      OR hrm.hrm07_jwt_tenant_id() IS DISTINCT FROM p_tenant_id
      OR hrm.hrm07_jwt_college_id() IS NULL
      OR hrm.hrm07_jwt_department_id() IS NULL
    THEN false
    ELSE EXISTS (
      SELECT 1
      FROM hrm.exit_cases c
      WHERE c.tenant_id = p_tenant_id
        AND c.id = p_case_id
        AND c.college_id = hrm.hrm07_jwt_college_id()
        AND c.department_id = hrm.hrm07_jwt_department_id()
    )
  END;
$$;

CREATE OR REPLACE FUNCTION hrm.hrm07_case_in_campus(p_tenant_id uuid, p_case_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = hrm, core, iam, pg_temp
AS $$
  SELECT CASE
    WHEN hrm.hrm07_jwt_claims() IS NULL
      OR hrm.hrm07_jwt_tenant_id() IS DISTINCT FROM p_tenant_id
      OR hrm.hrm07_jwt_college_id() IS NULL
    THEN false
    ELSE EXISTS (
      SELECT 1
      FROM hrm.exit_cases c
      WHERE c.tenant_id = p_tenant_id
        AND c.id = p_case_id
        AND c.college_id = hrm.hrm07_jwt_college_id()
    )
  END;
$$;

-- Narrow public E1 letter verification function (US-029; sole unauthenticated exception)
-- Returns strictly tier E1 employment-date validity (zero separation_type / TERMINATED leak)
-- and checks hrm.exit_cases.status = 'CLOSED_SEPARATED' so retried cases verify cleanly.
CREATE OR REPLACE FUNCTION hrm.hrm07_verify_letter_public(p_verification_code text)
RETURNS TABLE (
  valid boolean,
  employee_no text,
  join_date date,
  approved_lwd date,
  closed_at timestamptz
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = hrm, core, iam, pg_temp
AS $$
  SELECT
    true AS valid,
    COALESCE(c.employee_no, s.employee_no) AS employee_no,
    c.date_of_joining AS join_date,
    c.approved_lwd,
    COALESCE(c.closed_at, s.closed_at) AS closed_at
  FROM hrm.exit_closure_snapshots s
  JOIN hrm.exit_cases c
    ON c.tenant_id = s.tenant_id
   AND c.id = s.exit_case_id
  WHERE p_verification_code IS NOT NULL
    AND char_length(p_verification_code) >= 32
    AND s.verification_code = p_verification_code
    AND c.status = 'CLOSED_SEPARATED'
  ORDER BY s.attempt_no DESC
  LIMIT 1;
$$;

-- ----------------------------------------------------------------------------
-- 5. Append-Only BEFORE UPDATE OR DELETE Triggers (SQLState 42501)
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION hrm.prevent_mutation_exit_append_only()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
  RAISE EXCEPTION 'Table %.% is append-only (operation=%)', TG_TABLE_SCHEMA, TG_TABLE_NAME, TG_OP
    USING ERRCODE = '42501';
END;
$$;

DROP TRIGGER IF EXISTS trg_exit_stage_history_append_only ON hrm.exit_stage_history;
CREATE TRIGGER trg_exit_stage_history_append_only
  BEFORE UPDATE OR DELETE ON hrm.exit_stage_history
  FOR EACH ROW EXECUTE FUNCTION hrm.prevent_mutation_exit_append_only();

DROP TRIGGER IF EXISTS trg_exit_closure_snapshots_append_only ON hrm.exit_closure_snapshots;
CREATE TRIGGER trg_exit_closure_snapshots_append_only
  BEFORE UPDATE OR DELETE ON hrm.exit_closure_snapshots
  FOR EACH ROW EXECUTE FUNCTION hrm.prevent_mutation_exit_append_only();

DROP TRIGGER IF EXISTS trg_exit_post_closure_addenda_append_only ON hrm.exit_post_closure_addenda;
CREATE TRIGGER trg_exit_post_closure_addenda_append_only
  BEFORE UPDATE OR DELETE ON hrm.exit_post_closure_addenda
  FOR EACH ROW EXECUTE FUNCTION hrm.prevent_mutation_exit_append_only();

-- ----------------------------------------------------------------------------
-- 6. Grants to authenticated Role
-- ----------------------------------------------------------------------------
REVOKE ALL ON FUNCTION hrm.hrm07_current_employee_id() FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm07_has_active_delegation(uuid, uuid) FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm07_is_own_case(uuid, uuid) FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm07_case_in_hod_dept(uuid, uuid) FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm07_case_in_campus(uuid, uuid) FROM PUBLIC;
REVOKE ALL ON FUNCTION hrm.hrm07_verify_letter_public(text) FROM PUBLIC;

GRANT EXECUTE ON FUNCTION hrm.hrm07_jwt_claims() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_jwt_role() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_jwt_sub() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_jwt_tenant_id() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_jwt_college_id() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_jwt_department_id() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_current_employee_id() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_is_unit_signatory(text, text, text) TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_has_active_delegation(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_is_own_case(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_case_in_hod_dept(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_case_in_campus(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm07_verify_letter_public(text) TO authenticated;

GRANT SELECT, INSERT, UPDATE, DELETE ON
  hrm.exit_policies,
  hrm.exit_clearance_units,
  hrm.exit_templates,
  hrm.exit_cases,
  hrm.exit_approvals,
  hrm.exit_approval_delegations,
  hrm.exit_clearances,
  hrm.exit_handovers,
  hrm.exit_interviews,
  hrm.exit_settlement_inputs
TO authenticated;

GRANT SELECT, INSERT ON
  hrm.exit_stage_history,
  hrm.exit_closure_snapshots,
  hrm.exit_post_closure_addenda
TO authenticated;

-- ----------------------------------------------------------------------------
-- 7. 100% ENABLE + FORCE ROW LEVEL SECURITY on All 13 hrm.exit_* Tables
-- ----------------------------------------------------------------------------
ALTER TABLE hrm.exit_policies ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_policies FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_clearance_units ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_clearance_units FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_templates ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_templates FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_cases ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_cases FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_stage_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_stage_history FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_approvals ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_approvals FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_approval_delegations ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_approval_delegations FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_clearances ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_clearances FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_handovers ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_handovers FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_interviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_interviews FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_settlement_inputs ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_settlement_inputs FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_closure_snapshots ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_closure_snapshots FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.exit_post_closure_addenda ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.exit_post_closure_addenda FORCE ROW LEVEL SECURITY;

-- ----------------------------------------------------------------------------
-- 8. FORCE RLS Policies (Fail Closed When Claims Absent)
-- ----------------------------------------------------------------------------

-- 8.1 hrm.exit_policies
DROP POLICY IF EXISTS p_exit_policies_select ON hrm.exit_policies;
CREATE POLICY p_exit_policies_select ON hrm.exit_policies FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() NOT IN ('', 'PUBLIC_VERIFY_LETTER')
);

DROP POLICY IF EXISTS p_exit_policies_write ON hrm.exit_policies;
CREATE POLICY p_exit_policies_write ON hrm.exit_policies FOR ALL TO authenticated
USING (tenant_id = hrm.hrm07_jwt_tenant_id() AND hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17'))
WITH CHECK (tenant_id = hrm.hrm07_jwt_tenant_id() AND hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17'));

-- 8.2 hrm.exit_clearance_units
DROP POLICY IF EXISTS p_exit_units_select ON hrm.exit_clearance_units;
CREATE POLICY p_exit_units_select ON hrm.exit_clearance_units FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() NOT IN ('', 'PUBLIC_VERIFY_LETTER')
);

DROP POLICY IF EXISTS p_exit_units_write ON hrm.exit_clearance_units;
CREATE POLICY p_exit_units_write ON hrm.exit_clearance_units FOR ALL TO authenticated
USING (tenant_id = hrm.hrm07_jwt_tenant_id() AND hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17'))
WITH CHECK (tenant_id = hrm.hrm07_jwt_tenant_id() AND hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17'));

-- 8.3 hrm.exit_templates
DROP POLICY IF EXISTS p_exit_templates_select ON hrm.exit_templates;
CREATE POLICY p_exit_templates_select ON hrm.exit_templates FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() NOT IN ('', 'PUBLIC_VERIFY_LETTER')
);

DROP POLICY IF EXISTS p_exit_templates_write ON hrm.exit_templates;
CREATE POLICY p_exit_templates_write ON hrm.exit_templates FOR ALL TO authenticated
USING (tenant_id = hrm.hrm07_jwt_tenant_id() AND hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17'))
WITH CHECK (tenant_id = hrm.hrm07_jwt_tenant_id() AND hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17'));

-- 8.4 hrm.exit_cases
--   - HR_MANAGER/R17, HR_OFFICER/R18, PRINCIPAL/R05, AUDITOR/R28, SERVICE_CLIENT/R27: tenant-scoped read
--   - VICE_PRINCIPAL/R06, DEAN/R07, REGISTRAR/R31: ONLY with active delegation (or own record)
--   - HOD/R08: own campus + department (or own record)
--   - COLLEGE_ADMIN/R04: own campus ONLY (E1 readiness projected in Java; zero E2/E3) or own record
--   - All other employee-linked roles (incl. R15, R16, R21, R22, R24, R41): own record ONLY
DROP POLICY IF EXISTS p_exit_cases_select ON hrm.exit_cases;
CREATE POLICY p_exit_cases_select ON hrm.exit_cases FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05', 'AUDITOR', 'R28', 'SERVICE_CLIENT', 'R27')
    OR hrm.hrm07_has_active_delegation(tenant_id, id)
    OR (
      hrm.hrm07_jwt_role() IN ('HOD', 'R08')
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND hrm.hrm07_jwt_department_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
      AND department_id = hrm.hrm07_jwt_department_id()
    )
    OR (
      hrm.hrm07_jwt_role() IN ('COLLEGE_ADMIN', 'R04')
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
    )
    OR (hrm.hrm07_current_employee_id() IS NOT NULL AND employee_id = hrm.hrm07_current_employee_id())
    OR (hrm.hrm07_jwt_sub() IS NOT NULL AND employee_user_id = hrm.hrm07_jwt_sub())
  )
);

DROP POLICY IF EXISTS p_exit_cases_insert ON hrm.exit_cases;
CREATE POLICY p_exit_cases_insert ON hrm.exit_cases FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND hrm.hrm07_jwt_role() NOT IN ('AUDITOR', 'R28', 'SERVICE_CLIENT', 'R27')
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05')
    OR (hrm.hrm07_current_employee_id() IS NOT NULL AND employee_id = hrm.hrm07_current_employee_id())
    OR (hrm.hrm07_jwt_sub() IS NOT NULL AND employee_user_id = hrm.hrm07_jwt_sub())
  )
);

DROP POLICY IF EXISTS p_exit_cases_update ON hrm.exit_cases;
CREATE POLICY p_exit_cases_update ON hrm.exit_cases FOR UPDATE TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() NOT IN ('', 'PUBLIC_VERIFY_LETTER', 'AUDITOR', 'R28')
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05', 'SERVICE_CLIENT', 'R27')
    OR hrm.hrm07_has_active_delegation(tenant_id, id)
    OR (
      hrm.hrm07_jwt_role() IN ('HOD', 'R08')
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND hrm.hrm07_jwt_department_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
      AND department_id = hrm.hrm07_jwt_department_id()
    )
    OR (hrm.hrm07_current_employee_id() IS NOT NULL AND employee_id = hrm.hrm07_current_employee_id())
    OR (hrm.hrm07_jwt_sub() IS NOT NULL AND employee_user_id = hrm.hrm07_jwt_sub())
  )
)
WITH CHECK (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05', 'SERVICE_CLIENT', 'R27')
    OR hrm.hrm07_has_active_delegation(tenant_id, id)
    OR (
      hrm.hrm07_jwt_role() IN ('HOD', 'R08')
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND hrm.hrm07_jwt_department_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
      AND department_id = hrm.hrm07_jwt_department_id()
    )
    OR (hrm.hrm07_current_employee_id() IS NOT NULL AND employee_id = hrm.hrm07_current_employee_id())
    OR (hrm.hrm07_jwt_sub() IS NOT NULL AND employee_user_id = hrm.hrm07_jwt_sub())
  )
);

-- 8.5 hrm.exit_stage_history (Append-only: SELECT + INSERT only)
DROP POLICY IF EXISTS p_exit_hist_select ON hrm.exit_stage_history;
CREATE POLICY p_exit_hist_select ON hrm.exit_stage_history FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05', 'AUDITOR', 'R28', 'SERVICE_CLIENT', 'R27')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
    OR (hrm.hrm07_jwt_role() IN ('HOD', 'R08') AND hrm.hrm07_case_in_hod_dept(tenant_id, exit_case_id))
    OR hrm.hrm07_is_own_case(tenant_id, exit_case_id)
  )
);

DROP POLICY IF EXISTS p_exit_hist_insert ON hrm.exit_stage_history;
CREATE POLICY p_exit_hist_insert ON hrm.exit_stage_history FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND hrm.hrm07_jwt_role() NOT IN ('AUDITOR', 'R28')
);

-- 8.6 hrm.exit_approvals (Zero R04, zero clearance-only signatories except own case)
DROP POLICY IF EXISTS p_exit_appr_select ON hrm.exit_approvals;
CREATE POLICY p_exit_appr_select ON hrm.exit_approvals FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05', 'AUDITOR', 'R28')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
    OR (hrm.hrm07_jwt_role() IN ('HOD', 'R08') AND hrm.hrm07_case_in_hod_dept(tenant_id, exit_case_id))
    OR hrm.hrm07_is_own_case(tenant_id, exit_case_id)
  )
);

DROP POLICY IF EXISTS p_exit_appr_insert ON hrm.exit_approvals;
CREATE POLICY p_exit_appr_insert ON hrm.exit_approvals FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'PRINCIPAL', 'R05')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
    OR (hrm.hrm07_jwt_role() IN ('HOD', 'R08') AND hrm.hrm07_case_in_hod_dept(tenant_id, exit_case_id))
  )
);

-- 8.7 hrm.exit_approval_delegations (R05-exclusive write; read by R05/R17/R28 or delegate own row)
DROP POLICY IF EXISTS p_exit_del_select ON hrm.exit_approval_delegations;
CREATE POLICY p_exit_del_select ON hrm.exit_approval_delegations FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND (
    hrm.hrm07_jwt_role() IN ('PRINCIPAL', 'R05', 'HR_MANAGER', 'R17', 'AUDITOR', 'R28')
    OR (hrm.hrm07_jwt_sub() IS NOT NULL AND delegate_user_id = hrm.hrm07_jwt_sub())
  )
);

DROP POLICY IF EXISTS p_exit_del_write ON hrm.exit_approval_delegations;
CREATE POLICY p_exit_del_write ON hrm.exit_approval_delegations FOR ALL TO authenticated
USING (tenant_id = hrm.hrm07_jwt_tenant_id() AND hrm.hrm07_jwt_role() IN ('PRINCIPAL', 'R05'))
WITH CHECK (tenant_id = hrm.hrm07_jwt_tenant_id() AND hrm.hrm07_jwt_role() IN ('PRINCIPAL', 'R05'));

-- 8.8 hrm.exit_clearances (Strict campus + dept + unit isolation; R41 IT_ASSETS only; R04 campus read-only; R15 cross-unit DUES_FLAGGED recovery co-approval)
DROP POLICY IF EXISTS p_exit_clr_select ON hrm.exit_clearances;
CREATE POLICY p_exit_clr_select ON hrm.exit_clearances FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() NOT IN ('', 'PUBLIC_VERIFY_LETTER')
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05', 'AUDITOR', 'R28')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
    OR (
      hrm.hrm07_jwt_role() IN ('COLLEGE_ADMIN', 'R04')
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
    )
    OR (
      hrm.hrm07_jwt_role() IN ('FINANCE_MANAGER', 'R15')
      AND status IN ('DUES_FLAGGED', 'CLEARED_WITH_RECOVERY')
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
    )
    OR (
      hrm.hrm07_is_unit_signatory(hrm.hrm07_jwt_role(), unit_code, owning_role_code)
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
      AND (scope_level <> 'DEPT' OR (hrm.hrm07_jwt_department_id() IS NOT NULL AND department_id = hrm.hrm07_jwt_department_id()))
    )
    OR hrm.hrm07_is_own_case(tenant_id, exit_case_id)
  )
);

DROP POLICY IF EXISTS p_exit_clr_insert ON hrm.exit_clearances;
CREATE POLICY p_exit_clr_insert ON hrm.exit_clearances FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
  )
);

DROP POLICY IF EXISTS p_exit_clr_update ON hrm.exit_clearances;
CREATE POLICY p_exit_clr_update ON hrm.exit_clearances FOR UPDATE TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() NOT IN ('', 'PUBLIC_VERIFY_LETTER', 'AUDITOR', 'R28', 'COLLEGE_ADMIN', 'R04')
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
    OR (
      hrm.hrm07_jwt_role() IN ('FINANCE_MANAGER', 'R15')
      AND status IN ('DUES_FLAGGED', 'CLEARED_WITH_RECOVERY')
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
    )
    OR (
      hrm.hrm07_is_unit_signatory(hrm.hrm07_jwt_role(), unit_code, owning_role_code)
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
      AND (scope_level <> 'DEPT' OR (hrm.hrm07_jwt_department_id() IS NOT NULL AND department_id = hrm.hrm07_jwt_department_id()))
    )
  )
)
WITH CHECK (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
    OR (
      hrm.hrm07_jwt_role() IN ('FINANCE_MANAGER', 'R15')
      AND status IN ('DUES_FLAGGED', 'CLEARED_WITH_RECOVERY')
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
    )
    OR (
      hrm.hrm07_is_unit_signatory(hrm.hrm07_jwt_role(), unit_code, owning_role_code)
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
      AND (scope_level <> 'DEPT' OR (hrm.hrm07_jwt_department_id() IS NOT NULL AND department_id = hrm.hrm07_jwt_department_id()))
    )
  )
);

-- 8.9 hrm.exit_handovers
DROP POLICY IF EXISTS p_exit_ho_select ON hrm.exit_handovers;
CREATE POLICY p_exit_ho_select ON hrm.exit_handovers FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05', 'AUDITOR', 'R28')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
    OR (
      hrm.hrm07_jwt_role() IN ('HOD', 'R08')
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND hrm.hrm07_jwt_department_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
      AND department_id = hrm.hrm07_jwt_department_id()
    )
    OR hrm.hrm07_is_own_case(tenant_id, exit_case_id)
  )
);

DROP POLICY IF EXISTS p_exit_ho_write ON hrm.exit_handovers;
CREATE POLICY p_exit_ho_write ON hrm.exit_handovers FOR ALL TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() NOT IN ('AUDITOR', 'R28', 'COLLEGE_ADMIN', 'R04')
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05')
    OR (
      hrm.hrm07_jwt_role() IN ('HOD', 'R08')
      AND hrm.hrm07_jwt_college_id() IS NOT NULL
      AND hrm.hrm07_jwt_department_id() IS NOT NULL
      AND college_id = hrm.hrm07_jwt_college_id()
      AND department_id = hrm.hrm07_jwt_department_id()
    )
    OR hrm.hrm07_is_own_case(tenant_id, exit_case_id)
  )
)
WITH CHECK (tenant_id = hrm.hrm07_jwt_tenant_id());

-- 8.10 hrm.exit_interviews (STRICT Tier E3 Isolation)
--   - ZERO access for R04, R08, R18, R28, R41, R15/R16/R21/R22/R24, undelegated/delegated R06/R07
--   - R17/R05 ONLY when NOT named in named_conflict_roles on escalated interviews
--   - REGISTRAR (R31) ONLY when escalate_to_board_ombuds = true AND NOT own case AND NOT named conflicted
--   - Employee self ONLY for own case
DROP POLICY IF EXISTS p_exit_int_select ON hrm.exit_interviews;
CREATE POLICY p_exit_int_select ON hrm.exit_interviews FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND (
    hrm.hrm07_is_own_case(tenant_id, exit_case_id)
    OR (
      hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17')
      AND NOT (
        escalate_to_board_ombuds = true
        AND (named_conflict_roles && ARRAY['R17', 'HR_MANAGER']::text[])
      )
    )
    OR (
      hrm.hrm07_jwt_role() IN ('PRINCIPAL', 'R05')
      AND NOT (
        escalate_to_board_ombuds = true
        AND (named_conflict_roles && ARRAY['R05', 'PRINCIPAL']::text[])
      )
    )
    OR (
      hrm.hrm07_jwt_role() IN ('REGISTRAR', 'R31')
      AND escalate_to_board_ombuds = true
      AND NOT hrm.hrm07_is_own_case(tenant_id, exit_case_id)
      AND NOT (named_conflict_roles && ARRAY['R31', 'REGISTRAR']::text[])
    )
  )
);

DROP POLICY IF EXISTS p_exit_int_write ON hrm.exit_interviews;
CREATE POLICY p_exit_int_write ON hrm.exit_interviews FOR ALL TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND hrm.hrm07_is_own_case(tenant_id, exit_case_id)
)
WITH CHECK (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_is_own_case(tenant_id, exit_case_id)
);

-- 8.11 hrm.exit_settlement_inputs (Raw FnF inputs; zero R04, zero R08, zero clearance-only signatories)
DROP POLICY IF EXISTS p_exit_fnf_select ON hrm.exit_settlement_inputs;
CREATE POLICY p_exit_fnf_select ON hrm.exit_settlement_inputs FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'PRINCIPAL', 'R05', 'FINANCE_MANAGER', 'R15', 'AUDITOR', 'R28', 'SERVICE_CLIENT', 'R27')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
    OR hrm.hrm07_is_own_case(tenant_id, exit_case_id)
  )
);

DROP POLICY IF EXISTS p_exit_fnf_write ON hrm.exit_settlement_inputs;
CREATE POLICY p_exit_fnf_write ON hrm.exit_settlement_inputs FOR ALL TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'PRINCIPAL', 'R05')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
  )
)
WITH CHECK (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'PRINCIPAL', 'R05')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
  )
);

-- 8.12 hrm.exit_closure_snapshots (Append-only: SELECT + INSERT only; zero R04 E2)
DROP POLICY IF EXISTS p_exit_snap_select ON hrm.exit_closure_snapshots;
CREATE POLICY p_exit_snap_select ON hrm.exit_closure_snapshots FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'HR_OFFICER', 'R18', 'PRINCIPAL', 'R05', 'AUDITOR', 'R28', 'SERVICE_CLIENT', 'R27')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
    OR hrm.hrm07_is_own_case(tenant_id, exit_case_id)
  )
);

DROP POLICY IF EXISTS p_exit_snap_insert ON hrm.exit_closure_snapshots;
CREATE POLICY p_exit_snap_insert ON hrm.exit_closure_snapshots FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'PRINCIPAL', 'R05')
    OR hrm.hrm07_has_active_delegation(tenant_id, exit_case_id)
  )
);

-- 8.13 hrm.exit_post_closure_addenda (Append-only: SELECT + INSERT only)
DROP POLICY IF EXISTS p_exit_add_select ON hrm.exit_post_closure_addenda;
CREATE POLICY p_exit_add_select ON hrm.exit_post_closure_addenda FOR SELECT TO authenticated
USING (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() <> ''
  AND (
    hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'PRINCIPAL', 'R05', 'FINANCE_MANAGER', 'R15', 'AUDITOR', 'R28', 'SERVICE_CLIENT', 'R27')
    OR hrm.hrm07_is_own_case(tenant_id, exit_case_id)
  )
);

DROP POLICY IF EXISTS p_exit_add_insert ON hrm.exit_post_closure_addenda;
CREATE POLICY p_exit_add_insert ON hrm.exit_post_closure_addenda FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = hrm.hrm07_jwt_tenant_id()
  AND hrm.hrm07_jwt_role() IN ('HR_MANAGER', 'R17', 'FINANCE_MANAGER', 'R15', 'PRINCIPAL', 'R05')
);

-- ----------------------------------------------------------------------------
-- 9. Seed Flagged Placeholder Policies & 6 Data-Driven Clearance Units (Active DEV Tenants)
--    IT_ASSETS mapped directly to IT_MANAGER (R41); FACILITIES permanently to R24.
-- ----------------------------------------------------------------------------
INSERT INTO hrm.exit_policies (
  tenant_id, version_no, effective_from,
  cadre_notice_days_json, notice_clock_start_mode, timezone_id,
  leave_extends_lwd, withdrawal_cutoff_days, approver_sla_working_days,
  clearance_reminder_offsets_json, revocation_hour_ist, revocation_unacked_alert_hours,
  fallback_grace_days_after_lwd, allow_r17_death_in_service_confirm,
  working_day_calendar_mode, weekly_off_days_json,
  is_unconfirmed_placeholder, placeholder_flags_json, status
)
SELECT
  t.id, 1, CURRENT_DATE,
  '{"TEACHING":90,"NON_TEACHING":60,"ADMIN":60,"SUPPORT":30,"PROBATION":15}'::jsonb,
  'DAY_AFTER_SUBMISSION', 'Asia/Kolkata',
  false, 3, 5,
  '[14,7,3]'::jsonb, 18, 2,
  2, true,
  'MON_SAT_CONFIGURABLE', '["SUNDAY"]'::jsonb,
  true,
  '{"OD-01":"UNCONFIRMED_PLACEHOLDER","OD-02":"UNCONFIRMED_PLACEHOLDER","OD-10":"UNCONFIRMED_PLACEHOLDER","OD-14":"UNCONFIRMED_PLACEHOLDER"}'::jsonb,
  'ACTIVE'
FROM core.tenants t
WHERE t.deleted_at IS NULL
ON CONFLICT (tenant_id, version_no) DO NOTHING;

INSERT INTO hrm.exit_clearance_units (
  tenant_id, unit_code, unit_name, owning_role_code, owning_role_id, secondary_role_code,
  scope_level, applicability_rule_json, is_mandatory, display_order, status
)
SELECT
  t.id, u.unit_code, u.unit_name, u.owning_role_code, u.owning_role_id, u.secondary_role_code,
  u.scope_level, u.applicability_rule_json::jsonb, true, u.display_order, 'ACTIVE'
FROM core.tenants t
CROSS JOIN (VALUES
  ('ACADEMIC_DEPT', 'Academic Department & Lab Handover', 'HOD',              'R08', NULL,         'DEPT',   '{"cadres":["TEACHING","ADMIN"]}', 10),
  ('LIBRARY',       'Central & Department Library',       'LIBRARIAN',        'R21', NULL,         'CAMPUS', '{"allCadres":true}',              20),
  ('HOSTEL',        'Hostel & Staff Quarters',            'HOSTEL_WARDEN',    'R22', NULL,         'CAMPUS', '{"requiresHostelResident":true}', 30),
  ('FACILITIES',    'Campus Facilities & Keys',           'FACILITY_MANAGER', 'R24', NULL,         'CAMPUS', '{"allCadres":true}',              40),
  ('IT_ASSETS',     'IT Hardware, Devices & Assets',      'IT_MANAGER',       'R41', NULL,         'CAMPUS', '{"allCadres":true}',              50),
  ('FINANCE',       'Accounts, Advances & Payroll Dues',  'FINANCE_MANAGER',  'R15', 'ACCOUNTANT', 'CAMPUS', '{"allCadres":true}',              60)
) AS u(unit_code, unit_name, owning_role_code, owning_role_id, secondary_role_code, scope_level, applicability_rule_json, display_order)
WHERE t.deleted_at IS NULL
ON CONFLICT (tenant_id, unit_code) DO NOTHING;

COMMIT;
