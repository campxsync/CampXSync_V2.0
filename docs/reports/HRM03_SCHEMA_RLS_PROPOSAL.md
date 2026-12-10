# HRM-03 Attendance Management Service — Schema & FORCE RLS Proposal

> **PROPOSAL ONLY — NO MIGRATION EXECUTED.**  
> Target environment verified read-only: **DEV `azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`).  
> Zero DDL, zero grants, and zero writes were executed during Step 0.

---

## 1. Reconciliation with Existing `Scripts_V3.0` DEV Tables

Read-only inspection of `azulbaxszsqxymqmlwfe` confirmed 6 existing `hrm.*` attendance tables created by `database/migrations/Scripts_V3.0/20_tables.sql` (lines 7921–8060), all with **0 rows**, `rowsecurity = true`, and **`relforcerowsecurity = false`**:

| Existing DEV Table | DEV Rows | `FORCE RLS` | Reconciliation Action (Non-Destructive) |
|---|---|---|---|
| `hrm.shifts` | 0 | `false` | **Retain & alter:** Reconciles conceptual `attendance_shift_definitions`. Add `shift_type`, `expected_working_minutes`, `cross_midnight_cutoff_time`; enable `FORCE ROW LEVEL SECURITY`. |
| `hrm.shift_assignments` | 0 | `false` | **Retain & alter:** Reconciles conceptual `employee_shift_assignments`. Add `schedule_id`, `is_primary`, `scope_type`; enable `FORCE RLS`. |
| `hrm.attendance_policies` | 0 | `false` | **Retain & alter:** Keep as policy header; bind immutable effective-dated snapshots in `hrm.attendance_policy_versions`; add `current_version_id`, `scope_type`, `scope_ref_id`, `backdate_window_days`; enable `FORCE RLS`. |
| `hrm.attendance_punches` | 0 | `false` | **Retain & alter (RANGE-partitioned):** Existing partitions `attendance_punches_default` + `p202610`–`p202701`. Add `attendance_day_id`, `idempotency_key`, `fingerprint_hash`, `site_id`, `work_mode`; add `BEFORE UPDATE OR DELETE` append-only trigger; restrict `SELECT` policy to exclude `AUDITOR (R28)` raw punch reads (`HRM03-OPEN-20`); enable `FORCE RLS`; run `sys.ensure_partitions` for 2027+ coverage. |
| `hrm.attendance_days` | 0 | `false` | **Retain & alter:** Reconciles conceptual `attendance_records`. Expand `ck_attendance_days_status` to V1.1 primary statuses (`SCHEDULED` lifecycle + `PRESENT`, `ABSENT`, `HALF_DAY`, `ON_LEAVE`, `HOLIDAY`, `WEEKLY_OFF`, `WORK_FROM_HOME`, `OFFICIAL_DUTY`, `MISSING_PUNCH`); add `lifecycle_state`, `is_early_departure`, `is_overtime`, `late_minutes`, `early_departure_minutes`, `leave_attendance_conflict`, `reconciliation_status`, `policy_version_id`; enable `FORCE RLS`. |
| `hrm.attendance_regularizations` | 0 | `false` | **Retain & alter:** Expand `request_type` (`MISSED_CHECK_IN`, `MISSED_CHECK_OUT`, `INCORRECT_ATTENDANCE`, `WRONG_SHIFT`, `WRONG_STATUS`, `WORK_FROM_HOME`, `OFFICIAL_DUTY`, `FIELD_DUTY`, plus legacy values) and `status` (`DRAFT`, `SUBMITTED`, `PENDING_APPROVAL`, `RETURNED`, `APPROVED`, `REJECTED`, `FINALIZED`, `CANCELLED`, `WITHDRAWN`); add `document_ref_id`, `assigned_approver_id`, `on_behalf_by_actor_id`, `proposed_shift_id`, `proposed_status`; enable `FORCE RLS`. |

All existing DEV rows in `hrm.*` (`employees: 21`, `employee_assignments: 16`, `employment_events: 32`, `employee_change_requests: 5`, `employee_document_refs: 2`, `employee_idempotency_keys: 7`, `leave_applications: 53`, `employee_leave_balances: 49`, etc.) remain untouched via `CREATE TABLE IF NOT EXISTS` and `ALTER TABLE ... ADD COLUMN IF NOT EXISTS`.

---

## 2. Complete Relational Schema (`HRM-03` Tables + `sys.outbox_events`)

### 2.1 Existing Tables — Proposed Additive `ALTER` Statements
1. **`hrm.shifts`** *(conceptual `attendance_shift_definitions`)*:
   - Existing: `id uuid PK`, `tenant_id uuid`, `code text`, `name text`, `start_time time`, `end_time time`, `break_minutes int`, `grace_minutes int`, `is_night_shift boolean`, `is_active boolean`, `row_version int`.
   - Add: `shift_type text NOT NULL DEFAULT 'GENERAL' CHECK (shift_type IN ('GENERAL','MORNING','EVENING','NIGHT','ROTATIONAL','CUSTOM'))`, `expected_working_minutes integer NOT NULL DEFAULT 480`, `cross_midnight_cutoff_time time`.
2. **`hrm.shift_assignments`** *(conceptual `employee_shift_assignments`)*:
   - Existing: `id uuid PK`, `tenant_id uuid`, `employee_id uuid`, `shift_id uuid`, `valid_from date`, `valid_to date`, `weekly_pattern jsonb`, `row_version int`.
   - Add: `schedule_id uuid`, `is_primary boolean NOT NULL DEFAULT true`.
   - Add FKs: `(tenant_id, employee_id) -> hrm.employees(tenant_id, id)`, `(tenant_id, shift_id) -> hrm.shifts(tenant_id, id)`, `(tenant_id, schedule_id) -> hrm.attendance_schedules(tenant_id, id)`.
3. **`hrm.attendance_policies`**:
   - Existing: `id uuid PK`, `tenant_id uuid`, `name text`, `applies_to jsonb`, `late_after_minutes int`, `half_day_hours numeric(18,2)`, `full_day_hours numeric(18,2)`, `overtime_after_hours numeric(18,2)`, `lop_rule jsonb`, `effective_from date`, `effective_to date`, `is_active boolean`, `row_version int`.
   - Add: `current_version_id uuid`, `scope_type text NOT NULL DEFAULT 'INSTITUTION' CHECK (scope_type IN ('INSTITUTION','COLLEGE','CAMPUS','DEPARTMENT','DEPARTMENT_EMP_TYPE','EMPLOYEE'))`, `scope_ref_id uuid`, `priority integer NOT NULL DEFAULT 100`.
4. **`hrm.attendance_punches`** *(append-only, RANGE-partitioned by `punched_at`)*:
   - Existing: `id uuid`, `tenant_id uuid`, `employee_id uuid`, `punched_at timestamptz`, `punch_type text ('IN','OUT')`, `source text ('BIOMETRIC','MOBILE','WEB','MANUAL','RFID')`, `device_id text`, `latitude numeric(18,4)`, `longitude numeric(18,4)`, `PRIMARY KEY (id, punched_at)`.
   - Add: `attendance_day_id uuid`, `idempotency_key text`, `fingerprint_hash text`, `site_id text`, `work_mode text DEFAULT 'ONSITE' CHECK (work_mode IN ('ONSITE','WFH','OFFICIAL_DUTY','FIELD_DUTY'))`.
   - Add unique/dedup index on `(tenant_id, employee_id, fingerprint_hash, punched_at)` and `ix_attendance_punches_idempotency`.
5. **`hrm.attendance_days`** *(conceptual `attendance_records`)*:
   - Existing: `id uuid PK`, `tenant_id uuid`, `employee_id uuid`, `attendance_date date`, `shift_id uuid`, `first_in timestamptz`, `last_out timestamptz`, `worked_minutes int`, `overtime_minutes int`, `status text`, `is_late boolean`, `leave_application_id uuid`, `is_regularized boolean`, `locked boolean`, `row_version int`.
   - Replace `ck_attendance_days_status` with: `CHECK (status IN ('SCHEDULED','PRESENT','ABSENT','HALF_DAY','ON_LEAVE','LEAVE','HOLIDAY','WEEKLY_OFF','WEEK_OFF','WORK_FROM_HOME','OFFICIAL_DUTY','ON_DUTY','MISSING_PUNCH','LOP'))`.
   - Add: `lifecycle_state text NOT NULL DEFAULT 'SCHEDULED' CHECK (lifecycle_state IN ('SCHEDULED','CHECKED_IN','CHECKED_OUT','MISSED_PUNCH','REGULARIZATION','CALCULATED','FINALIZED','PROCESSED'))`, `is_early_departure boolean NOT NULL DEFAULT false`, `is_overtime boolean NOT NULL DEFAULT false`, `late_minutes integer NOT NULL DEFAULT 0`, `early_departure_minutes integer NOT NULL DEFAULT 0`, `leave_attendance_conflict boolean NOT NULL DEFAULT false`, `reconciliation_status text CHECK (reconciliation_status IN ('PENDING','RECONCILED','RECONCILIATION_DEFERRED'))`, `policy_version_id uuid`, `schedule_id uuid`, `finalized_at timestamptz`, `processed_at timestamptz`.
6. **`hrm.attendance_regularizations`**:
   - Existing: `id uuid PK`, `tenant_id uuid`, `employee_id uuid`, `attendance_date date`, `request_type text`, `requested_in timestamptz`, `requested_out timestamptz`, `reason text`, `status text`, `workflow_instance_id uuid`, `row_version int`.
   - Expand `ck_attendance_regularizations_request_type` and `ck_attendance_regularizations_status` to all V1.1 values (`DRAFT`, `SUBMITTED`, `PENDING_APPROVAL`, `RETURNED`, `APPROVED`, `REJECTED`, `FINALIZED`, `CANCELLED`, `WITHDRAWN`).
   - Add: `attendance_day_id uuid`, `document_ref_id uuid` *(references `doc.documents.id`, zero BLOBs)*, `assigned_approver_id uuid`, `on_behalf_by_actor_id uuid`, `proposed_shift_id uuid`, `proposed_status text`, `submitted_at timestamptz`, `decided_at timestamptz`.

### 2.2 New V1.1 Tables (`CREATE TABLE IF NOT EXISTS`)

7. **`hrm.attendance_schedules`** *(work schedules & weekly-off patterns)*:
   - `id uuid PK`, `tenant_id uuid NOT NULL`, `code text NOT NULL`, `name text NOT NULL`, `scope_type text NOT NULL`, `scope_ref_id uuid`, `working_days jsonb NOT NULL DEFAULT '["MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY","SATURDAY"]'::jsonb`, `weekly_off_days jsonb NOT NULL DEFAULT '["SUNDAY"]'::jsonb`, `timezone text NOT NULL DEFAULT 'Asia/Kolkata'`, `is_active boolean NOT NULL DEFAULT true`, `created_at`, `updated_at`, `row_version integer NOT NULL DEFAULT 1`, `deleted_at`.
   - `UNIQUE (tenant_id, id)`, `UNIQUE (tenant_id, code) WHERE deleted_at IS NULL`.

8. **`hrm.attendance_policy_versions`** *(immutable effective-dated policy snapshots)*:
   - `id uuid PK`, `tenant_id uuid NOT NULL`, `policy_id uuid NOT NULL`, `version_number integer NOT NULL`, `rules_snapshot jsonb NOT NULL`, `grace_minutes integer NOT NULL DEFAULT 0`, `late_after_minutes integer NOT NULL DEFAULT 15`, `early_departure_minutes integer NOT NULL DEFAULT 15`, `min_working_minutes integer NOT NULL DEFAULT 240`, `half_day_minutes integer NOT NULL DEFAULT 240`, `full_day_minutes integer NOT NULL DEFAULT 480`, `overtime_eligible boolean NOT NULL DEFAULT false`, `overtime_after_minutes integer NOT NULL DEFAULT 480`, `missing_punch_rule text NOT NULL DEFAULT 'MARK_MISSED_PUNCH'`, `backdate_window_days integer NOT NULL DEFAULT 7`, `effective_from date NOT NULL`, `effective_to date`, `published_at timestamptz NOT NULL DEFAULT now()`, `published_by uuid`.
   - `UNIQUE (tenant_id, id)`, `UNIQUE (tenant_id, policy_id, version_number)`, `FK (tenant_id, policy_id) -> hrm.attendance_policies(tenant_id, id)`.

9. **`hrm.attendance_calculations`** *(reproducible calculation breakdown per day/recalculation)*:
   - `id uuid PK`, `tenant_id uuid NOT NULL`, `attendance_day_id uuid NOT NULL`, `employee_id uuid NOT NULL`, `attendance_date date NOT NULL`, `policy_version_id uuid NOT NULL`, `shift_id uuid`, `schedule_id uuid`, `scheduled_start timestamptz`, `scheduled_end timestamptz`, `actual_first_in timestamptz`, `actual_last_out timestamptz`, `worked_minutes integer NOT NULL DEFAULT 0`, `break_deducted_minutes integer NOT NULL DEFAULT 0`, `late_minutes integer NOT NULL DEFAULT 0`, `early_departure_minutes integer NOT NULL DEFAULT 0`, `overtime_minutes integer NOT NULL DEFAULT 0`, `derived_status text NOT NULL`, `condition_flags jsonb NOT NULL DEFAULT '[]'::jsonb`, `calculated_at timestamptz NOT NULL DEFAULT now()`, `calculation_hash text`.
   - `UNIQUE (tenant_id, id)`, `FK (tenant_id, attendance_day_id) -> hrm.attendance_days(tenant_id, id)`, `FK (tenant_id, policy_version_id) -> hrm.attendance_policy_versions(tenant_id, id)`.

10. **`hrm.attendance_regularization_approvals`** *(dual provenance)*:
    - `id uuid PK`, `tenant_id uuid NOT NULL`, `regularization_id uuid NOT NULL`, `step_no integer NOT NULL DEFAULT 1`, `decision text NOT NULL CHECK (decision IN ('APPROVED','REJECTED','RETURNED','EXTERNAL_RECORDED'))`, `approved_by_actor_id uuid NOT NULL`, `delegated_from_actor_id uuid`, `delegation_id uuid`, `external_approval_ref text`, `remarks text NOT NULL`, `decided_at timestamptz NOT NULL DEFAULT now()`.
    - `FK (tenant_id, regularization_id) -> hrm.attendance_regularizations(tenant_id, id)`.

11. **`hrm.attendance_delegations`**:
    - `id uuid PK`, `tenant_id uuid NOT NULL`, `delegator_id uuid NOT NULL`, `delegate_id uuid NOT NULL`, `scope_type text NOT NULL CHECK (scope_type IN ('DEPARTMENT','COLLEGE'))`, `scope_ref_id uuid NOT NULL`, `valid_from date NOT NULL`, `valid_to date NOT NULL`, `revoked_at timestamptz`, `revoked_by uuid`, `reason text`, `created_at`, `updated_at`, `row_version integer NOT NULL DEFAULT 1`.
    - `CONSTRAINT ck_attendance_delegations_no_self CHECK (delegator_id <> delegate_id)`, `CONSTRAINT ck_attendance_delegations_dates CHECK (valid_to >= valid_from)`.

12. **`hrm.attendance_adjustments`** *(append-only immutable adjustment/transaction ledger)*:
    - `id uuid PK`, `tenant_id uuid NOT NULL`, `attendance_day_id uuid NOT NULL`, `employee_id uuid NOT NULL`, `regularization_id uuid`, `adjustment_type text NOT NULL CHECK (adjustment_type IN ('REGULARIZATION_APPROVAL','ADMIN_ADJUSTMENT','LEAVE_RECONCILIATION','POST_FINALIZATION_RESTATEMENT'))`, `reason_code text NOT NULL`, `before_state jsonb NOT NULL`, `after_state jsonb NOT NULL`, `actor_id uuid NOT NULL`, `correlation_id text`, `created_at timestamptz NOT NULL DEFAULT now()`.
    - `UNIQUE (tenant_id, id)`, `FK (tenant_id, attendance_day_id) -> hrm.attendance_days(tenant_id, id)`.

13. **`hrm.attendance_daily_summaries`** & **`hrm.attendance_monthly_summaries`** *(rebuildable projections)*:
    - `hrm.attendance_daily_summaries`: `(id, tenant_id, college_id, department_id, summary_date, total_employees, present_count, absent_count, half_day_count, on_leave_count, holiday_count, weekly_off_count, late_count, overtime_minutes_total, rebuilt_at)` with `UNIQUE (tenant_id, college_id, department_id, summary_date)`.
    - `hrm.attendance_monthly_summaries`: `(id, tenant_id, employee_id, summary_year, summary_month, present_days, absent_days, half_days, leave_days, holiday_days, weekly_off_days, late_count, early_departure_count, worked_minutes_total, overtime_minutes_total, finalized_days, processed_days, rebuilt_at)` with `UNIQUE (tenant_id, employee_id, summary_year, summary_month)`.

14. **`hrm.attendance_history`** *(append-only lifecycle history)*:
    - `id uuid PK`, `tenant_id uuid NOT NULL`, `entity_type text NOT NULL`, `entity_id uuid NOT NULL`, `from_state text`, `to_state text NOT NULL`, `action text NOT NULL`, `actor_id uuid NOT NULL`, `delegated_from_actor_id uuid`, `note text`, `correlation_id text`, `created_at timestamptz NOT NULL DEFAULT now()`.

15. **`hrm.attendance_idempotency_keys`** *(matching `hrm.employee_idempotency_keys` / `hrm.leave_idempotency_keys`)*:
    - `id uuid PK`, `tenant_id uuid NOT NULL`, `idempotency_key text NOT NULL`, `actor_id uuid NOT NULL`, `request_method text NOT NULL`, `request_path text NOT NULL`, `request_hash text NOT NULL`, `response_status integer NOT NULL`, `response_body jsonb NOT NULL`, `created_at timestamptz NOT NULL DEFAULT now()`, `expires_at timestamptz NOT NULL DEFAULT (now() + interval '24 hours')`.
    - `UNIQUE (tenant_id, idempotency_key, request_method, request_path)`.

16. **`sys.outbox_events`** *(existing shared table — no DDL needed)*:
    - `HRM-03` inserts all 17 domain events (`service = 'hrm-03-attendance-service'`) atomically via `PostgresOutboxRepository`.

*(Note: No `hrm.attendance_holidays` table is proposed — holiday/weekly-off resolution reads `ACD-07` / temporary `HRM-02` `/holidays` per `HRM03-OPEN-06`.)*

---

## 3. `FORCE ROW LEVEL SECURITY`, Append-Only Triggers & Partition Coverage

1. **Enable + `FORCE ROW LEVEL SECURITY` on all 16 `hrm.*` attendance tables:**
   - `ALTER TABLE hrm.<table_name> ENABLE ROW LEVEL SECURITY; ALTER TABLE hrm.<table_name> FORCE ROW LEVEL SECURITY;`
   - Every policy filters by `tenant_id = core.current_tenant_id()`.
   - Self-service policies enforce `employee_id = core.current_employee_id()`.
   - Department/college scope policies use `iam.perm_all(...)` and `core.employees_in_scope(...)`.
   - **`Auditor (R28)` raw punch restriction (`HRM03-OPEN-20`):** `hrm.attendance_punches` `SELECT` policy restricts to `hrm03.view.all` or `employee_id = core.current_employee_id()`; `R28` holds `hrm03.view` only and reads audit trails via `audit.events`.
2. **Append-Only Triggers (`BEFORE UPDATE OR DELETE`):**
   - Attach `sys.forbid_mutation()` (or dedicated `trg_append_only`) on:
     - `hrm.attendance_punches` (`US-029`)
     - `hrm.attendance_adjustments` (`US-041`)
     - `hrm.attendance_history` (`US-045`)
3. **Partition Coverage (`sys.ensure_partitions`):**
   - `hrm.attendance_punches` currently has `p202610`–`p202701` + `attendance_punches_default`.
   - Invoke `SELECT sys.ensure_partitions(12)` during migration (with `attendance_punches_default` empty, verified 0 rows) to pre-create monthly partitions through 2027+.
4. **Justified Indexes:**
   - `ix_attendance_days_tenant_date_lifecycle (tenant_id, attendance_date, lifecycle_state)`
   - `ix_attendance_punches_tenant_emp_time (tenant_id, employee_id, punched_at DESC)` *(existing)*
   - `ix_attendance_regularizations_approver_status (tenant_id, assigned_approver_id, status)`
   - `ix_attendance_adjustments_day (tenant_id, attendance_day_id, created_at DESC)`
   - `ix_attendance_history_entity (tenant_id, entity_type, entity_id, created_at DESC)`

---

## 4. Explicit Open Items Requiring Gate G1 Sign-Off
1. **`HRM03-OPEN-01`:** Approval to alter the 6 existing `Scripts_V3.0` `hrm.*` attendance tables (0 rows), enable `FORCE RLS`, and create the 10 new V1.1 tables.
2. **`HRM03-OPEN-02`:** Approval to grant `hrm03.view.own` to employee-linked canonical roles, `hrm03.write.own` to `R31`, and `hrm03.review` to `R05` (if `R05` approves HOD/HR regularizations).
3. **`HRM03-OPEN-20`:** Confirmation that `Auditor (R28)` has zero direct `SELECT` on `hrm.attendance_punches` and reads audit trails via `audit.events` only.
4. **`HRM03-OPEN-06` / `09` / `13` / `16`–`19` / `21`:** Owner sign-off on Gate G1 checklist items in [HRM03_STEP0_REPORT.md](file:///d:/CampXSync/CampXSync_V2.0/docs/reports/HRM03_STEP0_REPORT.md).
