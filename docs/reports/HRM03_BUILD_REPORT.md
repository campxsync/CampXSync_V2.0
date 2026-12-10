# HRM-03 Attendance Management Service — Build & 81-Story Reconciliation Report

**Date:** 2026-12-10  
**Branch:** `feature/java-backend-integration`  
**Target Environment:** Development Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`)  
**Pre-Build Registry Commit:** `c62d1d8a` (`docs(registry): register HRM-03 Attendance Management In Progress (DEV) on port 8117`)  
**Post-Build Registry Commit:** `a27b0163` (`docs(registry): mark HRM-03 Built (DEV Verified) on port 8117 with 81-story reconciliation`)  
**Correction Pass Start Registry Commit:** `e7df449f` (`docs(registry): mark HRM-03 Correction pass in progress`)  
**Correction Pass Final Registry Commit:** *Recorded in Step Final below*

---

## 1. Delivered Architecture & Artifacts

- **Java 1.8 Service (`:8117`):** `services/hrm-services/hrm-03-attendance-service` (JDK built-in `HttpServer`, `campx-logger`, RFC 7807 `problem+json` with `HTTP 409 Conflict` and `HTTP 400/422`, HikariCP with `SET LOCAL ROLE authenticated` + `request.jwt.claims` + `prepareThreshold=0`). Registered in `services/hrm-services/pom.xml` and `scripts/dev/start_stack.ps1`.
- **API Gateway (`:8080`):** `GatewayConfig.java` routes `/api/v1/hrm/03` → `http://localhost:8117/api/v1/hrm/03`; `GatewayRateLimiter.java` adds fail-closed `hrm03-bulk` group; `GatewayHmacVerifier.java` (`logger/`) supports dual-secret (`CAMPX_INTERNAL_SECRET` + `CAMPX_INTERNAL_SECRET_PREVIOUS`) zero-downtime HMAC key rotation (`US-081`).
- **Blocked Roles (`CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md`):** `R02` (**System Admin**), `R25` (**Student**), `R26` (**Parent / Guardian**), `R30` (**Guest**), `R32` (**Applicant**), and `R37` (**External Verification Agency**) are denied (`HTTP 403`) in `Hrm03SecurityContext.DENIED_ROLES`.
- **`Auditor (R28)` Self-Service Posture (`default pending owner approval`):** `Auditor (R28)` is permitted own-record self-service on `/faculty/attendance-hr` only (`nav-config.ts`, `middleware.ts`, `faculty/attendance-hr/page.tsx`), while `/college/attendance-hr` and direct raw-punch endpoints (`GET /api/v1/hrm/03/punches`) remain denied (`HTTP 403`).
- **OpenAPI Contract:** `services/hrm-services/hrm-03-attendance-service/openapi.yaml` (`US-005`).
- **Outbox Dispatcher (`US-079`, `HRM03-OPEN-09`):** `Hrm03OutboxDispatcher` polls `sys.outbox_events` using `PostgresOutboxRepository` + `OutboxRetryPolicy` with bounded exponential backoff and `sys.dead_letter_events` quarantine (Kafka remains `HELD`).
- **Stitch MCP Design Pack (`334720232683809107`):** 4 screens saved under `docs/design/stitch/hrm-03/README.md`.
- **Frontend & Zero `@/lib/db`:** `/college/attendance-hr`, `/faculty/attendance-hr`, `/api/college/attendance-hr`, `/api/faculty/attendance-hr` (`fetchFromGateway` only, zero `@/lib/db`), empty-default `CAMPX_HRM03_ALLOWLIST` in `middleware.ts`.

---

## 2. DEV Database (`azulbaxszsqxymqmlwfe`) Migrations & 10-Role IAM Inventory

1. `database/migrations/20261209150000_hrm03_foundation_schema_and_force_rls.sql` (+ paired rollback):
   - Altered 6 `Scripts_V3.0` `hrm.*` attendance tables, created 10 V1.1 tables, enabled `FORCE ROW LEVEL SECURITY` on all **16** tables, attached `BEFORE UPDATE OR DELETE` append-only triggers (`attendance_punches`, `attendance_adjustments`, `attendance_history`), and ran `SELECT sys.ensure_partitions(12)` (`p202610`–`p202712` + `default`).
2. `database/migrations/20261209151000_hrm03_iam_grants.sql` (+ rollback + snapshot):
   - `iam.permissions`: `730 -> 730` (SHA-256 `9ce1af21d2f865b4674189d1741e1e7d0d699373bb5fa0dac7931df38b24e31c`, **IDENTICAL**).
   - `iam.role_template_permissions`: `2373 -> 2385` (`+12`); `iam.role_permissions`: `301254 -> 302778` (`+1524`).
3. `database/migrations/20261210110000_hrm03_r04_r28_write_own.sql` (+ rollback + `20261210110000_snapshot__hrm03_r04_r28_write_own.json`):
   - Granted `hrm03.write.own` to `COLLEGE_ADMIN (R04)` and `AUDITOR (R28)` (own employee record only; zero new permission keys).
   - `iam.permissions`: `730 -> 730` (SHA-256 `9ce1af21d2f865b4674189d1741e1e7d0d699373bb5fa0dac7931df38b24e31c`, **IDENTICAL**).
   - `iam.role_template_permissions`: `2385 -> 2387` (`+2`); `iam.role_permissions`: `302778 -> 303032` (`+254` across 127 tenants).

### Effective `hrm03.*` Permissions Across All 10 Employee-Linked Roles in DEV
- `Faculty (R10)`: `hrm03.view`, `hrm03.view.own`, `hrm03.write.own`
- `HR Manager (R17)`: `hrm03.manage`, `hrm03.review`, `hrm03.view`, `hrm03.view.all`, `hrm03.view.own`, `hrm03.write`, `hrm03.write.own`
- `HR Officer (R18)`: `hrm03.view`, `hrm03.view.all`, `hrm03.view.own`, `hrm03.write`, `hrm03.write.own`
- `Principal (R05)`: `hrm03.review`, `hrm03.view`, `hrm03.view.all`, `hrm03.view.own`, `hrm03.write.own`
- `Head of Department (R08)`: `hrm03.review`, `hrm03.view`, `hrm03.view.all`, `hrm03.view.own`, `hrm03.write.own`
- `Dean (R07)`: `hrm03.view`, `hrm03.view.own`, `hrm03.write.own`
- `Program Coordinator (R09)`: `hrm03.view`, `hrm03.view.own`, `hrm03.write.own`
- `Registrar (R31)`: `hrm03.view.own`, `hrm03.write.own`
- `College Admin (R04)`: `hrm03.view`, `hrm03.view.all`, `hrm03.view.own`, `hrm03.write.own`
- `Auditor (R28)`: `hrm03.view`, `hrm03.view.own`, `hrm03.write.own`

---

## 3. Verification & Test Results

| Check | Result | Scope / Notes |
|---|---|---|
| `Hrm03UnitAndSecurityTest` | **10 run, 0 failures, 0 errors, 0 skipped** | Cross-midnight night shift, orthogonal flags + multi-pair, holiday work, check-out < check-in (`409`), illegal transitions (`409`), 5-tier precedence, dual-secret HMAC rotation (`US-081`), `NotificationAdapter` fault isolation, RFC 7807 `ProblemJson`, 1,000-calc in-memory unit benchmark. |
| `Hrm03LiveRlsAndWorkflowIntegrationTest` | **1 run, 0 failures, 0 errors, 0 skipped** | Live DEV `azulbaxszsqxymqmlwfe`: 16/16 `FORCE RLS`, `Auditor R28` raw punch denial (`403`), policy V1, check-in/out + `Idempotency-Key`, cross-tenant RLS (`0` rows), append-only `attendance_punches` `UPDATE` block, finalization → `PROCESSED` ack → restatement, `Hrm03OutboxDispatcher`, `RECONCILIATION_DEFERRED`. |
| `Hrm03ComprehensivePriority2Test` | **1 run, 0 failures, 0 errors, 0 skipped** | Live DEV `azulbaxszsqxymqmlwfe`: Daily Record Generator (`US-069`) + re-run idempotency, `HRM-02` presence lookup (`US-072`), approved-leave punch conflict + leave cancel (`US-075`), regularization lifecycle (`create`, backdate `422`, duplicate `409`, `submit`, `return`, `approve`, finalized lock `409`, `withdraw`, `reject`, `EXTERNAL_RECORDED`), `R17` routine approval `403`, `HOD` self-approval `403`, absence reconciliation (`US-042`), monthly summaries (`US-044`), inbound `HRM-01` replay/malformed/`EmployeeSeparated` (`US-048`, `US-078`), and all 10 employee-linked roles self-service punch & regularization. |
| `Hrm03ConformanceAndContractTest` | **2 run, 0 failures, 0 errors, 0 skipped** | `pom.xml` zero Kafka/Redis/Spring Boot/prod refs; `openapi.yaml` route parity & `ACD-06` exclusion (`US-046`). |
| `GatewayRateLimiterTest` (`api-gateway`) | **15 run, 0 failures, 0 errors, 0 skipped** | Verifies Gateway rate limiter including `hrm03-bulk` group. |
| **Restart Proof (`US-003`)** | **PASS** (`docs/hrm/hrm-03/evidence/restart/RESTART_PROOF.json`) | Created shift `SYNTH_RST_58649` via `:8117` (`201`), killed & restarted `:8117`, verified `200` read-back. |
| **Headed Playwright (`1440x900` Page Load & Guard)** | **8/8 PASS** (`docs/hrm/hrm-03/evidence/headed/RESULTS.json`) | `01_empty_allowlist_denied`, `02_r17_hr_manager_attendance_desk`, `03_r18_hr_officer_attendance_desk`, `04_r05_principal_approver_desk`, `05_r08_hod_dept_approver_desk`, `06_r04_college_admin_readonly`, `07_r10_faculty_self_attendance`, `08_r28_auditor_raw_punch_denied`. |
| **Headed Playwright (`1440x900` Click-Throughs)** | **1 PASS (`click_01_faculty_regularization`), 4 carried over** | `click_01_faculty_regularization` (`Faculty R10` draft regularization click on `/faculty/attendance-hr`) **PASS**; `click_02` (`HR Manager R17` finalize click) timed out on `SYNTH-HRM01-R17` synthetic session without real Supabase JWT (`hrm03-finalize-btn` not rendered), so `click_02`–`click_05` (`R17` finalize/correct, `R08` approve, `R05` reject, `R28` `/faculty/attendance-hr`) are carried over. |
| `cd frontend; npx tsc --noEmit` | **EXIT 0 (0 errors)** | Covers `/college/attendance-hr`, `/faculty/attendance-hr`, BFF routes, `middleware.ts`, `nav-config.ts`. |

---

## 4. 81-Story Reconciliation Summary (`docs/user-stories/HRM03_USER_STORIES.csv`)

- **Total Stories:** `81` (`US-001`–`US-081`) · **13 columns** verified.
- **`Demo-verified`:** `13` (`US-001`, `US-003`, `US-009`–`US-012`, `US-015`, `US-016`, `US-021`, `US-054`–`US-057`)
- **`API-ready`:** `54`
- **`Partial`:** `9` (`US-013`, `US-014`, `US-050`, `US-051`, `US-070`, `US-071`, `US-072`, `US-080`, `US-081`)
- **`HELD`:** `5` (`US-058`–`US-062`)

---

## 5. Defaults Awaiting Owner Approval
See [HRM03_BUILD_DEFAULTS.md](file:///d:/CampXSync/CampXSync_V2.0/docs/reports/HRM03_BUILD_DEFAULTS.md) §2 (`Asia/Kolkata` timezone, cross-midnight shift-start attribution, 7-day back-date window, 5-tier precedence, primary status + orthogonal flags, `Auditor R28` Shared-Audit-only model, `Principal R05` external approval recording, and `Auditor R28` own-record self-service on `/faculty/attendance-hr`).

---

## 6. Carry-over items

1. **`HRM-02` wiring to `HRM-03` presence lookup (`US-072`, `HRM-02 US-051` / `US-041`):**
   - `GET /api/v1/hrm/03/integrations/leave/presence` is implemented and tested in `HRM-03`, but `HRM-02 Leave Management` is not yet wired to call it for `ATTENDANCE_CONFLICT` or back-dated leave checks.
2. **`HRM-05` and `HRM-08` consumers & `PROCESSED` acknowledgement (`US-050`, `US-051`, `US-070`, `US-071`):**
   - Producer endpoints (`/integrations/payroll/facts`, `/integrations/payroll/acknowledge`, `/integrations/analytics/projections`) and `FINALIZED -> PROCESSED` + `AttendanceCorrected` restatements are verified in `HRM-03`, but `HRM-05` and `HRM-08` consumer services do not exist yet.
3. **Live `HRM-01` inbound events (`US-048`, `US-078`):**
   - `POST /api/v1/hrm/03/integrations/hrm01/events` is verified with simulated payloads in `Hrm03ComprehensivePriority2Test`; live `HRM-01` webhook emission is not wired yet.
4. **Load targets and cross-service contract suites (`US-080`, `HRM03-OPEN-21`):**
   - Owner latency/throughput SLO targets were not decided; only a 1,000-calculation in-memory unit benchmark ran, and `HRM-05`/`HRM-08` do not exist for live contract suites.
5. **Database partition upkeep (`hrm.attendance_punches`):**
   - Monthly partitions currently end at `p202712` (December 2027); `pg_cron` or scheduled `SELECT sys.ensure_partitions(3)` must be enabled before January 2028.
6. **Scheduled jobs vs endpoint-only execution (`US-069`, `US-042`, `US-070`, `HRM03-OPEN-18`):**
   - Daily record generation (`/daily-records/generate`), absence reconciliation (`/reconciliation/run`), and day finalization (`/finalization/lock`) currently run **by HTTP endpoint only** (no background cron scheduler exists in `HRM-03`).
7. **Database credential rotation (`US-081`, `HRM03-OPEN-15`):**
   - Zero-downtime dual-secret HMAC key rotation is implemented and unit-tested in `GatewayHmacVerifier`, whereas zero-downtime database credential rotation in `Hrm03Database` (HikariCP pool) is not implemented.
8. **Headed browser click-throughs (`US-013`, `US-014`):**
   - `click_01_faculty_regularization` (`Faculty R10` draft regularization) passed; `HR Manager (R17)` finalize/correct, `HOD (R08)` approve, `Principal (R05)` reject, delegation, and `Auditor (R28)` `/faculty/attendance-hr` browser click-throughs remain carried over (blocked on `SYNTH-HRM01-R17` lacking a real Supabase `auth.users` JWT in DEV).
