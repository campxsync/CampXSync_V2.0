# HRM-01 Employee Information Service — Schema & RLS Proposal

**Status:** **PROPOSAL ONLY** (Gate G1/G2 design artifact; **zero DDL executed** on DEV `azulbaxszsqxymqmlwfe`).  
**Target Database:** Development Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`).

---

## 1. Reconciliation with Existing `Scripts_V3.0` Tables

Live inspection of `azulbaxszsqxymqmlwfe` confirms `Scripts_V3.0` already created and populated:

| Existing Table | Live Rows | `rowsecurity` | `relforcerowsecurity` | Reconciliation Action |
|---|---|---|---|---|
| `core.persons` | `22` | `true` | `true` | **Reuse** for core person identity (`first_name`, `middle_name`, `last_name`, `display_name`, `date_of_birth`, `gender`, `blood_group`, `nationality`, `marital_status`, `primary_email`, `primary_phone`, `photo_document_id`). |
| `core.person_contacts` | `0` | `true` | `false` | **Reuse** for T2/T3 personal & official contacts; add `FORCE RLS`. |
| `core.person_emergency_contacts` | `0` | `true` | `false` | **Reuse** for T3 emergency contacts; add `FORCE RLS`. |
| `core.person_identifiers` | `0` | `true` | `false` | **Reuse** for T4 govt IDs (`id_type`, `masked_value`, `value_ciphertext`, `value_hash`, `is_verified`); add `FORCE RLS`. |
| `core.person_qualifications` | `0` | `true` | `false` | **Reuse** for academic qualifications; add `FORCE RLS`. |
| `core.person_experience` | `0` | `true` | `false` | **Reuse** for prior employment experience; add `FORCE RLS`. |
| `hrm.designations` | `0` | `true` | `false` | **Reuse** as `HRM-01`-owned designation master; add `FORCE RLS`. |
| `hrm.employees` | `3` | `true` | `false` | **Reuse & preserve all 3 rows**; add `FORCE RLS`, expand `ck_employees_status` (if `OD-03` approved), and keep `row_version` for optimistic concurrency. |
| `hrm.employee_assignments` | `0` | `true` | `false` | **Reuse** for effective-dated assignments (`PRIMARY`, `SECONDARY`, `ADDITIONAL_CHARGE`, `DEPUTATION`); add `reporting_manager_id` / `work_location` if needed + exclusion/overlap guard + `FORCE RLS`. |
| `hrm.employment_events` | `0` | `true` | `false` | **Reuse** as append-only business lifecycle ledger (`INSERT`/`SELECT` policies only); add `FORCE RLS`. |

> **Non-Destructive Preservation:** Existing `3` rows in `hrm.employees` and `22` rows in `core.persons` (referenced by `CADM-09` `acd.timetable_entries` and `/college/faculty`) **must not be dropped or truncated**. All schema additions use `CREATE TABLE IF NOT EXISTS` / `ALTER TABLE ... ADD COLUMN IF NOT EXISTS` with paired `*rollback*.sql` and before/after snapshots.

---

## 2. Logical-to-Physical Entity Mapping

| Logical Entity (Prompt) | Physical Table | Key Columns & Constraints | Concurrency & Integrity |
|---|---|---|---|
| `emp_master` | `hrm.employees` + `core.persons` | `id (PK)`, `tenant_id (FK core.tenants)`, `person_id (FK core.persons)`, `college_id (FK core.colleges)`, `department_id (FK core.departments)`, `designation_id (FK hrm.designations)`, `reporting_manager_id (FK hrm.employees)`, `employee_no`, `status` | `row_version integer NOT NULL DEFAULT 1`; `uq_employees_tenant_id_employee_no` (`WHERE deleted_at IS NULL`); `uq_employees_tenant_id_person_id_college_id` |
| `emp_contacts` | `core.person_contacts` + `core.addresses` | `id (PK)`, `tenant_id`, `person_id (FK core.persons)`, contact type/value, `is_primary`, `is_verified` | `row_version integer NOT NULL DEFAULT 1`; T2 vs T3 projection in Java DTOs |
| `emp_emergency_contacts` | `core.person_emergency_contacts` | `id (PK)`, `tenant_id`, `person_id (FK core.persons)`, `name`, `relationship`, `phone`, `alt_phone`, `priority` | `row_version integer NOT NULL DEFAULT 1` |
| `emp_identifiers` | `core.person_identifiers` | `id (PK)`, `tenant_id`, `person_id (FK core.persons)`, `id_type`, `masked_value`, `value_ciphertext (bytea)`, `value_hash (bytea)`, `is_verified` | `row_version integer NOT NULL DEFAULT 1`; T4 never returned in search/directory |
| `emp_qualifications` | `core.person_qualifications` | `id (PK)`, `tenant_id`, `person_id (FK core.persons)`, `level_code`, `degree`, `institution`, `year_of_passing`, `document_id` | `row_version integer NOT NULL DEFAULT 1` |
| `emp_prior_experience` | `core.person_experience` | `id (PK)`, `tenant_id`, `person_id (FK core.persons)`, organization, role, `from_date`, `to_date` | `row_version integer NOT NULL DEFAULT 1` |
| `emp_assignments` | `hrm.employee_assignments` | `id (PK)`, `tenant_id`, `employee_id (FK hrm.employees)`, `college_id`, `campus_id`, `department_id`, `designation_id`, `assignment_type`, `effective_from`, `effective_to`, `reason` | `row_version integer NOT NULL DEFAULT 1`; `ck_employee_assignments_x1` (`effective_to >= effective_from`); partial unique index on active `PRIMARY` (`WHERE effective_to IS NULL AND assignment_type = 'PRIMARY' AND deleted_at IS NULL`) |
| `emp_document_refs` | **`hrm.employee_document_refs` (NEW)** | `id (PK)`, `tenant_id`, `employee_id (FK hrm.employees)`, `document_id (uuid NOT NULL)` (ref to Shared Document Service `doc.documents`), `document_type`, `issue_date`, `expiry_date`, `verification_status`, `verified_by`, `verified_at` | `row_version integer NOT NULL DEFAULT 1`; **zero `bytea`/BLOB columns** (`US-032`) |
| `emp_history` | `hrm.employment_events` | `id (PK)`, `tenant_id`, `employee_id (FK hrm.employees)`, `event_type`, `event_date`, `from_value (jsonb)`, `to_value (jsonb)`, `reason`, `workflow_instance_id` | **Append-only** (no `UPDATE`/`DELETE` RLS policies; trigger/permission guard) |
| `emp_idempotency` | **`hrm.employee_idempotency_keys` (NEW)** | `id (PK)`, `tenant_id`, `idempotency_key (text NOT NULL)`, `actor_id (uuid NOT NULL)`, `request_method`, `request_path`, `request_hash`, `response_status (int)`, `response_body (jsonb)`, `created_at`, `expires_at` | `UNIQUE (tenant_id, idempotency_key, request_method, request_path)` |

---

## 3. Proposed `FORCE ROW LEVEL SECURITY` Policies

All `HRM-01` tables (`hrm.employees`, `hrm.designations`, `hrm.employee_assignments`, `hrm.employment_events`, `hrm.employee_document_refs`, `hrm.employee_idempotency_keys`) will enforce:
1. `ALTER TABLE <table> ENABLE ROW LEVEL SECURITY;`
2. `ALTER TABLE <table> FORCE ROW LEVEL SECURITY;` (prevents table-owner bypass; `campx_app_server` already has `rolbypassrls = false`).
3. **Fail-closed Tenant Isolation:** Every `SELECT`, `INSERT`, `UPDATE`, `DELETE` policy requires `tenant_id = (SELECT core.current_tenant_id())` — returns zero rows / denies writes when `request.jwt.claims` is absent.
4. **Scoped Read (`SELECT`):**
   - `iam.perm_all('hrm01.view.all')` OR `college_id IN (SELECT unnest(iam.perm_colleges('hrm01.view.all')))` OR `department_id IN (SELECT unnest(iam.perm_department_ids('hrm01.view.all')))` OR self-record (`id = (SELECT core.current_employee_id())`).
5. **Scoped Write (`INSERT` / `UPDATE`):**
   - `iam.perm_all('hrm01.write')` OR `college_id IN (SELECT unnest(iam.perm_colleges('hrm01.write')))` (with `WITH CHECK` enforcing `tenant_id = core.current_tenant_id()`).
6. **Append-Only History (`hrm.employment_events`):** `INSERT` + `SELECT` policies only; **no `UPDATE` or `DELETE` policy** (PostgreSQL default-deny).
7. **Idempotency (`hrm.employee_idempotency_keys`):** `SELECT` + `INSERT` scoped by `tenant_id = core.current_tenant_id()` and `actor_id = auth.uid()`.

---

## 4. Justified Indexes (Proposed Additions)
- `hrm.employee_assignments`: `CREATE UNIQUE INDEX uq_emp_assignments_active_primary ON hrm.employee_assignments (tenant_id, employee_id) WHERE assignment_type = 'PRIMARY' AND effective_to IS NULL AND deleted_at IS NULL;` (prevents concurrent overlapping open primary assignments).
- `hrm.employee_document_refs`: `(tenant_id, employee_id)` where `deleted_at IS NULL`; `(tenant_id, document_id)` unique where `deleted_at IS NULL`.
- `hrm.employee_idempotency_keys`: `UNIQUE (tenant_id, idempotency_key, request_method, request_path)` + `(expires_at)` for cleanup.

---

## 5. Explicit Open Items (Pending Gate G1 Owner Sign-Off)
1. **`HRM01-OD-01`:** Confirm `R04` (`COLLEGE_ADMIN`) stays read-only on `HRM-01` (no `write`/`manage` grants).
2. **`HRM01-OD-02`:** Confirm `core.number_sequences` format (`EMP-{YYYY}-{NNNNNN}`) and whether manual `employee_no` entry is allowed during initial onboarding.
3. **`HRM01-OD-03`:** Confirm expanding `ck_employees_status` from 6 states to the 10–11 Blueprint §6.4 states.
4. **`HRM01-OD-05`:** Confirm T4 encryption key-management approach (`pgcrypto` / app-level KMS envelope) for `core.person_identifiers.value_ciphertext`.
5. **`HRM01-OD-06`:** Confirm dual-control (`R18` submit → `R17` approve) table/workflow storage (`hrm.employment_events` pending state vs dedicated `hrm.employee_change_requests`).
