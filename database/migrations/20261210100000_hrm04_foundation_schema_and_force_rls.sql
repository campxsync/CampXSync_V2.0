-- HRM-04 Performance Management Foundation Schema, Append-Only Snapshots & FORCE ROW LEVEL SECURITY
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. Preserves all existing DEV rows.

BEGIN;

-- 1. hrm.perf_cycles
CREATE TABLE IF NOT EXISTS hrm.perf_cycles (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  code text NOT NULL,
  name text NOT NULL,
  cycle_type text NOT NULL DEFAULT 'ANNUAL' CHECK (cycle_type IN ('ANNUAL','MID_YEAR','PROBATION')),
  phase_state text NOT NULL DEFAULT 'DRAFT' CHECK (phase_state IN (
    'DRAFT','GOAL_SETTING','IN_PROGRESS','SELF_REVIEW_PENDING','MANAGER_REVIEW_PENDING',
    'CALIBRATION_PENDING','FINALIZED','ACKNOWLEDGED','ARCHIVED'
  )),
  start_date date NOT NULL,
  end_date date NOT NULL,
  goal_deadline date,
  self_review_deadline date,
  manager_review_deadline date,
  ack_window_days integer NOT NULL DEFAULT 14,
  auto_ack_on_expiry boolean NOT NULL DEFAULT false,
  min_peer_responders integer NOT NULL DEFAULT 3 CHECK (min_peer_responders >= 1),
  rating_scale_json jsonb NOT NULL DEFAULT '{"min":1.0,"max":5.0,"bands":[{"code":"OS","label":"Outstanding","min":4.5,"max":5.0},{"code":"EE","label":"Exceeds Expectations","min":3.5,"max":4.49},{"code":"ME","label":"Meets Expectations","min":2.5,"max":3.49},{"code":"NI","label":"Needs Improvement","min":1.5,"max":2.49},{"code":"UN","label":"Unsatisfactory","min":1.0,"max":1.49}]}'::jsonb,
  reviewer_weights_json jsonb NOT NULL DEFAULT '{"self":0.20,"manager":0.60,"peer360":0.20}'::jsonb,
  missing_reviewer_policy text NOT NULL DEFAULT 'REDISTRIBUTE' CHECK (missing_reviewer_policy IN ('REDISTRIBUTE','BLOCK_PROGRESSION','HR_EXTEND')),
  eligibility_rules_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  hr_extension_until date,
  hr_extension_reason text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz,
  CONSTRAINT uq_perf_cycles_tenant_id UNIQUE (tenant_id, id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_perf_cycles_tenant_code
  ON hrm.perf_cycles (tenant_id, code) WHERE deleted_at IS NULL;

-- 2. hrm.perf_participants
CREATE TABLE IF NOT EXISTS hrm.perf_participants (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  cycle_id uuid NOT NULL,
  employee_id uuid NOT NULL,
  employee_role_code text NOT NULL DEFAULT 'FACULTY',
  college_id uuid,
  department_id uuid,
  primary_reviewer_id uuid,
  primary_reviewer_role text,
  routing_rule text NOT NULL DEFAULT 'DEPT_HOD',
  eligibility_status text NOT NULL DEFAULT 'ELIGIBLE' CHECK (eligibility_status IN ('ELIGIBLE','EXEMPT','EXITED','LATE_JOINER')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz,
  CONSTRAINT uq_perf_participants_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_perf_participants_cycle FOREIGN KEY (tenant_id, cycle_id) REFERENCES hrm.perf_cycles(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_perf_participants_emp FOREIGN KEY (tenant_id, employee_id) REFERENCES hrm.employees(tenant_id, id) ON DELETE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_perf_participants_cycle_emp
  ON hrm.perf_participants (tenant_id, cycle_id, employee_id) WHERE deleted_at IS NULL;

-- 3. hrm.perf_delegations (time-bounded reviewer delegations & HR reassignments, HRM04-OD-10)
CREATE TABLE IF NOT EXISTS hrm.perf_delegations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  cycle_id uuid,
  delegator_employee_id uuid NOT NULL,
  delegate_employee_id uuid NOT NULL,
  department_id uuid,
  delegation_type text NOT NULL DEFAULT 'DELEGATION' CHECK (delegation_type IN ('DELEGATION','HR_REASSIGNMENT')),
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
  CONSTRAINT ck_perf_delegations_dates CHECK (valid_to >= valid_from),
  CONSTRAINT ck_perf_delegations_no_self CHECK (delegator_employee_id <> delegate_employee_id)
);
CREATE INDEX IF NOT EXISTS ix_perf_delegations_active
  ON hrm.perf_delegations (tenant_id, delegator_employee_id, valid_from, valid_to) WHERE is_active = true;

-- 4. hrm.perf_goals (KRAs/KPIs only; OKRs excluded per US-068)
CREATE TABLE IF NOT EXISTS hrm.perf_goals (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  cycle_id uuid NOT NULL,
  employee_id uuid NOT NULL,
  department_id uuid,
  title text NOT NULL,
  description text,
  category text NOT NULL DEFAULT 'TEACHING' CHECK (category IN ('TEACHING','RESEARCH','ADMINISTRATIVE','OPERATIONAL')),
  weightage numeric(5,2) NOT NULL CHECK (weightage > 0 AND weightage <= 100),
  target_metric text NOT NULL,
  approval_status text NOT NULL DEFAULT 'DRAFT' CHECK (approval_status IN ('DRAFT','SUBMITTED','APPROVED','RETURNED','REVISION_PENDING')),
  revision_no integer NOT NULL DEFAULT 1,
  prior_revision_json jsonb,
  approved_by uuid,
  approved_at timestamptz,
  reviewer_remarks text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz,
  CONSTRAINT fk_perf_goals_cycle FOREIGN KEY (tenant_id, cycle_id) REFERENCES hrm.perf_cycles(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_perf_goals_emp FOREIGN KEY (tenant_id, employee_id) REFERENCES hrm.employees(tenant_id, id) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS ix_perf_goals_cycle_emp
  ON hrm.perf_goals (tenant_id, cycle_id, employee_id) WHERE deleted_at IS NULL;

-- 5. hrm.perf_appraisals
CREATE TABLE IF NOT EXISTS hrm.perf_appraisals (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  cycle_id uuid NOT NULL,
  employee_id uuid NOT NULL,
  college_id uuid,
  department_id uuid,
  assigned_reviewer_id uuid,
  state text NOT NULL DEFAULT 'DRAFT' CHECK (state IN (
    'DRAFT','GOAL_SETTING','IN_PROGRESS','SELF_REVIEW_PENDING','MANAGER_REVIEW_PENDING',
    'CALIBRATION_PENDING','FINALIZED','ACKNOWLEDGED','ARCHIVED'
  )),
  self_score numeric(5,2),
  manager_score numeric(5,2),
  peer_360_score numeric(5,2),
  composite_score numeric(5,2),
  calibrated_score numeric(5,2),
  final_rating_band text,
  rater_actor_id uuid,
  calibrator_actor_id uuid,
  final_approver_actor_id uuid,
  principal_rated_exception boolean NOT NULL DEFAULT false,
  external_approval_ref text,
  external_approved_by_name text,
  external_recorded_by uuid,
  skill_gap_tags jsonb NOT NULL DEFAULT '[]'::jsonb,
  development_recommendations text,
  probation_outcome text CHECK (probation_outcome IS NULL OR probation_outcome IN ('CONFIRMED','EXTENDED','NOT_CONFIRMED')),
  finalized_at timestamptz,
  acknowledged_at timestamptz,
  appeal_status text CHECK (appeal_status IS NULL OR appeal_status IN ('NONE','APPEALED','REVIEWED','CLOSED')),
  appeal_reason text,
  appealed_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz,
  CONSTRAINT uq_perf_appraisals_tenant_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_perf_appraisals_cycle FOREIGN KEY (tenant_id, cycle_id) REFERENCES hrm.perf_cycles(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_perf_appraisals_emp FOREIGN KEY (tenant_id, employee_id) REFERENCES hrm.employees(tenant_id, id) ON DELETE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_perf_appraisals_cycle_emp
  ON hrm.perf_appraisals (tenant_id, cycle_id, employee_id) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS ix_perf_appraisals_dept_state
  ON hrm.perf_appraisals (tenant_id, department_id, state) WHERE deleted_at IS NULL;

-- 6. hrm.perf_reviews (Self, Manager/HOD, 360 Peer, Continuous Feedback)
CREATE TABLE IF NOT EXISTS hrm.perf_reviews (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  appraisal_id uuid NOT NULL,
  cycle_id uuid NOT NULL,
  employee_id uuid NOT NULL,
  reviewer_id uuid NOT NULL,
  reviewer_role text NOT NULL CHECK (reviewer_role IN ('SELF','MANAGER_HOD','PEER_360','CONTINUOUS_FEEDBACK')),
  acting_for_delegator_id uuid,
  kra_ratings_json jsonb NOT NULL DEFAULT '[]'::jsonb,
  overall_score numeric(5,2),
  narrative_text text,
  document_ref_ids jsonb NOT NULL DEFAULT '[]'::jsonb,
  is_draft boolean NOT NULL DEFAULT true,
  is_anonymous_peer boolean NOT NULL DEFAULT false,
  submitted_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz,
  CONSTRAINT fk_perf_reviews_appraisal FOREIGN KEY (tenant_id, appraisal_id) REFERENCES hrm.perf_appraisals(tenant_id, id) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS ix_perf_reviews_appraisal_role
  ON hrm.perf_reviews (tenant_id, appraisal_id, reviewer_role) WHERE deleted_at IS NULL;

-- 7. hrm.perf_calibration (P4 restricted from subject employee)
CREATE TABLE IF NOT EXISTS hrm.perf_calibration (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  appraisal_id uuid NOT NULL,
  cycle_id uuid NOT NULL,
  employee_id uuid NOT NULL,
  pre_score numeric(5,2) NOT NULL,
  post_score numeric(5,2) NOT NULL,
  pre_band text,
  post_band text,
  rationale_code text NOT NULL,
  calibration_notes text,
  calibrated_by uuid NOT NULL,
  is_post_lock_override boolean NOT NULL DEFAULT false,
  override_status text CHECK (override_status IS NULL OR override_status IN ('PROVISIONAL','REAPPROVED','REJECTED')),
  reapproved_by uuid,
  reapproved_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT fk_perf_calibration_appraisal FOREIGN KEY (tenant_id, appraisal_id) REFERENCES hrm.perf_appraisals(tenant_id, id) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS ix_perf_calibration_appraisal
  ON hrm.perf_calibration (tenant_id, appraisal_id, created_at DESC);

-- 8. hrm.perf_pip (Performance Improvement Plans)
CREATE TABLE IF NOT EXISTS hrm.perf_pip (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  cycle_id uuid,
  appraisal_id uuid,
  employee_id uuid NOT NULL,
  department_id uuid,
  mentor_id uuid NOT NULL,
  trigger_reason text NOT NULL,
  start_date date NOT NULL,
  end_date date NOT NULL,
  milestones_json jsonb NOT NULL DEFAULT '[]'::jsonb,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','EXTENDED','CLOSED_IMPROVED','CLOSED_UNSATISFACTORY')),
  closure_remarks text,
  closed_by uuid,
  closed_at timestamptz,
  outcome_published_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT fk_perf_pip_emp FOREIGN KEY (tenant_id, employee_id) REFERENCES hrm.employees(tenant_id, id) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS ix_perf_pip_emp_status
  ON hrm.perf_pip (tenant_id, employee_id, status);

-- 9. hrm.perf_snapshots (Append-only immutable finalized scorecards)
CREATE TABLE IF NOT EXISTS hrm.perf_snapshots (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  appraisal_id uuid NOT NULL,
  cycle_id uuid NOT NULL,
  employee_id uuid NOT NULL,
  snapshot_revision integer NOT NULL DEFAULT 1,
  final_rating_band text NOT NULL,
  calibrated_score numeric(5,2) NOT NULL,
  p1_p3_payload_json jsonb NOT NULL,
  finalized_by uuid NOT NULL,
  finalized_at timestamptz NOT NULL DEFAULT now(),
  idempotency_key text,
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT uq_perf_snapshots_rev UNIQUE (tenant_id, appraisal_id, snapshot_revision),
  CONSTRAINT fk_perf_snapshots_appraisal FOREIGN KEY (tenant_id, appraisal_id) REFERENCES hrm.perf_appraisals(tenant_id, id) ON DELETE RESTRICT
);

CREATE OR REPLACE FUNCTION hrm.prevent_mutation_perf_snapshots()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
  RAISE EXCEPTION 'hrm.perf_snapshots is append-only; UPDATE and DELETE are forbidden' USING ERRCODE = '42501';
END;
$$;

DROP TRIGGER IF EXISTS trg_perf_snapshots_append_only ON hrm.perf_snapshots;
CREATE TRIGGER trg_perf_snapshots_append_only
  BEFORE UPDATE OR DELETE ON hrm.perf_snapshots
  FOR EACH ROW EXECUTE FUNCTION hrm.prevent_mutation_perf_snapshots();

-- 10. hrm.perf_idempotency_keys (Idempotency + inbound HRM-01 event dedup)
CREATE TABLE IF NOT EXISTS hrm.perf_idempotency_keys (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  idempotency_key text NOT NULL,
  operation text NOT NULL,
  request_hash text NOT NULL,
  response_status integer NOT NULL,
  response_body jsonb NOT NULL DEFAULT '{}'::jsonb,
  event_version bigint,
  created_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL DEFAULT (now() + interval '7 days'),
  CONSTRAINT uq_perf_idempotency_key UNIQUE (tenant_id, operation, idempotency_key)
);

-- 11. Enable + FORCE ROW LEVEL SECURITY on all 10 HRM-04 tables & deny R04 explicitly (D-RBAC-M12)
ALTER TABLE hrm.perf_cycles ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_cycles FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_participants ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_participants FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_delegations ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_delegations FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_goals ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_goals FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_appraisals ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_appraisals FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_reviews FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_calibration ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_calibration FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_pip ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_pip FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_snapshots ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_snapshots FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_idempotency_keys ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.perf_idempotency_keys FORCE ROW LEVEL SECURITY;

-- Helper expression inline in policies:
-- tenant_id = (SELECT core.current_tenant_id())
-- AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')

-- perf_cycles policies
DROP POLICY IF EXISTS perf_cycles_select ON hrm.perf_cycles;
CREATE POLICY perf_cycles_select ON hrm.perf_cycles FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );
DROP POLICY IF EXISTS perf_cycles_write ON hrm.perf_cycles;
CREATE POLICY perf_cycles_write ON hrm.perf_cycles FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
    AND ((SELECT iam.has_permission('hrm04.manage')) OR (SELECT iam.has_permission('hrm04.write')))
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );

-- perf_participants policies
DROP POLICY IF EXISTS perf_participants_select ON hrm.perf_participants;
CREATE POLICY perf_participants_select ON hrm.perf_participants FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
    AND (
      (SELECT iam.perm_all('hrm04.view.all'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm04.view.all', false))
      OR employee_id = (SELECT core.current_employee_id())
      OR primary_reviewer_id = (SELECT core.current_employee_id())
    )
  );
DROP POLICY IF EXISTS perf_participants_write ON hrm.perf_participants;
CREATE POLICY perf_participants_write ON hrm.perf_participants FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
    AND ((SELECT iam.has_permission('hrm04.manage')) OR (SELECT iam.has_permission('hrm04.write')))
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );

-- perf_delegations policies
DROP POLICY IF EXISTS perf_delegations_select ON hrm.perf_delegations;
CREATE POLICY perf_delegations_select ON hrm.perf_delegations FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );
DROP POLICY IF EXISTS perf_delegations_write ON hrm.perf_delegations;
CREATE POLICY perf_delegations_write ON hrm.perf_delegations FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );

-- perf_goals policies
DROP POLICY IF EXISTS perf_goals_select ON hrm.perf_goals;
CREATE POLICY perf_goals_select ON hrm.perf_goals FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
    AND (
      (SELECT iam.perm_all('hrm04.view.all'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm04.view.all', false))
      OR employee_id = (SELECT core.current_employee_id())
    )
  );
DROP POLICY IF EXISTS perf_goals_write ON hrm.perf_goals;
CREATE POLICY perf_goals_write ON hrm.perf_goals FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );

-- perf_appraisals policies
DROP POLICY IF EXISTS perf_appraisals_select ON hrm.perf_appraisals;
CREATE POLICY perf_appraisals_select ON hrm.perf_appraisals FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
    AND (
      (SELECT iam.perm_all('hrm04.view.all'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm04.view.all', false))
      OR employee_id = (SELECT core.current_employee_id())
      OR assigned_reviewer_id = (SELECT core.current_employee_id())
    )
  );
DROP POLICY IF EXISTS perf_appraisals_write ON hrm.perf_appraisals;
CREATE POLICY perf_appraisals_write ON hrm.perf_appraisals FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );

-- perf_reviews policies (P4: hide PEER_360 individual rows from subject employee)
DROP POLICY IF EXISTS perf_reviews_select ON hrm.perf_reviews;
CREATE POLICY perf_reviews_select ON hrm.perf_reviews FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
    AND (
      (SELECT iam.has_permission('hrm04.manage'))
      OR (SELECT iam.has_permission('hrm04.approve'))
      OR reviewer_id = (SELECT core.current_employee_id())
      OR (
        reviewer_role <> 'PEER_360'
        AND (
          employee_id = (SELECT core.current_employee_id())
          OR employee_id IN (SELECT core.employees_in_scope('hrm04.view.all', false))
        )
      )
    )
  );
DROP POLICY IF EXISTS perf_reviews_write ON hrm.perf_reviews;
CREATE POLICY perf_reviews_write ON hrm.perf_reviews FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );

-- perf_calibration policies (P4: strictly masked from subject employee)
DROP POLICY IF EXISTS perf_calibration_select ON hrm.perf_calibration;
CREATE POLICY perf_calibration_select ON hrm.perf_calibration FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
    AND employee_id <> COALESCE((SELECT core.current_employee_id()), '00000000-0000-0000-0000-000000000000'::uuid)
    AND ((SELECT iam.has_permission('hrm04.manage')) OR (SELECT iam.has_permission('hrm04.approve')))
  );
DROP POLICY IF EXISTS perf_calibration_write ON hrm.perf_calibration;
CREATE POLICY perf_calibration_write ON hrm.perf_calibration FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
    AND ((SELECT iam.has_permission('hrm04.manage')) OR (SELECT iam.has_permission('hrm04.approve')))
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );

-- perf_pip policies
DROP POLICY IF EXISTS perf_pip_select ON hrm.perf_pip;
CREATE POLICY perf_pip_select ON hrm.perf_pip FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
    AND (
      (SELECT iam.perm_all('hrm04.view.all'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm04.view.all', false))
      OR employee_id = (SELECT core.current_employee_id())
      OR mentor_id = (SELECT core.current_employee_id())
    )
  );
DROP POLICY IF EXISTS perf_pip_write ON hrm.perf_pip;
CREATE POLICY perf_pip_write ON hrm.perf_pip FOR ALL TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );

-- perf_snapshots policies (append-only)
DROP POLICY IF EXISTS perf_snapshots_select ON hrm.perf_snapshots;
CREATE POLICY perf_snapshots_select ON hrm.perf_snapshots FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
    AND (
      (SELECT iam.perm_all('hrm04.view.all'))
      OR employee_id IN (SELECT core.employees_in_scope('hrm04.view.all', false))
      OR employee_id = (SELECT core.current_employee_id())
    )
  );
DROP POLICY IF EXISTS perf_snapshots_insert ON hrm.perf_snapshots;
CREATE POLICY perf_snapshots_insert ON hrm.perf_snapshots FOR INSERT TO authenticated
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );

-- perf_idempotency_keys policies
DROP POLICY IF EXISTS perf_idempotency_select ON hrm.perf_idempotency_keys;
CREATE POLICY perf_idempotency_select ON hrm.perf_idempotency_keys FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );
DROP POLICY IF EXISTS perf_idempotency_insert ON hrm.perf_idempotency_keys;
CREATE POLICY perf_idempotency_insert ON hrm.perf_idempotency_keys FOR INSERT TO authenticated
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')
  );

COMMIT;
