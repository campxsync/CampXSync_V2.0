-- HRM-02 Foundation Schema, Additive V1.1 Tables, Append-Only Guards & FORCE ROW LEVEL SECURITY
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. Preserves all existing DEV rows.

BEGIN;

-- 1. Alter existing 6 Bootstrap hrm.leave_* tables non-destructively
ALTER TABLE hrm.leave_types
  ADD COLUMN IF NOT EXISTS half_day_enabled boolean NOT NULL DEFAULT true,
  ADD COLUMN IF NOT EXISTS attachment_threshold_days numeric(5,2),
  ADD COLUMN IF NOT EXISTS is_duty_leave boolean NOT NULL DEFAULT false;

ALTER TABLE hrm.leave_policies
  ADD COLUMN IF NOT EXISTS current_version_id uuid,
  ADD COLUMN IF NOT EXISTS allow_negative_balance boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS allow_lwp_fallback boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS allow_overlap boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS backdate_limit_days integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS blackout_windows jsonb NOT NULL DEFAULT '[]'::jsonb,
  ADD COLUMN IF NOT EXISTS emergency_proof_grace_days integer;

ALTER TABLE hrm.leave_entitlements
  ADD COLUMN IF NOT EXISTS policy_version_id uuid,
  ADD COLUMN IF NOT EXISTS rule_id uuid,
  ADD COLUMN IF NOT EXISTS prorated_days numeric(18,2) NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS lapsed_days numeric(18,2) NOT NULL DEFAULT 0;

ALTER TABLE hrm.leave_applications DROP CONSTRAINT IF EXISTS ck_leave_applications_status;
ALTER TABLE hrm.leave_applications ADD CONSTRAINT ck_leave_applications_status CHECK (
  status IN (
    'DRAFT',
    'SUBMITTED',
    'PENDING_APPROVAL',
    'RETURNED',
    'REJECTED',
    'APPROVED',
    'SCHEDULED',
    'AVAILED',
    'COMPLETED',
    'CANCELLED',
    'WITHDRAWN'
  )
);

ALTER TABLE hrm.leave_applications
  ADD COLUMN IF NOT EXISTS policy_version_id uuid,
  ADD COLUMN IF NOT EXISTS half_day_slot text DEFAULT 'FULL_DAY',
  ADD COLUMN IF NOT EXISTS document_ref_id uuid,
  ADD COLUMN IF NOT EXISTS on_behalf_by_actor_id uuid,
  ADD COLUMN IF NOT EXISTS assigned_approver_id uuid,
  ADD COLUMN IF NOT EXISTS assigned_scope_type text,
  ADD COLUMN IF NOT EXISTS assigned_scope_ref_id uuid,
  ADD COLUMN IF NOT EXISTS attendance_conflict_flag boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS deferred_proof_due_at timestamptz,
  ADD COLUMN IF NOT EXISTS submitted_at timestamptz,
  ADD COLUMN IF NOT EXISTS decided_at timestamptz;

ALTER TABLE hrm.leave_applications DROP CONSTRAINT IF EXISTS ck_leave_applications_half_day_slot;
ALTER TABLE hrm.leave_applications ADD CONSTRAINT ck_leave_applications_half_day_slot
  CHECK (half_day_slot IS NULL OR half_day_slot IN ('FULL_DAY', 'FIRST_HALF', 'SECOND_HALF'));

ALTER TABLE hrm.leave_application_days
  ADD COLUMN IF NOT EXISTS half_day_slot text NOT NULL DEFAULT 'FULL_DAY',
  ADD COLUMN IF NOT EXISTS is_weekly_off boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS is_sandwich_counted boolean NOT NULL DEFAULT false;

ALTER TABLE hrm.leave_ledger DROP CONSTRAINT IF EXISTS ck_leave_ledger_entry_type;
ALTER TABLE hrm.leave_ledger ADD CONSTRAINT ck_leave_ledger_entry_type CHECK (
  entry_type IN (
    'OPENING', 'OPENING_BALANCE', 'ALLOCATION', 'ACCRUAL',
    'RESERVE', 'RELEASE', 'CONSUMED', 'COMP_OFF_CREDIT',
    'CARRY_FORWARD', 'LAPSED', 'EXPIRY', 'ENCASHED',
    'ADJUSTMENT', 'RESTORATION', 'CANCELLATION_REVERSAL'
  )
);

ALTER TABLE hrm.leave_ledger
  ADD COLUMN IF NOT EXISTS balance_before numeric(18,2),
  ADD COLUMN IF NOT EXISTS balance_after numeric(18,2),
  ADD COLUMN IF NOT EXISTS reason_code text,
  ADD COLUMN IF NOT EXISTS correlation_id text,
  ADD COLUMN IF NOT EXISTS evidence_ref text;

-- 2. New V1.1 Tables
CREATE TABLE IF NOT EXISTS hrm.leave_policy_versions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  policy_id uuid NOT NULL,
  version_number integer NOT NULL,
  rules_snapshot jsonb NOT NULL,
  effective_from date NOT NULL,
  effective_to date,
  published_at timestamptz NOT NULL DEFAULT now(),
  published_by uuid,
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_leave_policy_versions_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT uq_leave_policy_versions_num UNIQUE (tenant_id, policy_id, version_number),
  CONSTRAINT fk_leave_policy_versions_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id),
  CONSTRAINT fk_leave_policy_versions_policy FOREIGN KEY (tenant_id, policy_id) REFERENCES hrm.leave_policies(tenant_id, id)
);

CREATE TABLE IF NOT EXISTS hrm.leave_entitlement_rules (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  policy_version_id uuid NOT NULL,
  accrual_frequency text NOT NULL DEFAULT 'ANNUAL_UPFRONT',
  annual_quota numeric(18,2) NOT NULL DEFAULT 0,
  joining_proration_mode text NOT NULL DEFAULT 'PRO_RATA_MONTH',
  probation_eligible boolean NOT NULL DEFAULT false,
  carry_forward_cap numeric(18,2) NOT NULL DEFAULT 0,
  expiry_months integer,
  encashable_cap numeric(18,2) NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz,
  CONSTRAINT ck_leave_ent_rules_freq CHECK (accrual_frequency IN ('ANNUAL_UPFRONT', 'MONTHLY', 'NONE')),
  CONSTRAINT uq_leave_ent_rules_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_leave_ent_rules_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id),
  CONSTRAINT fk_leave_ent_rules_pv FOREIGN KEY (tenant_id, policy_version_id) REFERENCES hrm.leave_policy_versions(tenant_id, id)
);

CREATE TABLE IF NOT EXISTS hrm.employee_leave_balances (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  employee_id uuid NOT NULL,
  leave_type_id uuid NOT NULL,
  leave_period_year smallint NOT NULL,
  opening_days numeric(18,2) NOT NULL DEFAULT 0,
  allocated_days numeric(18,2) NOT NULL DEFAULT 0,
  adjustment_days numeric(18,2) NOT NULL DEFAULT 0,
  restored_days numeric(18,2) NOT NULL DEFAULT 0,
  consumed_days numeric(18,2) NOT NULL DEFAULT 0,
  reserved_days numeric(18,2) NOT NULL DEFAULT 0,
  lapsed_days numeric(18,2) NOT NULL DEFAULT 0,
  updated_at timestamptz NOT NULL DEFAULT now(),
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT uq_emp_leave_balances_emp_type_year UNIQUE (tenant_id, employee_id, leave_type_id, leave_period_year),
  CONSTRAINT fk_emp_leave_balances_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id),
  CONSTRAINT fk_emp_leave_balances_emp FOREIGN KEY (tenant_id, employee_id) REFERENCES hrm.employees(tenant_id, id),
  CONSTRAINT fk_emp_leave_balances_type FOREIGN KEY (tenant_id, leave_type_id) REFERENCES hrm.leave_types(tenant_id, id)
);

CREATE TABLE IF NOT EXISTS hrm.leave_approvals (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  application_id uuid NOT NULL,
  step_no integer NOT NULL DEFAULT 1,
  decision text NOT NULL,
  approved_by_actor_id uuid NOT NULL,
  delegated_from_actor_id uuid,
  delegation_id uuid,
  remarks text,
  decided_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT ck_leave_approvals_decision CHECK (decision IN ('APPROVED', 'REJECTED', 'RETURNED')),
  CONSTRAINT fk_leave_approvals_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id),
  CONSTRAINT fk_leave_approvals_app FOREIGN KEY (tenant_id, application_id) REFERENCES hrm.leave_applications(tenant_id, id)
);

CREATE TABLE IF NOT EXISTS hrm.leave_delegations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  delegator_id uuid NOT NULL,
  delegate_id uuid NOT NULL,
  scope_type text NOT NULL,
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
  CONSTRAINT ck_leave_delegations_scope CHECK (scope_type IN ('DEPARTMENT', 'COLLEGE')),
  CONSTRAINT ck_leave_delegations_no_self CHECK (delegator_id <> delegate_id),
  CONSTRAINT ck_leave_delegations_dates CHECK (valid_to >= valid_from),
  CONSTRAINT uq_leave_delegations_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_leave_delegations_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id)
);

CREATE TABLE IF NOT EXISTS hrm.leave_cancellations_modifications (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  application_id uuid NOT NULL,
  modification_type text NOT NULL,
  requested_by_actor_id uuid NOT NULL,
  approved_by_actor_id uuid,
  original_from_date date NOT NULL,
  original_to_date date NOT NULL,
  revised_from_date date,
  revised_to_date date,
  restored_days numeric(18,2) NOT NULL DEFAULT 0,
  reason text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT ck_leave_mod_type CHECK (modification_type IN ('FULL_CANCEL', 'PARTIAL_CANCEL', 'CURTAILMENT', 'RECALL')),
  CONSTRAINT fk_leave_mod_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id),
  CONSTRAINT fk_leave_mod_app FOREIGN KEY (tenant_id, application_id) REFERENCES hrm.leave_applications(tenant_id, id)
);

CREATE TABLE IF NOT EXISTS hrm.holiday_calendars (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  college_id uuid,
  campus_id uuid,
  core_calendar_id uuid,
  calendar_year smallint NOT NULL,
  holiday_date date NOT NULL,
  title text NOT NULL,
  holiday_type text NOT NULL DEFAULT 'INSTITUTIONAL',
  weekly_off_days jsonb NOT NULL DEFAULT '["SUNDAY"]'::jsonb,
  is_active boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz,
  CONSTRAINT ck_holiday_calendars_type CHECK (holiday_type IN ('INSTITUTIONAL', 'REGIONAL', 'ACADEMIC_VACATION', 'RESTRICTED')),
  CONSTRAINT fk_holiday_calendars_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id)
);

CREATE TABLE IF NOT EXISTS hrm.leave_history (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  application_id uuid NOT NULL,
  from_status text,
  to_status text NOT NULL,
  action text NOT NULL,
  actor_id uuid NOT NULL,
  delegated_from_actor_id uuid,
  note text,
  correlation_id text,
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT fk_leave_history_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id),
  CONSTRAINT fk_leave_history_app FOREIGN KEY (tenant_id, application_id) REFERENCES hrm.leave_applications(tenant_id, id)
);

CREATE TABLE IF NOT EXISTS hrm.leave_idempotency_keys (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  idempotency_key text NOT NULL,
  actor_id uuid NOT NULL,
  request_method text NOT NULL,
  request_path text NOT NULL,
  request_hash text NOT NULL,
  response_status integer NOT NULL,
  response_body jsonb NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL DEFAULT (now() + interval '24 hours'),
  CONSTRAINT uq_leave_idempotency_key UNIQUE (tenant_id, idempotency_key, request_method, request_path),
  CONSTRAINT fk_leave_idempotency_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id)
);

-- 3. Justified Indexes
CREATE INDEX IF NOT EXISTS ix_leave_balances_emp_year
  ON hrm.employee_leave_balances (tenant_id, employee_id, leave_period_year);
CREATE INDEX IF NOT EXISTS ix_leave_apps_approver_status
  ON hrm.leave_applications (tenant_id, assigned_approver_id, status) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS ix_leave_apps_overlap
  ON hrm.leave_applications (tenant_id, employee_id, from_date, to_date)
  WHERE status IN ('PENDING_APPROVAL','APPROVED','SCHEDULED','AVAILED') AND deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS ix_leave_delegations_active
  ON hrm.leave_delegations (tenant_id, delegate_id, valid_from, valid_to) WHERE revoked_at IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_holiday_calendars_tenant_college_date
  ON hrm.holiday_calendars (tenant_id, COALESCE(college_id, '00000000-0000-0000-0000-000000000000'::uuid), holiday_date)
  WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS ix_holiday_calendars_lookup
  ON hrm.holiday_calendars (tenant_id, college_id, holiday_date) WHERE deleted_at IS NULL AND is_active = true;
CREATE INDEX IF NOT EXISTS ix_leave_history_app_created
  ON hrm.leave_history (tenant_id, application_id, created_at);
CREATE INDEX IF NOT EXISTS ix_leave_idempotency_expires
  ON hrm.leave_idempotency_keys (expires_at);

-- 4. Append-Only Triggers on hrm.leave_ledger and hrm.leave_history
CREATE OR REPLACE FUNCTION hrm.prevent_leave_append_only_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
  RAISE EXCEPTION 'Table %.% is append-only; UPDATE and DELETE are forbidden', TG_TABLE_SCHEMA, TG_TABLE_NAME;
END;
$$;

DROP TRIGGER IF EXISTS trg_leave_ledger_append_only ON hrm.leave_ledger;
CREATE TRIGGER trg_leave_ledger_append_only
  BEFORE UPDATE OR DELETE ON hrm.leave_ledger
  FOR EACH ROW EXECUTE FUNCTION hrm.prevent_leave_append_only_mutation();

DROP TRIGGER IF EXISTS trg_leave_history_append_only ON hrm.leave_history;
CREATE TRIGGER trg_leave_history_append_only
  BEFORE UPDATE OR DELETE ON hrm.leave_history
  FOR EACH ROW EXECUTE FUNCTION hrm.prevent_leave_append_only_mutation();

-- 5. Grants to authenticated
GRANT SELECT, INSERT, UPDATE, DELETE ON hrm.leave_policy_versions TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON hrm.leave_entitlement_rules TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON hrm.employee_leave_balances TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON hrm.leave_approvals TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON hrm.leave_delegations TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON hrm.leave_cancellations_modifications TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON hrm.holiday_calendars TO authenticated;
GRANT SELECT, INSERT ON hrm.leave_history TO authenticated;
GRANT SELECT, INSERT ON hrm.leave_idempotency_keys TO authenticated;
REVOKE UPDATE, DELETE ON hrm.leave_ledger FROM authenticated;
REVOKE UPDATE, DELETE ON hrm.leave_history FROM authenticated;

-- 6. Enable + FORCE ROW LEVEL SECURITY on all 15 HRM-02 tables
ALTER TABLE hrm.leave_types ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_types FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_policies ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_policies FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_policy_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_policy_versions FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_entitlement_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_entitlement_rules FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_entitlements ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_entitlements FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.employee_leave_balances ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.employee_leave_balances FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_applications ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_applications FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_application_days ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_application_days FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_approvals ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_approvals FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_delegations ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_delegations FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_cancellations_modifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_cancellations_modifications FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_ledger FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.holiday_calendars ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.holiday_calendars FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_history FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_idempotency_keys ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_idempotency_keys FORCE ROW LEVEL SECURITY;

-- 7. RLS Policies for new V1.1 tables (tenant_id = core.current_tenant_id() + role/scope checks)
DROP POLICY IF EXISTS leave_policy_versions_select ON hrm.leave_policy_versions;
CREATE POLICY leave_policy_versions_select ON hrm.leave_policy_versions FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS leave_policy_versions_insert ON hrm.leave_policy_versions;
CREATE POLICY leave_policy_versions_insert ON hrm.leave_policy_versions FOR INSERT TO authenticated
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()) AND ((SELECT iam.has_permission('hrm02.manage')) OR (SELECT iam.has_permission('hrm02.write'))));

DROP POLICY IF EXISTS leave_ent_rules_select ON hrm.leave_entitlement_rules;
CREATE POLICY leave_ent_rules_select ON hrm.leave_entitlement_rules FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS leave_ent_rules_write ON hrm.leave_entitlement_rules;
CREATE POLICY leave_ent_rules_write ON hrm.leave_entitlement_rules FOR ALL TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()) AND ((SELECT iam.has_permission('hrm02.manage')) OR (SELECT iam.has_permission('hrm02.write'))))
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()) AND ((SELECT iam.has_permission('hrm02.manage')) OR (SELECT iam.has_permission('hrm02.write'))));

DROP POLICY IF EXISTS emp_leave_balances_select ON hrm.employee_leave_balances;
CREATE POLICY emp_leave_balances_select ON hrm.employee_leave_balances FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm02.view.all'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm02.view.all', false))
      OR employee_id = (SELECT core.current_employee_id())
    )
  );
DROP POLICY IF EXISTS emp_leave_balances_write ON hrm.employee_leave_balances;
CREATE POLICY emp_leave_balances_write ON hrm.employee_leave_balances FOR ALL TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()))
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS leave_approvals_select ON hrm.leave_approvals;
CREATE POLICY leave_approvals_select ON hrm.leave_approvals FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS leave_approvals_insert ON hrm.leave_approvals;
CREATE POLICY leave_approvals_insert ON hrm.leave_approvals FOR INSERT TO authenticated
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS leave_delegations_select ON hrm.leave_delegations;
CREATE POLICY leave_delegations_select ON hrm.leave_delegations FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS leave_delegations_write ON hrm.leave_delegations;
CREATE POLICY leave_delegations_write ON hrm.leave_delegations FOR ALL TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()))
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS leave_mod_select ON hrm.leave_cancellations_modifications;
CREATE POLICY leave_mod_select ON hrm.leave_cancellations_modifications FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS leave_mod_insert ON hrm.leave_cancellations_modifications;
CREATE POLICY leave_mod_insert ON hrm.leave_cancellations_modifications FOR INSERT TO authenticated
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS holiday_calendars_select ON hrm.holiday_calendars;
CREATE POLICY holiday_calendars_select ON hrm.holiday_calendars FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS holiday_calendars_write ON hrm.holiday_calendars;
CREATE POLICY holiday_calendars_write ON hrm.holiday_calendars FOR ALL TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()) AND ((SELECT iam.has_permission('hrm02.manage')) OR (SELECT iam.has_permission('hrm02.write'))))
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()) AND ((SELECT iam.has_permission('hrm02.manage')) OR (SELECT iam.has_permission('hrm02.write'))));

DROP POLICY IF EXISTS leave_history_select ON hrm.leave_history;
CREATE POLICY leave_history_select ON hrm.leave_history FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS leave_history_insert ON hrm.leave_history;
CREATE POLICY leave_history_insert ON hrm.leave_history FOR INSERT TO authenticated
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS leave_idempotency_select ON hrm.leave_idempotency_keys;
CREATE POLICY leave_idempotency_select ON hrm.leave_idempotency_keys FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));
DROP POLICY IF EXISTS leave_idempotency_insert ON hrm.leave_idempotency_keys;
CREATE POLICY leave_idempotency_insert ON hrm.leave_idempotency_keys FOR INSERT TO authenticated
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

-- Ensure leave_applications_update allows approvers (hrm02.approve) and HR (hrm02.manage/write) + own withdraw
-- Ensure leave_applications_select and leave_applications_update allow tenant-scoped approvers (R05/R08), HR (R17/R18), view roles (R04/R28), and own
DROP POLICY IF EXISTS leave_applications_select ON hrm.leave_applications;
CREATE POLICY leave_applications_select ON hrm.leave_applications FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.has_permission('hrm02.view.all'))
      OR (SELECT iam.has_permission('hrm02.approve'))
      OR (SELECT iam.has_permission('hrm02.manage'))
      OR (SELECT iam.has_permission('hrm02.view'))
      OR employee_id = (SELECT core.current_employee_id())
    )
  );

DROP POLICY IF EXISTS leave_applications_update ON hrm.leave_applications;
CREATE POLICY leave_applications_update ON hrm.leave_applications FOR UPDATE TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.has_permission('hrm02.manage'))
      OR (SELECT iam.has_permission('hrm02.write'))
      OR (SELECT iam.has_permission('hrm02.approve'))
      OR employee_id = (SELECT core.current_employee_id())
    )
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.has_permission('hrm02.manage'))
      OR (SELECT iam.has_permission('hrm02.write'))
      OR (SELECT iam.has_permission('hrm02.approve'))
      OR employee_id = (SELECT core.current_employee_id())
    )
  );

-- Ensure leave_ledger allows tenant-scoped INSERT by service/HR/approvers/own-reserve and blocks UPDATE/DELETE
DROP POLICY IF EXISTS leave_ledger_insert ON hrm.leave_ledger;
CREATE POLICY leave_ledger_insert ON hrm.leave_ledger FOR INSERT TO authenticated
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.has_permission('hrm02.manage'))
      OR (SELECT iam.has_permission('hrm02.write'))
      OR (SELECT iam.has_permission('hrm02.approve'))
      OR ((SELECT iam.has_permission('hrm02.write.own')) AND employee_id = (SELECT core.current_employee_id()))
    )
  );
DROP POLICY IF EXISTS leave_ledger_update ON hrm.leave_ledger;
DROP POLICY IF EXISTS leave_ledger_delete ON hrm.leave_ledger;

COMMIT;
