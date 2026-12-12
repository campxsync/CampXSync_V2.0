-- HRM-06 Recruitment & Onboarding Service — 13-Table Foundation Schema & 100% FORCE ROW LEVEL SECURITY
-- Target: DEV Supabase (azulbaxszsqxymqmlwfe) ONLY. Additive only — leaves 12 empty legacy recruitment tables untouched.
-- Gate G1 Approved: G1-1, G1-2, G1-3 (CANDIDATE R40 + R30 alias), G1-4, G1-6.

BEGIN;

-- 0. Null-safe JWT helper functions (mirrors hrm.hrm05_jwt_role)
CREATE OR REPLACE FUNCTION hrm.hrm06_jwt_claim(claim_key text)
RETURNS text
LANGUAGE sql
STABLE
AS $$
  SELECT COALESCE(
    NULLIF(current_setting('request.jwt.claims', true)::jsonb ->> claim_key, ''),
    NULLIF(current_setting('request.jwt.claims', true)::jsonb -> 'app_metadata' ->> claim_key, '')
  );
$$;

CREATE OR REPLACE FUNCTION hrm.hrm06_jwt_role()
RETURNS text
LANGUAGE sql
STABLE
AS $$
  SELECT UPPER(COALESCE(
    NULLIF(current_setting('request.jwt.claims', true)::jsonb ->> 'user_role', ''),
    NULLIF(current_setting('request.jwt.claims', true)::jsonb ->> 'role_code', ''),
    NULLIF(current_setting('request.jwt.claims', true)::jsonb -> 'app_metadata' ->> 'role', ''),
    NULLIF(current_setting('request.jwt.claims', true)::jsonb ->> 'app_role', ''),
    ''
  ));
$$;

CREATE OR REPLACE FUNCTION hrm.hrm06_jwt_sub()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
  SELECT COALESCE(
    auth.uid(),
    CASE
      WHEN NULLIF(current_setting('request.jwt.claims', true)::jsonb ->> 'sub', '') ~* '^[0-9a-f-]{36}$'
      THEN (current_setting('request.jwt.claims', true)::jsonb ->> 'sub')::uuid
      ELSE NULL
    END
  );
$$;

GRANT EXECUTE ON FUNCTION hrm.hrm06_jwt_claim(text) TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm06_jwt_role() TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm06_jwt_sub() TO authenticated;

-- 1. hrm.rec_templates
CREATE TABLE IF NOT EXISTS hrm.rec_templates (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  template_type text NOT NULL CHECK (template_type IN ('INTERVIEW_RUBRIC','OFFER_LETTER','ONBOARDING_CHECKLIST','REASON_CODE_CATALOGUE','APPLICATION_FORM_SCHEMA')),
  code text NOT NULL,
  name text NOT NULL,
  designation_ref text,
  version_no integer NOT NULL DEFAULT 1 CHECK (version_no >= 1),
  schema_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, template_type, code, version_no)
);

-- 2. hrm.rec_requisitions
CREATE TABLE IF NOT EXISTS hrm.rec_requisitions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  requisition_code text NOT NULL,
  college_id uuid NOT NULL,
  department_id uuid NOT NULL,
  designation_ref text NOT NULL,
  title text NOT NULL,
  employment_type text NOT NULL CHECK (employment_type IN ('REGULAR','CONTRACT','PROBATION','GUEST','VISITING')),
  staff_category text NOT NULL CHECK (staff_category IN ('TEACHING','NON_TEACHING')),
  post_type text NOT NULL CHECK (post_type IN ('NEW_POST','REPLACEMENT')),
  reporting_manager_ref uuid,
  expected_joining_date date,
  sanctioned_post_ref text,
  budget_ref text,
  approved_vacancies integer NOT NULL CHECK (approved_vacancies >= 1),
  reserved_vacancies integer NOT NULL DEFAULT 0 CHECK (reserved_vacancies >= 0),
  filled_vacancies integer NOT NULL DEFAULT 0 CHECK (filled_vacancies >= 0),
  status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PENDING_APPROVAL','APPROVED','REJECTED','CLOSED','CANCELLED')),
  requester_id uuid NOT NULL,
  approved_by uuid,
  approved_at timestamptz,
  rejection_reason text,
  close_disposition text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, requisition_code),
  CONSTRAINT chk_rec_req_vacancy_cap CHECK (reserved_vacancies + filled_vacancies <= approved_vacancies),
  CONSTRAINT chk_rec_req_sod CHECK (approved_by IS NULL OR approved_by <> requester_id)
);

-- 3. hrm.rec_postings
CREATE TABLE IF NOT EXISTS hrm.rec_postings (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  requisition_id uuid NOT NULL,
  posting_code text NOT NULL,
  title text NOT NULL,
  department_id uuid NOT NULL,
  college_id uuid NOT NULL,
  channel text NOT NULL CHECK (channel IN ('INTERNAL','EXTERNAL','BOTH')),
  eligibility_summary text,
  description_public text,
  form_schema_template_id uuid,
  open_at timestamptz NOT NULL,
  close_at timestamptz NOT NULL,
  status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','OPEN','PAUSED','CLOSED')),
  published_by uuid,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, posting_code),
  CONSTRAINT chk_rec_post_window CHECK (close_at >= open_at),
  CONSTRAINT fk_rec_post_req FOREIGN KEY (tenant_id, requisition_id) REFERENCES hrm.rec_requisitions(tenant_id, id) ON DELETE RESTRICT
);

-- 4. hrm.rec_candidates
CREATE TABLE IF NOT EXISTS hrm.rec_candidates (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  candidate_user_id uuid,
  existing_employee_id uuid,
  is_internal boolean NOT NULL DEFAULT false,
  full_name text NOT NULL,
  email_normalized text NOT NULL,
  phone_normalized text,
  resume_document_ref uuid,
  consent_text_version text NOT NULL,
  consent_purpose text NOT NULL,
  consent_accepted_at timestamptz NOT NULL DEFAULT now(),
  consent_withdrawn_at timestamptz,
  merged_into_candidate_id uuid,
  merge_provenance_json jsonb,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','MERGED','WITHDRAWN')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id)
);

-- 5. hrm.rec_applications
CREATE TABLE IF NOT EXISTS hrm.rec_applications (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  posting_id uuid NOT NULL,
  requisition_id uuid NOT NULL,
  candidate_id uuid NOT NULL,
  department_id uuid NOT NULL,
  college_id uuid NOT NULL,
  source_channel text NOT NULL CHECK (source_channel IN ('PUBLIC_PORTAL','INTERNAL_PORTAL','WALK_IN_IMPORT','HR_MANUAL')),
  stage text NOT NULL DEFAULT 'APPLIED' CHECK (stage IN (
    'APPLIED','SCREENING','SHORTLISTED','INTERVIEWING',
    'SELECTED_PENDING_APPROVAL','WAITLISTED','ON_HOLD',
    'OFFER_EXTENDED','OFFER_ACCEPTED','OFFER_DECLINED','OFFER_EXPIRED','OFFER_WITHDRAWN',
    'ONBOARDING_IN_PROGRESS','BGV_FAILED','NO_SHOW',
    'HANDOFF_PARTIAL_FAILED','HIRED_HANDED_OFF','REJECTED','WITHDRAWN'
  )),
  resume_document_ref uuid,
  form_answers_json jsonb DEFAULT '{}'::jsonb,
  merit_rank integer,
  duplicate_flag boolean NOT NULL DEFAULT false,
  rejection_reason_code text,
  idempotency_key text,
  applied_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, posting_id, candidate_id),
  CONSTRAINT fk_rec_app_post FOREIGN KEY (tenant_id, posting_id) REFERENCES hrm.rec_postings(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_rec_app_req FOREIGN KEY (tenant_id, requisition_id) REFERENCES hrm.rec_requisitions(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_rec_app_cand FOREIGN KEY (tenant_id, candidate_id) REFERENCES hrm.rec_candidates(tenant_id, id) ON DELETE RESTRICT
);

-- 6. hrm.rec_stage_history (append-only)
CREATE TABLE IF NOT EXISTS hrm.rec_stage_history (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  application_id uuid NOT NULL,
  from_stage text,
  to_stage text NOT NULL,
  actor_id uuid NOT NULL,
  actor_role text NOT NULL,
  reason_code text,
  notes_redacted text,
  changed_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  CONSTRAINT fk_rec_hist_app FOREIGN KEY (tenant_id, application_id) REFERENCES hrm.rec_applications(tenant_id, id) ON DELETE RESTRICT
);

-- 7. hrm.rec_interviews
CREATE TABLE IF NOT EXISTS hrm.rec_interviews (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  application_id uuid NOT NULL,
  round_number integer NOT NULL CHECK (round_number >= 1),
  round_name text NOT NULL,
  interview_mode text NOT NULL CHECK (interview_mode IN ('IN_PERSON','VIDEO','PANEL_DEMO')),
  scheduled_start timestamptz NOT NULL,
  scheduled_end timestamptz NOT NULL,
  location_or_link text,
  rubric_template_id uuid,
  panelist_assignments_json jsonb NOT NULL DEFAULT '[]'::jsonb,
  status text NOT NULL DEFAULT 'SCHEDULED' CHECK (status IN ('SCHEDULED','RESCHEDULED','COMPLETED','CANCELLED','NO_SHOW')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  CONSTRAINT chk_rec_int_window CHECK (scheduled_end > scheduled_start),
  CONSTRAINT fk_rec_int_app FOREIGN KEY (tenant_id, application_id) REFERENCES hrm.rec_applications(tenant_id, id) ON DELETE RESTRICT
);

-- 8. hrm.rec_conflict_declarations
CREATE TABLE IF NOT EXISTS hrm.rec_conflict_declarations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  interview_id uuid NOT NULL,
  application_id uuid NOT NULL,
  panelist_actor_id text NOT NULL,
  panelist_type text NOT NULL CHECK (panelist_type IN ('INTERNAL','EXTERNAL_PANELIST')),
  has_conflict boolean NOT NULL,
  conflict_details text,
  recused boolean NOT NULL DEFAULT false,
  declared_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, interview_id, panelist_actor_id),
  CONSTRAINT fk_rec_coi_int FOREIGN KEY (tenant_id, interview_id) REFERENCES hrm.rec_interviews(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_rec_coi_app FOREIGN KEY (tenant_id, application_id) REFERENCES hrm.rec_applications(tenant_id, id) ON DELETE RESTRICT
);

-- 9. hrm.rec_interview_scorecards
CREATE TABLE IF NOT EXISTS hrm.rec_interview_scorecards (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  interview_id uuid NOT NULL,
  application_id uuid NOT NULL,
  panelist_actor_id text NOT NULL,
  panelist_type text NOT NULL CHECK (panelist_type IN ('INTERNAL','EXTERNAL_PANELIST')),
  rubric_scores_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  total_score numeric(6,2) NOT NULL CHECK (total_score >= 0),
  recommendation text NOT NULL CHECK (recommendation IN ('STRONG_HIRE','HIRE','HOLD','NO_HIRE')),
  comments text,
  submitted_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, interview_id, panelist_actor_id),
  CONSTRAINT fk_rec_sc_int FOREIGN KEY (tenant_id, interview_id) REFERENCES hrm.rec_interviews(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_rec_sc_app FOREIGN KEY (tenant_id, application_id) REFERENCES hrm.rec_applications(tenant_id, id) ON DELETE RESTRICT
);

-- 10. hrm.rec_offers
CREATE TABLE IF NOT EXISTS hrm.rec_offers (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  application_id uuid NOT NULL,
  requisition_id uuid NOT NULL,
  revision_no integer NOT NULL DEFAULT 1 CHECK (revision_no >= 1),
  pay_model text NOT NULL CHECK (pay_model IN ('CTC_BAND','CONSOLIDATED_PAY')),
  pay_grade_ref text,
  proposed_ctc numeric(14,2) CHECK (proposed_ctc IS NULL OR proposed_ctc >= 0),
  consolidated_pay numeric(14,2) CHECK (consolidated_pay IS NULL OR consolidated_pay >= 0),
  out_of_band_flag boolean NOT NULL DEFAULT false,
  out_of_band_justification text,
  expected_joining_date date NOT NULL,
  offer_template_id uuid,
  offer_document_ref uuid,
  offer_pdf_sha256 text,
  status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PENDING_APPROVAL','APPROVED','EXTENDED','ACCEPTED','DECLINED','EXPIRED','WITHDRAWN','SUPERSEDED')),
  drafter_id uuid NOT NULL,
  reviewer_id uuid,
  approved_by uuid,
  approver_role text,
  fallback_reason text,
  board_resolution_ref text,
  approved_at timestamptz,
  released_at timestamptz,
  expires_at timestamptz,
  acceptance_mode text CHECK (acceptance_mode IS NULL OR acceptance_mode IN ('OTP_DIGITAL','SIGNED_PDF')),
  acceptance_ip text,
  acceptance_consent_version text,
  signed_offer_document_ref uuid,
  responded_at timestamptz,
  withdrawal_reason text,
  withdrawn_by uuid,
  idempotency_key text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, application_id, revision_no),
  CONSTRAINT chk_rec_offer_sod CHECK (approved_by IS NULL OR (approved_by <> drafter_id AND (reviewer_id IS NULL OR approved_by <> reviewer_id))),
  CONSTRAINT fk_rec_offer_app FOREIGN KEY (tenant_id, application_id) REFERENCES hrm.rec_applications(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_rec_offer_req FOREIGN KEY (tenant_id, requisition_id) REFERENCES hrm.rec_requisitions(tenant_id, id) ON DELETE RESTRICT
);

-- 11. hrm.rec_onboarding_cases
CREATE TABLE IF NOT EXISTS hrm.rec_onboarding_cases (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  application_id uuid NOT NULL,
  offer_id uuid NOT NULL,
  candidate_id uuid NOT NULL,
  college_id uuid NOT NULL,
  department_id uuid NOT NULL,
  expected_joining_date date NOT NULL,
  bgv_status text NOT NULL DEFAULT 'PENDING' CHECK (bgv_status IN ('PENDING','IN_PROGRESS','CLEARED','CONDITIONAL_OVERRIDE','FAILED')),
  bgv_override_approved_by uuid,
  bgv_override_reason text,
  joined_confirmed_at timestamptz,
  joined_confirmed_by uuid,
  handoff_mode text CHECK (handoff_mode IS NULL OR handoff_mode IN ('CREATE_NEW_MASTER','UPDATE_EXISTING_MASTER')),
  handoff_status text NOT NULL DEFAULT 'PENDING' CHECK (handoff_status IN ('PENDING','HANDOFF_PARTIAL_FAILED','HIRED_HANDED_OFF','CANCELLED')),
  hrm01_employee_ref uuid,
  hrm05_fixation_ref uuid,
  last_handoff_error_code text,
  handoff_idempotency_key text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, id),
  UNIQUE (tenant_id, application_id),
  CONSTRAINT fk_rec_onb_app FOREIGN KEY (tenant_id, application_id) REFERENCES hrm.rec_applications(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_rec_onb_offer FOREIGN KEY (tenant_id, offer_id) REFERENCES hrm.rec_offers(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_rec_onb_cand FOREIGN KEY (tenant_id, candidate_id) REFERENCES hrm.rec_candidates(tenant_id, id) ON DELETE RESTRICT
);

-- 12. hrm.rec_joining_forms
CREATE TABLE IF NOT EXISTS hrm.rec_joining_forms (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  onboarding_case_id uuid NOT NULL,
  candidate_id uuid NOT NULL,
  personal_details_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  emergency_contacts_json jsonb NOT NULL DEFAULT '[]'::jsonb,
  qualifications_json jsonb NOT NULL DEFAULT '[]'::jsonb,
  experience_json jsonb NOT NULL DEFAULT '[]'::jsonb,
  bank_details_encrypted text,
  bank_account_masked text,
  gov_id_type text,
  gov_id_masked text,
  gov_id_document_ref uuid,
  submitted_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  UNIQUE (tenant_id, onboarding_case_id),
  CONSTRAINT fk_rec_jf_case FOREIGN KEY (tenant_id, onboarding_case_id) REFERENCES hrm.rec_onboarding_cases(tenant_id, id) ON DELETE RESTRICT,
  CONSTRAINT fk_rec_jf_cand FOREIGN KEY (tenant_id, candidate_id) REFERENCES hrm.rec_candidates(tenant_id, id) ON DELETE RESTRICT
);

-- 13. hrm.rec_onboarding_tasks
CREATE TABLE IF NOT EXISTS hrm.rec_onboarding_tasks (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT,
  onboarding_case_id uuid NOT NULL,
  college_id uuid NOT NULL,
  task_category text NOT NULL CHECK (task_category IN ('DOC_VERIFICATION','CAMPUS_READINESS')),
  owner_group text NOT NULL CHECK (owner_group IN ('HR','IT','LIBRARY','FACILITIES')),
  title text NOT NULL,
  is_mandatory boolean NOT NULL DEFAULT true,
  document_ref uuid,
  status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','SUBMITTED','VERIFIED','COMPLETED','REJECTED')),
  completed_by uuid,
  completed_at timestamptz,
  remarks text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT fk_rec_task_case FOREIGN KEY (tenant_id, onboarding_case_id) REFERENCES hrm.rec_onboarding_cases(tenant_id, id) ON DELETE RESTRICT
);

-- Indexes
CREATE INDEX IF NOT EXISTS idx_rec_req_tenant_college_status ON hrm.rec_requisitions (tenant_id, college_id, status);
CREATE INDEX IF NOT EXISTS idx_rec_post_public_open ON hrm.rec_postings (tenant_id, status, channel, open_at, close_at);
CREATE INDEX IF NOT EXISTS idx_rec_cand_email ON hrm.rec_candidates (tenant_id, email_normalized);
CREATE INDEX IF NOT EXISTS idx_rec_cand_phone ON hrm.rec_candidates (tenant_id, phone_normalized);
CREATE INDEX IF NOT EXISTS idx_rec_cand_user ON hrm.rec_candidates (tenant_id, candidate_user_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_rec_app_idem ON hrm.rec_applications (tenant_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_rec_app_req_stage ON hrm.rec_applications (tenant_id, requisition_id, stage);
CREATE INDEX IF NOT EXISTS idx_rec_hist_app_time ON hrm.rec_stage_history (tenant_id, application_id, changed_at);
CREATE INDEX IF NOT EXISTS idx_rec_int_app_round ON hrm.rec_interviews (tenant_id, application_id, round_number);
CREATE INDEX IF NOT EXISTS idx_rec_int_window ON hrm.rec_interviews (tenant_id, scheduled_start, scheduled_end);
CREATE UNIQUE INDEX IF NOT EXISTS uq_rec_offer_idem ON hrm.rec_offers (tenant_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_rec_offer_status_exp ON hrm.rec_offers (tenant_id, status, expires_at);
CREATE INDEX IF NOT EXISTS idx_rec_onb_college_date ON hrm.rec_onboarding_cases (tenant_id, college_id, expected_joining_date, handoff_status);
CREATE INDEX IF NOT EXISTS idx_rec_task_case_owner ON hrm.rec_onboarding_tasks (tenant_id, onboarding_case_id, owner_group, status);

-- Append-only trigger on hrm.rec_stage_history
CREATE OR REPLACE FUNCTION hrm.prevent_mutation_rec_stage_history()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'hrm.rec_stage_history is append-only (operation=%)', TG_OP
    USING ERRCODE = '42501';
END;
$$;

DROP TRIGGER IF EXISTS trg_rec_stage_history_append_only ON hrm.rec_stage_history;
CREATE TRIGGER trg_rec_stage_history_append_only
  BEFORE UPDATE OR DELETE ON hrm.rec_stage_history
  FOR EACH ROW EXECUTE FUNCTION hrm.prevent_mutation_rec_stage_history();

-- Grants to authenticated role
GRANT SELECT, INSERT, UPDATE, DELETE ON
  hrm.rec_templates,
  hrm.rec_requisitions,
  hrm.rec_postings,
  hrm.rec_candidates,
  hrm.rec_applications,
  hrm.rec_interviews,
  hrm.rec_conflict_declarations,
  hrm.rec_interview_scorecards,
  hrm.rec_offers,
  hrm.rec_onboarding_cases,
  hrm.rec_joining_forms,
  hrm.rec_onboarding_tasks
TO authenticated;

GRANT SELECT, INSERT ON hrm.rec_stage_history TO authenticated;

-- 100% ENABLE + FORCE ROW LEVEL SECURITY on all 13 tables
ALTER TABLE hrm.rec_templates ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_templates FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_requisitions ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_requisitions FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_postings ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_postings FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_candidates ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_candidates FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_applications ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_applications FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_stage_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_stage_history FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_interviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_interviews FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_conflict_declarations ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_conflict_declarations FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_interview_scorecards ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_interview_scorecards FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_offers ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_offers FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_onboarding_cases ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_onboarding_cases FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_joining_forms ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_joining_forms FORCE ROW LEVEL SECURITY;

ALTER TABLE hrm.rec_onboarding_tasks ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.rec_onboarding_tasks FORCE ROW LEVEL SECURITY;

-- Policies (fail-closed: tenant_id = core.current_tenant_id() returns NULL when claims absent)

-- 1. rec_templates (zero PUBLIC_CAREERS, zero R04)
DROP POLICY IF EXISTS p_rec_templates_select ON hrm.rec_templates;
CREATE POLICY p_rec_templates_select ON hrm.rec_templates FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','HOD','R08','FACULTY','R10','EXTERNAL_PANELIST','AUDITOR','R28')
);
DROP POLICY IF EXISTS p_rec_templates_write ON hrm.rec_templates;
CREATE POLICY p_rec_templates_write ON hrm.rec_templates FOR ALL TO authenticated
USING (tenant_id = core.current_tenant_id() AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17'))
WITH CHECK (tenant_id = core.current_tenant_id() AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17'));

-- 2. rec_requisitions (zero PUBLIC_CAREERS; R04 read-only R2 counts)
DROP POLICY IF EXISTS p_rec_requisitions_select ON hrm.rec_requisitions;
CREATE POLICY p_rec_requisitions_select ON hrm.rec_requisitions FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','HOD','R08','COLLEGE_ADMIN','R04','AUDITOR','R28','SERVICE_CLIENT','R27')
);
DROP POLICY IF EXISTS p_rec_requisitions_write ON hrm.rec_requisitions;
CREATE POLICY p_rec_requisitions_write ON hrm.rec_requisitions FOR ALL TO authenticated
USING (tenant_id = core.current_tenant_id() AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','HOD','R08'))
WITH CHECK (tenant_id = core.current_tenant_id() AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','HOD','R08'));

-- 3. rec_postings (ONLY table readable by PUBLIC_CAREERS, strictly OPEN + EXTERNAL/BOTH + active window)
DROP POLICY IF EXISTS p_rec_postings_public_select ON hrm.rec_postings;
CREATE POLICY p_rec_postings_public_select ON hrm.rec_postings FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() = 'PUBLIC_CAREERS'
  AND status = 'OPEN'
  AND channel IN ('EXTERNAL','BOTH')
  AND now() BETWEEN open_at AND close_at
);
DROP POLICY IF EXISTS p_rec_postings_auth_select ON hrm.rec_postings;
CREATE POLICY p_rec_postings_auth_select ON hrm.rec_postings FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() <> 'PUBLIC_CAREERS'
  AND hrm.hrm06_jwt_role() <> ''
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','HOD','R08','COLLEGE_ADMIN','R04','AUDITOR','R28','SERVICE_CLIENT','R27')
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40','R30') AND status = 'OPEN' AND channel IN ('EXTERNAL','BOTH'))
    OR (status = 'OPEN' AND channel IN ('INTERNAL','BOTH'))
  )
);
DROP POLICY IF EXISTS p_rec_postings_write ON hrm.rec_postings;
CREATE POLICY p_rec_postings_write ON hrm.rec_postings FOR ALL TO authenticated
USING (tenant_id = core.current_tenant_id() AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18'))
WITH CHECK (tenant_id = core.current_tenant_id() AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18'));

-- 4. rec_candidates (zero PUBLIC_CAREERS, zero R04; candidate self-isolation)
DROP POLICY IF EXISTS p_rec_candidates_select ON hrm.rec_candidates;
CREATE POLICY p_rec_candidates_select ON hrm.rec_candidates FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','HOD','R08','AUDITOR','R28')
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40','R30','FACULTY','R10','EMPLOYEE','DEAN','R07','PROGRAM_COORDINATOR','R09') AND candidate_user_id = hrm.hrm06_jwt_sub())
    OR (hrm.hrm06_jwt_role() IN ('FACULTY','R10','EXTERNAL_PANELIST') AND EXISTS (
      SELECT 1 FROM hrm.rec_applications a
      JOIN hrm.rec_interviews i ON i.tenant_id = a.tenant_id AND i.application_id = a.id
      WHERE a.tenant_id = rec_candidates.tenant_id AND a.candidate_id = rec_candidates.id
        AND (i.panelist_assignments_json::text ILIKE '%' || COALESCE(hrm.hrm06_jwt_claim('sub'), '__none__') || '%'
             OR i.id::text = COALESCE(hrm.hrm06_jwt_claim('interview_round_id'), '__none__'))
    ))
  )
);
DROP POLICY IF EXISTS p_rec_candidates_write ON hrm.rec_candidates;
CREATE POLICY p_rec_candidates_write ON hrm.rec_candidates FOR ALL TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18')
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40','R30','FACULTY','R10','EMPLOYEE','HOD','R08','DEAN','R07','PROGRAM_COORDINATOR','R09','REGISTRAR','R31') AND candidate_user_id = hrm.hrm06_jwt_sub())
  )
)
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18')
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40','R30','FACULTY','R10','EMPLOYEE','HOD','R08','DEAN','R07','PROGRAM_COORDINATOR','R09','REGISTRAR','R31') AND candidate_user_id = hrm.hrm06_jwt_sub())
  )
);

-- 5. rec_applications (zero PUBLIC_CAREERS, zero R04; candidate self-isolation; panelist round isolation)
DROP POLICY IF EXISTS p_rec_applications_select ON hrm.rec_applications;
CREATE POLICY p_rec_applications_select ON hrm.rec_applications FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','HOD','R08','AUDITOR','R28','SERVICE_CLIENT','R27')
    OR EXISTS (
      SELECT 1 FROM hrm.rec_candidates c
      WHERE c.tenant_id = rec_applications.tenant_id AND c.id = rec_applications.candidate_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
    OR (hrm.hrm06_jwt_role() IN ('FACULTY','R10','EXTERNAL_PANELIST') AND EXISTS (
      SELECT 1 FROM hrm.rec_interviews i
      WHERE i.tenant_id = rec_applications.tenant_id AND i.application_id = rec_applications.id
        AND (i.panelist_assignments_json::text ILIKE '%' || COALESCE(hrm.hrm06_jwt_claim('sub'), '__none__') || '%'
             OR i.id::text = COALESCE(hrm.hrm06_jwt_claim('interview_round_id'), '__none__'))
    ))
  )
);
DROP POLICY IF EXISTS p_rec_applications_write ON hrm.rec_applications;
CREATE POLICY p_rec_applications_write ON hrm.rec_applications FOR ALL TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','HOD','R08')
    OR EXISTS (
      SELECT 1 FROM hrm.rec_candidates c
      WHERE c.tenant_id = rec_applications.tenant_id AND c.id = rec_applications.candidate_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
  )
)
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','HOD','R08')
    OR EXISTS (
      SELECT 1 FROM hrm.rec_candidates c
      WHERE c.tenant_id = rec_applications.tenant_id AND c.id = rec_applications.candidate_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
  )
);

-- 6. rec_stage_history (append-only; zero PUBLIC_CAREERS, zero R04)
DROP POLICY IF EXISTS p_rec_stage_history_select ON hrm.rec_stage_history;
CREATE POLICY p_rec_stage_history_select ON hrm.rec_stage_history FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','HOD','R08','AUDITOR','R28','SERVICE_CLIENT','R27')
    OR EXISTS (
      SELECT 1 FROM hrm.rec_applications a
      JOIN hrm.rec_candidates c ON c.tenant_id = a.tenant_id AND c.id = a.candidate_id
      WHERE a.tenant_id = rec_stage_history.tenant_id AND a.id = rec_stage_history.application_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
  )
);
DROP POLICY IF EXISTS p_rec_stage_history_insert ON hrm.rec_stage_history;
CREATE POLICY p_rec_stage_history_insert ON hrm.rec_stage_history FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() NOT IN ('', 'PUBLIC_CAREERS', 'COLLEGE_ADMIN', 'R04', 'AUDITOR', 'R28')
);

-- 7. rec_interviews (zero PUBLIC_CAREERS, zero R04; panelist round isolation)
DROP POLICY IF EXISTS p_rec_interviews_select ON hrm.rec_interviews;
CREATE POLICY p_rec_interviews_select ON hrm.rec_interviews FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','HOD','R08','AUDITOR','R28')
    OR (hrm.hrm06_jwt_role() IN ('FACULTY','R10','EXTERNAL_PANELIST') AND (
      panelist_assignments_json::text ILIKE '%' || COALESCE(hrm.hrm06_jwt_claim('sub'), '__none__') || '%'
      OR id::text = COALESCE(hrm.hrm06_jwt_claim('interview_round_id'), '__none__')
    ))
    OR EXISTS (
      SELECT 1 FROM hrm.rec_applications a
      JOIN hrm.rec_candidates c ON c.tenant_id = a.tenant_id AND c.id = a.candidate_id
      WHERE a.tenant_id = rec_interviews.tenant_id AND a.id = rec_interviews.application_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
  )
);
DROP POLICY IF EXISTS p_rec_interviews_write ON hrm.rec_interviews;
CREATE POLICY p_rec_interviews_write ON hrm.rec_interviews FOR ALL TO authenticated
USING (tenant_id = core.current_tenant_id() AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18'))
WITH CHECK (tenant_id = core.current_tenant_id() AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18'));

-- 8. rec_conflict_declarations (zero PUBLIC_CAREERS, zero R04, zero candidates)
DROP POLICY IF EXISTS p_rec_coi_select ON hrm.rec_conflict_declarations;
CREATE POLICY p_rec_coi_select ON hrm.rec_conflict_declarations FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','HOD','R08','AUDITOR','R28')
    OR (hrm.hrm06_jwt_role() IN ('FACULTY','R10','EXTERNAL_PANELIST')
        AND panelist_actor_id = COALESCE(hrm.hrm06_jwt_claim('sub'), hrm.hrm06_jwt_claim('panelist_actor_id'), '__none__'))
  )
);
DROP POLICY IF EXISTS p_rec_coi_write ON hrm.rec_conflict_declarations;
CREATE POLICY p_rec_coi_write ON hrm.rec_conflict_declarations FOR ALL TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','HOD','R08','FACULTY','R10','EXTERNAL_PANELIST')
)
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','HOD','R08','FACULTY','R10','EXTERNAL_PANELIST')
);

-- 9. rec_interview_scorecards (zero PUBLIC_CAREERS, zero R04, zero candidates; panelist blind-review isolation)
DROP POLICY IF EXISTS p_rec_scorecards_select ON hrm.rec_interview_scorecards;
CREATE POLICY p_rec_scorecards_select ON hrm.rec_interview_scorecards FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','HOD','R08','AUDITOR','R28')
    OR (hrm.hrm06_jwt_role() IN ('FACULTY','R10','EXTERNAL_PANELIST') AND (
      panelist_actor_id = COALESCE(hrm.hrm06_jwt_claim('sub'), hrm.hrm06_jwt_claim('panelist_actor_id'), '__none__')
      OR EXISTS (
        SELECT 1 FROM hrm.rec_interview_scorecards own_sc
        WHERE own_sc.tenant_id = rec_interview_scorecards.tenant_id
          AND own_sc.interview_id = rec_interview_scorecards.interview_id
          AND own_sc.panelist_actor_id = COALESCE(hrm.hrm06_jwt_claim('sub'), hrm.hrm06_jwt_claim('panelist_actor_id'), '__none__')
      )
    ))
  )
);
DROP POLICY IF EXISTS p_rec_scorecards_write ON hrm.rec_interview_scorecards;
CREATE POLICY p_rec_scorecards_write ON hrm.rec_interview_scorecards FOR ALL TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','HOD','R08','FACULTY','R10','EXTERNAL_PANELIST')
)
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','HOD','R08','FACULTY','R10','EXTERNAL_PANELIST')
);

-- 10. rec_offers (R4: zero PUBLIC_CAREERS, zero R04, zero R08, zero R10)
DROP POLICY IF EXISTS p_rec_offers_select ON hrm.rec_offers;
CREATE POLICY p_rec_offers_select ON hrm.rec_offers FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','AUDITOR','R28')
    OR EXISTS (
      SELECT 1 FROM hrm.rec_applications a
      JOIN hrm.rec_candidates c ON c.tenant_id = a.tenant_id AND c.id = a.candidate_id
      WHERE a.tenant_id = rec_offers.tenant_id AND a.id = rec_offers.application_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
  )
);
DROP POLICY IF EXISTS p_rec_offers_write ON hrm.rec_offers;
CREATE POLICY p_rec_offers_write ON hrm.rec_offers FOR ALL TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31')
    OR EXISTS (
      SELECT 1 FROM hrm.rec_applications a
      JOIN hrm.rec_candidates c ON c.tenant_id = a.tenant_id AND c.id = a.candidate_id
      WHERE a.tenant_id = rec_offers.tenant_id AND a.id = rec_offers.application_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
  )
)
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31')
    OR EXISTS (
      SELECT 1 FROM hrm.rec_applications a
      JOIN hrm.rec_candidates c ON c.tenant_id = a.tenant_id AND c.id = a.candidate_id
      WHERE a.tenant_id = rec_offers.tenant_id AND a.id = rec_offers.application_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
  )
);

-- 11. rec_onboarding_cases (zero PUBLIC_CAREERS; R04 read-only R2 projection)
DROP POLICY IF EXISTS p_rec_onboarding_cases_select ON hrm.rec_onboarding_cases;
CREATE POLICY p_rec_onboarding_cases_select ON hrm.rec_onboarding_cases FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','COLLEGE_ADMIN','R04','AUDITOR','R28','LIBRARIAN','R21','FACILITY_MANAGER','R24','IAM_OPERATOR','R38')
    OR EXISTS (
      SELECT 1 FROM hrm.rec_candidates c
      WHERE c.tenant_id = rec_onboarding_cases.tenant_id AND c.id = rec_onboarding_cases.candidate_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
  )
);
DROP POLICY IF EXISTS p_rec_onboarding_cases_write ON hrm.rec_onboarding_cases;
CREATE POLICY p_rec_onboarding_cases_write ON hrm.rec_onboarding_cases FOR ALL TO authenticated
USING (tenant_id = core.current_tenant_id() AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05'))
WITH CHECK (tenant_id = core.current_tenant_id() AND hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05'));

-- 12. rec_joining_forms (R4: zero PUBLIC_CAREERS, zero R04, zero R08, zero R10)
DROP POLICY IF EXISTS p_rec_joining_forms_select ON hrm.rec_joining_forms;
CREATE POLICY p_rec_joining_forms_select ON hrm.rec_joining_forms FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','AUDITOR','R28')
    OR EXISTS (
      SELECT 1 FROM hrm.rec_candidates c
      WHERE c.tenant_id = rec_joining_forms.tenant_id AND c.id = rec_joining_forms.candidate_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
  )
);
DROP POLICY IF EXISTS p_rec_joining_forms_write ON hrm.rec_joining_forms;
CREATE POLICY p_rec_joining_forms_write ON hrm.rec_joining_forms FOR ALL TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18')
    OR EXISTS (
      SELECT 1 FROM hrm.rec_candidates c
      WHERE c.tenant_id = rec_joining_forms.tenant_id AND c.id = rec_joining_forms.candidate_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
  )
)
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18')
    OR EXISTS (
      SELECT 1 FROM hrm.rec_candidates c
      WHERE c.tenant_id = rec_joining_forms.tenant_id AND c.id = rec_joining_forms.candidate_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    )
  )
);

-- 13. rec_onboarding_tasks (zero PUBLIC_CAREERS; R04 read-only CAMPUS_READINESS; IT/LIBRARY/FACILITIES scoped)
DROP POLICY IF EXISTS p_rec_onboarding_tasks_select ON hrm.rec_onboarding_tasks;
CREATE POLICY p_rec_onboarding_tasks_select ON hrm.rec_onboarding_tasks FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','AUDITOR','R28')
    OR (hrm.hrm06_jwt_role() IN ('COLLEGE_ADMIN','R04') AND task_category = 'CAMPUS_READINESS')
    OR (hrm.hrm06_jwt_role() IN ('LIBRARIAN','R21') AND owner_group = 'LIBRARY')
    OR (hrm.hrm06_jwt_role() IN ('FACILITY_MANAGER','R24') AND owner_group = 'FACILITIES')
    OR (hrm.hrm06_jwt_role() IN ('IAM_OPERATOR','R38') AND owner_group = 'IT')
    OR (task_category = 'DOC_VERIFICATION' AND EXISTS (
      SELECT 1 FROM hrm.rec_onboarding_cases oc
      JOIN hrm.rec_candidates c ON c.tenant_id = oc.tenant_id AND c.id = oc.candidate_id
      WHERE oc.tenant_id = rec_onboarding_tasks.tenant_id AND oc.id = rec_onboarding_tasks.onboarding_case_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    ))
  )
);
DROP POLICY IF EXISTS p_rec_onboarding_tasks_write ON hrm.rec_onboarding_tasks;
CREATE POLICY p_rec_onboarding_tasks_write ON hrm.rec_onboarding_tasks FOR ALL TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18')
    OR (hrm.hrm06_jwt_role() IN ('LIBRARIAN','R21') AND owner_group = 'LIBRARY')
    OR (hrm.hrm06_jwt_role() IN ('FACILITY_MANAGER','R24') AND owner_group = 'FACILITIES')
    OR (hrm.hrm06_jwt_role() IN ('IAM_OPERATOR','R38') AND owner_group = 'IT')
    OR (task_category = 'DOC_VERIFICATION' AND EXISTS (
      SELECT 1 FROM hrm.rec_onboarding_cases oc
      JOIN hrm.rec_candidates c ON c.tenant_id = oc.tenant_id AND c.id = oc.candidate_id
      WHERE oc.tenant_id = rec_onboarding_tasks.tenant_id AND oc.id = rec_onboarding_tasks.onboarding_case_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    ))
  )
)
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18')
    OR (hrm.hrm06_jwt_role() IN ('LIBRARIAN','R21') AND owner_group = 'LIBRARY')
    OR (hrm.hrm06_jwt_role() IN ('FACILITY_MANAGER','R24') AND owner_group = 'FACILITIES')
    OR (hrm.hrm06_jwt_role() IN ('IAM_OPERATOR','R38') AND owner_group = 'IT')
    OR (task_category = 'DOC_VERIFICATION' AND EXISTS (
      SELECT 1 FROM hrm.rec_onboarding_cases oc
      JOIN hrm.rec_candidates c ON c.tenant_id = oc.tenant_id AND c.id = oc.candidate_id
      WHERE oc.tenant_id = rec_onboarding_tasks.tenant_id AND oc.id = rec_onboarding_tasks.onboarding_case_id
        AND c.candidate_user_id = hrm.hrm06_jwt_sub()
    ))
  )
);

COMMIT;
