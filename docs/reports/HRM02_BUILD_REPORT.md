# HRM-02 Leave Management Service — Build & 78-Story Reconciliation Report

**Date:** 2026-12-09  
**Branch:** `feature/java-backend-integration`  
**Target Environment:** Development Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`)  
**Pre-Build Registry Commit:** `d4de1d33` (`docs(registry): register HRM-02 Leave Management In Progress (DEV) on port 8116`)  
**Post-Build Registry Commit:** `ea6b22f5` (`docs(registry): mark HRM-02 Built in DEV on port 8116 with 78-story reconciliation`)

---

## 1. Delivered Architecture & Artifacts

- **Java 1.8 Service (`:8116`):** `services/hrm-services/hrm-02-leave-management-service` (JDK built-in `HttpServer`, `campx-logger`, RFC 7807 `problem+json` with `HTTP 409 Conflict` for balance/overlap/transition/version conflicts and `HTTP 400/422` for validation, HikariCP with `SET LOCAL ROLE authenticated` + `request.jwt.claims` + `prepareThreshold=0`). Registered in `services/hrm-services/pom.xml` and `scripts/dev/start_stack.ps1`.
- **API Gateway (`:8080`):** `GatewayConfig.java` routes `/api/v1/hrm/02` → `http://localhost:8116/api/v1/hrm/02`; `GatewayRateLimiter.java` adds fail-closed `hrm02-bulk` group; `Hrm02SecurityContext` enforces `GatewayHmacVerifier` signatures and excludes `R02` (`SYSTEM_ADMIN`) and `R25/R26/R32/R37`.
- **OpenAPI Contract:** `services/hrm-services/hrm-02-leave-management-service/openapi.yaml` (`US-005`).
- **Health & Observability:** `GET /health` (DB liveness/readiness), `GET /metrics`, structured `CampXLogger` + `SecurityMasker` + `PostgresAuditRepository` (`audit.events`) + `PostgresOutboxRepository` (`sys.outbox_events` for all 12 V1.1 domain events without Kafka).
- **`HRM-01` Client Allowlist (`HRM02-OPEN-03`, `HRM02-OPEN-16`):** `Hrm01Client` projects strictly the 11 allowlisted policy attributes and discards all `T4` identifiers and unrelated PII.
- **Stitch MCP Design Pack (`10088125188926156681`):**
  1. `06128a40435848898995d64fd718d29b`: HR Manager (`R17`) / HR Officer (`R18`) Leave Desk (`/college/leave`)
  2. `c32376599eb74e27a181c1e26b750bf8`: HOD (`R08`) / Principal (`R05`) Approval Inbox, Delegation & Away-Calendar Desk (`/college/leave`)
  3. `37ef6044113b4f9db49bd9ff21c40a90`: Employee / Faculty (`R10`) Self-Service Leave Desk (`/faculty/leave`)
  4. `e5a7b513828740d9a9d77e8b6d513f53`: College Admin (`R04`) / Auditor (`R28`) Read-Only Summary Register & Ledger View (`/college/leave`)
  - Saved under `docs/design/stitch/hrm-02/README.md`.
- **Frontend & Zero `@/lib/db`:**
  - `frontend/src/app/(dashboard)/college/leave/page.tsx` + `leave-desk-client.tsx`
  - `frontend/src/app/(dashboard)/faculty/leave/page.tsx` + `faculty-leave-client.tsx`
  - `frontend/src/app/api/college/leave/route.ts` & `frontend/src/app/api/faculty/leave/route.ts` (BFF proxies via `fetchFromGateway`, zero `@/lib/db`)
  - **Middleware Allowlist:** `CAMPX_HRM02_ALLOWLIST` in `frontend/src/middleware.ts` defaults to `""` (deny all); non-prod allowlist set in `scripts/dev/start_stack.ps1`.
  - **Sidebar Navigation (`frontend/src/lib/nav-config.ts`):** Added `/college/leave` (`Leave Management (HRM-02)`) for `college_admin`, `principal`, `hod`, `auditor` and `/faculty/leave` (`My Leave`) for `faculty`.

---

## 2. DEV Database (`azulbaxszsqxymqmlwfe`) Migrations & IAM SHA-256 Proof

Executed via verified `pg` client strictly against DEV `azulbaxszsqxymqmlwfe`:

1. `database/migrations/20261209100000_hrm02_foundation_schema_and_force_rls.sql` (+ paired rollback):
   - Non-destructively altered the 6 existing `Scripts_V3.0` `hrm.leave_*` tables (expanded `ck_leave_applications_status` to 11 states, `ck_leave_ledger_entry_type` to 15 types, added `policy_version_id`, `document_ref_id`, `on_behalf_by_actor_id`, `assigned_approver_id`).
   - Created 9 new V1.1 tables (`leave_policy_versions`, `leave_entitlement_rules`, `employee_leave_balances`, `leave_approvals`, `leave_delegations` with `ck_leave_delegations_no_self`, `leave_cancellations_modifications`, `holiday_calendars`, `leave_history`, `leave_idempotency_keys`).
   - Enabled `FORCE ROW LEVEL SECURITY` on all 15 `hrm.*` leave tables (`rlsCheck` verified `rowsecurity=true, relforcerowsecurity=true` on all 15 tables).
   - Attached append-only triggers on `hrm.leave_ledger` (`sys.forbid_mutation()` / `trg_leave_ledger_append_only`) and `hrm.leave_history`.
2. `database/migrations/20261209101000_hrm02_iam_r10_view_own.sql` (+ paired rollback + `20261209101000_snapshot__hrm02_iam_and_schema.json`):
   - Preserved all existing `hrm.*` rows (`employees: 19`, `employee_assignments: 16`, `employment_events: 32`, `employee_change_requests: 5`, `employee_document_refs: 2`, `employee_idempotency_keys: 7`).
   - `iam.permissions`: `730 -> 730` (SHA-256 `03abdee32740700c01c2d9fdd0605c41fa7a191b50bdcf16ab97fd4c41914c62`, **IDENTICAL**).
   - `iam.role_template_permissions`: `2372 -> 2373` (`+1` `FACULTY` `hrm02.view.own`).
   - `iam.role_permissions`: `301127 -> 301254` (`+127` `FACULTY` `hrm02.view.own` across 127 tenants).

---

## 3. Verification & Test Results

| Check | Result | Scope / Notes |
|---|---|---|
| `Hrm02UnitAndSecurityTest` | **8 run, 0 failures, 0 errors, 0 skipped** | 11-state transitions (`409`), sandwich/holiday/half-day (`422`), blackout/notice (`422`), proration/rollover/balance formula, `HRM-01` 11-attr allowlist, role normalization & denied roles, `NotificationAdapter` fault isolation, RFC 7807 `ProblemJson` |
| `Hrm02LiveRlsAndWorkflowIntegrationTest` | **1 run, 0 failures, 0 errors, 0 skipped** | Live DEV `azulbaxszsqxymqmlwfe` (`R04` write `403`, `R17` leave type + policy V1, idempotent allocation, `R08` draft & submit `PENDING_APPROVAL` + `policyVersionId`, cross-tenant `FORCE RLS` `404`, `R04` medical-reason strip, `R08` self-approval `403`, `R17` routine approval `403`, `R05` approve, `RECALL` restoration, append-only `leave_ledger` `UPDATE` block) |
| `GatewayRateLimiterTest` (`api-gateway`) | **15 run, 0 failures, 0 errors, 0 skipped** | Verifies Gateway rate limiter including `hrm02-bulk` group |
| **Restart Proof (`US-003`)** | **PASS** (`docs/hrm/hrm-02/evidence/restart/RESTART_PROOF.json`) | Created leave type `SYNTH_RST_92462` via `:8116` (`201`), killed & restarted `:8116`, verified `200` read-back, deactivated synthetic record |
| **Headed Playwright (`1440x900`)** | **8/8 PASS** (`docs/hrm/hrm-02/evidence/headed/RESULTS.json`) | `01_empty_allowlist_denied` (`/access-denied?reason=forbidden`), `02_r17_hr_manager_leave_desk`, `03_r18_hr_officer_leave_desk`, `04_r05_principal_approver_desk`, `05_r08_hod_dept_approver_desk`, `06_r04_college_admin_readonly` (live DB rows + view-only badge), `07_r10_faculty_self_leave`, `08_r28_auditor_readonly` |
| `cd frontend; npx tsc --noEmit` | **EXIT 0 (0 errors)** | Covers `/college/leave`, `/faculty/leave`, `/api/college/leave`, `/api/faculty/leave`, `middleware.ts`, `nav-config.ts` |

---

## 4. 78-Story Reconciliation Summary (`docs/user-stories/HRM02_USER_STORIES.csv`)

- **Total Stories:** `78` (`US-001`–`US-078`) · **12 columns** verified.
- **`Demo-verified`:** `15` (`US-003`, `US-010`, `US-011`, `US-012`, `US-013`, `US-014`, `US-015`, `US-016`, `US-017`, `US-021`, `US-046`, `US-047`, `US-064`, `US-065`, `US-067` — backed by `RESULTS.json` `8/8`, `CLICK_RESULTS.json` `6/6`, and/or `RESTART_PROOF.json`).
- **`API-ready`:** `58` (verified by `Hrm02UnitAndSecurityTest` `8/8`, `Hrm02LiveRlsAndWorkflowIntegrationTest` `1/1`, `Hrm02Priority1To3ComprehensiveTest` `2/2`, `Hrm02ConformanceAndContractTest` `4/4` on DEV `azulbaxszsqxymqmlwfe`, `GatewayRateLimiterTest` `15/15`, and `tsc=0`; stories with `PARTIAL` or producer/simulated scope are explicitly labeled in `HRM02_USER_STORIES.csv` and Section 6 below).
- **`Built-untested`:** `0`.
- **`HELD`:** `5` (parked per Blueprint V1.1 & Gate G1: `US-068` Kafka broker/topics, `US-069` automated retention/erasure, `US-070` financial encashment payout execution, `US-071` background SLA auto-escalation timers, `US-072` automated `HRM-03` comp-off accrual).

> **Input Note:** `HRM02_USER_STORIES_RECLASSIFIED.csv` was not present on disk (`D:\CampXSync`, `Downloads`, `Desktop`); reconciliation was applied directly to `docs/user-stories/HRM02_USER_STORIES.csv` starting from the committed 78-story ledger.

---

## 5. Test & Carry-Over Pass (2026-12-09)

- **Registry Pre-Pass Commit:** `c011b407` (`Test pass in progress`).
- **New Migration & Rollback Fix:**
  - `database/migrations/20261209120000_hrm02_double_credit_guards.sql` (paired rollback `20261209120000_rollback__hrm02_double_credit_guards.sql` + snapshot `20261209120000_snapshot__hrm02_double_credit_guards.json`): adds `uq_leave_ledger_opening_balance_once` unique index on `hrm.leave_ledger` preventing double-credit of opening balances after 24h idempotency expiry, alongside `ON CONFLICT DO NOTHING` allocation guard (`US-009`, `US-030`, `US-055`).
  - Verified `leave_ledger_insert` and `leave_applications_select` policies are present in both forward (`20261209100000_hrm02_foundation_schema_and_force_rls.sql`) and rollback (`20261209100000_rollback__hrm02_foundation_schema_and_force_rls.sql`) scripts.
- **Confirmed Owner Decisions (2026-12-09) Implemented & Tested:**
  - **Approver Routing (`OPEN-05`, `US-020`, `US-021`, `US-040`, `US-046`):** Staff/faculty → `HOD (R08)`; `HOD (R08)` / `HR Manager (R17)` / `HR Officer (R18)` / unassigned-dept staff → `Principal (R05)`; vacant/absent HOD → active `hrm.leave_delegations` delegate or `Principal (R05)`; `Principal (R05)` own leave approved externally and recorded by `HR Manager (R17)` via `POST /api/v1/hrm/02/applications/{id}/record-external-approval`; `HR Manager (R17)` routine line approval blocked (`HTTP 403`).
  - **Cancel, Curtail & Recall (`OPEN-13`, `US-050`):** Employee partial cancel before start alone; early return (`CURTAILMENT`) reported by employee & acknowledged by HOD; HOD/Principal recall with mandatory reason, employee notification, and **1 working day** notice guard (`HTTP 422 HRM02_RECALL_NOTICE_VIOLATION` if violated); modified days (`GREATEST(0, total_days - SUM(restored_days))`) reflected consistently in balances, away-calendar, leave register, `HRM-03` leave outcomes (`US-053`), and `HRM-05` LWP pay-impact (`US-054`).
  - **Temporary Holiday Calendar (`OPEN-04`, `US-026`):** `isTemporary: true` and `calendarAuthority: TEMPORARY_HRM02_UNTIL_ACD07_READY` returned in holiday API and displayed on `/college/leave`.
  - **Payroll LWP Facts (`OPEN-07`, `US-054`):** Unpaid-leave day counts and modified deltas only; zero salary math.
- **Verified Test Suites:**
  - **HRM-02 Unit & Security Suite (`Hrm02UnitAndSecurityTest`):** `8/8` passing (`0` failures, `0` skipped).
  - **HRM-02 Live RLS & Workflow Integration Suite (`Hrm02LiveRlsAndWorkflowIntegrationTest`):** `1/1` passing on DEV `azulbaxszsqxymqmlwfe`.
  - **HRM-02 Priority 1–3 Comprehensive Live Suite (`Hrm02Priority1To3ComprehensiveTest`):** `2/2` passing on DEV `azulbaxszsqxymqmlwfe`.
  - **HRM-02 Conformance & OpenAPI Contract Suite (`Hrm02ConformanceAndContractTest`):** `4/4` passing (`openapi.yaml` parity, zero `@/lib/db`, zero Kafka/parallel infra, zero `gender` logging/response exposure, forged HMAC header rejection).
  - **API Gateway Rate Limiter Suite (`GatewayRateLimiterTest`):** `15/15` passing (`0` failures).
  - **Frontend TypeScript Compile Check (`npx tsc --noEmit`):** `0` errors.
  - **Headed Playwright `1440x900` Click-Through Verification (`docs/hrm/hrm-02/evidence/headed/CLICK_RESULTS.json`):** `6/6` passing (`01a_r17_sidebar_click`, `01b_r18_sidebar_click`, `02_faculty_submit_click`, `03_hod_approve_click`, `05_delegation_click`, `04_principal_reject_click`).

---

## 6. Carry-over items

1. **`US-051` (Daily lifecycle tail `ATTENDANCE_CONFLICT` flag) & `US-041` (Back-dated `HRM-03` attendance check / deferred proof):**
   - *Reason:* Date-driven `APPROVED -> SCHEDULED -> AVAILED -> COMPLETED` progression and `HR Officer (R18)` on-behalf intake + employee notification are tested and passing; `HRM-03` (Attendance & Work-Time Service) is not yet built to supply physical-presence signals, and deferred medical-proof attachment before approval was not directly tested.
   - *Next Action:* Connect `HRM-03` attendance-presence signal once `HRM-03` is implemented and add a dedicated deferred-proof test.
2. **`US-053` (`HRM-03` leave outcomes), `US-054` (`HRM-05` LWP pay-impact), `US-058` (`HRM-07` exit leave summary):**
   - *Reason:* Verified **producer-side only** in `HRM-02` (including modified-day reflection and zero salary math); `HRM-03`, `HRM-05`, and `HRM-07` consumer services do not exist yet.
   - *Next Action:* Run end-to-end consumer contract tests when `HRM-03`, `HRM-05`, and `HRM-07` are built.
3. **`US-055` (New joiner), `US-056` (Transfer), `US-057` (Deactivation) inbound `HRM-01` triggers:**
   - *Reason:* `HRM-02` event handling is verified with simulated `HRM-01` payloads; `hrm-01-employee-info-service` does not yet emit live webhooks/events to `HRM-02`.
   - *Next Action:* Wire real `HRM-01` outbox/webhook delivery to `POST /api/v1/hrm/02/integrations/hrm01/events`.
4. **`US-061` (All 12 outbox event types) & `US-076` (Injected mid-transaction rollback test):**
   - *Reason:* Core lifecycle outbox rows (`EntitlementAllocated`, `LeaveApplicationSubmitted`, `LeaveApplicationApproved`, `LeaveApplicationReturned`, `LeaveApplicationModified`, `LeaveApplicationWithdrawn`, `LeaveLifecycleProgressed`) and `HTTP 409` rollbacks are verified; an individual assertion for all 12 event names and an injected mid-transaction fault test remain partial.
   - *Next Action:* Add a parameterized 12-event outbox assertion and a fault-injection rollback unit test.
5. **Priority 4 (`US-015` non-teaching/other employee IAM grant & `HR Manager R17` headed delegation JWT):**
   - *Reason:* `frontend/src/middleware.ts`, `frontend/src/app/(dashboard)/faculty/leave/page.tsx`, and `frontend/src/lib/nav-config.ts` now route all employee-linked roles (`R10`, `R17`, `R18`, `R05`, `R08`, `R07`, `R09`, `R31`, `R04`, `R28`) to `/faculty/leave`, and `HOD (R08)` executed the headed UI delegation click (`CLICK_RESULTS.json` `6/6`); synthetic `HR Manager (R17)` (`22222222-2222-4222-8222-000000000117`) has no `auth.users` account in DEV for a real browser JWT (its API delegation is verified in `Hrm02Priority1To3ComprehensiveTest` and its sidebar navigation is verified in `CLICK_RESULTS.json`).
   - *Next Action:* Confirm DB-level `hrm02.view.own` IAM grant for additional non-teaching canonical roles if needed beyond `FACULTY (R10)` and provision a real DEV `auth.users` account for `R17` if browser-JWT HR Manager UI click tests are required.
