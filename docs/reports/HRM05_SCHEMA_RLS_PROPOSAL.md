# HRM-05 Payroll Fixation Service — Schema & `FORCE RLS` Proposal (Gate G1/G2)

> **Proposal Only — Zero DB Writes Performed.**  
> **Target Environment:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`) ONLY.  
> **Banned:** `kpwdvvcschankgggitnj` | **Forbidden:** `ekspahbsbwdpraaqfqui`.

---

## 1. Reconciliation with Existing DEV Schema
- **Verified in Step 0 (`azulbaxszsqxymqmlwfe`):**
  - `hrm.*` has `105` tables (all `rowsecurity = true`) and **`0`** HRM-05 tables.
  - `fin.*` has `44` tables (fees, scholarships, vendor invoices, expenses, GL) and **`0`** payroll tables.
  - `pay.*` has `17` legacy V3.0 tables (`pay.employee_compensations`, `pay.payroll_runs`, `pay.payslips`, `pay.employee_loans`, etc.) with **`0` rows total** and `force_rls = false`. **Zero destructive changes** will be made to `pay.*` (deferred to `FIN-06`).
- **Additive Design & Platform Reuse:**
  - All `16` HRM-05 tables are brand-new in schema `hrm`, referencing `core.tenants(id)` and `hrm.employees(tenant_id, id)` without cross-service foreign keys into `HRM-02`, `HRM-03`, `HRM-04`, or `FIN-06`.
  - Monetary columns strictly use `NUMERIC(14,2)` (mapped to Java `BigDecimal`; zero `float`/`double`/`real`).
  - Domain events reuse platform `sys.outbox_events`; audit trails reuse `audit.events`; fixation letters, Board resolutions, and tax proofs reuse `doc.documents` (`STM-06`). Zero duplicate outbox/audit/binary tables.
  - Uses existing DEV RLS helper functions: `core.current_tenant_id()`, `core.current_employee_id()`, `iam.has_permission(text)`, and `current_setting('request.jwt.claims', true)::jsonb`.

---

## 2. Proposed `16` `hrm.*` Tables (`20261211100000_hrm05_foundation_schema_and_force_rls.sql`)

All `16` tables include `id uuid PRIMARY KEY DEFAULT gen_random_uuid()`, `tenant_id uuid NOT NULL DEFAULT core.current_tenant_id() REFERENCES core.tenants(id) ON DELETE RESTRICT`, `created_at timestamptz NOT NULL DEFAULT now()`, `updated_at timestamptz NOT NULL DEFAULT now()`, `created_by uuid DEFAULT auth.uid()`, `updated_by uuid`, and `row_version integer NOT NULL DEFAULT 1` (except append-only `hrm.fixation_snapshots` and `hrm.batch_acknowledgements` which omit mutable `updated_at`/`updated_by`).

| # | Table | Purpose & Key Columns / Constraints |
|---|---|---|
| **1** | `hrm.pay_components` | Versioned institutional pay components (`code`, `name`, `category` IN `EARNING`/`ALLOWANCE`/`STATUTORY_DEDUCTION`/`EMPLOYER_CONTRIBUTION`/`REIMBURSEMENT`, `formula_type` IN `FIXED`/`PCT_OF_BASIC`/`PCT_OF_GROSS`/`SLAB`, `formula_expression`, `rounding_mode` IN `HALF_UP`/`CEILING`/`FLOOR`/`HALF_EVEN`, `rounding_scale` IN `(0, 2)`, `version_no`, `effective_from`, `effective_to`, `status` IN `ACTIVE`/`INACTIVE`). No hard deletes (`US-008`). |
| **2** | `hrm.pay_grades` | Versioned pay grades with Total CTC bounds (`HRM05-OD-08`): `grade_code`, `name`, `designation_ref` (`HRM-01` designation code/UUID), `min_ctc numeric(14,2)`, `max_ctc numeric(14,2)` (`CHECK (min_ctc >= 0 AND max_ctc >= min_ctc)`), `version_no`, `effective_from`, `effective_to`, `status`. |
| **3** | `hrm.pay_grade_templates` | Ordered grade-to-component mapping (`pay_grade_id`, `pay_component_id`, `display_order`, `default_value numeric(14,4)`, `is_mandatory`). Formula DAG cycle detection enforced in Java (`422 FORMULA_CYCLE_DETECTED`, `US-010`). |
| **4** | `hrm.statutory_slabs` | Effective-dated statutory rules (`HRM05-OD-01`): `slab_type` IN `EPF`/`ESI`/`PT`/`LWF`/`NPS`, `state_code text` (`CHECK (slab_type <> 'PT' OR state_code IS NOT NULL)`), `slab_version`, `effective_from`, `effective_to`, `rules_json jsonb` (thresholds, employee/employer rates, caps), `status`. |
| **5** | `hrm.increment_policies` | Rating-to-increment rules (`US-014`): `appraisal_cycle_ref`, `rating_band`, `pay_grade_id uuid` (nullable = institution-wide), `increment_mode` IN `PERCENTAGE`/`FLAT`, `min_value numeric(10,4)`, `default_value numeric(10,4)`, `max_value numeric(10,4)`, `effective_from`, `effective_to`, `status`. |
| **6** | `hrm.salary_fixations` | Effective-dated employee fixation header (`employee_id`, `campus_id`, `pay_grade_id`, `designation_ref`, `fixation_reason` IN `NEW_HIRE`/`OPENING_BALANCE`/`ANNUAL_INCREMENT`/`PROMOTION`/`PAY_REVISION`/`CORRECTION`, `effective_from date NOT NULL`, `effective_to date` nullable for open-ended, `gross_monthly numeric(14,2)`, `total_ctc_monthly numeric(14,2)`, `total_ctc_annual numeric(14,2)`, `exception_flag boolean`, `exception_justification text`, `salary_hold_flag boolean NOT NULL DEFAULT false`, `salary_hold_reason text`, `status` IN `DRAFT`/`PENDING_HR_REVIEW`/`PENDING_APPROVAL`/`APPROVED`/`REJECTED`/`WITHDRAWN`/`CANCELLED`/`REVERSED`, `drafter_id uuid NOT NULL`, `last_edited_by uuid`, `submitted_by uuid`, `hr_reviewed_by uuid`, `hr_reviewed_at timestamptz`, `approved_by uuid`, `approved_at timestamptz`, `delegation_id uuid`, `external_approval_ref text`, `board_resolution_date date`, `board_document_ref uuid`, `letter_document_ref uuid`, `rejection_reason text`, `reversal_reason text`, `prior_fixation_id uuid`, `bulk_run_id uuid`, `idempotency_key text`). DB checks: `effective_to IS NULL OR effective_to >= effective_from`; SoD checks `approved_by IS NULL OR (approved_by <> drafter_id AND (last_edited_by IS NULL OR approved_by <> last_edited_by) AND (submitted_by IS NULL OR approved_by <> submitted_by))`. |
| **7** | `hrm.salary_fixation_items` | Itemized `BigDecimal` lines per fixation (`fixation_id`, `pay_component_id`, `component_code`, `category`, `monthly_amount numeric(14,2)`, `annual_amount numeric(14,2)`, `rounding_applied text`, `display_order`). FK `(tenant_id, fixation_id) REFERENCES hrm.salary_fixations(tenant_id, id)`. |
| **8** | `hrm.statutory_profiles` | Effective-dated, versioned statutory applicability (`employee_id`, `version_no`, `effective_from`, `effective_to`, `epf_applicable boolean`, `epf_voluntary_pct numeric(5,2)`, `esi_applicable boolean`, `pt_applicable boolean`, `pt_state_code text`, `lwf_applicable boolean`, `nps_applicable boolean`, `nps_employer_pct numeric(5,2)`, `uan_encrypted text`, `uan_masked text`, `esic_encrypted text`, `esic_masked text`). **Zero `PAN` or bank account columns (`HRM05-OD-12`).** |
| **9** | `hrm.tax_declaration_windows` | Per-FY submission/verification windows (`financial_year text`, `submission_open_at timestamptz`, `submission_close_at timestamptz`, `proof_cutoff_at timestamptz`, `status` IN `OPEN`/`CLOSED`). |
| **10** | `hrm.tax_declarations` | Versioned employee tax declarations (`employee_id`, `financial_year`, `version_no`, `tax_regime` IN `OLD`/`NEW`, `declared_exemptions_json jsonb`, `declared_total numeric(14,2)`, `verified_total numeric(14,2)`, `proof_document_refs jsonb` [`STM-06` UUIDs], `status` IN `PENDING`/`VERIFIED`/`REJECTED`, `verified_by uuid`, `verified_at timestamptz`, `verification_remarks text`). |
| **11** | `hrm.pay_adjustments` | One-time `BONUS`/`RECOVERY`/`ARREAR` (`employee_id`, `campus_id`, `pay_period text`, `adjustment_type`, `amount numeric(14,2)`, `reason`, `status` IN `DRAFT`/`PENDING_APPROVAL`/`APPROVED`/`REJECTED`/`CANCELLED`, `drafter_id uuid`, `approved_by uuid`, `approved_at timestamptz`). DB check `approved_by IS NULL OR approved_by <> drafter_id`. |
| **12** | `hrm.approval_delegations` | `R05`-only time-bound approval delegations (`delegator_user_id uuid NOT NULL`, `delegator_role text NOT NULL CHECK (delegator_role = 'PRINCIPAL')`, `delegate_user_id uuid NOT NULL`, `delegate_role text NOT NULL CHECK (delegate_role NOT IN ('HR_MANAGER','HR_OFFICER','COLLEGE_ADMIN','HOD'))`, `campus_id uuid`, `valid_from date NOT NULL`, `valid_to date NOT NULL`, `reason text NOT NULL`, `is_active boolean NOT NULL DEFAULT true`, `revoked_at timestamptz`, `revoked_by uuid`, `CHECK (valid_to >= valid_from AND delegator_user_id <> delegate_user_id)`). |
| **13** | `hrm.upstream_input_snapshots` | Reproducible upstream snapshots (`batch_id uuid`, `employee_id uuid`, `pay_period text`, `source_service text` IN `HRM-01`/`HRM-02`/`HRM-03`/`HRM-04`/`HRM-06`/`HRM-07`, `source_record_id text`, `fetched_at timestamptz NOT NULL`, `hrm02_leave_lop_days numeric(6,2)`, `hrm03_absence_lop_days numeric(6,2)`, `hrm03_overtime_hours numeric(6,2)`, `hrm04_rating_band text`, `hrm04_calibrated_score numeric(5,2)`, `hrm01_status text`, `hrm01_designation_ref text`, `hrm01_campus_id uuid`, `payload_json jsonb`, `is_period_finalized boolean`). |
| **14** | `hrm.payroll_fixation_batches` | Monthly `REGULAR` & off-cycle `SUPPLEMENTARY` (`HRM05-OD-14`) batches: `campus_id uuid NOT NULL`, `pay_period text NOT NULL` (`YYYY-MM`), `batch_type text NOT NULL CHECK (batch_type IN ('REGULAR','SUPPLEMENTARY'))`, `sequence_no integer NOT NULL DEFAULT 1`, `status text NOT NULL CHECK (status IN ('DRAFT','CONSOLIDATED','SEALED','REOPENED'))`, `employee_count integer NOT NULL DEFAULT 0`, `canonical_sha256 text`, `sealed_by uuid`, `sealed_at timestamptz`, `reopened_by uuid`, `reopened_at timestamptz`, `reopen_reason text`, `idempotency_key text`. |
| **15** | `hrm.fixation_snapshots` | **Append-only trigger-locked** sealed employee payload (`batch_id uuid NOT NULL`, `employee_id uuid NOT NULL`, `fixation_id uuid NOT NULL`, `pay_period text NOT NULL`, `batch_type text NOT NULL`, `sequence_no integer NOT NULL`, `salary_hold_flag boolean NOT NULL DEFAULT false`, `effective_structure_json jsonb NOT NULL`, `statutory_profile_json jsonb NOT NULL`, `statutory_slab_version_json jsonb NOT NULL`, `upstream_inputs_json jsonb NOT NULL`, `adjustments_json jsonb NOT NULL`, `arrear_metadata_json jsonb`, `line_sha256 text NOT NULL`, `sealed_by uuid NOT NULL`, `sealed_at timestamptz NOT NULL DEFAULT now()`). |
| **16** | `hrm.batch_acknowledgements` | Idempotent `FIN-06` handoff acks (`batch_id uuid NOT NULL`, `ack_status text NOT NULL CHECK (ack_status IN ('ACCEPTED','DISCREPANCY_REJECTED'))`, `fin06_run_ref text NOT NULL`, `discrepancy_details_json jsonb`, `acknowledged_by_actor text NOT NULL`, `acknowledged_at timestamptz NOT NULL DEFAULT now()`, `idempotency_key text NOT NULL`). |

---

## 3. `100% FORCE ROW LEVEL SECURITY` Policy Architecture

Every one of the `16` tables executes:
```sql
ALTER TABLE hrm.<table_name> ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.<table_name> FORCE ROW LEVEL SECURITY;
```

### 3.1 Fail-Closed Tenant & Role Matrix
Every policy starts with `tenant_id = (SELECT core.current_tenant_id())` (returns `NULL` / `0` rows when verified gateway `request.jwt.claims` are absent).

| Table Group | `R17` / `R18` / `R05` (HR & Principal) | `R04` (`COLLEGE_ADMIN`) & `R08` (`HOD`) | Employee Self-Service (`R10`/`R07`/`R09`/`R31`/etc. + `R04`/`R08` Own Only) | `R28` (`AUDITOR`) | `R27` (`FIN-06` / `HRM-08`) |
|---|---|---|---|---|---|
| **Catalog & Config** (`pay_components`, `pay_grades`, `pay_grade_templates`, `statutory_slabs`, `increment_policies`) | `SELECT`: `hrm05.catalog.read`; `ALL`: `hrm05.catalog.manage` (`R17`) | **DENIED (0 rows)** — explicit `role NOT IN ('COLLEGE_ADMIN','R04','HOD','R08')` | **DENIED (0 rows)** | `SELECT` metadata (`hrm05.audit.read`) | `SELECT` on `statutory_slabs`/`pay_grades` (`hrm05.catalog.read`) |
| **Tax Windows** (`tax_declaration_windows`) | `SELECT`: all; `ALL`: `hrm05.catalog.manage` (`R17`) | `SELECT` only (to submit own tax declaration) | `SELECT` only (`hrm05.self.read` / `hrm05.self.tax.write`) | `SELECT` | **DENIED** |
| **Employee Fixations** (`salary_fixations`, `salary_fixation_items`) | `SELECT`: `hrm05.fixation.read`; `INSERT/UPDATE`: `hrm05.fixation.write`/`review`/`approve` | **DENIED on non-self rows**; `SELECT` **ONLY** `employee_id = core.current_employee_id() AND status = 'APPROVED'` (`HRM05-OD-09`) | `SELECT` **ONLY** `employee_id = core.current_employee_id() AND status = 'APPROVED'` (`hrm05.self.read`) | `SELECT` metadata only (`hrm05.audit.read`; amounts masked in service) | **DENIED** (reads sealed snapshots only) |
| **Statutory Profiles** (`statutory_profiles`) | `SELECT`: `hrm05.fixation.read`; `INSERT`: `hrm05.statutory.write` | **DENIED on non-self**; `SELECT` own `employee_id = core.current_employee_id()` | `SELECT` own (`hrm05.self.read`; `uan_encrypted`/`esic_encrypted` never returned) | `SELECT` metadata (`hrm05.audit.read`) | **DENIED** |
| **Tax Declarations** (`tax_declarations`) | `SELECT/UPDATE`: `hrm05.statutory.write` / `fixation.read` | **DENIED on non-self**; `SELECT`/`INSERT`/`UPDATE` own `employee_id = core.current_employee_id()` (`hrm05.self.tax.write`) | `SELECT`/`INSERT`/`UPDATE` own (`hrm05.self.tax.write`) | `SELECT` metadata (`hrm05.audit.read`) | **DENIED** |
| **Adjustments & Delegations** (`pay_adjustments`, `approval_delegations`) | `pay_adjustments`: `R17`/`R18`/`R05`; `approval_delegations`: `R05` write, `R17`/`R05` read | **DENIED (0 rows)** | **DENIED (0 rows)** | `SELECT` (`hrm05.audit.read`) | **DENIED** |
| **Batches & Snapshots** (`upstream_input_snapshots`, `payroll_fixation_batches`, `fixation_snapshots`) | `R17`/`R18`/`R05` (`hrm05.batch.manage` / `fixation.read`) | **DENIED (0 rows)** | **DENIED (0 rows)** | `SELECT` metadata (`hrm05.audit.read`) | `SELECT` sealed batches/snapshots (`hrm05.fin06.consume`); zero writes |
| **FIN-06 Acks** (`batch_acknowledgements`) | `SELECT`: `R17`/`R18`/`R05` | **DENIED (0 rows)** | **DENIED (0 rows)** | `SELECT` (`hrm05.audit.read`) | `SELECT` + `INSERT` (`hrm05.fin06.consume`); zero `UPDATE`/`DELETE` |

---

## 4. Append-Only Trigger (`hrm.fixation_snapshots`) & `F4` Masking

### 4.1 Append-Only Trigger (Mandatory Immutability Lock)
```sql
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
```
*(A matching append-only guard will also block `UPDATE`/`DELETE` on `hrm.batch_acknowledgements`.)*

### 4.2 `F4` Encryption & Masking (`UAN` / `ESIC` Only — `US-031`)
- **Zero `PAN` or Bank Storage (`HRM05-OD-12`):** `hrm.statutory_profiles` omits `pan` and `bank_*` columns entirely; API rejects payloads containing them (`422`).
- **Encryption at Rest:** `uan_encrypted` and `esic_encrypted` store AES-256-GCM ciphertext (key from env `CAMPX_HRM05_F4_ENCRYPTION_KEY`, never logged or committed).
- **Masked by Default:** Standard `GET` endpoints return `uan_masked` / `esic_masked` (e.g., `********9012`) only.
- **Audited Unmask:** `POST /api/v1/hrm/05/employees/{employeeRef}/statutory-profiles/unmask` requires `hrm05.f4.unmask` + mandatory `reason`, decrypts in memory, and atomically writes an `HRM05_F4_UNMASK` row to `audit.events` (zero plaintext `UAN`/`ESIC` in logs or audit payloads via `SecurityMasker`).

---

## 5. Key Indexes & Uniqueness Guards

| Table | Index / Constraint | Purpose |
|---|---|---|
| `hrm.pay_components` | `UNIQUE (tenant_id, code, version_no)` + partial `UNIQUE (tenant_id, code) WHERE status = 'ACTIVE'` | Prevent duplicate active component codes (`409`). |
| `hrm.pay_grades` | `UNIQUE (tenant_id, grade_code, version_no)` | Versioned grade lookup & CTC bound validation. |
| `hrm.statutory_slabs` | `UNIQUE (tenant_id, slab_type, COALESCE(state_code, 'ALL'), slab_version)` | Multi-state PT & tenant statutory slab resolution. |
| `hrm.salary_fixations` | `INDEX (tenant_id, employee_id, effective_from, effective_to) WHERE status = 'APPROVED'` | Fast as-of-date active fixation resolution & overlap check (`US-019`, `US-021`). |
| `hrm.salary_fixations` | `INDEX (tenant_id, campus_id, status)` + partial `UNIQUE (tenant_id, idempotency_key) WHERE idempotency_key IS NOT NULL` | Approval queue filtering & idempotent approval retries. |
| `hrm.statutory_profiles` | `UNIQUE (tenant_id, employee_id, version_no)` + `INDEX (tenant_id, employee_id, effective_from)` | Effective-dated version history (`US-030`). |
| `hrm.tax_declarations` | `UNIQUE (tenant_id, employee_id, financial_year, version_no)` | Versioned per-FY tax declarations (`US-033`). |
| `hrm.payroll_fixation_batches` | `UNIQUE (tenant_id, campus_id, pay_period, batch_type, sequence_no)` + partial `UNIQUE (tenant_id, campus_id, pay_period) WHERE batch_type = 'REGULAR' AND status IN ('DRAFT','CONSOLIDATED','SEALED')` | Allows multiple `SUPPLEMENTARY` batches while keeping active `REGULAR` monthly batch unique (`HRM05-OD-14`). |
| `hrm.fixation_snapshots` | `UNIQUE (tenant_id, batch_id, employee_id)` + `INDEX (tenant_id, pay_period, batch_type)` | Paginated `FIN-06` handoff up to 2,000 employees/campus (`US-043`, `US-059`). |
| `hrm.batch_acknowledgements` | `UNIQUE (tenant_id, batch_id, idempotency_key)` | Idempotent `FIN-06` acks (`US-044`). |

---

## 6. Paired Rollback Scripts (Prepared for Prompt 2 — Not Executed)

### 6.1 Schema Rollback (`20261211100000_hrm05_foundation_schema_and_force_rls.rollback.sql`)
```sql
BEGIN;
DROP TRIGGER IF EXISTS trg_fixation_snapshots_append_only ON hrm.fixation_snapshots;
DROP FUNCTION IF EXISTS hrm.prevent_mutation_fixation_snapshots();
DROP TABLE IF EXISTS
  hrm.batch_acknowledgements,
  hrm.fixation_snapshots,
  hrm.payroll_fixation_batches,
  hrm.upstream_input_snapshots,
  hrm.approval_delegations,
  hrm.pay_adjustments,
  hrm.tax_declarations,
  hrm.tax_declaration_windows,
  hrm.statutory_profiles,
  hrm.salary_fixation_items,
  hrm.salary_fixations,
  hrm.increment_policies,
  hrm.statutory_slabs,
  hrm.pay_grade_templates,
  hrm.pay_grades,
  hrm.pay_components
CASCADE;
COMMIT;
```

### 6.2 IAM Rollback (`20261211101000_hrm05_iam_grants.rollback.sql`)
```sql
BEGIN;
DELETE FROM iam.role_permissions
WHERE permission_id IN (
  SELECT id FROM iam.permissions
  WHERE code IN (
    'hrm05.catalog.manage','hrm05.catalog.read','hrm05.fixation.write','hrm05.fixation.review',
    'hrm05.fixation.approve','hrm05.fixation.read','hrm05.statutory.write','hrm05.batch.manage',
    'hrm05.fin06.consume','hrm05.analytics.read','hrm05.audit.read','hrm05.f4.unmask',
    'hrm05.self.read','hrm05.self.tax.write'
  )
);
DELETE FROM iam.role_template_permissions
WHERE permission_code IN (
  'hrm05.catalog.manage','hrm05.catalog.read','hrm05.fixation.write','hrm05.fixation.review',
  'hrm05.fixation.approve','hrm05.fixation.read','hrm05.statutory.write','hrm05.batch.manage',
  'hrm05.fin06.consume','hrm05.analytics.read','hrm05.audit.read','hrm05.f4.unmask',
  'hrm05.self.read','hrm05.self.tax.write'
);
DELETE FROM iam.permissions
WHERE code IN (
  'hrm05.catalog.manage','hrm05.catalog.read','hrm05.fixation.write','hrm05.fixation.review',
  'hrm05.fixation.approve','hrm05.fixation.read','hrm05.statutory.write','hrm05.batch.manage',
  'hrm05.fin06.consume','hrm05.analytics.read','hrm05.audit.read','hrm05.f4.unmask',
  'hrm05.self.read','hrm05.self.tax.write'
);
-- Preserves all 8 pre-existing legacy hrm05.* keys and existing role assignments untouched.
COMMIT;
```
