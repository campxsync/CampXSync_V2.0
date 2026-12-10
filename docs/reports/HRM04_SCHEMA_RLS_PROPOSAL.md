# HRM-04 Performance Management Service — Schema & RLS Proposal (Gate G1/G2)

> **Proposal Only — Zero DB Writes Performed.** Target DEV project: `azulbaxszsqxymqmlwfe`.

## 1. Reconciliation with Existing DEV Schema & `Scripts_V3.0`
- **Verified in Step 0:** Neither `database/migrations/Scripts_V3.0/20_tables.sql` nor live DEV `azulbaxszsqxymqmlwfe` contains any `hrm.perf_*`, `hrm.appraisal*`, `hrm.kpi*`, or `hrm.kra*` tables (`rpt.kpi_definitions` and `rpt.kpi_values` belong to generic reporting).
- **Additive Design:** All 9 `HRM-04` tables are brand-new in schema `hrm`, using loose `UUID` references (`employee_id`, `department_id`, `college_id`) to `HRM-01` without cross-service foreign keys into `HRM-02`, `HRM-03`, or `ACD/LMS`.
- **Outbox & Audit Reuse:** Domain events reuse shared `sys.outbox_events` (`PostgresOutboxRepository`) and `audit.events` (`PostgresAuditRepository`); no duplicate `hrm.perf_outbox` table is created.

---

## 2. Proposed Tables (9 Conceptual Groups in `hrm.*`)

1. **`hrm.perf_cycles`** — Appraisal cycle definitions, type (`ANNUAL`, `MID_YEAR`, `PROBATION`), phase state (`DRAFT`..`ARCHIVED`), window dates, `rating_scale_json`, `reviewer_weights_json` (`HRM04-OD-09`), `min_peer_responders` (`HRM04-OD-02`, default `3`), `ack_window_days` (`HRM04-OD-04`), `row_version`.
2. **`hrm.perf_participants`** — Enrolled `employee_id`, `cycle_id`, `college_id`, `department_id`, `primary_reviewer_id` (dept-based routing per `HRM04-OD-10`), `delegated_reviewer_id`, `delegation_valid_from`, `delegation_valid_to`, `eligibility_status`, `row_version`.
3. **`hrm.perf_goals`** — KRA/KPI items (`OKR` excluded per `US-068`), `category` (`TEACHING`, `RESEARCH`, `ADMINISTRATIVE`, `OPERATIONAL`), `weightage` (`NUMERIC(5,2)`, active sum = `100.00` enforced in Java + check/trigger), `target_metric`, `approval_status`, `revision_no`, `row_version`.
4. **`hrm.perf_appraisals`** — Aggregate appraisal header per `(tenant_id, cycle_id, employee_id)`, lifecycle `state` (`DRAFT`, `GOAL_SETTING`, `IN_PROGRESS`, `SELF_REVIEW_PENDING`, `MANAGER_REVIEW_PENDING`, `CALIBRATION_PENDING`, `FINALIZED`, `ACKNOWLEDGED`, `ARCHIVED`), `self_score`, `manager_score`, `peer_360_score`, `composite_score`, `final_rating_band`, `finalized_by`, `finalized_at`, `external_approval_ref` (for `R05` own appraisal), `acknowledged_at`, `appeal_status`, `row_version`.
5. **`hrm.perf_reviews`** — Individual `SELF`, `MANAGER_HOD`, `PEER_360`, and `CONTINUOUS_FEEDBACK` entries; `reviewer_id`, `reviewer_role`, `kra_ratings_json`, `narrative_text` (`P3`/`P4`), `document_ref_ids` (`doc.documents` UUIDs only), `submitted_at`, `is_anonymous_peer` (`P4` masked from subject), `row_version`.
6. **`hrm.perf_calibration`** — Pre/post-calibration normalization records (`pre_score`, `post_score`, `pre_band`, `post_band`, `rationale_code`, `calibration_notes` [`P4` masked], `calibrated_by`, `is_post_lock_override`, `override_status` [`PROVISIONAL` / `REAPPROVED`], `reapproved_by`, `reapproved_at`), `row_version`.
7. **`hrm.perf_pip`** — Performance Improvement Plans (`trigger_reason`, `mentor_id`, `start_date`, `end_date`, `milestones_json`, `status` [`ACTIVE`, `EXTENDED`, `CLOSED_IMPROVED`, `CLOSED_UNSATISFACTORY`], `closure_outcome_published_at`), `row_version`.
8. **`hrm.perf_snapshots`** — Immutable finalized scorecards (`snapshot_revision`, `appraisal_id`, `employee_id`, `cycle_id`, `final_rating_band`, `calibrated_score`, `p1_p3_payload_json`, `finalized_by`, `finalized_at`, `idempotency_key`). **Append-only** (`UPDATE`/`DELETE` blocked by trigger).
9. **`hrm.perf_idempotency_keys`** — Idempotency dedup (`idempotency_key`, `operation`, `request_hash`, `response_status`, `response_body`, `expires_at`) + inbound `HRM-01` event dedup (`last_event_version`).

*(All tables include `id UUID PRIMARY KEY`, `tenant_id UUID NOT NULL`, `created_at`, `updated_at`, `created_by`, `updated_by`, `deleted_at` where soft-delete applies.)*

---

## 3. Row-Level Security (`FORCE ROW LEVEL SECURITY`) & `D-RBAC-M12`
Every `hrm.perf_*` table enables `ENABLE ROW LEVEL SECURITY` and `FORCE ROW LEVEL SECURITY`:
- **Fail-Closed Tenant Context:** `tenant_id = app_current_tenant_id()` (reads `request.jwt.claims`; returns `NULL`/denies all if missing).
- **Explicit `R04` Exclusion (`D-RBAC-M12`):** Every policy explicitly includes `AND COALESCE(current_setting('request.jwt.claims', true)::jsonb->>'role', '') NOT IN ('COLLEGE_ADMIN', 'R04')` (denying `R04` at DB layer even for own-record until `HRM04-OD-11` is decided).
- **Self-Scope (`US-015`):** Subject employees (`R10`, `R07`, `R09`, `R31`, `R28`, etc.) can `SELECT` own `perf_participants`, `perf_goals`, `perf_appraisals`, `perf_snapshots`, and own `SELF` rows in `perf_reviews`, and `SELECT` **zero** `perf_calibration` rows or `PEER_360` reviewer identities (`P4` masking).
- **Departmental Scope (`R08` HOD):** Scoped to `department_id = app_current_department_id()` and `employee_id <> app_current_employee_id()` for review/approval mutations (SoD).
- **HR Scope (`R17`/`R18`) & Principal (`R05`):** Tenant/college-scoped read/write per role matrix; Java enforces `R17 != subjectEmployeeId` and three-actor separation (`US-058`).

---

## 4. Append-Only Trigger & Indexes
- **Append-Only Trigger on `hrm.perf_snapshots`:**
  `CREATE TRIGGER trg_perf_snapshots_append_only BEFORE UPDATE OR DELETE ON hrm.perf_snapshots FOR EACH ROW EXECUTE FUNCTION hrm.prevent_mutation_perf_snapshots();` (raises `ERRCODE = '42501'`).
- **Key Indexes:**
  - `(tenant_id, cycle_id, employee_id)` unique on `perf_participants` and `perf_appraisals`
  - `(tenant_id, department_id, state)` on `perf_appraisals` (HOD/HR desk filtering)
  - `(tenant_id, appraisal_id, reviewer_role)` on `perf_reviews`
  - `(tenant_id, appraisal_id, snapshot_revision)` unique on `perf_snapshots`
  - `(tenant_id, idempotency_key)` unique on `perf_idempotency_keys`
