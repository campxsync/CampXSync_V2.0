-- HRM-03 Foundation Schema, Additive V1.1 Tables, Append-Only Guards, Partitions & FORCE ROW LEVEL SECURITY
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. Preserves all existing DEV rows.

BEGIN;

-- 1. Alter existing 6 Bootstrap hrm.* attendance tables non-destructively
ALTER TABLE hrm.shifts
  ADD COLUMN IF NOT EXISTS shift_type text NOT NULL DEFAULT 'GENERAL',
  ADD COLUMN IF NOT EXISTS expected_working_minutes integer NOT NULL DEFAULT 480,
  ADD COLUMN IF NOT EXISTS cross_midnight_cutoff_time time;

ALTER TABLE hrm.shifts DROP CONSTRAINT IF EXISTS ck_shifts_shift_type;
ALTER TABLE hrm.shifts ADD CONSTRAINT ck_shifts_shift_type
  CHECK (shift_type IN ('GENERAL','MORNING','EVENING','NIGHT','ROTATIONAL','CUSTOM'));

-- 2. New V1.1 schedule table (referenced by shift_assignments & attendance_days)
CREATE TABLE IF NOT EXISTS hrm.attendance_schedules (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  code text NOT NULL,
  name text NOT NULL,
  scope_type text NOT NULL DEFAULT 'INSTITUTION' CHECK (scope_type IN ('INSTITUTION','COLLEGE','CAMPUS','DEPARTMENT','DEPARTMENT_EMP_TYPE','EMPLOYEE')),
  scope_ref_id uuid,
  working_days jsonb NOT NULL DEFAULT '["MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY","SATURDAY"]'::jsonb,
  weekly_off_days jsonb NOT NULL DEFAULT '["SUNDAY"]'::jsonb,
  timezone text NOT NULL DEFAULT 'Asia/Kolkata',
  is_active boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz,
  CONSTRAINT uq_attendance_schedules_tenant_id UNIQUE (tenant_id, id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_attendance_schedules_tenant_code
  ON hrm.attendance_schedules (tenant_id, code) WHERE deleted_at IS NULL;

ALTER TABLE hrm.shift_assignments
  ADD COLUMN IF NOT EXISTS schedule_id uuid,
  ADD COLUMN IF NOT EXISTS is_primary boolean NOT NULL DEFAULT true,
  ADD COLUMN IF NOT EXISTS scope_type text NOT NULL DEFAULT 'EMPLOYEE';

ALTER TABLE hrm.shift_assignments DROP CONSTRAINT IF EXISTS fk_shift_assignments_employee;
ALTER TABLE hrm.shift_assignments ADD CONSTRAINT fk_shift_assignments_employee
  FOREIGN KEY (tenant_id, employee_id) REFERENCES hrm.employees(tenant_id, id) ON DELETE RESTRICT;

ALTER TABLE hrm.shift_assignments DROP CONSTRAINT IF EXISTS fk_shift_assignments_shift;
ALTER TABLE hrm.shift_assignments ADD CONSTRAINT fk_shift_assignments_shift
  FOREIGN KEY (tenant_id, shift_id) REFERENCES hrm.shifts(tenant_id, id) ON DELETE RESTRICT;

ALTER TABLE hrm.shift_assignments DROP CONSTRAINT IF EXISTS fk_shift_assignments_schedule;
ALTER TABLE hrm.shift_assignments ADD CONSTRAINT fk_shift_assignments_schedule
  FOREIGN KEY (tenant_id, schedule_id) REFERENCES hrm.attendance_schedules(tenant_id, id) ON DELETE RESTRICT;

ALTER TABLE hrm.attendance_policies
  ADD COLUMN IF NOT EXISTS current_version_id uuid,
  ADD COLUMN IF NOT EXISTS scope_type text NOT NULL DEFAULT 'INSTITUTION',
  ADD COLUMN IF NOT EXISTS scope_ref_id uuid,
  ADD COLUMN IF NOT EXISTS priority integer NOT NULL DEFAULT 100,
  ADD COLUMN IF NOT EXISTS backdate_window_days integer NOT NULL DEFAULT 7;

ALTER TABLE hrm.attendance_policies DROP CONSTRAINT IF EXISTS ck_attendance_policies_scope_type;
ALTER TABLE hrm.attendance_policies ADD CONSTRAINT ck_attendance_policies_scope_type
  CHECK (scope_type IN ('INSTITUTION','COLLEGE','CAMPUS','DEPARTMENT','DEPARTMENT_EMP_TYPE','EMPLOYEE'));

CREATE TABLE IF NOT EXISTS hrm.attendance_policy_versions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  policy_id uuid NOT NULL,
  version_number integer NOT NULL,
  rules_snapshot jsonb NOT NULL DEFAULT '{}'::jsonb,
  grace_minutes integer NOT NULL DEFAULT 0,
  late_after_minutes integer NOT NULL DEFAULT 15,
  early_departure_minutes integer NOT NULL DEFAULT 15,
  min_working_minutes integer NOT NULL DEFAULT 240,
  half_day_minutes integer NOT NULL DEFAULT 240,
  full_day_minutes integer NOT NULL DEFAULT 480,
  overtime_eligible boolean NOT NULL DEFAULT false,
  overtime_after_minutes integer NOT NULL DEFAULT 480,
  missing_punch_rule text NOT NULL DEFAULT 'MARK_MISSED_PUNCH',
  backdate_window_days integer NOT NULL DEFAULT 7,
  effective_from date NOT NULL,
  effective_to date,
  published_at timestamptz NOT NULL DEFAULT now(),
  published_by uuid DEFAULT auth.uid(),
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_attendance_policy_versions_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT uq_attendance_policy_versions_num UNIQUE (tenant_id, policy_id, version_number),
  CONSTRAINT fk_attendance_policy_versions_policy FOREIGN KEY (tenant_id, policy_id) REFERENCES hrm.attendance_policies(tenant_id, id) ON DELETE RESTRICT
);

ALTER TABLE hrm.attendance_punches
  ADD COLUMN IF NOT EXISTS attendance_day_id uuid,
  ADD COLUMN IF NOT EXISTS idempotency_key text,
  ADD COLUMN IF NOT EXISTS fingerprint_hash text,
  ADD COLUMN IF NOT EXISTS site_id text,
  ADD COLUMN IF NOT EXISTS work_mode text DEFAULT 'ONSITE';

ALTER TABLE hrm.attendance_punches DROP CONSTRAINT IF EXISTS ck_attendance_punches_work_mode;
ALTER TABLE hrm.attendance_punches ADD CONSTRAINT ck_attendance_punches_work_mode
  CHECK (work_mode IS NULL OR work_mode IN ('ONSITE','WFH','OFFICIAL_DUTY','FIELD_DUTY'));

CREATE INDEX IF NOT EXISTS ix_attendance_punches_idempotency
  ON hrm.attendance_punches (tenant_id, idempotency_key, punched_at)
  WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS ix_attendance_punches_fingerprint
  ON hrm.attendance_punches (tenant_id, employee_id, fingerprint_hash, punched_at DESC)
  WHERE fingerprint_hash IS NOT NULL;

ALTER TABLE hrm.attendance_days DROP CONSTRAINT IF EXISTS ck_attendance_days_status;
ALTER TABLE hrm.attendance_days ADD CONSTRAINT ck_attendance_days_status CHECK (
  status IN (
    'SCHEDULED','PRESENT','ABSENT','HALF_DAY','ON_LEAVE','LEAVE',
    'HOLIDAY','WEEKLY_OFF','WEEK_OFF','WORK_FROM_HOME','OFFICIAL_DUTY','ON_DUTY','MISSING_PUNCH','LOP'
  )
);

ALTER TABLE hrm.attendance_days
  ADD COLUMN IF NOT EXISTS lifecycle_state text NOT NULL DEFAULT 'SCHEDULED',
  ADD COLUMN IF NOT EXISTS is_early_departure boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS is_overtime boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS late_minutes integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS early_departure_minutes integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS leave_attendance_conflict boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS reconciliation_status text,
  ADD COLUMN IF NOT EXISTS policy_version_id uuid,
  ADD COLUMN IF NOT EXISTS schedule_id uuid,
  ADD COLUMN IF NOT EXISTS finalized_at timestamptz,
  ADD COLUMN IF NOT EXISTS processed_at timestamptz;

ALTER TABLE hrm.attendance_days DROP CONSTRAINT IF EXISTS ck_attendance_days_lifecycle_state;
ALTER TABLE hrm.attendance_days ADD CONSTRAINT ck_attendance_days_lifecycle_state
  CHECK (lifecycle_state IN ('SCHEDULED','CHECKED_IN','CHECKED_OUT','MISSED_PUNCH','REGULARIZATION','CALCULATED','FINALIZED','PROCESSED'));

ALTER TABLE hrm.attendance_days DROP CONSTRAINT IF EXISTS ck_attendance_days_reconciliation_status;
ALTER TABLE hrm.attendance_days ADD CONSTRAINT ck_attendance_days_reconciliation_status
  CHECK (reconciliation_status IS NULL OR reconciliation_status IN ('PENDING','RECONCILED','RECONCILIATION_DEFERRED'));

CREATE INDEX IF NOT EXISTS ix_attendance_days_tenant_date_lifecycle
  ON hrm.attendance_days (tenant_id, attendance_date, lifecycle_state);

ALTER TABLE hrm.attendance_regularizations DROP CONSTRAINT IF EXISTS ck_attendance_regularizations_request_type;
ALTER TABLE hrm.attendance_regularizations ADD CONSTRAINT ck_attendance_regularizations_request_type CHECK (
  request_type IN (
    'MISSED_CHECK_IN','MISSED_CHECK_OUT','INCORRECT_ATTENDANCE','WRONG_SHIFT','WRONG_STATUS',
    'WORK_FROM_HOME','OFFICIAL_DUTY','FIELD_DUTY','MISSED_PUNCH','ON_DUTY','CORRECTION','ADJUSTMENT'
  )
);

ALTER TABLE hrm.attendance_regularizations DROP CONSTRAINT IF EXISTS ck_attendance_regularizations_status;
ALTER TABLE hrm.attendance_regularizations ADD CONSTRAINT ck_attendance_regularizations_status CHECK (
  status IN ('DRAFT','SUBMITTED','PENDING_APPROVAL','PENDING','RETURNED','APPROVED','REJECTED','FINALIZED','CANCELLED','WITHDRAWN')
);

ALTER TABLE hrm.attendance_regularizations
  ADD COLUMN IF NOT EXISTS attendance_day_id uuid,
  ADD COLUMN IF NOT EXISTS document_ref_id uuid,
  ADD COLUMN IF NOT EXISTS assigned_approver_id uuid,
  ADD COLUMN IF NOT EXISTS on_behalf_by_actor_id uuid,
  ADD COLUMN IF NOT EXISTS proposed_shift_id uuid,
  ADD COLUMN IF NOT EXISTS proposed_status text,
  ADD COLUMN IF NOT EXISTS submitted_at timestamptz,
  ADD COLUMN IF NOT EXISTS decided_at timestamptz;

CREATE INDEX IF NOT EXISTS ix_attendance_regularizations_approver_status
  ON hrm.attendance_regularizations (tenant_id, assigned_approver_id, status);

-- 3. Remaining New V1.1 Tables
CREATE TABLE IF NOT EXISTS hrm.attendance_calculations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  attendance_day_id uuid NOT NULL,
  employee_id uuid NOT NULL,
  attendance_date date NOT NULL,
  policy_version_id uuid NOT NULL,
  shift_id uuid,
  schedule_id uuid,
  scheduled_start timestamptz,
  scheduled_end timestamptz,
  actual_first_in timestamptz,
  actual_last_out timestamptz,
  worked_minutes integer NOT NULL DEFAULT 0,
  break_deducted_minutes integer NOT NULL DEFAULT 0,
  late_minutes integer NOT NULL DEFAULT 0,
  early_departure_minutes integer NOT NULL DEFAULT 0,
  overtime_minutes integer NOT NULL DEFAULT 0,
  derived_status text NOT NULL,
  condition_flags jsonb NOT NULL DEFAULT '[]'::jsonb,
  calculated_at timestamptz NOT NULL DEFAULT now(),
  calculation_hash text,
  CONSTRAINT uq_attendance_calculations_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_attendance_calc_day FOREIGN KEY (tenant_id, attendance_day_id) REFERENCES hrm.attendance_days(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_attendance_calc_pv FOREIGN KEY (tenant_id, policy_version_id) REFERENCES hrm.attendance_policy_versions(tenant_id, id) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS ix_attendance_calculations_day
  ON hrm.attendance_calculations (tenant_id, attendance_day_id, calculated_at DESC);

CREATE TABLE IF NOT EXISTS hrm.attendance_regularization_approvals (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  regularization_id uuid NOT NULL,
  step_no integer NOT NULL DEFAULT 1,
  decision text NOT NULL CHECK (decision IN ('APPROVED','REJECTED','RETURNED','EXTERNAL_RECORDED')),
  approved_by_actor_id uuid NOT NULL,
  delegated_from_actor_id uuid,
  delegation_id uuid,
  external_approval_ref text,
  remarks text NOT NULL,
  decided_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_attendance_reg_approvals_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_attendance_reg_approvals_reg FOREIGN KEY (tenant_id, regularization_id) REFERENCES hrm.attendance_regularizations(tenant_id, id) ON DELETE RESTRICT
);

CREATE TABLE IF NOT EXISTS hrm.attendance_delegations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  delegator_id uuid NOT NULL,
  delegate_id uuid NOT NULL,
  scope_type text NOT NULL CHECK (scope_type IN ('DEPARTMENT','COLLEGE')),
  scope_ref_id uuid NOT NULL,
  valid_from date NOT NULL,
  valid_to date NOT NULL,
  revoked_at timestamptz,
  revoked_by uuid,
  reason text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT ck_attendance_delegations_no_self CHECK (delegator_id <> delegate_id),
  CONSTRAINT ck_attendance_delegations_dates CHECK (valid_to >= valid_from),
  CONSTRAINT uq_attendance_delegations_tenant_id UNIQUE (tenant_id, id)
);

CREATE TABLE IF NOT EXISTS hrm.attendance_adjustments (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  attendance_day_id uuid NOT NULL,
  employee_id uuid NOT NULL,
  regularization_id uuid,
  adjustment_type text NOT NULL CHECK (adjustment_type IN ('REGULARIZATION_APPROVAL','ADMIN_ADJUSTMENT','LEAVE_RECONCILIATION','POST_FINALIZATION_RESTATEMENT')),
  reason_code text NOT NULL,
  before_state jsonb NOT NULL DEFAULT '{}'::jsonb,
  after_state jsonb NOT NULL DEFAULT '{}'::jsonb,
  actor_id uuid NOT NULL,
  correlation_id text,
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_attendance_adjustments_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_attendance_adjustments_day FOREIGN KEY (tenant_id, attendance_day_id) REFERENCES hrm.attendance_days(tenant_id, id) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS ix_attendance_adjustments_day
  ON hrm.attendance_adjustments (tenant_id, attendance_day_id, created_at DESC);

CREATE TABLE IF NOT EXISTS hrm.attendance_daily_summaries (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  college_id uuid,
  department_id uuid,
  summary_date date NOT NULL,
  total_employees integer NOT NULL DEFAULT 0,
  present_count integer NOT NULL DEFAULT 0,
  absent_count integer NOT NULL DEFAULT 0,
  half_day_count integer NOT NULL DEFAULT 0,
  on_leave_count integer NOT NULL DEFAULT 0,
  holiday_count integer NOT NULL DEFAULT 0,
  weekly_off_count integer NOT NULL DEFAULT 0,
  late_count integer NOT NULL DEFAULT 0,
  overtime_minutes_total integer NOT NULL DEFAULT 0,
  rebuilt_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_attendance_daily_summaries_key UNIQUE (tenant_id, college_id, department_id, summary_date)
);

CREATE TABLE IF NOT EXISTS hrm.attendance_monthly_summaries (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  employee_id uuid NOT NULL,
  summary_year smallint NOT NULL,
  summary_month smallint NOT NULL,
  present_days numeric(5,2) NOT NULL DEFAULT 0,
  absent_days numeric(5,2) NOT NULL DEFAULT 0,
  half_days numeric(5,2) NOT NULL DEFAULT 0,
  leave_days numeric(5,2) NOT NULL DEFAULT 0,
  holiday_days numeric(5,2) NOT NULL DEFAULT 0,
  weekly_off_days numeric(5,2) NOT NULL DEFAULT 0,
  late_count integer NOT NULL DEFAULT 0,
  early_departure_count integer NOT NULL DEFAULT 0,
  worked_minutes_total integer NOT NULL DEFAULT 0,
  overtime_minutes_total integer NOT NULL DEFAULT 0,
  finalized_days integer NOT NULL DEFAULT 0,
  processed_days integer NOT NULL DEFAULT 0,
  rebuilt_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_attendance_monthly_summaries_key UNIQUE (tenant_id, employee_id, summary_year, summary_month)
);

CREATE TABLE IF NOT EXISTS hrm.attendance_history (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  entity_type text NOT NULL,
  entity_id uuid NOT NULL,
  from_state text,
  to_state text NOT NULL,
  action text NOT NULL,
  actor_id uuid NOT NULL,
  delegated_from_actor_id uuid,
  note text,
  correlation_id text,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_attendance_history_entity
  ON hrm.attendance_history (tenant_id, entity_type, entity_id, created_at DESC);

CREATE TABLE IF NOT EXISTS hrm.attendance_idempotency_keys (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  idempotency_key text NOT NULL,
  actor_id uuid NOT NULL,
  request_method text NOT NULL,
  request_path text NOT NULL,
  request_hash text NOT NULL,
  response_status integer NOT NULL,
  response_body jsonb NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL DEFAULT (now() + interval '24 hours'),
  CONSTRAINT uq_attendance_idempotency_key UNIQUE (tenant_id, idempotency_key, request_method, request_path)
);

-- 4. Enable + FORCE RLS on all 16 HRM-03 tables
ALTER TABLE hrm.shifts ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.shifts FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.shift_assignments ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.shift_assignments FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_policies ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_policies FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_punches ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_punches FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_days ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_days FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_regularizations ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_regularizations FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_schedules ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_schedules FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_policy_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_policy_versions FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_calculations ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_calculations FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_regularization_approvals ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_regularization_approvals FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_delegations ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_delegations FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_adjustments ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_adjustments FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_daily_summaries ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_daily_summaries FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_monthly_summaries ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_monthly_summaries FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_history FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_idempotency_keys ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_idempotency_keys FORCE ROW LEVEL SECURITY;

-- 5. Grants to authenticated
GRANT SELECT, INSERT, UPDATE, DELETE ON
  hrm.shifts, hrm.shift_assignments, hrm.attendance_policies, hrm.attendance_days,
  hrm.attendance_regularizations, hrm.attendance_schedules, hrm.attendance_policy_versions,
  hrm.attendance_calculations, hrm.attendance_regularization_approvals, hrm.attendance_delegations,
  hrm.attendance_daily_summaries, hrm.attendance_monthly_summaries, hrm.attendance_idempotency_keys
  TO authenticated;

GRANT SELECT, INSERT ON
  hrm.attendance_punches, hrm.attendance_adjustments, hrm.attendance_history
  TO authenticated;

-- 6. Append-Only Triggers (BEFORE UPDATE OR DELETE) on attendance_punches, attendance_adjustments, attendance_history
DROP TRIGGER IF EXISTS trg_attendance_punches_append_only ON hrm.attendance_punches;
CREATE TRIGGER trg_attendance_punches_append_only
  BEFORE UPDATE OR DELETE ON hrm.attendance_punches
  FOR EACH ROW EXECUTE FUNCTION sys.forbid_mutation();

DROP TRIGGER IF EXISTS trg_attendance_adjustments_append_only ON hrm.attendance_adjustments;
CREATE TRIGGER trg_attendance_adjustments_append_only
  BEFORE UPDATE OR DELETE ON hrm.attendance_adjustments
  FOR EACH ROW EXECUTE FUNCTION sys.forbid_mutation();

DROP TRIGGER IF EXISTS trg_attendance_history_append_only ON hrm.attendance_history;
CREATE TRIGGER trg_attendance_history_append_only
  BEFORE UPDATE OR DELETE ON hrm.attendance_history
  FOR EACH ROW EXECUTE FUNCTION sys.forbid_mutation();

-- 7. RLS Policies (preserving tenant isolation, self-scope, and Auditor R28 raw-punch restriction)
DROP POLICY IF EXISTS attendance_punches_select ON hrm.attendance_punches;
CREATE POLICY attendance_punches_select ON hrm.attendance_punches FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm03.view.all'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm03.view.all', false))
      OR ((SELECT iam.has_permission('hrm03.view.own')) AND employee_id = (SELECT core.current_employee_id()))
    )
  );
DROP POLICY IF EXISTS attendance_punches_insert ON hrm.attendance_punches;
CREATE POLICY attendance_punches_insert ON hrm.attendance_punches FOR INSERT TO authenticated
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm03.write'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm03.write', true))
      OR ((SELECT iam.has_permission('hrm03.write.own')) AND employee_id = (SELECT core.current_employee_id()))
    )
  );

DROP POLICY IF EXISTS attendance_days_insert ON hrm.attendance_days;
CREATE POLICY attendance_days_insert ON hrm.attendance_days FOR INSERT TO authenticated
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm03.write'))
      OR (SELECT iam.has_permission('hrm03.manage'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm03.write', true))
      OR ((SELECT iam.has_permission('hrm03.write.own')) AND employee_id = (SELECT core.current_employee_id()))
    )
  );
DROP POLICY IF EXISTS attendance_days_update ON hrm.attendance_days;
CREATE POLICY attendance_days_update ON hrm.attendance_days FOR UPDATE TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm03.write'))
      OR (SELECT iam.has_permission('hrm03.manage'))
      OR (SELECT iam.has_permission('hrm03.review'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm03.write', true))
      OR ((SELECT iam.has_permission('hrm03.write.own')) AND employee_id = (SELECT core.current_employee_id()))
    )
  )
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS attendance_regularizations_update ON hrm.attendance_regularizations;
CREATE POLICY attendance_regularizations_update ON hrm.attendance_regularizations FOR UPDATE TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm03.write'))
      OR (SELECT iam.has_permission('hrm03.manage'))
      OR (SELECT iam.has_permission('hrm03.review'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm03.write', true))
      OR ((SELECT iam.has_permission('hrm03.write.own')) AND employee_id = (SELECT core.current_employee_id()))
    )
  )
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS attendance_schedules_select ON hrm.attendance_schedules;
CREATE POLICY attendance_schedules_select ON hrm.attendance_schedules FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS attendance_schedules_write ON hrm.attendance_schedules;
CREATE POLICY attendance_schedules_write ON hrm.attendance_schedules FOR ALL TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()) AND ((SELECT iam.has_permission('hrm03.manage')) OR (SELECT iam.has_permission('hrm03.write'))))
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()) AND ((SELECT iam.has_permission('hrm03.manage')) OR (SELECT iam.has_permission('hrm03.write'))));

DROP POLICY IF EXISTS attendance_policy_versions_select ON hrm.attendance_policy_versions;
CREATE POLICY attendance_policy_versions_select ON hrm.attendance_policy_versions FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS attendance_policy_versions_write ON hrm.attendance_policy_versions;
CREATE POLICY attendance_policy_versions_write ON hrm.attendance_policy_versions FOR ALL TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()) AND ((SELECT iam.has_permission('hrm03.manage')) OR (SELECT iam.has_permission('hrm03.write'))))
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()) AND ((SELECT iam.has_permission('hrm03.manage')) OR (SELECT iam.has_permission('hrm03.write'))));

DROP POLICY IF EXISTS attendance_calculations_select ON hrm.attendance_calculations;
CREATE POLICY attendance_calculations_select ON hrm.attendance_calculations FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm03.view.all'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm03.view.all', false))
      OR employee_id = (SELECT core.current_employee_id())
    )
  );
DROP POLICY IF EXISTS attendance_calculations_write ON hrm.attendance_calculations;
CREATE POLICY attendance_calculations_write ON hrm.attendance_calculations FOR ALL TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()))
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS attendance_reg_approvals_select ON hrm.attendance_regularization_approvals;
CREATE POLICY attendance_reg_approvals_select ON hrm.attendance_regularization_approvals FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS attendance_reg_approvals_insert ON hrm.attendance_regularization_approvals;
CREATE POLICY attendance_reg_approvals_insert ON hrm.attendance_regularization_approvals FOR INSERT TO authenticated
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS attendance_delegations_select ON hrm.attendance_delegations;
CREATE POLICY attendance_delegations_select ON hrm.attendance_delegations FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS attendance_delegations_write ON hrm.attendance_delegations;
CREATE POLICY attendance_delegations_write ON hrm.attendance_delegations FOR ALL TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()))
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS attendance_adjustments_select ON hrm.attendance_adjustments;
CREATE POLICY attendance_adjustments_select ON hrm.attendance_adjustments FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm03.view.all'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm03.view.all', false))
      OR employee_id = (SELECT core.current_employee_id())
    )
  );
DROP POLICY IF EXISTS attendance_adjustments_insert ON hrm.attendance_adjustments;
CREATE POLICY attendance_adjustments_insert ON hrm.attendance_adjustments FOR INSERT TO authenticated
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS attendance_daily_summaries_select ON hrm.attendance_daily_summaries;
CREATE POLICY attendance_daily_summaries_select ON hrm.attendance_daily_summaries FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS attendance_daily_summaries_write ON hrm.attendance_daily_summaries;
CREATE POLICY attendance_daily_summaries_write ON hrm.attendance_daily_summaries FOR ALL TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()))
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS attendance_monthly_summaries_select ON hrm.attendance_monthly_summaries;
CREATE POLICY attendance_monthly_summaries_select ON hrm.attendance_monthly_summaries FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm03.view.all'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm03.view.all', false))
      OR employee_id = (SELECT core.current_employee_id())
    )
  );
DROP POLICY IF EXISTS attendance_monthly_summaries_write ON hrm.attendance_monthly_summaries;
CREATE POLICY attendance_monthly_summaries_write ON hrm.attendance_monthly_summaries FOR ALL TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()))
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS attendance_history_select ON hrm.attendance_history;
CREATE POLICY attendance_history_select ON hrm.attendance_history FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS attendance_history_insert ON hrm.attendance_history;
CREATE POLICY attendance_history_insert ON hrm.attendance_history FOR INSERT TO authenticated
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS attendance_idempotency_select ON hrm.attendance_idempotency_keys;
CREATE POLICY attendance_idempotency_select ON hrm.attendance_idempotency_keys FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS attendance_idempotency_insert ON hrm.attendance_idempotency_keys;
CREATE POLICY attendance_idempotency_insert ON hrm.attendance_idempotency_keys FOR INSERT TO authenticated
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

-- 8. Ensure 2027+ monthly partitions for hrm.attendance_punches
SELECT sys.ensure_partitions(12);

COMMIT;
