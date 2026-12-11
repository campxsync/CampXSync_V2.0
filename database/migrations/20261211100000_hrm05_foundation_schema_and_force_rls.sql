-- HRM-05 Payroll Fixation Service Foundation Schema, Append-Only Snapshots & FORCE ROW LEVEL SECURITY
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. Preserves all existing DEV rows and legacy pay.* tables untouched.

BEGIN;

-- 1. hrm.pay_components
CREATE TABLE IF NOT EXISTS hrm.pay_components (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  code text NOT NULL,
  name text NOT NULL,
  category text NOT NULL CHECK (category IN ('EARNING','ALLOWANCE','STATUTORY_DEDUCTION','EMPLOYER_CONTRIBUTION','REIMBURSEMENT')),
  formula_type text NOT NULL DEFAULT 'FIXED' CHECK (formula_type IN ('FIXED','PCT_OF_BASIC','PCT_OF_GROSS','SLAB')),
  formula_expression text,
  depends_on_code text,
  rounding_mode text NOT NULL DEFAULT 'HALF_UP' CHECK (rounding_mode IN ('HALF_UP','CEILING','FLOOR','HALF_EVEN')),
  rounding_scale integer NOT NULL DEFAULT 2 CHECK (rounding_scale IN (0, 2)),
  version_no integer NOT NULL DEFAULT 1 CHECK (version_no >= 1),
  effective_from date NOT NULL DEFAULT CURRENT_DATE,
  effective_to date,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT uq_pay_components_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT uq_pay_components_version UNIQUE (tenant_id, code, version_no),
  CONSTRAINT ck_pay_components_dates CHECK (effective_to IS NULL OR effective_to >= effective_from)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_pay_components_active_code
  ON hrm.pay_components (tenant_id, code) WHERE status = 'ACTIVE';

-- 2. hrm.pay_grades (Total CTC min/max per HRM05-OD-08)
CREATE TABLE IF NOT EXISTS hrm.pay_grades (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  grade_code text NOT NULL,
  name text NOT NULL,
  designation_ref text NOT NULL,
  min_ctc numeric(14,2) NOT NULL CHECK (min_ctc >= 0),
  max_ctc numeric(14,2) NOT NULL CHECK (max_ctc >= min_ctc),
  version_no integer NOT NULL DEFAULT 1 CHECK (version_no >= 1),
  effective_from date NOT NULL DEFAULT CURRENT_DATE,
  effective_to date,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT uq_pay_grades_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT uq_pay_grades_version UNIQUE (tenant_id, grade_code, version_no),
  CONSTRAINT ck_pay_grades_dates CHECK (effective_to IS NULL OR effective_to >= effective_from)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_pay_grades_active_code
  ON hrm.pay_grades (tenant_id, grade_code) WHERE status = 'ACTIVE';

-- 3. hrm.pay_grade_templates
CREATE TABLE IF NOT EXISTS hrm.pay_grade_templates (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  pay_grade_id uuid NOT NULL,
  pay_component_id uuid NOT NULL,
  display_order integer NOT NULL DEFAULT 1,
  default_value numeric(14,4) NOT NULL DEFAULT 0,
  is_mandatory boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT uq_pay_grade_templates_pair UNIQUE (tenant_id, pay_grade_id, pay_component_id),
  CONSTRAINT fk_pgt_grade FOREIGN KEY (tenant_id, pay_grade_id) REFERENCES hrm.pay_grades(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_pgt_comp FOREIGN KEY (tenant_id, pay_component_id) REFERENCES hrm.pay_components(tenant_id, id) ON DELETE RESTRICT
);

-- 4. hrm.statutory_slabs (tenant-configurable + campus-state PT per HRM05-OD-01)
CREATE TABLE IF NOT EXISTS hrm.statutory_slabs (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  slab_type text NOT NULL CHECK (slab_type IN ('EPF','ESI','PT','LWF','NPS')),
  state_code text,
  slab_version text NOT NULL,
  effective_from date NOT NULL,
  effective_to date,
  rules_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT ck_statutory_slabs_pt_state CHECK (slab_type <> 'PT' OR (state_code IS NOT NULL AND length(trim(state_code)) > 0)),
  CONSTRAINT ck_statutory_slabs_dates CHECK (effective_to IS NULL OR effective_to >= effective_from)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_statutory_slabs_ver
  ON hrm.statutory_slabs (tenant_id, slab_type, COALESCE(state_code, 'ALL'), slab_version);

-- 5. hrm.increment_policies
CREATE TABLE IF NOT EXISTS hrm.increment_policies (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  appraisal_cycle_ref text NOT NULL,
  rating_band text NOT NULL,
  pay_grade_id uuid,
  increment_mode text NOT NULL DEFAULT 'PERCENTAGE' CHECK (increment_mode IN ('PERCENTAGE','FLAT')),
  min_value numeric(10,4) NOT NULL DEFAULT 0,
  default_value numeric(10,4) NOT NULL DEFAULT 0,
  max_value numeric(10,4) NOT NULL DEFAULT 0,
  effective_from date NOT NULL DEFAULT CURRENT_DATE,
  effective_to date,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT ck_inc_pol_bounds CHECK (min_value <= default_value AND default_value <= max_value),
  CONSTRAINT ck_inc_pol_dates CHECK (effective_to IS NULL OR effective_to >= effective_from)
);
CREATE INDEX IF NOT EXISTS ix_increment_policies_lookup
  ON hrm.increment_policies (tenant_id, appraisal_cycle_ref, rating_band) WHERE status = 'ACTIVE';

-- 6. hrm.salary_fixations (non-destructive effective-dated history + 2-stage SoD)
CREATE TABLE IF NOT EXISTS hrm.salary_fixations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  employee_id uuid NOT NULL,
  campus_id uuid,
  pay_grade_id uuid NOT NULL,
  designation_ref text NOT NULL,
  fixation_reason text NOT NULL CHECK (fixation_reason IN ('NEW_HIRE','OPENING_BALANCE','ANNUAL_INCREMENT','PROMOTION','PAY_REVISION','CORRECTION')),
  effective_from date NOT NULL,
  effective_to date,
  gross_monthly numeric(14,2) NOT NULL DEFAULT 0 CHECK (gross_monthly >= 0),
  total_ctc_monthly numeric(14,2) NOT NULL DEFAULT 0 CHECK (total_ctc_monthly >= 0),
  total_ctc_annual numeric(14,2) NOT NULL DEFAULT 0 CHECK (total_ctc_annual >= 0),
  exception_flag boolean NOT NULL DEFAULT false,
  exception_justification text,
  salary_hold_flag boolean NOT NULL DEFAULT false,
  salary_hold_reason text,
  status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PENDING_HR_REVIEW','PENDING_APPROVAL','APPROVED','REJECTED','WITHDRAWN','CANCELLED','REVERSED')),
  drafter_id uuid NOT NULL,
  last_edited_by uuid,
  submitted_by uuid,
  hr_reviewed_by uuid,
  hr_reviewed_at timestamptz,
  approved_by uuid,
  approved_at timestamptz,
  delegation_id uuid,
  external_approval_ref text,
  board_resolution_date date,
  board_document_ref uuid,
  letter_document_ref uuid,
  rejection_reason text,
  reversal_reason text,
  prior_fixation_id uuid,
  bulk_run_id uuid,
  idempotency_key text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT uq_salary_fixations_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_sf_grade FOREIGN KEY (tenant_id, pay_grade_id) REFERENCES hrm.pay_grades(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT ck_sf_dates CHECK (effective_to IS NULL OR effective_to >= effective_from),
  CONSTRAINT ck_sf_sod CHECK (
    approved_by IS NULL OR (
      approved_by <> drafter_id
      AND (last_edited_by IS NULL OR approved_by <> last_edited_by)
      AND (submitted_by IS NULL OR approved_by <> submitted_by)
    )
  )
);
CREATE INDEX IF NOT EXISTS ix_salary_fixations_emp_dates
  ON hrm.salary_fixations (tenant_id, employee_id, effective_from, effective_to);
CREATE INDEX IF NOT EXISTS ix_salary_fixations_campus_status
  ON hrm.salary_fixations (tenant_id, campus_id, status);
CREATE UNIQUE INDEX IF NOT EXISTS uq_salary_fixations_idem
  ON hrm.salary_fixations (tenant_id, idempotency_key) WHERE idempotency_key IS NOT NULL;

-- 7. hrm.salary_fixation_items
CREATE TABLE IF NOT EXISTS hrm.salary_fixation_items (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  fixation_id uuid NOT NULL,
  pay_component_id uuid,
  component_code text NOT NULL,
  component_name text NOT NULL,
  category text NOT NULL CHECK (category IN ('EARNING','ALLOWANCE','STATUTORY_DEDUCTION','EMPLOYER_CONTRIBUTION','REIMBURSEMENT')),
  monthly_amount numeric(14,2) NOT NULL DEFAULT 0,
  annual_amount numeric(14,2) NOT NULL DEFAULT 0,
  rounding_applied text NOT NULL DEFAULT 'HALF_UP:2',
  display_order integer NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT fk_sfi_fixation FOREIGN KEY (tenant_id, fixation_id) REFERENCES hrm.salary_fixations(tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS ix_salary_fixation_items_fix
  ON hrm.salary_fixation_items (tenant_id, fixation_id, display_order);

-- 8. hrm.statutory_profiles (zero PAN/bank per HRM05-OD-12; encrypted/masked UAN & ESIC)
CREATE TABLE IF NOT EXISTS hrm.statutory_profiles (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  employee_id uuid NOT NULL,
  version_no integer NOT NULL DEFAULT 1 CHECK (version_no >= 1),
  effective_from date NOT NULL,
  effective_to date,
  epf_applicable boolean NOT NULL DEFAULT true,
  epf_voluntary_pct numeric(5,2) NOT NULL DEFAULT 0,
  esi_applicable boolean NOT NULL DEFAULT false,
  pt_applicable boolean NOT NULL DEFAULT true,
  pt_state_code text,
  lwf_applicable boolean NOT NULL DEFAULT false,
  nps_applicable boolean NOT NULL DEFAULT false,
  nps_employer_pct numeric(5,2) NOT NULL DEFAULT 0,
  uan_encrypted text,
  uan_masked text,
  esic_encrypted text,
  esic_masked text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT uq_statutory_profiles_emp_ver UNIQUE (tenant_id, employee_id, version_no),
  CONSTRAINT ck_statutory_profiles_dates CHECK (effective_to IS NULL OR effective_to >= effective_from)
);
CREATE INDEX IF NOT EXISTS ix_statutory_profiles_emp_eff
  ON hrm.statutory_profiles (tenant_id, employee_id, effective_from);

-- 9. hrm.tax_declaration_windows
CREATE TABLE IF NOT EXISTS hrm.tax_declaration_windows (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  financial_year text NOT NULL,
  submission_open_at timestamptz NOT NULL,
  submission_close_at timestamptz NOT NULL,
  proof_cutoff_at timestamptz,
  status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','CLOSED')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT uq_tax_decl_win_fy UNIQUE (tenant_id, financial_year),
  CONSTRAINT ck_tax_decl_win_dates CHECK (submission_close_at >= submission_open_at)
);

-- 10. hrm.tax_declarations
CREATE TABLE IF NOT EXISTS hrm.tax_declarations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  employee_id uuid NOT NULL,
  financial_year text NOT NULL,
  version_no integer NOT NULL DEFAULT 1 CHECK (version_no >= 1),
  tax_regime text NOT NULL DEFAULT 'NEW' CHECK (tax_regime IN ('OLD','NEW')),
  declared_exemptions_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  declared_total numeric(14,2) NOT NULL DEFAULT 0 CHECK (declared_total >= 0),
  verified_total numeric(14,2) CHECK (verified_total IS NULL OR verified_total >= 0),
  proof_document_refs jsonb NOT NULL DEFAULT '[]'::jsonb,
  status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','VERIFIED','REJECTED')),
  verified_by uuid,
  verified_at timestamptz,
  verification_remarks text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT uq_tax_declarations_emp_fy_ver UNIQUE (tenant_id, employee_id, financial_year, version_no)
);

-- 11. hrm.pay_adjustments
CREATE TABLE IF NOT EXISTS hrm.pay_adjustments (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  employee_id uuid NOT NULL,
  campus_id uuid,
  pay_period text NOT NULL,
  adjustment_type text NOT NULL CHECK (adjustment_type IN ('BONUS','RECOVERY','ARREAR')),
  amount numeric(14,2) NOT NULL CHECK (amount > 0),
  reason text NOT NULL,
  status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PENDING_APPROVAL','APPROVED','REJECTED','CANCELLED')),
  drafter_id uuid NOT NULL,
  approved_by uuid,
  approved_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT ck_pay_adj_sod CHECK (approved_by IS NULL OR approved_by <> drafter_id)
);
CREATE INDEX IF NOT EXISTS ix_pay_adjustments_period
  ON hrm.pay_adjustments (tenant_id, pay_period, employee_id, status);

-- 12. hrm.approval_delegations (R05-only delegation)
CREATE TABLE IF NOT EXISTS hrm.approval_delegations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  delegator_user_id uuid NOT NULL,
  delegator_role text NOT NULL CHECK (delegator_role = 'PRINCIPAL'),
  delegate_user_id uuid NOT NULL,
  delegate_role text NOT NULL CHECK (delegate_role NOT IN ('HR_MANAGER','HR_OFFICER','COLLEGE_ADMIN','HOD','R17','R18','R04','R08')),
  campus_id uuid,
  valid_from date NOT NULL,
  valid_to date NOT NULL,
  reason text NOT NULL,
  is_active boolean NOT NULL DEFAULT true,
  revoked_at timestamptz,
  revoked_by uuid,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT ck_app_del_dates CHECK (valid_to >= valid_from),
  CONSTRAINT ck_app_del_no_self CHECK (delegator_user_id <> delegate_user_id)
);
CREATE INDEX IF NOT EXISTS ix_approval_delegations_active
  ON hrm.approval_delegations (tenant_id, delegate_user_id, valid_from, valid_to) WHERE is_active = true;

-- 13. hrm.upstream_input_snapshots
CREATE TABLE IF NOT EXISTS hrm.upstream_input_snapshots (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  batch_id uuid,
  employee_id uuid NOT NULL,
  pay_period text NOT NULL,
  source_service text NOT NULL CHECK (source_service IN ('HRM-01','HRM-02','HRM-03','HRM-04','HRM-06','HRM-07')),
  source_record_id text,
  fetched_at timestamptz NOT NULL DEFAULT now(),
  hrm02_leave_lop_days numeric(6,2) NOT NULL DEFAULT 0,
  hrm03_absence_lop_days numeric(6,2) NOT NULL DEFAULT 0,
  hrm03_overtime_hours numeric(6,2) NOT NULL DEFAULT 0,
  hrm04_rating_band text,
  hrm04_calibrated_score numeric(5,2),
  hrm01_status text,
  hrm01_designation_ref text,
  hrm01_campus_id uuid,
  payload_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  is_period_finalized boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS ix_upstream_snapshots_lookup
  ON hrm.upstream_input_snapshots (tenant_id, pay_period, employee_id, source_service);

-- 14. hrm.payroll_fixation_batches (REGULAR unique + SUPPLEMENTARY allowed per HRM05-OD-14)
CREATE TABLE IF NOT EXISTS hrm.payroll_fixation_batches (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  campus_id uuid NOT NULL,
  pay_period text NOT NULL,
  batch_type text NOT NULL DEFAULT 'REGULAR' CHECK (batch_type IN ('REGULAR','SUPPLEMENTARY')),
  sequence_no integer NOT NULL DEFAULT 1 CHECK (sequence_no >= 1),
  status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','CONSOLIDATED','SEALED','REOPENED')),
  employee_count integer NOT NULL DEFAULT 0,
  canonical_sha256 text,
  sealed_by uuid,
  sealed_at timestamptz,
  reopened_by uuid,
  reopened_at timestamptz,
  reopen_reason text,
  idempotency_key text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT uq_pfb_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT uq_pfb_key UNIQUE (tenant_id, campus_id, pay_period, batch_type, sequence_no)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_pfb_regular_active
  ON hrm.payroll_fixation_batches (tenant_id, campus_id, pay_period)
  WHERE batch_type = 'REGULAR' AND status IN ('DRAFT','CONSOLIDATED','SEALED');
CREATE UNIQUE INDEX IF NOT EXISTS uq_pfb_idem
  ON hrm.payroll_fixation_batches (tenant_id, idempotency_key) WHERE idempotency_key IS NOT NULL;

-- 15. hrm.fixation_snapshots (APPEND-ONLY trigger-locked)
CREATE TABLE IF NOT EXISTS hrm.fixation_snapshots (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  batch_id uuid NOT NULL,
  employee_id uuid NOT NULL,
  fixation_id uuid NOT NULL,
  pay_period text NOT NULL,
  batch_type text NOT NULL CHECK (batch_type IN ('REGULAR','SUPPLEMENTARY')),
  sequence_no integer NOT NULL DEFAULT 1,
  salary_hold_flag boolean NOT NULL DEFAULT false,
  effective_structure_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  statutory_profile_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  statutory_slab_version_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  upstream_inputs_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  adjustments_json jsonb NOT NULL DEFAULT '[]'::jsonb,
  arrear_metadata_json jsonb,
  line_sha256 text NOT NULL,
  sealed_by uuid NOT NULL,
  sealed_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  CONSTRAINT uq_fixation_snapshots_batch_emp UNIQUE (tenant_id, batch_id, employee_id),
  CONSTRAINT fk_fs_batch FOREIGN KEY (tenant_id, batch_id) REFERENCES hrm.payroll_fixation_batches(tenant_id, id) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS ix_fixation_snapshots_handoff
  ON hrm.fixation_snapshots (tenant_id, pay_period, batch_type, batch_id);

-- 16. hrm.batch_acknowledgements (APPEND-ONLY trigger-locked FIN-06 acks)
CREATE TABLE IF NOT EXISTS hrm.batch_acknowledgements (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  batch_id uuid NOT NULL,
  ack_status text NOT NULL CHECK (ack_status IN ('ACCEPTED','DISCREPANCY_REJECTED')),
  fin06_run_ref text NOT NULL,
  discrepancy_details_json jsonb,
  acknowledged_by_actor text NOT NULL,
  acknowledged_at timestamptz NOT NULL DEFAULT now(),
  idempotency_key text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  CONSTRAINT uq_batch_acks_idem UNIQUE (tenant_id, batch_id, idempotency_key),
  CONSTRAINT fk_ba_batch FOREIGN KEY (tenant_id, batch_id) REFERENCES hrm.payroll_fixation_batches(tenant_id, id) ON DELETE RESTRICT
);

-- =====================================================================
-- Append-only triggers on hrm.fixation_snapshots & hrm.batch_acknowledgements
-- =====================================================================
CREATE OR REPLACE FUNCTION hrm.prevent_mutation_fixation_snapshots()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'hrm.fixation_snapshots is append-only once sealed (operation=%)', TG_OP
    USING ERRCODE = '42501';
END;
$$;

DROP TRIGGER IF EXISTS trg_fixation_snapshots_append_only ON hrm.fixation_snapshots;
CREATE TRIGGER trg_fixation_snapshots_append_only
  BEFORE UPDATE OR DELETE ON hrm.fixation_snapshots
  FOR EACH ROW EXECUTE FUNCTION hrm.prevent_mutation_fixation_snapshots();

CREATE OR REPLACE FUNCTION hrm.prevent_mutation_batch_acknowledgements()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'hrm.batch_acknowledgements is append-only (operation=%)', TG_OP
    USING ERRCODE = '42501';
END;
$$;

DROP TRIGGER IF EXISTS trg_batch_acknowledgements_append_only ON hrm.batch_acknowledgements;
CREATE TRIGGER trg_batch_acknowledgements_append_only
  BEFORE UPDATE OR DELETE ON hrm.batch_acknowledgements
  FOR EACH ROW EXECUTE FUNCTION hrm.prevent_mutation_batch_acknowledgements();

-- =====================================================================
-- 100% ENABLE & FORCE ROW LEVEL SECURITY across all 16 HRM-05 tables
-- =====================================================================
ALTER TABLE hrm.pay_components ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.pay_components FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.pay_grades ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.pay_grades FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.pay_grade_templates ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.pay_grade_templates FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.statutory_slabs ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.statutory_slabs FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.increment_policies ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.increment_policies FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.salary_fixations ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.salary_fixations FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.salary_fixation_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.salary_fixation_items FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.statutory_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.statutory_profiles FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.tax_declaration_windows ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.tax_declaration_windows FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.tax_declarations ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.tax_declarations FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.pay_adjustments ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.pay_adjustments FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.approval_delegations ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.approval_delegations FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.upstream_input_snapshots ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.upstream_input_snapshots FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.payroll_fixation_batches ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.payroll_fixation_batches FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.fixation_snapshots ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.fixation_snapshots FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.batch_acknowledgements ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.batch_acknowledgements FORCE ROW LEVEL SECURITY;

-- Policy helper convention:
-- Fail closed on tenant_id = (SELECT core.current_tenant_id()).
-- R04 (COLLEGE_ADMIN) & R08 (HOD) explicitly excluded from ALL admin/HR/catalog/batch/other-employee access (D-RBAC-M12 + RBAC v3.0),
-- retaining ONLY own-record self-service (employee_id = (SELECT core.current_employee_id())) per HRM05-OD-09.

-- 1..5 Catalog tables: pay_components, pay_grades, pay_grade_templates, statutory_slabs, increment_policies
DO $$
DECLARE
  t text;
BEGIN
  FOREACH t IN ARRAY ARRAY['pay_components','pay_grades','pay_grade_templates','statutory_slabs','increment_policies']
  LOOP
    EXECUTE format('DROP POLICY IF EXISTS %I_select ON hrm.%I', t, t);
    EXECUTE format($pol$
      CREATE POLICY %I_select ON hrm.%I FOR SELECT TO authenticated
      USING (
        tenant_id = (SELECT core.current_tenant_id())
        AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
        AND (
          COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','AUDITOR','R28','SERVICE_CLIENT','R27')
          OR (SELECT iam.has_permission('hrm05.catalog.read'))
          OR (SELECT iam.has_permission('hrm05.catalog.manage'))
          OR (SELECT iam.has_permission('hrm05.audit.read'))
        )
      )
    $pol$, t, t);

    EXECUTE format('DROP POLICY IF EXISTS %I_write ON hrm.%I', t, t);
    EXECUTE format($pol$
      CREATE POLICY %I_write ON hrm.%I FOR ALL TO authenticated
      USING (
        tenant_id = (SELECT core.current_tenant_id())
        AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
        AND (
          COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17')
          OR (SELECT iam.has_permission('hrm05.catalog.manage'))
        )
      )
      WITH CHECK (
        tenant_id = (SELECT core.current_tenant_id())
        AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
        AND (
          COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17')
          OR (SELECT iam.has_permission('hrm05.catalog.manage'))
        )
      )
    $pol$, t, t);
  END LOOP;
END $$;

-- 6. hrm.salary_fixations (HR/Principal tenant read; R04/R08 & all staff own APPROVED self-service ONLY)
DROP POLICY IF EXISTS salary_fixations_select ON hrm.salary_fixations;
CREATE POLICY salary_fixations_select ON hrm.salary_fixations FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (
        COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
        AND (
          COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','AUDITOR','R28','DEAN','R07')
          OR (SELECT iam.has_permission('hrm05.fixation.read'))
          OR (SELECT iam.has_permission('hrm05.audit.read'))
        )
      )
      OR (
        employee_id = (SELECT core.current_employee_id())
        AND status = 'APPROVED'
      )
    )
  );

DROP POLICY IF EXISTS salary_fixations_write ON hrm.salary_fixations;
CREATE POLICY salary_fixations_write ON hrm.salary_fixations FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08','AUDITOR','R28','SERVICE_CLIENT','R27')
    AND (
      COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','DEAN','R07')
      OR (SELECT iam.has_permission('hrm05.fixation.write'))
      OR (SELECT iam.has_permission('hrm05.fixation.review'))
      OR (SELECT iam.has_permission('hrm05.fixation.approve'))
    )
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08','AUDITOR','R28','SERVICE_CLIENT','R27')
  );

-- 7. hrm.salary_fixation_items (inherits parent fixation visibility)
DROP POLICY IF EXISTS salary_fixation_items_select ON hrm.salary_fixation_items;
CREATE POLICY salary_fixation_items_select ON hrm.salary_fixation_items FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND EXISTS (
      SELECT 1 FROM hrm.salary_fixations sf
      WHERE sf.tenant_id = salary_fixation_items.tenant_id
        AND sf.id = salary_fixation_items.fixation_id
    )
  );

DROP POLICY IF EXISTS salary_fixation_items_write ON hrm.salary_fixation_items;
CREATE POLICY salary_fixation_items_write ON hrm.salary_fixation_items FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08','AUDITOR','R28','SERVICE_CLIENT','R27')
    AND (
      COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18')
      OR (SELECT iam.has_permission('hrm05.fixation.write'))
    )
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08','AUDITOR','R28','SERVICE_CLIENT','R27')
  );

-- 8. hrm.statutory_profiles (HR read/write; own-record self-service for all employee-linked roles incl. R04/R08)
DROP POLICY IF EXISTS statutory_profiles_select ON hrm.statutory_profiles;
CREATE POLICY statutory_profiles_select ON hrm.statutory_profiles FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (
        COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
        AND (
          COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','AUDITOR','R28')
          OR (SELECT iam.has_permission('hrm05.fixation.read'))
          OR (SELECT iam.has_permission('hrm05.audit.read'))
        )
      )
      OR employee_id = (SELECT core.current_employee_id())
    )
  );

DROP POLICY IF EXISTS statutory_profiles_write ON hrm.statutory_profiles;
CREATE POLICY statutory_profiles_write ON hrm.statutory_profiles FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08','AUDITOR','R28','SERVICE_CLIENT','R27')
    AND (
      COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18')
      OR (SELECT iam.has_permission('hrm05.statutory.write'))
    )
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08','AUDITOR','R28','SERVICE_CLIENT','R27')
  );

-- 9. hrm.tax_declaration_windows (readable by all tenant employees; writable only by R17)
DROP POLICY IF EXISTS tax_declaration_windows_select ON hrm.tax_declaration_windows;
CREATE POLICY tax_declaration_windows_select ON hrm.tax_declaration_windows FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS tax_declaration_windows_write ON hrm.tax_declaration_windows;
CREATE POLICY tax_declaration_windows_write ON hrm.tax_declaration_windows FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
    AND (
      COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17')
      OR (SELECT iam.has_permission('hrm05.catalog.manage'))
    )
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
  );

-- 10. hrm.tax_declarations (own-record self-service R/W incl. R04/R08; HR verify)
DROP POLICY IF EXISTS tax_declarations_select ON hrm.tax_declarations;
CREATE POLICY tax_declarations_select ON hrm.tax_declarations FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (
        COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
        AND (
          COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','AUDITOR','R28')
          OR (SELECT iam.has_permission('hrm05.statutory.write'))
          OR (SELECT iam.has_permission('hrm05.audit.read'))
        )
      )
      OR employee_id = (SELECT core.current_employee_id())
    )
  );

DROP POLICY IF EXISTS tax_declarations_write ON hrm.tax_declarations;
CREATE POLICY tax_declarations_write ON hrm.tax_declarations FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (
        COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08','AUDITOR','R28','SERVICE_CLIENT','R27')
        AND (
          COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18')
          OR (SELECT iam.has_permission('hrm05.statutory.write'))
        )
      )
      OR employee_id = (SELECT core.current_employee_id())
    )
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (
        COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08','AUDITOR','R28','SERVICE_CLIENT','R27')
        AND (
          COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18')
          OR (SELECT iam.has_permission('hrm05.statutory.write'))
        )
      )
      OR employee_id = (SELECT core.current_employee_id())
    )
  );

-- 11. hrm.pay_adjustments (HR/Principal/Auditor only; R04/R08 denied)
DROP POLICY IF EXISTS pay_adjustments_select ON hrm.pay_adjustments;
CREATE POLICY pay_adjustments_select ON hrm.pay_adjustments FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','AUDITOR','R28')
  );
DROP POLICY IF EXISTS pay_adjustments_write ON hrm.pay_adjustments;
CREATE POLICY pay_adjustments_write ON hrm.pay_adjustments FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05')
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05')
  );

-- 12. hrm.approval_delegations (R05 write only; R05/R17/R28/delegate read; R04/R08 denied)
DROP POLICY IF EXISTS approval_delegations_select ON hrm.approval_delegations;
CREATE POLICY approval_delegations_select ON hrm.approval_delegations FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
    AND (
      COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('PRINCIPAL','R05','HR_MANAGER','R17','AUDITOR','R28','DEAN','R07')
      OR delegate_user_id = auth.uid()
    )
  );
DROP POLICY IF EXISTS approval_delegations_write ON hrm.approval_delegations;
CREATE POLICY approval_delegations_write ON hrm.approval_delegations FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('PRINCIPAL','R05')
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('PRINCIPAL','R05')
  );

-- 13. hrm.upstream_input_snapshots (HR/Principal/Auditor read; HR write; R04/R08 denied)
DROP POLICY IF EXISTS upstream_input_snapshots_select ON hrm.upstream_input_snapshots;
CREATE POLICY upstream_input_snapshots_select ON hrm.upstream_input_snapshots FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','AUDITOR','R28')
  );
DROP POLICY IF EXISTS upstream_input_snapshots_write ON hrm.upstream_input_snapshots;
CREATE POLICY upstream_input_snapshots_write ON hrm.upstream_input_snapshots FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18')
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18')
  );

-- 14. hrm.payroll_fixation_batches (HR/Principal/Auditor/FIN-06 R27/R15/R16 read; HR write; R04/R08 denied)
DROP POLICY IF EXISTS payroll_fixation_batches_select ON hrm.payroll_fixation_batches;
CREATE POLICY payroll_fixation_batches_select ON hrm.payroll_fixation_batches FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','AUDITOR','R28','SERVICE_CLIENT','R27','FINANCE_MANAGER','R15','ACCOUNTANT','R16')
  );
DROP POLICY IF EXISTS payroll_fixation_batches_write ON hrm.payroll_fixation_batches;
CREATE POLICY payroll_fixation_batches_write ON hrm.payroll_fixation_batches FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18')
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18')
  );

-- 15. hrm.fixation_snapshots (read HR/R05/R28/R27/R15/R16; INSERT only R17; UPDATE/DELETE blocked by trigger)
DROP POLICY IF EXISTS fixation_snapshots_select ON hrm.fixation_snapshots;
CREATE POLICY fixation_snapshots_select ON hrm.fixation_snapshots FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','AUDITOR','R28','SERVICE_CLIENT','R27','FINANCE_MANAGER','R15','ACCOUNTANT','R16')
  );
DROP POLICY IF EXISTS fixation_snapshots_insert ON hrm.fixation_snapshots;
CREATE POLICY fixation_snapshots_insert ON hrm.fixation_snapshots FOR INSERT TO authenticated
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17')
  );

-- 16. hrm.batch_acknowledgements (read HR/R05/R28/R27/R15/R16; INSERT only R27/FIN-06; UPDATE/DELETE blocked by trigger)
DROP POLICY IF EXISTS batch_acknowledgements_select ON hrm.batch_acknowledgements;
CREATE POLICY batch_acknowledgements_select ON hrm.batch_acknowledgements FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','AUDITOR','R28','SERVICE_CLIENT','R27','FINANCE_MANAGER','R15','ACCOUNTANT','R16')
  );
DROP POLICY IF EXISTS batch_acknowledgements_insert ON hrm.batch_acknowledgements;
CREATE POLICY batch_acknowledgements_insert ON hrm.batch_acknowledgements FOR INSERT TO authenticated
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') IN ('SERVICE_CLIENT','R27')
  );

-- Grant table privileges to authenticated role (RLS governs row visibility)
GRANT SELECT, INSERT, UPDATE, DELETE ON
  hrm.pay_components,
  hrm.pay_grades,
  hrm.pay_grade_templates,
  hrm.statutory_slabs,
  hrm.increment_policies,
  hrm.salary_fixations,
  hrm.salary_fixation_items,
  hrm.statutory_profiles,
  hrm.tax_declaration_windows,
  hrm.tax_declarations,
  hrm.pay_adjustments,
  hrm.approval_delegations,
  hrm.upstream_input_snapshots,
  hrm.payroll_fixation_batches,
  hrm.fixation_snapshots,
  hrm.batch_acknowledgements
TO authenticated;

COMMIT;
