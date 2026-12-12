# HRM-06 Recruitment & Onboarding Service — Schema & `FORCE RLS` Proposal (Gate G1)

> **Proposal Only — Zero DB Writes Performed.**  
> **Target Environment:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`) ONLY.  
> **Banned:** `kpwdvvcschankgggitnj` | **Forbidden:** `ekspahbsbwdpraaqfqui`.

---

## 1. Reconciliation with Existing DEV Schema
- **Verified in Step 0 (`azulbaxszsqxymqmlwfe`):**
  - `hrm.*` contains `121` tables (`121` RLS enabled, `64` `FORCE RLS`) and **`0`** `hrm.rec_*` tables.
  - `12` legacy V3.0 recruitment/onboarding tables exist in `hrm.*` (`candidate_applications`, `candidates`, `interview_evaluations`, `interview_panelists`, `interview_rounds`, `interviews`, `job_descriptions`, `job_postings`, `offers`, `onboarding_tasks`, `onboardings`, `recruitment_channels`) — all **`0` exact rows** (`COUNT(*) = 0`) and `force_rls = false`. **Zero destructive changes** will be made to those `12` legacy tables.
- **Additive Design & Platform Reuse:**
  - All `13` HRM-06 tables are brand-new in schema `hrm` (`hrm.rec_*`), referencing `core.tenants(id)` with zero cross-service foreign keys into `HRM-01` (`hrm.employees`), `HRM-05` (`hrm.salary_fixations`), or `STM-02` (`stu.applications`).
  - Domain events reuse `sys.outbox_events` (`OnboardingCompletedHandoff` — zero `rec_outbox` table); audit logs reuse `audit.events`; resumes, offer PDFs, signed offers, and pre-joining proofs reuse `doc.documents` (`STM-06` — zero binary blobs in HRM-06 DB).
  - Monetary columns (`proposed_ctc`, `consolidated_pay`) strictly use `NUMERIC(14,2)` (Java `BigDecimal`; zero `float`/`double`).
  - Uses verified DEV RLS helpers: `core.current_tenant_id()`, `core.current_employee_id()`, `auth.uid()`, and `current_setting('request.jwt.claims', true)::jsonb` (plus a small additive helper `hrm.hrm06_jwt_role()` and `hrm.hrm06_jwt_claim(text)` mirroring `hrm.hrm05_jwt_role()`).

---

## 2. Proposed `13` `hrm.rec_*` Tables (`20261212100000_hrm06_foundation_schema_and_force_rls.sql`)

All `13` tables include `id uuid PRIMARY KEY DEFAULT gen_random_uuid()`, `tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT`, `created_at timestamptz NOT NULL DEFAULT now()`, `updated_at timestamptz NOT NULL DEFAULT now()`, `created_by uuid DEFAULT auth.uid()`, `updated_by uuid`, and `row_version integer NOT NULL DEFAULT 1` (except append-only `hrm.rec_stage_history`, which omits mutable `updated_at`/`updated_by`).

*(Note: A lightweight PostgreSQL advisory lock `pg_try_advisory_xact_lock(hashtext('hrm06_scheduler_' || job_name))` backs the in-process JDK `ScheduledExecutorService` so no 14th table is needed.)*

| # | Table | Purpose & Key Columns / Constraints |
|---:|---|---|
| **1** | `hrm.rec_templates` | Versioned recruitment templates per tenant (`template_type` IN `INTERVIEW_RUBRIC`/`OFFER_LETTER`/`ONBOARDING_CHECKLIST`/`REASON_CODE_CATALOGUE`/`APPLICATION_FORM_SCHEMA`, `code text NOT NULL`, `name text NOT NULL`, `designation_ref text`, `version_no integer NOT NULL DEFAULT 1`, `schema_json jsonb NOT NULL`, `status text NOT NULL CHECK (status IN ('ACTIVE','INACTIVE'))`). Checklist items specify `owner_group` (`HR`/`IT`/`LIBRARY`/`FACILITIES`). |
| **2** | `hrm.rec_requisitions` | Staffing demand (`requisition_code text NOT NULL`, `college_id uuid NOT NULL`, `department_id uuid NOT NULL`, `designation_ref text NOT NULL`, `title text NOT NULL`, `employment_type text NOT NULL CHECK (employment_type IN ('REGULAR','CONTRACT','PROBATION','GUEST','VISITING'))`, `staff_category text NOT NULL CHECK (staff_category IN ('TEACHING','NON_TEACHING'))`, `post_type text NOT NULL CHECK (post_type IN ('NEW_POST','REPLACEMENT'))`, `reporting_manager_ref uuid`, `expected_joining_date date`, `sanctioned_post_ref text`, `budget_ref text`, `approved_vacancies integer NOT NULL CHECK (approved_vacancies >= 1)`, `reserved_vacancies integer NOT NULL DEFAULT 0 CHECK (reserved_vacancies >= 0)`, `filled_vacancies integer NOT NULL DEFAULT 0 CHECK (filled_vacancies >= 0)`, `status text NOT NULL CHECK (status IN ('DRAFT','PENDING_APPROVAL','APPROVED','REJECTED','CLOSED','CANCELLED'))`, `requester_id uuid NOT NULL`, `approved_by uuid`, `approved_at timestamptz`, `rejection_reason text`, `close_disposition text`). **DB Invariants:** `CHECK (reserved_vacancies + filled_vacancies <= approved_vacancies)` (`OD-14`); `CHECK (approved_by IS NULL OR approved_by <> requester_id)` (`D-RBAC-M13`). |
| **3** | `hrm.rec_postings` | Published job openings (`requisition_id uuid NOT NULL`, `posting_code text NOT NULL`, `title text NOT NULL`, `department_id uuid NOT NULL`, `college_id uuid NOT NULL`, `channel text NOT NULL CHECK (channel IN ('INTERNAL','EXTERNAL','BOTH'))`, `eligibility_summary text`, `description_public text`, `form_schema_template_id uuid`, `open_at timestamptz NOT NULL`, `close_at timestamptz NOT NULL`, `status text NOT NULL CHECK (status IN ('DRAFT','OPEN','PAUSED','CLOSED'))`, `published_by uuid`). **DB Check:** `CHECK (close_at >= open_at)`. FK `(tenant_id, requisition_id) REFERENCES hrm.rec_requisitions(tenant_id, id)`. |
| **4** | `hrm.rec_candidates` | Candidate profile (`candidate_user_id uuid`, `existing_employee_id uuid`, `is_internal boolean NOT NULL DEFAULT false`, `full_name text NOT NULL`, `email_normalized text NOT NULL`, `phone_normalized text`, `resume_document_ref uuid`, `consent_text_version text NOT NULL`, `consent_purpose text NOT NULL`, `consent_accepted_at timestamptz NOT NULL`, `consent_withdrawn_at timestamptz`, `merged_into_candidate_id uuid`, `merge_provenance_json jsonb`, `status text NOT NULL CHECK (status IN ('ACTIVE','MERGED','WITHDRAWN'))`). Zero raw binaries. |
| **5** | `hrm.rec_applications` | ATS pipeline record (`posting_id uuid NOT NULL`, `requisition_id uuid NOT NULL`, `candidate_id uuid NOT NULL`, `department_id uuid NOT NULL`, `college_id uuid NOT NULL`, `source_channel text NOT NULL CHECK (source_channel IN ('PUBLIC_PORTAL','INTERNAL_PORTAL','WALK_IN_IMPORT','HR_MANUAL'))`, `stage text NOT NULL CHECK (stage IN ('APPLIED','SCREENING','SHORTLISTED','INTERVIEWING','SELECTED_PENDING_APPROVAL','WAITLISTED','ON_HOLD','OFFER_EXTENDED','OFFER_ACCEPTED','OFFER_DECLINED','OFFER_EXPIRED','OFFER_WITHDRAWN','ONBOARDING_IN_PROGRESS','BGV_FAILED','NO_SHOW','HANDOFF_PARTIAL_FAILED','HIRED_HANDED_OFF','REJECTED','WITHDRAWN'))`, `resume_document_ref uuid`, `form_answers_json jsonb`, `merit_rank integer`, `duplicate_flag boolean NOT NULL DEFAULT false`, `rejection_reason_code text`, `idempotency_key text`, `applied_at timestamptz NOT NULL DEFAULT now()`). |
| **6** | `hrm.rec_stage_history` | **Append-only trigger-locked** ATS audit trail (`application_id uuid NOT NULL`, `from_stage text`, `to_stage text NOT NULL`, `actor_id uuid NOT NULL`, `actor_role text NOT NULL`, `reason_code text`, `notes_redacted text`, `changed_at timestamptz NOT NULL DEFAULT now()`). |
| **7** | `hrm.rec_interviews` | Multi-round interview schedule (`application_id uuid NOT NULL`, `round_number integer NOT NULL CHECK (round_number >= 1)`, `round_name text NOT NULL`, `interview_mode text NOT NULL CHECK (interview_mode IN ('IN_PERSON','VIDEO','PANEL_DEMO'))`, `scheduled_start timestamptz NOT NULL`, `scheduled_end timestamptz NOT NULL`, `location_or_link text`, `rubric_template_id uuid`, `panelist_assignments_json jsonb NOT NULL` [array of `{userId, externalEmail, role, tokenHash, tokenExpiresAt, recused}`], `status text NOT NULL CHECK (status IN ('SCHEDULED','RESCHEDULED','COMPLETED','CANCELLED','NO_SHOW'))`, `CHECK (scheduled_end > scheduled_start)`). |
| **8** | `hrm.rec_conflict_declarations` | Mandatory panelist COI declaration (`interview_id uuid NOT NULL`, `application_id uuid NOT NULL`, `panelist_actor_id text NOT NULL`, `panelist_type text NOT NULL CHECK (panelist_type IN ('INTERNAL','EXTERNAL_PANELIST'))`, `has_conflict boolean NOT NULL`, `conflict_details text`, `recused boolean NOT NULL DEFAULT false`, `declared_at timestamptz NOT NULL DEFAULT now()`). |
| **9** | `hrm.rec_interview_scorecards` | Blind rubric scorecard (`interview_id uuid NOT NULL`, `application_id uuid NOT NULL`, `panelist_actor_id text NOT NULL`, `panelist_type text NOT NULL CHECK (panelist_type IN ('INTERNAL','EXTERNAL_PANELIST'))`, `rubric_scores_json jsonb NOT NULL`, `total_score numeric(6,2) NOT NULL`, `recommendation text NOT NULL CHECK (recommendation IN ('STRONG_HIRE','HIRE','HOLD','NO_HIRE'))`, `comments text`, `submitted_at timestamptz NOT NULL DEFAULT now()`). |
| **10** | `hrm.rec_offers` | Offer & SoD approval record (`application_id uuid NOT NULL`, `requisition_id uuid NOT NULL`, `revision_no integer NOT NULL DEFAULT 1`, `pay_model text NOT NULL CHECK (pay_model IN ('CTC_BAND','CONSOLIDATED_PAY'))`, `pay_grade_ref text`, `proposed_ctc numeric(14,2)`, `consolidated_pay numeric(14,2)`, `out_of_band_flag boolean NOT NULL DEFAULT false`, `out_of_band_justification text`, `expected_joining_date date NOT NULL`, `offer_template_id uuid`, `offer_document_ref uuid`, `offer_pdf_sha256 text`, `status text NOT NULL CHECK (status IN ('DRAFT','PENDING_APPROVAL','APPROVED','EXTENDED','ACCEPTED','DECLINED','EXPIRED','WITHDRAWN','SUPERSEDED'))`, `drafter_id uuid NOT NULL`, `reviewer_id uuid`, `approved_by uuid`, `approver_role text`, `fallback_reason text`, `board_resolution_ref text`, `approved_at timestamptz`, `released_at timestamptz`, `expires_at timestamptz`, `acceptance_mode text CHECK (acceptance_mode IN ('OTP_DIGITAL','SIGNED_PDF'))`, `acceptance_ip text`, `acceptance_consent_version text`, `signed_offer_document_ref uuid`, `responded_at timestamptz`, `withdrawal_reason text`, `withdrawn_by uuid`, `idempotency_key text`). **DB SoD Check:** `CHECK (approved_by IS NULL OR (approved_by <> drafter_id AND (reviewer_id IS NULL OR approved_by <> reviewer_id)))`. |
| **11** | `hrm.rec_onboarding_cases` | Pre-joining & Day-1 handoff tracker (`application_id uuid NOT NULL`, `offer_id uuid NOT NULL`, `candidate_id uuid NOT NULL`, `college_id uuid NOT NULL`, `department_id uuid NOT NULL`, `expected_joining_date date NOT NULL`, `bgv_status text NOT NULL DEFAULT 'PENDING' CHECK (bgv_status IN ('PENDING','IN_PROGRESS','CLEARED','CONDITIONAL_OVERRIDE','FAILED'))`, `bgv_override_approved_by uuid`, `bgv_override_reason text`, `joined_confirmed_at timestamptz`, `joined_confirmed_by uuid`, `handoff_mode text CHECK (handoff_mode IN ('CREATE_NEW_MASTER','UPDATE_EXISTING_MASTER'))`, `handoff_status text NOT NULL DEFAULT 'PENDING' CHECK (handoff_status IN ('PENDING','HANDOFF_PARTIAL_FAILED','HIRED_HANDED_OFF','CANCELLED'))`, `hrm01_employee_ref uuid`, `hrm05_fixation_ref uuid`, `last_handoff_error_code text`, `handoff_idempotency_key text`). |
| **12** | `hrm.rec_joining_forms` | Structured pre-joining data for `HRM-01` (`onboarding_case_id uuid NOT NULL`, `candidate_id uuid NOT NULL`, `personal_details_json jsonb NOT NULL`, `emergency_contacts_json jsonb NOT NULL`, `qualifications_json jsonb NOT NULL`, `experience_json jsonb NOT NULL`, `bank_details_encrypted text`, `bank_account_masked text`, `gov_id_type text`, `gov_id_masked text`, `gov_id_document_ref uuid`, `submitted_at timestamptz NOT NULL DEFAULT now()`). **Zero plaintext Gov IDs or bank numbers in logs/audit.** |
| **13** | `hrm.rec_onboarding_tasks` | Pre-joining doc verification & campus readiness tasks (`onboarding_case_id uuid NOT NULL`, `college_id uuid NOT NULL`, `task_category text NOT NULL CHECK (task_category IN ('DOC_VERIFICATION','CAMPUS_READINESS'))`, `owner_group text NOT NULL CHECK (owner_group IN ('HR','IT','LIBRARY','FACILITIES'))`, `title text NOT NULL`, `is_mandatory boolean NOT NULL DEFAULT true`, `document_ref uuid`, `status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','SUBMITTED','VERIFIED','COMPLETED','REJECTED'))`, `completed_by uuid`, `completed_at timestamptz`, `remarks text`). |

---

## 3. `100% FORCE ROW LEVEL SECURITY` Policy Architecture

Every one of the `13` tables executes:
```sql
ALTER TABLE hrm.<table_name> ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.<table_name> FORCE ROW LEVEL SECURITY;
```

### 3.1 Fail-Closed Tenant, Public, Candidate, Panelist & `R04` Matrix
Every policy begins with `tenant_id = (SELECT core.current_tenant_id())` (returns `NULL` / `0` rows when verified gateway `request.jwt.claims` are absent).

| Table(s) | `PUBLIC_CAREERS` (Anonymous Gateway Claim) | `CANDIDATE` (`R40`/`R30`) & Internal Self | `R17` / `R18` / `R05` (HR & Principal) | `R08` (`HOD` Dept-Scoped) | `R10` / `EXTERNAL_PANELIST` | `R04` (`COLLEGE_ADMIN` `D-RBAC-M12`) | `R28` (`AUDITOR`) / `R27` (`HRM-08`) |
|---|---|---|---|---|---|---|---|
| **`rec_postings`** | **`SELECT` ONLY** where `status = 'OPEN' AND channel IN ('EXTERNAL','BOTH') AND now() BETWEEN open_at AND close_at` (`OD-08`) | `SELECT` `OPEN` postings (`EXTERNAL`/`BOTH` for candidate; `INTERNAL`/`BOTH` for internal) | `R17`/`R18` `ALL`; `R05` `SELECT` | `SELECT` own dept | **0 rows** (or internal `SELECT`) | `SELECT` `R1`/`R2` counts only | `SELECT` |
| **`rec_templates`** | **0 rows (DENIED)** | **0 rows** | `R17` `ALL`; `R18`/`R05` `SELECT` | `SELECT` rubrics | `SELECT` assigned rubric | **0 rows (DENIED)** | `R28` `SELECT` |
| **`rec_requisitions`** | **0 rows (DENIED)** | **0 rows** | `R17`/`R18`/`R05` `ALL` (role-gated) | `SELECT`/`INSERT` own `department_id` | **0 rows** | **`SELECT` ONLY** (read-only `R2` counts; `0` writes) | `R28`/`R27` `SELECT` |
| **`rec_candidates`** | **0 rows (DENIED)** | `SELECT`/`INSERT`/`UPDATE` **ONLY** `candidate_user_id = auth.uid()` | `R17`/`R18` `ALL`; `R05` `SELECT` | `SELECT` candidates with app in own dept | `SELECT` assigned round only (post-COI in Java) | **0 rows (DENIED — `R3`)** | `R28` `SELECT` (masked in Java) |
| **`rec_applications`**, **`rec_stage_history`** | **0 rows (DENIED)** | `SELECT`/`INSERT` own `candidate_id` (`candidate_user_id = auth.uid()`) | `R17`/`R18`/`R05` `ALL` (stage history `INSERT` only) | `SELECT`/`UPDATE` own `department_id` | `SELECT` assigned round only | **0 rows (DENIED — `R3`)** | `R28`/`R27` `SELECT` |
| **`rec_interviews`**, **`rec_conflict_declarations`**, **`rec_interview_scorecards`** | **0 rows (DENIED)** | `rec_interviews`: `SELECT` own schedule only; COI/scorecards: **0 rows** | `R17`/`R18` `ALL`; `R05` `SELECT` | `SELECT` own dept + own panel rounds | `SELECT`/`INSERT` **ONLY** rounds where `panelist_actor_id` is assigned (`OD-10`); blind-review enforced in Java + RLS (`panelist_actor_id = current_actor` OR own scorecard exists) | **0 rows (DENIED — `R3`)** | `R28` `SELECT` |
| **`rec_offers`** | **0 rows (DENIED)** | `SELECT`/`UPDATE` (accept/decline only) own `application_id` | `R17`/`R18`/`R05` + `OD-09` fallback (`R06`/`R31`) | **0 rows (DENIED — `R4`)** | **0 rows (DENIED — `R4`)** | **0 rows (DENIED — `R4`)** | `R28` `SELECT` (CTC masked in Java) |
| **`rec_onboarding_cases`** | **0 rows (DENIED)** | `SELECT` own `candidate_id` | `R17`/`R18`/`R05` `ALL` | **0 rows** | **0 rows** | **`SELECT` ONLY** (`R2` campus readiness projection: `college_id`, `expected_joining_date`, `handoff_status` — `R3`/`R4` stripped in Java) | `R28` `SELECT` |
| **`rec_joining_forms`** | **0 rows (DENIED)** | `SELECT`/`INSERT`/`UPDATE` own `candidate_id` | `R17`/`R18` `SELECT`; zero `R05` raw bank | **0 rows (DENIED — `R4`)** | **0 rows (DENIED — `R4`)** | **0 rows (DENIED — `R4`)** | `R28` `SELECT` (Gov ID/bank masked) |
| **`rec_onboarding_tasks`** | **0 rows (DENIED)** | `SELECT`/`UPDATE` own `DOC_VERIFICATION` items | `R17`/`R18` `ALL`; `R05` `SELECT` | **0 rows** | **0 rows** | **`SELECT` ONLY** `CAMPUS_READINESS` tasks (`OD-07`); `R21`/`R24`/`R38` `SELECT`/`UPDATE` own `owner_group` | `R28` `SELECT` |

---

## 4. Append-Only Trigger (`hrm.rec_stage_history`) & `R4` Masking

### 4.1 Append-Only Trigger
```sql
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
```

### 4.2 `R4` Data Protection & Masking
- **Zero Binary Storage:** Resumes, offer letters, signed offers, and Gov IDs are stored exclusively in `STM-06` (`doc.documents`); `hrm.rec_*` stores UUID references + SHA-256 hashes only.
- **Bank Details Encryption (`rec_joining_forms`):** `bank_details_encrypted` stores AES-256-GCM ciphertext (`kv1:v1:` envelope, key from env `CAMPX_HRM06_R4_ENCRYPTION_KEY`, never logged or committed); `bank_account_masked` (e.g., `******4321`) and `gov_id_masked` (e.g., `XXXX-XXXX-9012`) are used for standard UI/API responses.
- **Role-Based DTO Masking (`US-031`):** `R1` public endpoints emit only posting metadata; `R04` receives `R2` campus readiness only; `R08`/`R10`/`R28` receive masked/omitted `R4` CTC & Gov IDs; `SecurityMasker` strips Bearer tokens, phone/email, Gov IDs, and CTC from `campx-logger`, `audit.events`, `sys.outbox_events`, and `COMM-01` notifications (`US-040`).

---

## 5. Key Indexes & Uniqueness Guards

| Table | Index / Constraint | Purpose |
|---|---|---|
| `hrm.rec_templates` | `UNIQUE (tenant_id, template_type, code, version_no)` | Versioned rubrics, offer letters, checklists & form schemas. |
| `hrm.rec_requisitions` | `UNIQUE (tenant_id, requisition_code)` + `INDEX (tenant_id, college_id, status)` | Fast requisition lookup, `SELECT ... FOR UPDATE` vacancy locking (`OD-14`), `R04` readiness counts. |
| `hrm.rec_postings` | `UNIQUE (tenant_id, posting_code)` + `INDEX (tenant_id, status, channel, open_at, close_at)` | Fast `PUBLIC_CAREERS` & `/my/careers` open-posting queries. |
| `hrm.rec_candidates` | `INDEX (tenant_id, email_normalized)` + `INDEX (tenant_id, phone_normalized)` + `INDEX (tenant_id, candidate_user_id)` | Cross-posting deduplication (`US-015`) & candidate self-isolation lookup. |
| `hrm.rec_applications` | `UNIQUE (tenant_id, posting_id, candidate_id)` + partial `UNIQUE (tenant_id, idempotency_key) WHERE idempotency_key IS NOT NULL` + `INDEX (tenant_id, requisition_id, stage)` | Same-posting `409 DUPLICATE_APPLICATION` guard (`US-015`), idempotent apply (`US-014`), ATS pipeline board. |
| `hrm.rec_stage_history` | `INDEX (tenant_id, application_id, changed_at)` | Append-only stage history & audit timeline. |
| `hrm.rec_interviews` | `INDEX (tenant_id, application_id, round_number)` + `INDEX (tenant_id, scheduled_start, scheduled_end)` | Multi-round scheduling & panelist slot-conflict detection (`US-018`). |
| `hrm.rec_conflict_declarations` | `UNIQUE (tenant_id, interview_id, panelist_actor_id)` | Mandatory COI gate prior to dossier access (`US-019`). |
| `hrm.rec_interview_scorecards` | `UNIQUE (tenant_id, interview_id, panelist_actor_id)` | One blind scorecard per panelist per round + quorum calculation (`US-019`, `US-020`). |
| `hrm.rec_offers` | `UNIQUE (tenant_id, application_id, revision_no)` + partial `UNIQUE (tenant_id, idempotency_key) WHERE idempotency_key IS NOT NULL` + `INDEX (tenant_id, status, expires_at)` | Offer revisions (`OD-02`), idempotent approval (`US-022`), JDK scheduler expiry sweep (`US-025`). |
| `hrm.rec_onboarding_cases` | `UNIQUE (tenant_id, application_id)` + `INDEX (tenant_id, college_id, expected_joining_date, handoff_status)` | Day-1 handoff idempotency (`OD-12`) & `R04` campus readiness (`OD-07`). |
| `hrm.rec_joining_forms` | `UNIQUE (tenant_id, onboarding_case_id)` | One structured joining form per onboarding case (`US-026`). |
| `hrm.rec_onboarding_tasks` | `INDEX (tenant_id, onboarding_case_id, owner_group, status)` | Task-owner completion (`IT`/`LIBRARY`/`FACILITIES`/`HR`) & `R04` readiness checklist (`US-027`, `US-030`). |

---

## 6. Paired Rollback Scripts (Prepared for Prompt 2 — Not Executed)

### 6.1 Schema Rollback (`20261212100000_hrm06_foundation_schema_and_force_rls.rollback.sql`)
```sql
BEGIN;
DROP TRIGGER IF EXISTS trg_rec_stage_history_append_only ON hrm.rec_stage_history;
DROP FUNCTION IF EXISTS hrm.prevent_mutation_rec_stage_history();

DROP TABLE IF EXISTS hrm.rec_onboarding_tasks CASCADE;
DROP TABLE IF EXISTS hrm.rec_joining_forms CASCADE;
DROP TABLE IF EXISTS hrm.rec_onboarding_cases CASCADE;
DROP TABLE IF EXISTS hrm.rec_offers CASCADE;
DROP TABLE IF EXISTS hrm.rec_interview_scorecards CASCADE;
DROP TABLE IF EXISTS hrm.rec_conflict_declarations CASCADE;
DROP TABLE IF EXISTS hrm.rec_interviews CASCADE;
DROP TABLE IF EXISTS hrm.rec_stage_history CASCADE;
DROP TABLE IF EXISTS hrm.rec_applications CASCADE;
DROP TABLE IF EXISTS hrm.rec_candidates CASCADE;
DROP TABLE IF EXISTS hrm.rec_postings CASCADE;
DROP TABLE IF EXISTS hrm.rec_requisitions CASCADE;
DROP TABLE IF EXISTS hrm.rec_templates CASCADE;

DROP FUNCTION IF EXISTS hrm.hrm06_jwt_role();
DROP FUNCTION IF EXISTS hrm.hrm06_jwt_claim(text);
COMMIT;
```

### 6.2 IAM Rollback (`20261212101000_hrm06_iam_permissions_v1_1.rollback.sql`)
```sql
BEGIN;
DELETE FROM iam.role_permissions
WHERE permission_id IN (
  SELECT id FROM iam.permissions
  WHERE code IN (
    'hrm06.config.manage','hrm06.requisition.request','hrm06.requisition.approve',
    'hrm06.posting.manage','hrm06.ats.manage','hrm06.ats.review',
    'hrm06.interview.schedule','hrm06.interview.evaluate','hrm06.offer.write',
    'hrm06.offer.approve','hrm06.onboarding.manage','hrm06.onboarding.task.complete',
    'hrm06.onboarding.handoff','hrm06.readiness.read','hrm06.analytics.read',
    'hrm06.audit.read','hrm06.candidate.self'
  )
);

DELETE FROM iam.role_template_permissions
WHERE permission_code IN (
  'hrm06.config.manage','hrm06.requisition.request','hrm06.requisition.approve',
  'hrm06.posting.manage','hrm06.ats.manage','hrm06.ats.review',
  'hrm06.interview.schedule','hrm06.interview.evaluate','hrm06.offer.write',
  'hrm06.offer.approve','hrm06.onboarding.manage','hrm06.onboarding.task.complete',
  'hrm06.onboarding.handoff','hrm06.readiness.read','hrm06.analytics.read',
  'hrm06.audit.read','hrm06.candidate.self'
);

DELETE FROM iam.permissions
WHERE code IN (
  'hrm06.config.manage','hrm06.requisition.request','hrm06.requisition.approve',
  'hrm06.posting.manage','hrm06.ats.manage','hrm06.ats.review',
  'hrm06.interview.schedule','hrm06.interview.evaluate','hrm06.offer.write',
  'hrm06.offer.approve','hrm06.onboarding.manage','hrm06.onboarding.task.complete',
  'hrm06.onboarding.handoff','hrm06.readiness.read','hrm06.analytics.read',
  'hrm06.audit.read','hrm06.candidate.self'
);

-- Only if CANDIDATE (R40) was newly added in the forward migration:
DELETE FROM iam.roles WHERE code = 'CANDIDATE';
DELETE FROM iam.role_templates WHERE code = 'CANDIDATE' AND catalogue_id = 'R40';
COMMIT;
```
