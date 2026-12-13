# HRM-07 Exit Management Service (`:8121`) — Step 0 Inventory-Verify Report

**Document:** `docs/hrm/hrm-07/STEP0_INVENTORY_REPORT.md`  
**Date:** 2026-12-13  
**Branch & Baseline Commit:** `feature/java-backend-integration` @ `43d0eec0` (*feat(rbac): implement HRM-07 RBAC amendment CXS-RBAC-AMD-HRM07-01 (IT_MANAGER R41, R31 escalated E3 & 19 hrm07.* keys)*)  
**Target Environment:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`) ONLY — strictly read-only inspection via Supabase MCP (`0` code, schema, IAM, or git mutations performed in Step 0). Production (`ekspahbsbwdpraaqfqui`) and legacy staging (`kpwdvvcschankgggitnj`) untouched.  
**Authoritative Baseline Read in Full:**
1. `D:\CampXSync\Documentation\HRMS\MicroServices\HRM07_V1_1_1_CHANGE_LOG.md`
2. `D:\CampXSync\Documentation\HRMS\MicroServices\hrm_07_exit_management_service_blueprintv1_1_1.png`
3. `D:\CampXSync\CampXSync_V2.0\docs\user-stories\HRM07_USER_STORIES_V1_1_1_FINAL.csv` (`47` stories: `US-001`..`US-047`; `42` Planned MVP + `1` Architecture-Constraint [`US-042`] + `4` HELD [`US-043`..`US-046`])
4. `D:\CampXSync\Documentation\HRMS\MicroServices\hrm_07_exit_management_service_blueprint_v1_1_1.md`
5. `D:\CampXSync\Documentation\OverAllArchitecture\CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` (`v3.0.1`) & `D:\CampXSync\Documentation\HRMS\MicroServices\RBAC_AMENDMENT_HRM07_IT_MANAGER_AND_REGISTRAR.md` (`CXS-RBAC-AMD-HRM07-01`)

---

## 0. Active Workspace MCP Servers & Tooling Routing Audit

Per the mandatory Step 0 MCP check, the following MCP servers and review tools were audited in this workspace (`C:\Users\niran\.gemini\antigravity\mcp` and installed plugins):

| MCP Server / Tool | Workspace Status | Routing & Usage in HRM-07 Gates |
|---|---|---|
| **`supabase` MCP** | **CONNECTED & ACTIVE** (`https://azulbaxszsqxymqmlwfe.supabase.co`) | Used in **Step 0** (`get_project_url`, `list_migrations`, `execute_sql`) for live RBAC & schema verification; will execute **G3** `apply_migration` + `FORCE RLS`/trigger checks and **G6** live negative RLS & SoD SQL proofs. |
| **`StitchMCP`** | **CONNECTED & ACTIVE** | Will be used in **Gate G5** (before coding UI) to design all 4 HRM-07 web workspaces (`/my/exit`, `/college/exit-management/cases`, `/college/exit-management/clearances`, `/college/exit-management/closure`). |
| **`chrome_devtools` / `browser`** | **CONNECTED & ACTIVE** | Available alongside local headed Playwright (`1440x900`) for Gate G5 workspace verification. |
| **`vercel` MCP** | **CONNECTED & ACTIVE** | Not used (HRM-07 runs strictly on local Windows DEV stack + DEV Supabase `azulbaxszsqxymqmlwfe`; zero external deployment). |
| **`ChatGPT MCP`** | **UNAVAILABLE IN WORKSPACE** | Audited `C:\Users\niran\.gemini\antigravity\mcp` (only `chrome_devtools`, `StitchMCP`, `supabase`, `vercel` exist), Agent Marketplace (`search_marketplace` for `chatgpt`, `openai`, `codex` → `0` results), and local shell (`Get-Command codex, chatgpt, openai` → `0` binaries). **Fallback attempted:** isolated independent reviewer subagent — **failed with `RESOURCE_EXHAUSTED (429)` quota error** (resets ~4h). Step 0 review in §6 is therefore an **agent self-review, NOT independent**. `coderabbit` CLI reviews code diffs only and is planned from G3 onward. |

---

## 1. Prompt 1 RBAC Seed Verification (`CXS-RBAC-AMD-HRM07-01`)

Verified live against DEV Supabase (`azulbaxszsqxymqmlwfe`) via `supabase` MCP:

### 1.1 Applied Migration Artefacts
- **Supabase `schema_migrations` entry:** `version = 20261213054255`, `name = hrm07_rbac_amendment_r41_it_manager_and_permissions`
- **Repository migration SQL:** `database/migrations/20261213113000_hrm07_rbac_amendment_r41_it_manager_and_permissions.sql` (commit `43d0eec0`)
- **Paired rollback & snapshot:** `database/migrations/20261213113000_hrm07_rbac_amendment_r41_it_manager_and_permissions.rollback.sql` & `database/migrations/20261213113000_snapshot__hrm07_rbac_amendment.json`

### 1.2 Role Allocations, Anti-Escalation Guards & Clearance Unit Mapping
1. **`IT Manager` Seeded as `R41` (`code = 'IT_MANAGER'`):**
   - `iam.role_templates` confirms `R40 = CANDIDATE` (`Recruitment Candidate`, ratified in `4ea3a276`) and **`R41 = IT_MANAGER`** (`IT Manager`, `kind = 'staff'`).
   - `iam.roles` confirms `IT_MANAGER` is active across **`14 / 14`** active DEV tenants (`deleted_at IS NULL`).
   - `IT_MANAGER (R41)` holds **only** `hrm07.clearance.sign` and `hrm07.self.exit` (`0` other HRM-07 or cross-module grants).
   - **Direct `IT_ASSETS` Mapping Confirmed (`HRM07-OD-13`):** Because `R41` (`IT_MANAGER`) is live on DEV, `IT_ASSETS` in `hrm.exit_clearance_units` will map **directly to `R41` (`IT_MANAGER`)** from Day 1 — **no temporary `Facility Manager (R24)` fallback row is needed**. `FACILITIES` maps permanently to `R24` (`FACILITY_MANAGER`).
   - **`Provisioning / IAM Operator (R38)` Verified Excluded:** Live query on `iam.role_template_permissions` confirms `IAM_OPERATOR` (`R38`) holds **only** `hrm07.self.exit` (`0` `hrm07.clearance.sign` rows) and is never mapped to `IT_ASSETS`.
2. **`College Admin (R04)` Assignment Block on `R41` Verified:**
   - `iam.role_grant_rules`: `grantable_role = 'IT_MANAGER'` has sole grantor `['INSTITUTION_ADMIN']` (`0` rows for `COLLEGE_ADMIN`).
   - `cadm03.is_prohibited_cadm03_target('IT_MANAGER') = true` and `cadm03.is_prohibited_cadm03_target('R41') = true`.
   - `plat.cadm03_revoke_role`, `IADM-03 GrantorCeiling.java`, and `CADM-03 CeilingReader.java` all prohibit `R04` from assigning, modifying, or revoking `R41`.
3. **`Registrar (R31)` Escalated `E3` Cell Verified (`HRM07-OD-18`):**
   - `REGISTRAR` (`R31`) is the **sole** holder of `hrm07.interview.read_escalated` (`127` tenant sets, `127` `iam.role_permissions` rows).
4. **Static Delegate Bindings on `R06` / `R07` / `R31` — Mandatory Active-Delegation Guard:**
   - `VICE_PRINCIPAL (R06)`, `DEAN (R07)`, and `REGISTRAR (R31)` hold static `iam.role_permissions` rows for `hrm07.case.read`, `hrm07.case.approve`, and `hrm07.closure.execute`.
   - **Enforcement Rule Locked:** Both HRM-07 Java authorization guards AND PostgreSQL `FORCE RLS` policies on `hrm.exit_cases`, `hrm.exit_approvals`, `hrm.exit_settlement_inputs`, and `hrm.exit_closure_snapshots` **MUST** require an active, non-revoked, time-valid (or case-matched one-case) delegation row in `hrm.exit_approval_delegations` whenever caller role is `R06`, `R07`, or `R31`. Undelegated `R06`/`R07`/`R31` calls to `case.read`, `case.approve`, or `closure.execute` MUST return HTTP `403` and `0` `FORCE RLS` rows (explicitly tested in `US-040`).

### 1.3 Live `iam.permissions` Audit (`19` Canonical Keys vs. `7` Ignored Legacy Keys)
- **Superseded draft keys (`hrm07.self.write`, `hrm07.case.coordinate`, `hrm07.case.manage`, `hrm07.case.close`):** **`0` rows** in `iam.permissions`.
- **`19` Canonical Blueprint V1.1.1 §4.2 Keys (All Present & Propagated):**

| # | Canonical `hrm07.*` Key | Seeded Role Templates (`iam.role_template_permissions`) | DEV `tenant_count` | `role_binding_rows` |
|---:|---|---|---:|---:|
| 1 | `hrm07.policy.manage` | `R17` | 127 | 127 |
| 2 | `hrm07.case.intake` | `R05`, `R17`, `R18` | 127 | 381 |
| 3 | `hrm07.case.read` | `R05`, `R06`*, `R07`*, `R17`, `R18`, `R31`* | 127 | 762 |
| 4 | `hrm07.case.review` | `R08` | 127 | 127 |
| 5 | `hrm07.case.approve` | `R05`, `R06`*, `R07`*, `R17`, `R31`* | 127 | 635 |
| 6 | `hrm07.delegation.manage` | `R05` | 127 | 127 |
| 7 | `hrm07.clearance.coordinate` | `R17`, `R18` | 127 | 254 |
| 8 | `hrm07.clearance.sign` | `R08`, `R15`, `R16`, `R21`, `R22`, `R24`, `R41` (`0` `R38`) | 127 | 776 |
| 9 | `hrm07.clearance.fallback` | `R05`, `R17` | 127 | 254 |
| 10 | `hrm07.recovery.approve` | `R05`, `R15`, `R17` | 127 | 381 |
| 11 | `hrm07.interview.schedule` | `R17`, `R18` | 127 | 254 |
| 12 | `hrm07.interview.read_e3` | `R05`, `R17` | 127 | 254 |
| 13 | `hrm07.interview.read_escalated` | `R31` ONLY | 127 | 127 |
| 14 | `hrm07.closure.execute` | `R05`, `R06`*, `R07`*, `R17`, `R31`* | 127 | 635 |
| 15 | `hrm07.readiness.read` | `R04` (`E1`-only), `R05`, `R17`, `R18` | 127 | 508 |
| 16 | `hrm07.analytics.read` | `R17`, `R27` (`SERVICE_CLIENT`) | 127 | 141 |
| 17 | `hrm07.outbox.consume` | `R27` (`SERVICE_CLIENT`) | 14 *(active)* | 14 |
| 18 | `hrm07.audit.read` | `R17`, `R28` (`AUDITOR`) | 127 | 254 |
| 19 | `hrm07.self.exit` | Employee-linked roles (`R04`–`R24`, `R31`, `R33`–`R36`, `R38`–`R39`, `R41` + legacy `EMPLOYEE`/`ACADEMIC_ADMIN`; `0` on `R02`,`R03`,`R27`,`R28`,`R37`,`R40`) | 127 | 3,824 |

*\*`R06`, `R07`, `R31` require an active row in `hrm.exit_approval_delegations` in both Java and `FORCE RLS`.*

- **`7` Preserved Legacy Keys (Strictly Ignored by HRM-07):** `hrm07.approve`, `hrm07.manage`, `hrm07.review`, `hrm07.view`, `hrm07.view.all`, `hrm07.write`, `hrm07.write.own`. Notably, `College Admin (R04)` holds legacy `hrm07.view` and `hrm07.view.all` in DEV — HRM-07 Java guards and `FORCE RLS` policies will reference **exclusively** the 19 canonical keys above (`hrm07.readiness.read` + own-record `hrm07.self.exit` for `R04`) so legacy grants never widen access.

---

## 2. Downstream Service Contracts & Minimal Additive Requirements (Blueprint §11 Items 3, 4, 7)

### 2.1 DEV Schema Check for `hrm.exit_*` and Shared Tables
- **`hrm.exit_*` tables in DEV:** **`0` existing tables** (`information_schema.tables` check for `%exit%`, `%clear%`, `%separat%` in `hrm` returned `0` rows). Clean greenfield namespace for all 13 `hrm.exit_*` tables.
- **Shared tables verified live:**
  - `sys.outbox_events` (`id`, `tenant_id`, `service`, `aggregate_type`, `aggregate_id`, `event_type`, `payload jsonb`, `headers jsonb`, `status`, `attempts`, `next_attempt_at`, `dispatched_at`, `created_at`, `updated_at`)
  - `audit.events` & `audit.log_event(...)` (`id`, `tenant_id`, `college_id`, `event_time`, `action`, `principal_id`, `principal_type`, `resource_type`, `resource_id`, `status`, `severity`, `correlation_id`, `detail jsonb`, `created_at`, `created_by`)
  - `core.current_employee_id()` (`SECURITY DEFINER`: resolves `hrm.employees.id` by `core.current_person_id()` + `core.current_tenant_id()`, ordering `(status = 'ACTIVE') DESC, created_at DESC LIMIT 1` — continues resolving the employee's ID while on notice).

### 2.2 Downstream Service-by-Service Contract Matrix

| Downstream Service | Live Verified State in Repo & DEV DB | Gap vs. HRM-07 V1.1.1 Blueprint | Proposed Minimal Additive Action (Zero Existing Test Breakage) |
|---|---|---|---|
| **`HRM-01` Employee Info (`:8115`, `/api/v1/hrm/01`)** | `hrm.employees` has `date_of_exit`, `exit_reason`, `probation_end_date`, `confirmation_date`, `employment_type` (`PERMANENT`, `CONTRACT`, `DEPUTATION`, etc.), and `ck_employees_status` allowing `['DRAFT','PENDING_VERIFICATION','ACTIVE','PROBATION','ON_LEAVE','SUSPENDED','NOTICE_PERIOD','EXITED','RETIRED','DECEASED','ARCHIVED']`. `EmployeeLifecycleStateMachine.java` uses `NOTICE_PERIOD` & `EXITED`, lacks `ON_NOTICE`, `SEPARATED`, `TERMINATED`, and `expected_exit_date`. `POST /exit-outcome` routes `R18` to change-requests and `applyStatusUpdate` does not set `date_of_exit`. No upcoming-separations endpoint exists (`US-009`). | Blueprint §7 & `OD-17` require `ON_NOTICE` + `expectedExitDate` on approval, revert to `ACTIVE` on withdrawal/reversal, final target statuses `SEPARATED`, `RETIRED`, `TERMINATED`, `DECEASED` on closure, and read-only upcoming separations (`US-009`). | **Minimal Additive `HRM-01` Extension (G3/G4/G5):**<br>1. **Additive DDL (with G3 migration approval):** `ALTER TABLE hrm.employees ADD COLUMN IF NOT EXISTS expected_exit_date DATE;` and additively widen `ck_employees_status` to include `'ON_NOTICE'`, `'SEPARATED'`, `'TERMINATED'` alongside all 11 existing values (zero destructive change).<br>2. **Additive `HRM-01` Java contract:** Add `ON_NOTICE`, `SEPARATED`, `TERMINATED` transitions to `EmployeeLifecycleStateMachine` (preserving all existing transitions so `HRM-01` 9/9 tests stay green) plus two thin HMAC-guarded endpoints on `Hrm01Controller`: `POST /api/v1/hrm/01/integrations/hrm07/status-handoff` (idempotent status + `expected_exit_date` / `date_of_exit` / `exit_reason` update owned by `HRM-01`) and `GET /api/v1/hrm/01/integrations/hrm07/upcoming-separations?days=90` (read-only lookahead across retirement/probation/contract/deputation dates). *(HRM-07 itself executes ZERO direct SQL writes to `hrm.employees` per `US-042`.)* |
| **`HRM-02` Leave Management (`:8116`, `/api/v1/hrm/02`)** | **`GET /api/v1/hrm/02/integrations/exit/leave-summary?employeeId={uuid}` already exists** (`Hrm02Controller.java:250-254`), returning `{ employeeRef, balances: [{ leaveTypeCode, availableDays, encashmentEligibleDays }] }`, alongside `GET /balances` and `GET /integrations/payroll/lwp-impact`. Per Blueprint §11 item 3c, `Hrm02DomainService.submitApplication` (`L896-902`) blocks `EXITED`, `RETIRED`, `DECEASED`, `SUSPENDED` and has **no special `ON_NOTICE` restriction rule**. | **Zero blocking gap.** Read-only unavailed/encashable leave balance endpoint is already live. (§11 item 3c `ON_NOTICE` leave behavior confirmed absent; zero rule invented.) | **Zero `HRM-02` schema/endpoint changes needed** for notice/closure read-only consumption (`US-012`, `US-027`). *(Optional 1-line guard in `HRM-02` `submitApplication` to also treat `SEPARATED`/`TERMINATED` as exited post-closure if approved, keeping `HRM-02` 15/15 tests green.)* |
| **`HRM-03` Attendance (`:8117`, `/api/v1/hrm/03`)** | Exposes read-only `GET /api/v1/hrm/03/records?fromDate=&toDate=&employeeId=`, `GET /api/v1/hrm/03/summaries/monthly?year=&month=&employeeId=`, and `GET /api/v1/hrm/03/integrations/leave/presence?employeeId=&fromDate=&toDate=`. | **Zero gap.** Supports read-only notice-period LOP/attendance lookup (`US-012`) and optional prolonged-absence reference verification on `ABSCONDING` (`US-011`). | **Zero `HRM-03` changes needed.** Strictly read-only REST consumption from HRM-07. |
| **`HRM-05` Payroll Fixation (`:8119`, `/api/v1/hrm/05`)** | Exposes `POST /integrations/onboarding-intake` (added for HRM-06), `/batches/exclusions`, `/salary-holds`, `/adjustments`, and `FORCE RLS` tables `hrm.upstream_input_snapshots`, `hrm.salary_fixations` (`salary_hold_flag`, `salary_hold_reason`), `hrm.pay_adjustments`. Currently has **no `/integrations/hrm07/*` exit endpoints**. | `US-014`, `US-016`, `US-017`, `US-027`, `US-028` require idempotent provisional exit hold/update/cancel, final raw FnF intake (`joinDate` + `approvedLwd` + `buyoutRecoveryDays` + recoveries — zero gratuity math), and post-closure late-dues addendum intake. | **Minimal Additive `HRM-05` Endpoints (G4/G5 — Zero `HRM-05` DDL Change):** Add 3 thin `Idempotency-Key`-guarded endpoints on `Hrm05Controller` writing to existing `hrm.upstream_input_snapshots` (`source_service = 'HRM-07'`) & `hrm.salary_fixations` hold metadata without altering any existing `HRM-05` tests (`32/32` remain green):<br>1. `POST /api/v1/hrm/05/integrations/hrm07/provisional-exit` (`ON_NOTICE` / `MODIFIED_LWD` / `CANCEL_HOLD`)<br>2. `POST /api/v1/hrm/05/integrations/hrm07/final-fnf-intake`<br>3. `POST /api/v1/hrm/05/integrations/hrm07/post-closure-addendum` |
| **`CADM-02` User Management (`:8108`, `/api/v1/cadm/02`)** | Exposes `POST /deactivate` and `POST /reactivate` (`R04`-gated, updates `iam.user_profiles.status` + Supabase GoTrue ban/unban; reports `sessionRevocation = "NOT_SUPPORTED"`). **No background `sys.outbox_events` polling consumer exists in `CADM-02` in DEV** (Blueprint §11 item 4 confirmed). | Blueprint §7 & §11 item 4 anticipate this: HRM-07 publishes events to `sys.outbox_events` for `R27` polling and requires `CADM-02` revocation ack (or audited closer override when `CADM-02` consumer is not polling live). | **Zero direct IAM mutation in HRM-07 (`US-042`).** HRM-07 implements:<br>- Transactional `sys.outbox_events` emission (`EmployeeAccessRevocationDue`, `Cancelled`, `Rescheduled`, `EmployeeAccessRestoreRequested`, `EmployeeOffboardingWorkReassignmentDue`, `EmployeeExitClosed`)<br>- `R27` (`hrm07.outbox.consume`) relay: `GET /api/v1/hrm/07/integrations/outbox/pending` + `POST /api/v1/hrm/07/integrations/outbox/{eventId}/ack`<br>- `R27` ack endpoints: `POST /api/v1/hrm/07/integrations/iam/revocations/{caseId}/ack` (`US-026`) and `POST /api/v1/hrm/07/integrations/iam/restores/{caseId}/ack` (`US-047`)<br>- Closure guard accepting either recorded `R27` revocation ack OR audited closer override (`US-027`). |
| **`STM-06` Shared Documents (`:8098`, `/api/v1/documents`)** | Confirmed `STM-06` (`doc.documents` + Supabase Storage) is the platform's shared document service already extended with module-scoped non-student hooks for `CADM-07` (`/cadm07/evidence`) and `HRM-06` (`/hrm06/upload`, `/hrm06/download-token`). Built-in `SignedDownloadTokenService` issues stateless 5-minute (`300s`) actor-bound tokens with **no 30-day TTL and no 5-download counter**. | Blueprint §11 item 7 confirmed (`STM-06` is used for HR artifacts). `US-010`/`011` need document reference validation/upload, and `US-029` requires a **30-day, max-5-downloads** post-revocation token sent to verified personal/nominee email + HR re-issue + public `GET /api/v1/hrm/07/public/verify-letter`. | **Thin Additive `STM-06` Hook (`G5`, Zero `STM-06` DDL Change):** Add `POST /api/v1/documents/hrm07/upload` (for HR generated PDFs/due-process scans, `ControlledMalwareScanAdapter` verified) and internal service-authenticated `POST /api/v1/documents/hrm07/stream` on `STM-06` (`DocumentControllerTest` 21/21 stays green). HRM-07 tracks the stateful 30-day expiry + `download_count <= 5` counter in PostgreSQL (zero binaries in HRM-07 DB) and exposes token redemption, HR re-issue, and `GET /api/v1/hrm/07/public/verify-letter` (`E1` validity only). |

---

## 3. Existing Platform & HRM Conventions to Mirror

| Layer | Verified Reference Implementation | Exact HRM-07 (`:8121`) Target Design |
|---|---|---|
| **Module & Port** | `services/hrm-services/hrm-06-recruitment-onboarding-service` (`:8120`, Java 1.8, `postgresql:42.7.3`, `HikariCP:4.0.3`, `campx-logger`, `junit:4.13.2` — zero Spring/Kafka/Redis) | `services/hrm-services/hrm-07-exit-management-service` on port **`8121`** (verified free across `GatewayConfig.java`, `services/hrm-services/pom.xml`, and `scripts/dev/start_stack.ps1`). |
| **HikariCP & `FORCE RLS` Session** | `Hrm06Database.java` (`L22-171`) & `Hrm05Database.java` (`L22-152`) | `Hrm07Database`: hard-blocks prod (`ekspahbsbwdpraaqfqui`) & legacy staging (`kpwdvvcschankgggitnj`); sets `prepareThreshold=0`, `SET LOCAL ROLE authenticated`, and `SELECT set_config('request.jwt.claims', ?, true)` on every tenant/user transaction. Null-safe `hrm.hrm07_jwt_role()` returns `0` rows when claims are absent. |
| **DB-Leased JDK Scheduler** | `Hrm06Scheduler.java` (`L20-104`) | `Hrm07Scheduler`: daemon `ScheduledExecutorService` acquiring `SELECT pg_try_advisory_xact_lock(hashtext('hrm07_scheduler_sweep'))` in IST (`Asia/Kolkata`) for 18:00 IST LWD revocations, 2-hr unacked revocation alerts, approver SLA breach escalations, and T-14/T-7/T-3 clearance reminders. |
| **API Gateway Routing, Rate Limits & Public Exception** | `GatewayConfig.java` (`L86-97`), `GatewayRateLimiter.java` (`L54-60, 132-137, 217-225`), `ReverseProxyHandler.java` (`L259-286, 510-553`), `JdbcIdentityResolver.java` (`L505` already recognizes `IT_MANAGER` / `R41` & `HOSTEL_WARDEN` / `R22`) | 1. Route `/api/v1/hrm/07` → `http://localhost:8121/api/v1/hrm/07`.<br>2. Add fail-closed `DATA_MOVEMENT_GROUPS` `hrm07` (`60`/min, burst `20`) and `hrm07-verify` (`15`/min, burst `5` — stricter public verification throttle).<br>3. Single explicit unauthenticated exception in `ReverseProxyHandler`: **`GET /api/v1/hrm/07/public/verify-letter`** ONLY (no JWT required, throttled under `hrm07-verify`, signed with synthetic `PUBLIC_VERIFY_LETTER` gateway context returning tier `E1` validity only). All other `/api/v1/hrm/07/*` routes fail closed (`401`/`403`). |
| **Canonical Downstream HMAC Signing** | `GatewayHmacProtocol.buildCanonicalPayload(timestamp, method, path, userId, tenantId, bodySha256)` (`6` fields in `ReverseProxyHandler.java` L546-547; avoids the 8-field mismatch noted in `Hrm06DownstreamClient.java` L120-123) | `Hrm07DownstreamClient` will call `GatewayHmacProtocol.buildCanonicalPayload(...)` + `GatewayHmacProtocol.calculateHmac(...)` directly so service-to-service calls authenticate cleanly when `campx.internal.auth.enabled=true`. |
| **Logging, Redaction & RFC 7807 Errors** | `CampXLoggerFactory`, `SecurityMasker.java` (`HRM-05`/`HRM-06`), `ProblemJson.java` | `ProblemJson` (`application/problem+json` with `type`, `title`, `status`, `code`, `detail`, `instance`, `correlationId`) + `Hrm07SecurityMasker` stripping Bearer/JWT tokens, `E3` exit-interview narratives, termination rationales, and personal/nominee email/phone PII from all logs, errors, notifications, and outbox payloads. |
| **Frontend Middleware, Role Resolution & Playwright** | `frontend/src/middleware.ts` (`CAMPX_HRM05_ALLOWLIST`, `CAMPX_HRM06_ALLOWLIST`), `resolve-role.ts`, `nav-config.ts` | 1. `CAMPX_HRM07_ALLOWLIST` defaults to `""` (deny-all) in `middleware.ts` for `/college/exit-management/*` and `/my/exit` (`US-006`).<br>2. **Important Step 0 Discovery:** `IT_MANAGER` (`R41`) and `HOSTEL_WARDEN` (`R22`) are not yet mapped in `frontend/src/lib/auth/resolve-role.ts`, `middleware.ts`, or `nav-config.ts`. In G3/G5 we will map `R41` and `R22` alongside `R21`/`R24` while preserving exact `iamRoleCode` and restricting `R41` strictly to `/college/exit-management/clearances` (`IT_ASSETS`) and `/my/exit`.<br>3. Next.js BFF routes `/api/my/exit/*` and `/api/college/exit-management/*` proxy strictly through Gateway `/api/v1/hrm/07/*` with **zero `@/lib/db` imports**, verified by `npx tsc --noEmit` + headed Playwright at `1440x900`. |

---

## 4. `OWNER-OPEN` / Placeholder Policy Parameters & Blueprint §11 Carry-Over Governance

Zero policy numbers will be hard-coded in Java, and zero speculative rules will be invented for Blueprint §11 open items. Every tenant-configurable policy parameter is persisted in `hrm.exit_policies` with an explicit `placeholder_flags_json` / `is_unconfirmed_placeholder = true` marker until HR/Owner sign-off:

| Decision / Blueprint §11 Item | Classification | Governed Implementation Posture in HRM-07 |
|---|---|---|
| **`HRM07-OD-01`** — Cadre notice days | `Assumed Default (placeholder)` | Stored per cadre in `hrm.exit_policies.cadre_notice_days_json` (e.g., `{"TEACHING":90,"NON_TEACHING":60,"ADMIN":60,"SUPPORT":30,"PROBATION":15}` flagged `UNCONFIRMED_PLACEHOLDER`), editable via `PUT /api/v1/hrm/07/policies` (`R17`). Zero hard-coded Java constants. |
| **`HRM07-OD-02`** — Withdrawal cutoff days before LWD | `Assumed Default (placeholder)` | Stored in `hrm.exit_policies.withdrawal_cutoff_days` (seeded placeholder `3`, flagged `UNCONFIRMED_PLACEHOLDER`), editable by `R17`. |
| **`HRM07-OD-10`** — `leaveExtendsLwd` & notice clock start rule | `APPROVED (V1.1)` (placeholder default) | Stored in `hrm.exit_policies.leave_extends_lwd` (default `false` placeholder) and `notice_clock_start_mode` (`DAY_AFTER_SUBMISSION` vs `DAY_AFTER_ACCEPTANCE`), evaluated on `Asia/Kolkata` (IST) dates. |
| **`HRM07-OD-14`** — Approver SLA working days | `APPROVED (V1.1; updated per OD-12)` | Stored in `hrm.exit_policies.approver_sla_working_days` (seeded placeholder `5`, flagged `UNCONFIRMED_PLACEHOLDER`); escalates to `Principal (R05)` or `HR Manager (R17)`. |
| **`HRM07-OD-12`** — `DEATH_IN_SERVICE` initiator/confirmer | `OWNER-OPEN` default | Configurable boolean `allow_r17_death_in_service_confirm` in `hrm.exit_policies` defaulting to `true` (`R17` or `R05` per Blueprint V1.1.1 §5.1 & `US-011`/`US-016` `OWNER-OPEN` default) so immediate revocation is not delayed, and switchable to `R05`-only without code change. |
| **Blueprint §11 Item 1** — Working-day calendar source | `OWNER-OPEN` | `hrm.exit_policies.working_day_calendar_mode` defaults to deterministic Mon–Sat / Mon–Fri configurable weekend mask (`weekly_off_days` JSON, optionally reading `hrm.holiday_calendars` read-only when present, with zero hard-coded holiday list and documented as `OWNER-OPEN` until Owner names authoritative calendar service). |
| **Blueprint §11 Item 2** — Silent-approver escalation beyond `R05`/`R17` & absent/vacant `HOD (R08)` detection | `OWNER-OPEN` | Scheduler escalates overdue `SUBMITTED` cases after `approver_sla_working_days` to `PENDING_PRINCIPAL_APPROVAL` (`R05`/`R17`) and allows `R17`/`R05` manual `HOD_VACANT_OR_ABSENT` audited escalation reason; zero invented escalation tier beyond `R05`/`R17`. |
| **Blueprint §11 Item 5** — Additional `EmployeeOffboardingWorkReassignmentDue` consumers (`HRM-02`, `HRM-04`) | `OWNER-OPEN` (Post-MVP) | Addressed strictly to `CADM-02` in MVP per `HRM07-OD-18`; recorded in final carry-over register. |
| **Blueprint §11 Item 6** — `R18` on-behalf paper intake email OTP | `OWNER-OPEN` | On `R18` paper intake, `personal_contact_email` is stored with `email_otp_verified = false` (allowing employee `/my/exit` OTP verification or audited HR verification before post-exit token dispatch, without inventing an unapproved third-party OTP flow). |
| **Blueprint §11 Item 8** — `Registrar (R31)` escalated-interview conflict edge case | `OWNER-OPEN` | If `R31` is the separating subject or named in `named_conflict_roles` on an escalated interview, `R31` is fail-closed (`403` / `0` rows under `actor != subject` & conflict check) and recorded as `OWNER-OPEN` (zero invented fallback role). |
| **Blueprint §11 Item 9** — RBAC Amendment (`IT Manager` + `Registrar`) | **RESOLVED IN PROMPT 1 (`43d0eec0`)** | Verified live in DEV (`azulbaxszsqxymqmlwfe`): `IT Manager` seeded as **`R41`** (`IT_MANAGER`), `Registrar (R31)` holds `hrm07.interview.read_escalated`, all `19` canonical `hrm07.*` keys active. |

---

## 5. Gate Progression & Approval Checklist (Requesting Sign-Off to Enter Gate G3)

1. **Step 0 Status:** Complete (`0` product code or DB mutations made).
2. **Confirmations Requested for Gate G3 (`US-001`..`US-008`, `US-010`..`US-013`) & Downstream Additive Hooks:**
   - **G3-A:** Create `services/hrm-services/hrm-07-exit-management-service` (`:8121`, Java 1.8 plain JDK `HttpServer`), Gateway `/api/v1/hrm/07/*` + `hrm07` & `hrm07-verify` rate limiters + single unauthenticated exception `GET /api/v1/hrm/07/public/verify-letter` (`E1` only), and `CAMPX_HRM07_ALLOWLIST=""` (deny-all) + `R41`/`R22` role mapping in `frontend/src/middleware.ts` & `resolve-role.ts`.
   - **G3-B:** Apply 13-table `hrm.exit_*` `ENABLE + FORCE ROW LEVEL SECURITY` migration on DEV (`azulbaxszsqxymqmlwfe`) via `supabase` MCP, mapping `IT_ASSETS -> R41 (IT_MANAGER)` directly, enforcing active `hrm.exit_approval_delegations` in `FORCE RLS` + Java for `R06`/`R07`/`R31`, and locking `exit_stage_history`, `exit_closure_snapshots`, and `exit_post_closure_addenda` with `BEFORE UPDATE OR DELETE` (`SQLState 42501`) triggers.
   - **G3-C:** Approve minimal additive downstream hooks (preserving 100% of existing downstream test suites):
     - `HRM-01 (:8115)`: Additive `expected_exit_date DATE` + additive `ON_NOTICE`, `SEPARATED`, `TERMINATED` in `ck_employees_status` & `EmployeeLifecycleStateMachine` + `/integrations/hrm07/status-handoff` & `/integrations/hrm07/upcoming-separations`.
     - `HRM-05 (:8119)` (in G4/G5): Additive idempotent `/integrations/hrm07/{provisional-exit,final-fnf-intake,post-closure-addendum}` endpoints (zero `HRM-05` DDL).
     - `STM-06 (:8098)` (in G3/G5): Additive `/api/v1/documents/hrm07/{upload,stream}` hooks (zero `STM-06` DDL; 30-day / max-5-download token state enforced in HRM-07).

---

## 6. Step 0 Gate Review (Agent Self-Review — NOT Independent)

> [!WARNING]
> ChatGPT MCP is not connected and the independent reviewer subagent failed on a quota error (`429`). The findings below come from the build agent re-checking its own report. Owner may wish to run an external review before approving G3.

| # | Severity | Finding | Proposed Disposition |
|---:|---|---|---|
| F-01 | **HIGH** | §2.2 proposed adding `ON_NOTICE`/`SEPARATED`/`TERMINATED` to `hrm.employees.status`. HRM-01 already has semantic equivalents `NOTICE_PERIOD` and `EXITED`. HRM-02 `Hrm02DomainService.java:899` blocks only `EXITED`/`RETIRED`/`DECEASED`/`SUSPENDED`, and HRM-03 generates records only for `ACTIVE`/`PROBATION`. New `SEPARATED`/`TERMINATED` values would let separated staff still apply for leave in HRM-02 (silent regression). | **Revise G3-C:** map Blueprint `ON_NOTICE → NOTICE_PERIOD` and `SEPARATED → EXITED` (zero CHECK change for these). For `TERMINATED`, either (a) map to `EXITED` + `exit_reason='TERMINATED'` (zero DDL, recommended), or (b) add `TERMINATED` and also patch the HRM-02 guard. Only additive DDL left: `expected_exit_date DATE`. **Owner decision needed.** |
| F-02 | **HIGH** | `COMM-01` Notification Service is **Not started** (registry row 43). Email OTP (`US-010`), T-14/T-7/T-3 reminders (`US-019`), 2-hr revocation alert (`US-026`), `CLOSER_UNAVAILABLE` (`US-027`) and post-exit letter token email (`US-029`) have no delivery channel. | Implement a `NotificationPort` that writes notification intents to `sys.outbox_events` + `audit.events` (no fake "sent"). OTP verification code is generated/hashed in HRM-07; DEV delivery is outbox-only. Affected stories are capped at **partially completed** until COMM-01 exists. |
| F-03 | **HIGH** | `CADM-02` has no `sys.outbox_events` consumer and its `/deactivate` is `R04`-only. Revocation/restore acks will never arrive in DEV. | HRM-07 builds the full `R27` relay + ack endpoints; live proof via a test `R27` caller. Closure in DEV relies on audited closer override. `US-026`/`US-047` capped at **partially completed** (consumer side unbuilt). No change to CADM-02 in this build. |
| F-04 | **HIGH** | `FORCE RLS` policies on `exit_cases` etc. that subquery `exit_approval_delegations` (itself FORCE RLS) risk policy recursion — HRM-06 needed two follow-up recursion-fix migrations (`hrm06_rls_break_*`). | Put delegation/role checks in `SECURITY DEFINER` helpers (`hrm.hrm07_has_active_delegation(case_id)`, `hrm.hrm07_jwt_role()`) with `search_path=''`, designed in the first G3 migration. |
| F-05 | **MEDIUM** | Public `GET /public/verify-letter` has no tenant context. Under `FORCE RLS` it returns 0 rows, and the Gateway limiter bucket key `tenant\|user\|group` would collapse all anonymous callers into one shared bucket (easy DoS of legitimate verifiers). | Lookup via a narrow `SECURITY DEFINER` function returning only `E1` fields for a high-entropy code (≥128-bit). Bucket `hrm07-verify` keyed by client IP. Rates (`15/min`, burst `5`) are agent defaults — **owner to confirm**. |
| F-06 | **MEDIUM** | HRM-07 → HRM-01/HRM-05 calls need a service identity. HRM-01 `/exit-outcome` turns `R18` callers into pending change requests, and the existing `Hrm06DownstreamClient` HMAC payload has 8 fields vs the 6-field `GatewayHmacProtocol`. | Use `GatewayHmacProtocol.buildCanonicalPayload` (6 fields), forward the verified approver identity, and use the new `/integrations/hrm07/*` endpoints instead of `/exit-outcome`. |
| F-07 | **MEDIUM** | §4 shows example cadre notice days (`90/60/60/30/15`) and cutoff `3`. These numbers are agent-invented. | Seed them **only** as flagged `UNCONFIRMED_PLACEHOLDER` rows in `hrm.exit_policies` (never Java constants), or seed `NULL` and block intake until R17 configures. **Owner to choose.** |
| F-08 | **LOW** | `docs/user-stories/HRM07_USER_STORIES_V1_1_1_FINAL.csv` is **untracked** in git. | Include it in the first HRM-07 local commit (with authorization). |
| F-09 | **LOW** | Frontend `resolve-role.ts` / `middleware.ts` do not map `IT_MANAGER (R41)` or `HOSTEL_WARDEN (R22)`; both currently fail closed (`no_role_assigned`). Gateway `JdbcIdentityResolver.java:505,508` already recognises both. | Add both mappings in G3 (US-006), keep exact `iamRoleCode`, restrict R41 to clearances + `/my/exit`. |
| F-10 | **VERIFIED_OK** | `R41 = IT_MANAGER` on 14/14 tenants; R04 block in `iam.role_grant_rules`, `cadm03.is_prohibited_cadm03_target`, `GrantorCeiling.java:23`, CADM-03 `CeilingReader.java:18`; R31 sole holder of `read_escalated`; R38 has 0 `clearance.sign`; 19 canonical keys present, 4 superseded keys absent; `0` `hrm.exit_*` tables; port `:8121` free. | None. |

---

## 7. Owner Step 0 Approval & Locked Decisions (`APPROVED STEP 0` — 2026-12-13)

| # | Decision Topic | Owner-Locked Resolution |
|---:|---|---|
| 1 | **Employee Status Alignment (Option A)** | Map Blueprint `ON_NOTICE` → existing `HRM-01` `NOTICE_PERIOD`, `SEPARATED` → `EXITED`, `RETIRED` → `RETIRED`, `DECEASED` → `DECEASED`. For `TERMINATION` and `ABSCONDING`, map to **`EXITED` with `exit_reason = 'TERMINATED'`** (preserving exact `separation_type` in `hrm.exit_closure_snapshots` and `EmployeeExitClosed`). Zero `ck_employees_status` enum change and zero `HRM-02` patch required. |
| 2 | **Policy Defaults** | Seed clearly flagged `UNCONFIRMED_PLACEHOLDER` defaults in `hrm.exit_policies` (matching Blueprint V1.1.1 §6/§9 `Assumed Default (placeholder)`), with **zero** hard-coded policy numbers in Java business logic so `HR Manager (R17)` can update them via API and G3–G5 tests / `RESTART_PROOF.json` are unblocked. |
| 3 | **Public `verify-letter` Rate Limit** | Approved **`15 req/min`, burst `5`**, keyed per client IP under `hrm07-verify`; ≥128-bit random verification code; safe client IP extraction (never blindly trust spoofed `X-Forwarded-For`); strictly tier `E1` validity only. |
| 4 | **Additive Downstream Hooks** | Approved strictly additive, backwards-compatible hooks on `HRM-01` (`expected_exit_date DATE` included in G3 migration review package + `/integrations/hrm07/*`), `HRM-05` (`/integrations/hrm07/*`, zero DDL), and `STM-06` (`/hrm07/{upload,stream}`, zero DDL). Re-run existing `HRM-01`, `HRM-02`, `HRM-05`, and `STM-06` Maven suites to prove zero regressions. |
| 5 | **Review Gate & Guardrails** | Self-check + **CodeRabbit** review on each gate's code changes, stopping before DEV migration apply and at each gate boundary for external architectural review. Pin `SET search_path = hrm, core, iam, pg_temp` on all `SECURITY DEFINER` helpers; store hashed OTPs only (never log raw OTPs); integration-test HRM-07's full `R27` ack endpoints (`US-026`, `US-047`) with an `R27` JWT; track `HRM07_USER_STORIES_V1_1_1_FINAL.csv` in git during G3; add `R41` & `R22` to frontend role registry before G5. |

