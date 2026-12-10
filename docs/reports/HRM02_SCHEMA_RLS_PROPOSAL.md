# HRM-02 Leave Management Service — Schema & FORCE RLS Proposal

> **PROPOSAL ONLY — NO MIGRATION EXECUTED.**  
> Target environment verified read-only: **DEV `azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`).  
> Zero DDL, zero grants, and zero writes were executed during Step 0.

---

## 1. Reconciliation with Existing `Scripts_V3.0` DEV Tables

Read-only inspection of `azulbaxszsqxymqmlwfe` confirmed 6 existing `hrm.*` leave tables created by `database/migrations/Scripts_V3.0/20_tables.sql` (lines 7771–7920), all with **0 rows**, `rowsecurity = true`, and **`relforcerowsecurity = false`**:

| Existing DEV Table | DEV Rows | `FORCE RLS` | Reconciliation Action (Non-Destructive) |
|---|---|---|---|
| `hrm.leave_types` | 0 | `false` | **Retain & alter:** Add `half_day_enabled`, `attachment_threshold_days`; enable `FORCE ROW LEVEL SECURITY`. |
| `hrm.leave_policies` | 0 | `false` | **Retain & alter:** Keep as policy header; bind immutable effective-dated snapshots in `hrm.leave_policy_versions` (`CA-05`); enable `FORCE RLS`. |
| `hrm.leave_entitlements` | 0 | `false` | **Retain & alter:** Reconcile as `employee_leave_entitlements`; add `policy_version_id`, `rule_id`, `prorated_days`; enable `FORCE RLS`. |
| `hrm.leave_applications` | 0 | `false` | **Retain & alter:** Expand `ck_leave_applications_status` to all 11 V1.1 states (`DRAFT`, `SUBMITTED`, `PENDING_APPROVAL`, `RETURNED`, `REJECTED`, `APPROVED`, `SCHEDULED`, `AVAILED`, `COMPLETED`, `CANCELLED`, `WITHDRAWN`); add `policy_version_id`, `half_day_slot`, `document_ref_id`, `on_behalf_by_actor_id`, `assigned_approver_id`, `attendance_conflict_flag`, `deferred_proof_due_at`, `submitted_at`; enable `FORCE RLS`. |
| `hrm.leave_application_days` | 0 | `false` | **Retain & alter:** Add `half_day_slot` (`FIRST_HALF`/`SECOND_HALF`/`FULL_DAY`), `is_weekly_off`, `is_sandwich_counted`; enable `FORCE RLS`. |
| `hrm.leave_ledger` | 0 | `false` | **Retain & alter:** Reconcile as immutable `leave_transactions` ledger; expand `ck_leave_ledger_entry_type` (`OPENING_BALANCE`, `ALLOCATION`, `ACCRUAL`, `RESERVE`, `RELEASE`, `CONSUMED`, `COMP_OFF_CREDIT`, `CARRY_FORWARD`, `EXPIRY`, `ADJUSTMENT`, `RESTORATION`, `CANCELLATION_REVERSAL`, `ENCASHED`); add `balance_before`, `balance_after`, `reason_code`, `correlation_id`; add `BEFORE UPDATE OR DELETE` append-only trigger; enable `FORCE RLS`. |

All existing DEV rows across `hrm.*` (including `19` `hrm.employees`, `16` `hrm.employee_assignments`, `32` `hrm.employment_events`, `5` `hrm.employee_change_requests`, `2` `hrm.employee_document_refs`, `7` `hrm.employee_idempotency_keys`) are preserved untouched by using `CREATE TABLE IF NOT EXISTS` and `ALTER TABLE ... ADD COLUMN IF NOT EXISTS`.

---

## 2. Complete Relational Schema (15 Domain Tables + `sys.outbox_events`)

### 2.1 Existing Tables — Proposed Additive `ALTER` Statements
1. **`hrm.leave_types`**:
   - Existing PK: `id uuid`, `UNIQUE (tenant_id, id)`, `UNIQUE (tenant_id, code) WHERE deleted_at IS NULL`, `row_version integer NOT NULL DEFAULT 1`.
   - Add: `half_day_enabled boolean NOT NULL DEFAULT true`, `attachment_threshold_days numeric(5,2)`, `is_duty_leave boolean NOT NULL DEFAULT false`.
2. **`hrm.leave_policies`**:
   - Existing PK: `id uuid`, `FK (tenant_id, leave_type_id) -> hrm.leave_types(tenant_id, id)`, `row_version integer NOT NULL DEFAULT 1`.
   - Add: `current_version_id uuid`, `allow_negative_balance boolean NOT NULL DEFAULT false`, `allow_lwp_fallback boolean NOT NULL DEFAULT false`, `allow_overlap boolean NOT NULL DEFAULT false`, `backdate_limit_days integer NOT NULL DEFAULT 0`, `blackout_windows jsonb NOT NULL DEFAULT '[]'::jsonb`, `emergency_proof_grace_days integer`.
3. **`hrm.leave_entitlements`** *(conceptual `employee_leave_entitlements`)*:
   - Existing PK: `id uuid`, `FK (tenant_id, employee_id) -> hrm.employees(tenant_id, id)`, `FK (tenant_id, leave_type_id)`, `FK (tenant_id, policy_id)`, `row_version integer NOT NULL DEFAULT 1`.
   - Add: `policy_version_id uuid`, `rule_id uuid`, `prorated_days numeric(18,2) NOT NULL DEFAULT 0`, `lapsed_days numeric(18,2) NOT NULL DEFAULT 0`.
4. **`hrm.leave_applications`**:
   - Existing PK: `id uuid`, `FK (tenant_id, employee_id) -> hrm.employees(tenant_id, id)`, `FK (tenant_id, leave_type_id)`, `row_version integer NOT NULL DEFAULT 1`.
   - Replace `ck_leave_applications_status` with:
     `CHECK (status IN ('DRAFT','SUBMITTED','PENDING_APPROVAL','RETURNED','REJECTED','APPROVED','SCHEDULED','AVAILED','COMPLETED','CANCELLED','WITHDRAWN'))`.
   - Add: `policy_version_id uuid`, `half_day_slot text CHECK (half_day_slot IN ('FULL_DAY','FIRST_HALF','SECOND_HALF'))`, `document_ref_id uuid` (references `doc.documents.id`, zero BLOBs), `on_behalf_by_actor_id uuid`, `assigned_approver_id uuid`, `assigned_scope_type text`, `assigned_scope_ref_id uuid`, `attendance_conflict_flag boolean NOT NULL DEFAULT false`, `deferred_proof_due_at timestamptz`, `submitted_at timestamptz`, `decided_at timestamptz`.
5. **`hrm.leave_application_days`**:
   - Existing PK: `id uuid`, `FK (tenant_id, application_id) -> hrm.leave_applications(tenant_id, id)`, `row_version integer NOT NULL DEFAULT 1`.
   - Add: `half_day_slot text NOT NULL DEFAULT 'FULL_DAY'`, `is_weekly_off boolean NOT NULL DEFAULT false`, `is_sandwich_counted boolean NOT NULL DEFAULT false`.
6. **`hrm.leave_ledger`** *(conceptual `leave_transactions` — append-only)*:
   - Existing PK: `id uuid`, `FK (tenant_id, employee_id)`, `FK (tenant_id, leave_type_id)`, `FK (tenant_id, application_id)`.
   - Expand `ck_leave_ledger_entry_type` to include `'OPENING_BALANCE'`, `'ALLOCATION'`, `'ACCRUAL'`, `'RESERVE'`, `'RELEASE'`, `'CONSUMED'`, `'COMP_OFF_CREDIT'`, `'CARRY_FORWARD'`, `'EXPIRY'`, `'ADJUSTMENT'`, `'RESTORATION'`, `'CANCELLATION_REVERSAL'`, `'ENCASHED'`, `'OPENING'`, `'LAPSED'`.
   - Add: `balance_before numeric(18,2)`, `balance_after numeric(18,2)`, `reason_code text`, `correlation_id text`, `evidence_ref text`.

### 2.2 New V1.1 Tables (`CREATE TABLE IF NOT EXISTS`)

7. **`hrm.leave_policy_versions`** (`CA-05` immutable effective-dated snapshots):
   - `id uuid PK`, `tenant_id uuid NOT NULL`, `policy_id uuid NOT NULL`, `version_number integer NOT NULL`, `rules_snapshot jsonb NOT NULL`, `effective_from date NOT NULL`, `effective_to date`, `published_at timestamptz NOT NULL DEFAULT now()`, `published_by uuid`, `created_at timestamptz NOT NULL DEFAULT now()`.
   - `UNIQUE (tenant_id, id)`, `UNIQUE (tenant_id, policy_id, version_number)`.
   - `FK (tenant_id, policy_id) -> hrm.leave_policies(tenant_id, id)`.

8. **`hrm.leave_entitlement_rules`**:
   - `id uuid PK`, `tenant_id uuid NOT NULL`, `policy_version_id uuid NOT NULL`, `accrual_frequency text NOT NULL CHECK (accrual_frequency IN ('ANNUAL_UPFRONT','MONTHLY','NONE'))`, `annual_quota numeric(18,2) NOT NULL`, `joining_proration_mode text NOT NULL DEFAULT 'PRO_RATA_MONTH'`, `probation_eligible boolean NOT NULL DEFAULT false`, `carry_forward_cap numeric(18,2) NOT NULL DEFAULT 0`, `expiry_months integer`, `encashable_cap numeric(18,2) NOT NULL DEFAULT 0`, `created_at`, `updated_at`, `row_version integer NOT NULL DEFAULT 1`, `deleted_at`.
   - `UNIQUE (tenant_id, id)`, `FK (tenant_id, policy_version_id) -> hrm.leave_policy_versions(tenant_id, id)`.

9. **`hrm.employee_leave_balances`** (locked operational balance projection; `HRM02-OPEN-12`):
   - `id uuid PK`, `tenant_id uuid NOT NULL`, `employee_id uuid NOT NULL`, `leave_type_id uuid NOT NULL`, `leave_period_year smallint NOT NULL`, `opening_days numeric(18,2) NOT NULL DEFAULT 0`, `allocated_days numeric(18,2) NOT NULL DEFAULT 0`, `adjustment_days numeric(18,2) NOT NULL DEFAULT 0`, `restored_days numeric(18,2) NOT NULL DEFAULT 0`, `consumed_days numeric(18,2) NOT NULL DEFAULT 0`, `reserved_days numeric(18,2) NOT NULL DEFAULT 0`, `lapsed_days numeric(18,2) NOT NULL DEFAULT 0`, `updated_at timestamptz NOT NULL DEFAULT now()`, `row_version integer NOT NULL DEFAULT 1`.
   - `UNIQUE (tenant_id, employee_id, leave_type_id, leave_period_year)`.
   - `FK (tenant_id, employee_id) -> hrm.employees(tenant_id, id)`, `FK (tenant_id, leave_type_id) -> hrm.leave_types(tenant_id, id)`.

10. **`hrm.leave_approvals`** (`CA-04` dual provenance):
    - `id uuid PK`, `tenant_id uuid NOT NULL`, `application_id uuid NOT NULL`, `step_no integer NOT NULL DEFAULT 1`, `decision text NOT NULL CHECK (decision IN ('APPROVED','REJECTED','RETURNED'))`, `approved_by_actor_id uuid NOT NULL`, `delegated_from_actor_id uuid`, `delegation_id uuid`, `remarks text`, `decided_at timestamptz NOT NULL DEFAULT now()`, `created_at timestamptz NOT NULL DEFAULT now()`.
    - `FK (tenant_id, application_id) -> hrm.leave_applications(tenant_id, id)`.

11. **`hrm.leave_delegations`** (`CA-04` invariants):
    - `id uuid PK`, `tenant_id uuid NOT NULL`, `delegator_id uuid NOT NULL`, `delegate_id uuid NOT NULL`, `scope_type text NOT NULL CHECK (scope_type IN ('DEPARTMENT','COLLEGE'))`, `scope_ref_id uuid NOT NULL`, `valid_from date NOT NULL`, `valid_to date NOT NULL`, `revoked_at timestamptz`, `revoked_by uuid`, `reason text`, `created_at`, `updated_at`, `created_by`, `row_version integer NOT NULL DEFAULT 1`.
    - `CONSTRAINT ck_leave_delegations_no_self CHECK (delegator_id <> delegate_id)`.
    - `CONSTRAINT ck_leave_delegations_dates CHECK (valid_to >= valid_from)`.
    - `UNIQUE (tenant_id, id)`.

12. **`hrm.leave_cancellations_modifications`** (`CA-06` full/partial cancel, curtailment, recall):
    - `id uuid PK`, `tenant_id uuid NOT NULL`, `application_id uuid NOT NULL`, `modification_type text NOT NULL CHECK (modification_type IN ('FULL_CANCEL','PARTIAL_CANCEL','CURTAILMENT','RECALL'))`, `requested_by_actor_id uuid NOT NULL`, `approved_by_actor_id uuid`, `original_from_date date NOT NULL`, `original_to_date date NOT NULL`, `revised_from_date date`, `revised_to_date date`, `restored_days numeric(18,2) NOT NULL DEFAULT 0`, `reason text NOT NULL`, `created_at timestamptz NOT NULL DEFAULT now()`.
    - `FK (tenant_id, application_id) -> hrm.leave_applications(tenant_id, id)`.

13. **`hrm.holiday_calendars`** (`HRM02-OPEN-04`):
    - `id uuid PK`, `tenant_id uuid NOT NULL`, `college_id uuid`, `campus_id uuid`, `core_calendar_id uuid` *(optional reference to `core.calendars.id`)*, `calendar_year smallint NOT NULL`, `holiday_date date NOT NULL`, `title text NOT NULL`, `holiday_type text NOT NULL CHECK (holiday_type IN ('INSTITUTIONAL','REGIONAL','ACADEMIC_VACATION','RESTRICTED'))`, `weekly_off_days jsonb NOT NULL DEFAULT '["SUNDAY"]'::jsonb`, `is_active boolean NOT NULL DEFAULT true`, `created_at`, `updated_at`, `row_version integer NOT NULL DEFAULT 1`, `deleted_at`.
    - `UNIQUE (tenant_id, college_id, holiday_date) WHERE deleted_at IS NULL`.

14. **`hrm.leave_history`** (append-only business lifecycle history):
    - `id uuid PK`, `tenant_id uuid NOT NULL`, `application_id uuid NOT NULL`, `from_status text`, `to_status text NOT NULL`, `action text NOT NULL`, `actor_id uuid NOT NULL`, `delegated_from_actor_id uuid`, `note text`, `correlation_id text`, `created_at timestamptz NOT NULL DEFAULT now()`.
    - `FK (tenant_id, application_id) -> hrm.leave_applications(tenant_id, id)`.

15. **`hrm.leave_idempotency_keys`** (matching `hrm.employee_idempotency_keys`):
    - `id uuid PK`, `tenant_id uuid NOT NULL`, `idempotency_key text NOT NULL`, `actor_id uuid NOT NULL`, `request_method text NOT NULL`, `request_path text NOT NULL`, `request_hash text NOT NULL`, `response_status integer NOT NULL`, `response_body jsonb NOT NULL`, `created_at timestamptz NOT NULL DEFAULT now()`, `expires_at timestamptz NOT NULL DEFAULT (now() + interval '24 hours')`.
    - `UNIQUE (tenant_id, idempotency_key, request_method, request_path)`.

16. **`sys.outbox_events`** (existing shared table — no DDL needed):
    - `HRM-02` inserts all 12 V1.1 domain events (`service = 'hrm-02-leave-service'`, `aggregate_type = 'LEAVE_APPLICATION' | 'LEAVE_BALANCE' | 'LEAVE_ENTITLEMENT'`) via `PostgresOutboxRepository` inside the same JDBC transaction.

---

## 3. `FORCE ROW LEVEL SECURITY` & Append-Only Triggers

1. **Enable + Force RLS on all 15 `hrm.*` leave tables:**
   ```sql
   ALTER TABLE hrm.<table_name> ENABLE ROW LEVEL SECURITY;
   ALTER TABLE hrm.<table_name> FORCE ROW LEVEL SECURITY;
   ```
2. **RLS Policy Pattern (per table, `TO authenticated`):**
   - **Tenant isolation (universal):** `tenant_id = (SELECT core.current_tenant_id())`.
   - **Employee self-scope:** `employee_id = (SELECT core.current_employee_id())` for `SELECT` and `DRAFT`/`SUBMITTED`/`WITHDRAWN` self-mutations when `iam.has_permission('hrm02.write.own')`.
   - **Department/College ABAC scope:** `(SELECT iam.perm_all('hrm02.view.all'))` OR `employee_id IN (SELECT core.employees_in_scope('hrm02.view.all', false))` (and `hrm02.approve` / `hrm02.write` / `hrm02.manage` for writes/approvals).
   - **Append-only enforcement on `hrm.leave_ledger` & `hrm.leave_history`:**
     - Zero `UPDATE` / `DELETE` RLS policies (deny all for `authenticated`).
     - Trigger `trg_leave_ledger_append_only` & `trg_leave_history_append_only` (`BEFORE UPDATE OR DELETE FOR EACH ROW EXECUTE FUNCTION core.prevent_append_only_mutation()` — or dedicated `RAISE EXCEPTION 'Append-only table'`).

---

## 4. Justified Indexes

- `ix_leave_balances_emp_year` on `hrm.employee_leave_balances (tenant_id, employee_id, leave_period_year)` — fast balance lookup & `FOR UPDATE` locking.
- `ix_leave_apps_approver_status` on `hrm.leave_applications (tenant_id, assigned_approver_id, status)` WHERE `deleted_at IS NULL` — approver inbox (`R08`/`R05`).
- `ix_leave_apps_overlap` on `hrm.leave_applications (tenant_id, employee_id, from_date, to_date)` WHERE `status IN ('PENDING_APPROVAL','APPROVED','SCHEDULED','AVAILED') AND deleted_at IS NULL` — overlap check (`US-043`).
- `ix_leave_delegations_active` on `hrm.leave_delegations (tenant_id, delegate_id, valid_from, valid_to)` WHERE `revoked_at IS NULL` — delegation lookup (`CA-04`).
- `ix_holiday_calendars_lookup` on `hrm.holiday_calendars (tenant_id, college_id, holiday_date)` WHERE `deleted_at IS NULL AND is_active = true` — working-day calculation (`US-026`, `US-027`).
- `ix_leave_history_app_created` on `hrm.leave_history (tenant_id, application_id, created_at)` — chronological history.
- `ix_leave_idempotency_expires` on `hrm.leave_idempotency_keys (expires_at)` — TTL cleanup.

---

## 5. Explicit Open Items (Gated on Owner Sign-Off at Gate G1)
1. **`HRM02-OPEN-01`:** Confirm additive `ALTER` of the 6 existing `Scripts_V3.0` `hrm.leave_*` tables + creation of the 9 new tables in one numbered migration (`YYYYMMDDHHMMSS_hrm02_foundation_schema_and_force_rls.sql` + paired rollback + snapshot).
2. **`HRM02-OPEN-02`:** Confirm whether `FACULTY (R10)` keeps `hrm02.view` + `hrm02.write.own` or also receives `hrm02.view.own` in `iam.role_template_permissions` / `iam.role_permissions`.
3. **`HRM02-OPEN-05`:** Confirm fallback approver routing for Principal (`R05`), HR Manager (`R17`), HR Officer (`R18`), and unassigned-department employees.
4. **`HRM02-OPEN-09`:** Legal retention periods & archival rules remain `HELD` (`US-069`).
