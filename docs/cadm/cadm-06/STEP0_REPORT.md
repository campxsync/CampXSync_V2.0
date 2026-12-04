# CADM-06 Reporting & Analytics — Step 0 Read-Only Inspection Report

**Story:** `CADM-06-US-001` (Step 0 read-only inspection report) & `CADM-06-US-002` (Assess source contracts for CR-01, CR-02, CR-03)  
**Branch:** `feature/java-backend-integration`  
**Mode:** READ-ONLY (zero code edits, zero migrations, zero permission/database changes, zero Git commits/pushes, zero background processes left running)  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`) and local repository workspace  
**Governing Design Sources (read in place):**
- `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-06_Reporting_Analytics_Blueprint_V1.1.md`
- `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-06_v1.1_Change_log_and_Carry_Over.md`
- `D:\CampXSync\CampXSync_V2.0\docs\user-stories\CADM-06_User_Stories.csv`
- `D:\CampXSync\Documentation\CollegeAdminModule\CADM_Architecture_Design.md` (V2.0)
- `D:\CampXSync\Documentation\OverAllArchitecture\CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md`
- `D:\CampXSync\Documentation\Platform_InstituteAdmin\MicroServices\CampXSync_IADM-05_Detailed_Blueprint_V1.2.md`
- `D:\CampXSync\Documentation\Platform_InstituteAdmin\MicroServices\CampXSync_IADM-06_Detailed_Blueprint_V1.2.md`
- `docs/cadm/cadm-04/STEP0_REPORT.md`, `docs/cadm/cadm-04/CLOSE_OUT_REPORT.md`, `docs/cadm/cadm-05/STEP0_REPORT.md`, `docs/cadm/cadm-05/CLOSE_OUT_REPORT.md`

---

## Executive Summary (10 lines max)

1. No `CADM-06` (College Reporting & Analytics) service, database schema, permission keys, or `/college/reports` frontend desk exists today (**NOT FOUND**).
2. Legacy `college-admin-service` (`ADM-02`, port `8082`) contains in-memory-only report definitions, runs (hardcoded 42 rows), schedules, and dashboard snapshots; it is **not started** in the default development stack (`scripts/dev/start_stack.ps1`).
3. Database schema `rpt.*` (`database/migrations/Scripts_V3.0/20_tables.sql`) has 9 tables, but **0** Java or frontend readers/writers.
4. Port **`8112`** and Gateway prefix **`/api/v1/cadm/06`** are free and proposed for `cadm-06-reporting-service`, following `CADM-04` (`:8110`) and `CADM-05` (`:8111`).
5. API Gateway (`:8080`) forwards `X-User-Id`, `X-Tenant-Id`, `X-User-Role`, and `X-College-Id`, **but does NOT forward `X-Department-Id`**; Head of Department (`R08`) department scope relies on `course-management-service` (`ACD-01`, `:8083`, not in default DEV startup).
6. All three candidate reports — College User Account Register (`CR-01`), Student & Faculty Directory Summary (`CR-02`), and User Administration Activity Summary (`CR-03`) — are **BLOCKED** due to missing bounded/aggregate source contracts or missing Human Resource Management (`HRM-01`) service.
7. Data Governance & Privacy (`IADM-05`, `:8103`) has `GET /domain/resolve-policy`, **but no `EXPORT` policy propose/publish path**; exports remain disabled by default.
8. Shared audit (`audit.log_event` / `audit.events`) is **EXISTS (verified)** and proven by `CADM-04` and `CADM-05`; `CADM-06` will prove live write/read-back during build.
9. No new infrastructure is needed; the constrained V1 framework can be built with metadata-only `cadm06` storage (Decision `D-01`) and the isolated synthetic test fixture (`CADM06_TEST_SYNTHETIC_REPORT`).

---

## Plain-Language Glossary

| Code / Abbreviation | Plain-Language Meaning |
|---|---|
| `CADM-01` .. `CADM-06` | College Administration Module services: College Profile (`:8107`), User Management (`:8108`), Roles & Access (`:8109`), Student & Faculty Directory (`:8110`), Campus Resources (`:8111`), Reporting & Analytics (`:8112` proposed) |
| `IADM-01` .. `IADM-08` | Institute Administration Module services: Tenant Lifecycle (`:8099`), Platform Config (`:8100`), Identity & Access (`:8101`), Billing (`:8102`), Data Governance & Privacy (`:8103`), Platform Analytics (`:8104`), Security & Compliance (`:8105`), Audit/Health/Ops (`:8106`) |
| `ADM-01` / `ADM-02` | Legacy `institute-admin-service` (`:8081`) / Legacy `college-admin-service` (`:8082`) |
| `ACD-01` / `ACD-10` | Course Management Service (`:8083`) / Academic Reporting & Analytics Service (`:8092`) |
| `STM-01` .. `STM-06` | Student Module services (`student-service` `:8093`, `admissions-service` `:8094`, `enrollment-service` `:8095`, `lifecycle-service` `:8096`, `guardian-service` `:8097`, `document-service` `:8098`) |
| `HRM-01` / `FAC-01` | Human Resource Management — Employee Information / `faculty-service` (empty placeholder) |
| `R01` / `R02` / `R03` | Super Admin / System Admin / Institution Admin |
| `R04` / `R05` / `R08` / `R31` | College Admin / Principal / Head of Department (HOD) / Registrar |
| `R07` / `R10` / `R24` / `R28` / `R34` / `R35` / `R38` / `R39` | Dean / Faculty / Facility Manager / Auditor / Department Staff / Academic Records Officer / Provisioning & IAM Operator / Faculty Advisor |
| `M` / `V` / `E` | Manage / View / Export permissions |
| `RLS` / `FORCE RLS` | Row-Level Security / PostgreSQL rule forcing even table owners through RLS policies |
| `HMAC` | Hash-based Message Authentication Code (`X-Gateway-Timestamp`, `X-Gateway-Signature`) |
| `BFF` | Backend for Frontend (Next.js server API routes under `frontend/src/app/api/**`) |
| `CR-01` / `CR-02` / `CR-03` | Candidate Reports 1–3 from Blueprint V1.1 §15A |
| `CO-01` .. `CO-27` | Carry-over / Owner-open items 1–27 from `CADM-06_v1.1_Change_log_and_Carry_Over.md` |

---

## 1. Existing Reporting Code

| Artifact / Component | Tag | Location & Proof | Owner | Readers / Writers | Runs in Default DEV Stack? |
|---|---|---|---|---|---|
| `CADM-06` Reporting & Analytics service | **NOT FOUND** | `docs/MODULE_STATUS_REGISTRY.csv:15` (`Not started`); `Get-ChildItem services/administration-services` | — | None | No |
| Legacy `college-admin-service` (`ADM-02`, `:8082`) reporting | **EXISTS (verified)** | `CollegeAdminController.java:483-525`; `CollegeAdminDomainService.java:2321-2427` (in-memory `reportDefinitions`, `reportRuns` with hardcoded `rowCount(42)` & `s3://...` string, `reportSchedules`, `dashboardSnapshots`) | Legacy `ADM-02` | In-memory maps only (`CollegeAdminDomainService.java:47-51`) | **No** (`scripts/dev/start_stack.ps1` has 0 references to `8082`) |
| `analytics-service` (`ACD-10`, `:8092`) | **EXISTS (verified)** | `services/analytics-services/analytics-service/`; `GatewayConfig.java:156-165` (`/api/v1/analytics*`, `/api/v1/reports`) | Academic (`ACD-10`) | Reads `acd.*`, `stu.students` (`MODULE_STATUS_REGISTRY.csv:38`) | **Yes** (`scripts/dev/start_stack.ps1:450-464, 715-724`) |
| `iadm-06-platform-analytics-service` (`IADM-06`, `:8104`) | **EXISTS (verified)** | `services/administration-services/iadm-06-platform-analytics-service/` | Platform (`IADM-06`) | Reads `IADM-01`, `IADM-04`, `IADM-05`; writes `iadm06.*` | **Yes** (`scripts/dev/start_stack.ps1`) |
| Domain-specific reports (`IADM-04`, `IADM-07`, `STM-04`) | **EXISTS (verified)** | `frontend/src/app/api/platform/billing/route.ts:67-70`; `.../platform/security/route.ts:36`; `.../college/lifecycle/route.ts:24-25` | Respective domain services | Domain-only | `IADM-04`, `IADM-07`, `STM-04` run in `start_stack.ps1` |
| Database `rpt.*` schema (9 tables) | **EXISTS (verified)** (unused) | `database/migrations/Scripts_V3.0/20_tables.sql:9524-9704`; `60_rls.sql:1897-1935` (`report_definitions`, `report_schedules`, `report_executions`, `dashboards`, `dashboard_widgets`, `kpi_definitions`, `kpi_values`, `snapshots`, `refresh_status`) | Shared V3.0 DDL | **0 readers / 0 writers** in `services/` and `frontend/` (`git grep "rpt\." -- services/ frontend/` = 0 hits) | N/A (DDL only) |
| Frontend `/college/attendance/report` | **EXISTS (verified)** (deviation) | `frontend/src/app/api/college/attendance/report/route.ts:92-192` | Legacy BFF deviation | Direct `@/lib/db` SQL query + CSV download | Yes (Next.js `:3000`) |
| Frontend `/college/reports` desk | **NOT FOUND** | `Get-ChildItem frontend/src/app/(dashboard)/college` (no `reports` folder) | — | None | No |

---

## 2. Conventions to Reuse (from `CADM-04` and `CADM-05`)

- **Service Port Sequence (`EXISTS (verified)`):**
  - `CADM-01` College Profile & Configuration: `8107` (`scripts/dev/start_stack.ps1:267`)
  - `CADM-02` College User Management: `8108` (`scripts/dev/start_stack.ps1:288`)
  - `CADM-03` College Roles & Access: `8109` (`scripts/dev/start_stack.ps1:314`)
  - `CADM-04` Student & Faculty Administrative Directory: `8110` (`scripts/dev/start_stack.ps1:340`)
  - `CADM-05` Campus Resources & Operations: `8111` (`scripts/dev/start_stack.ps1:366`)
  - **Proposed `CADM-06` port:** **`8112`** (confirmed free: `netstat -ano | Select-String "8112"` returned 0 output; `git grep -n "8112" -- services/ api-gateway/ scripts/ docs/` returned 0 hits).
- **Gateway Prefix (`EXISTS (verified)`):** `GatewayConfig.java:70-79` maps `/api/v1/cadm/01` through `/api/v1/cadm/05`. **Proposed `CADM-06` Gateway prefix:** **`/api/v1/cadm/06`** → `http://localhost:8112/api/v1/cadm/06` (not yet registered).
- **Permission-Key Naming (`EXISTS (verified)`):** Additive service-scoped keys (`cadm04.*` in `Cadm04PermissionMatrix.java:16-20`, `cadm05.*` in `20261204180000_cadm05_foundation_keys_and_iadm01_campus_read.sql`). **Proposed `CADM-06` keys:** `cadm06.view`, `cadm06.run`, `cadm06.export`, `cadm06.manage-college-settings`, `cadm06.view-history-all`, `cadm06.view-history-own`, leaving all non-`cadm06` keys/grants hash-identical.
- **Route Allowlist Guard (`EXISTS (verified)`):** `FirstReleaseAllowlist.java` in `CADM-04`/`CADM-05` reads `CAMPX_CADM04_ALLOWLIST` / `CAMPX_CADM05_ALLOWLIST` (or `-Dcampx.cadm04.allowlist` / `-Dcampx.cadm05.allowlist`), defaulting to `""` (empty = deny all). Frontend `frontend/src/middleware.ts:355-408` enforces the same env var for `/college/directory*` and `/college/resources*`. **Proposed for `CADM-06`:** `CAMPX_CADM06_ALLOWLIST` / `-Dcampx.cadm06.allowlist` (empty default in code; DEV-only config in `start_stack.ps1`).
- **Schema & Forced Row-Level Security (`EXISTS (verified)`):** `cadm03` and `cadm04` schemas use `ENABLE ROW LEVEL SECURITY` + `FORCE ROW LEVEL SECURITY` scoped by `tenant_id = core.current_tenant_id()` and `college_id`. **Proposed for `CADM-06`:** schema `cadm06` with `FORCE RLS` (Decision `D-01`).

---

## 3. Trusted Request Context

- **Headers forwarded by API Gateway (`EXISTS (verified)`):**
  - `GatewayHmacProtocol.java:24-29`: `X-Gateway-Timestamp`, `X-Gateway-Signature`, `X-User-Id`, `X-Tenant-Id`, `X-User-Role`, `X-College-Id`.
  - `GatewayHmacProtocol.java:35-42` (`STRIPPED_INBOUND_HEADERS`): strips any client-supplied copies of those 6 headers before signing and forwarding.
  - `Cadm05/GatewayHmacVerifier.java:60-117`: validates HMAC-SHA256 signature, replay window, and UUID format for `X-User-Id`, `X-Tenant-Id`, and `X-College-Id`.
- **Department Scope Propagation (`EXISTS (verified)` gap):**
  - `JdbcIdentityResolver.java:160,171,321` resolves `department_id` into `ResolvedIdentity.java:31,121` (`getDepartmentId()`).
  - **However, `GatewayHmacProtocol.java` and `ReverseProxyHandler.java` do NOT forward `X-Department-Id`** (`git grep "X-Department-Id" -- logger/ api-gateway/src/main/` = 0 hits).
  - Instead, `CADM-02` (`Cadm02DomainService.java:347-349`) and `CADM-04` (`HodScopeAdapter.java:26`) resolve Head of Department (`R08`) department scope by calling `course-management-service` (`ACD-01`, `:8083`, `GET /api/v1/courses/hod-department-scope`, `CourseController.java:638-689`).
  - `ACD-01` (`:8083`) is **not started** in `scripts/dev/start_stack.ps1` (`MODULE_STATUS_REGISTRY.csv:29`), and `CADM-02`/`CADM-04` fail closed when it is unavailable or returns empty `departmentIds`.

---

## 4. Role Enforcement & DEV Demo Accounts

- **Enterprise RBAC Matrix V3.0 Row (`EXISTS (verified)`):** `CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md:235`:
  - **College Admin (`R04`):** `M / E` (Manage + Export, college scope)
  - **Principal (`R05`):** `V / E` (View + Export)
  - **Head of Department (`R08`):** `V / E` (View + Export, department scope)
  - **Registrar (`R31`):** `V / E` (View + Export)
  - **Institution Admin (`R03`):** `—` (No direct CADM-06 access)
  - **Deliberate no-access roles (`CADM-06` Blueprint V1.1 §4):** Super Admin (`R01`), System Admin (`R02`), Institution Admin (`R03`), Dean (`R07`), Faculty (`R10`), Facility Manager (`R24`), Auditor (`R28`), Department Staff (`R34`), Academic Records Officer (`R35`), Provisioning / IAM Operator (`R38`), Faculty Advisor (`R39`).
- **How roles map to services today (`EXISTS (verified)`):** Gateway resolves `user_role` from `iam.role_assignments` / `iam.roles` (`JdbcIdentityResolver.java`) and forwards `X-User-Role`; each service enforces its own `FirstReleaseAllowlist` + DB permission check (`iam.has_permission(...)`) under `SET LOCAL ROLE authenticated`.
- **DEV Demo Accounts in `.env.audit` (`EXISTS (verified)` via key-name scan):**
  - **Present in `.env.audit`:** Super Admin (`R01`, `PLATFORM_ADMIN_EMAIL`), Institution Admin (`R03`, `INSTITUTION_ADMIN_EMAIL`), College Admin (`R04`, `COLLEGE_ADMIN_EMAIL`), Principal (`R05`, `PRINCIPAL_EMAIL`), Head of Department (`R08`, `HOD_EMAIL`), Faculty (`R10`, `FACULTY_EMAIL`), Registrar (`R31`, `REGISTRAR_PILOT_EMAIL`), Student (`STUDENT1_EMAIL`, `STUDENT2_EMAIL`).
  - **Absent from `.env.audit` (consistent with `CADM-05` Close-Out Report §5):** System Admin (`R02`), Dean (`R07`), Facility Manager (`R24`), Auditor (`R28`), Department Staff (`R34`), Academic Records Officer (`R35`), Provisioning / IAM Operator (`R38`), Faculty Advisor (`R39`). *(Note: `iadm02_seed_auditor_r28.mjs` and `iadm02_seed_second_r01.mjs` exist as standalone scripts, not in `.env.audit`.)*

---

## 5. Source Contracts Inventory

| Candidate Source Domain | Tag | Published Read API / Read Model? | Writer / Readers | College Aggregate / Summary Endpoint? | Department Filtering? | Status Values Returned |
|---|---|---|---|---|---|---|
| **College Identity / Hierarchy (`IADM-01`, `:8099`)** | **EXISTS (verified)** | `GET /api/v1/iadm/01/colleges/{id}`, `GET /api/v1/iadm/01/campuses` (`Iadm01Controller.java:193,308`) | `IADM-01` writes `core.tenants`, `core.colleges`; `CADM-01` & `CADM-05` read | `GET /institutes/summary`, `/analytics-aggregates` (institute-level, not college report) | No (college-level only; `CADM-05 STEP0_REPORT.md:138`) | `core.colleges` / `core.campuses`: `ACTIVE`, `SUSPENDED`, `INACTIVE`, `ARCHIVED` |
| **College User Management (`CADM-02`, `:8108`)** | **EXISTS (verified)** (partial) | `GET /api/v1/cadm/02/overview`, `/users`, `/users/{id}`, `/history` (`Cadm02Controller.java:67-124`) | `CADM-02` writes `iam.user_profiles` | **No** aggregate/summary endpoint; `/users` is unpaginated list (`Cadm02DomainService.java:329-358`) | Yes for `R08` via `ACD-01` (`:8083`), which is not in `start_stack.ps1` | `iam.user_profiles.status` (e.g., `ACTIVE`, `INACTIVE`, `PENDING`); `accountCategoryStatus = "OWNER-OPEN"` |
| **Student & Faculty Directory (`CADM-04`, `:8110`)** | **EXISTS (verified)** (partial) | `GET /api/v1/cadm/04/overview`, `/students` (requires `>=2` char `search`), `/faculty` (fail-closed) (`Cadm04Controller.java:91-142`) | `CADM-04` reads `STM-01` (`:8093`); writes `cadm04.*` findings/links only | **No** (`/overview` returns adapter status flags only, zero counts; `Cadm04DomainService.java:103-114`) | Yes for `R08` via `ACD-01` (`:8083`) | Student `status` (`ACTIVE` filtered); Faculty `HELD_NOT_RUNNING` |
| **Student Management / Admissions (`STM-01` `:8093`, `STM-02` `:8094`)** | **EXISTS (verified)** | `GET /api/v1/students` (`StudentController.java:135`); `admissions-service` (`:8094`, not in `start_stack.ps1`) | `STM-01` writes `stu.students`; `CADM-04` reads roster | No CADM-06 aggregate report contract | Optional `collegeId`; no `departmentId` parameter on `getRoster` (`CADM-04 STEP0_REPORT.md:170`) | Student status verbatim (e.g., `ACTIVE`) |
| **Human Resource Management (`HRM-01` / `FAC-01`)** | **NOT FOUND** | Empty `services/faculty-services/faculty-service` (0 Java files, `.gitkeep` only) | Direct `@/lib/db` deviation in `frontend/.../college/faculty/page.tsx:47` | **No** | **No** | N/A |
| **Academic Modules (`ACD-01`..`ACD-10`)** | **EXISTS (verified)** | `ACD-10` (`:8092`) has `/api/v1/analytics*`, `/api/v1/reports`; `ACD-01` (`:8083`) has `/hod-department-scope` | Academic services write `acd.*` | `ACD-10` owns academic analytics (`attendance`, `progression`, `timetable`) | `ACD-01` provides HOD `departmentIds` | Academic-specific |
| **Finance Module** | **NOT FOUND** | No Finance service exists in `services/` (`IADM-04` `:8102` is platform subscription billing only) | — | **No** | **No** | N/A |
| **Learning Management (`ACD-08`, `:8090`)** | **EXISTS (verified)** | `learning-resource-service` (`/api/v1/resources/*`, `/api/v1/versions/*`) | `ACD-08` | **No** CADM-06 report contract | **No** | Resource-specific |
| **Examination (`EXAM-01`)** | **NOT FOUND** | Empty `services/examination-services/examination-service` (0 Java files) | — | **No** | **No** | N/A |

---

## 6. Candidate Reports Assessment (`CR-01`, `CR-02`, `CR-03`)

| Candidate Report | Verdict | Reason & Missing Contract |
|---|---|---|
| **CR-01: College User Account Register** | **BLOCKED** | `CADM-02` (`:8108`) exposes `GET /api/v1/cadm/02/users` (`Cadm02DomainService.java:329-358`), but it is an unpaginated operational list without a published reporting contract, `accountCategoryStatus` is `"OWNER-OPEN"` (`line 339`), Head of Department (`R08`) scope depends on `ACD-01` (`:8083`, not in default DEV stack), and owner-approved fields/formula/audience do not exist yet. |
| **CR-02: Student & Faculty Directory Summary** | **BLOCKED** | `CADM-04` (`:8110`) `GET /api/v1/cadm/04/overview` (`Cadm04DomainService.java:103-114`) returns adapter status flags only (no counts); `GET /api/v1/cadm/04/students` rejects full-directory scans (`search.length() < 2`, `line 123`); and `HRM-01` (`faculty-service`) does not exist (`0` Java files, `hrmSourceStatus = "HELD_NOT_RUNNING"`). |
| **CR-03: User Administration Activity Summary (optional)** | **BLOCKED** | `CADM-02` `GET /api/v1/cadm/02/history` (`Cadm02DomainService.java:809-834`) queries `audit.events` directly via `SharedAuditHistoryReader` (`"source": "audit.events (shared audit; no CADM-02 history table)"`). Blueprint §15A CR-03 forbids reading shared audit storage directly or duplicating shared audit; no CADM-02-owned activity metadata store or aggregate contract exists. |

---

## 7. Data Governance & Privacy (`IADM-05`, `:8103`) Policy Contract

- **Policy Resolution Endpoint (`EXISTS (verified)`):** `Iadm05Controller.java:202-206` exposes `GET /api/v1/iadm/05/domain/resolve-policy?policyType=<type>&domainCode=<domain>`, returning the single published policy version (`policyId`, `code`, `policyType`, `versionNo`) or `404`/`409` if missing/conflicting.
- **Export Policy Path (`NOT FOUND`):** As verified in `Iadm06/Iadm05PolicyClient.java:19-24`, `IADM-05` has **no propose/publish path for `policy_type=EXPORT`** (`EXPORT` is only a governance-request submission workflow at `POST /api/v1/iadm/05/exports`, `Iadm05Controller.java:154-157`, not a synchronous policy-decision contract).
- **Consequence for `CADM-06` V1:** Exports remain **disabled by default** (`CO-09`, `CO-22`..`CO-25`). Even with explicit `Export` (`E`) permission, real export requests fail closed with a clear explanation until `IADM-05` export policy, source-domain export contract, file format, delivery model, and size limits are approved.

---

## 8. Shared Audit (`audit.log_event` & `audit.events`)

- **Function & Parameters (`EXISTS (verified)`):** `audit.log_event(uuid, uuid, text, text, uuid, text, text, inet, jsonb, uuid)` is `SECURITY DEFINER` and granted to `authenticated, service_role` (`20261122010300_iadm01_grant_audit_log_event.sql:6-7`).
- **Invocation Pattern (`EXISTS (verified)`):** `cadm-05/.../DurableAuditWriter.java:39-77` executes `SELECT audit.log_event(?, ?, ?, ?, ?, ?, 'INFO', NULL, ?::jsonb, NULL)` inside the service transaction under `SET LOCAL ROLE authenticated` and fails closed (`AuditUnavailableException`) if `audit.log_event` is unavailable or returns null.
- **How it will be proven in build (`US-007` / `US-041`):** No event was written in this read-only Step 0. During S0/S4 build, `CADM-06` will execute `audit.log_event` using its own service identity (`CADM06_%` actions, no `cadm06` audit table) and read the persisted row back from `audit.events` in DEV.

---

## 9. Platform Behaviours

| Behaviour | Tag | Verified State in Codebase |
|---|---|---|
| **Logging** | **EXISTS (verified)** | Uses shared `CampXLogger` / `LogContext` (`logger/`). Risk: logging raw source payloads or report rows in diagnostics/errors. Mitigated by `AC-13` / `CO-27`: log metadata, correlation IDs, and sanitized errors only; automated test asserts zero synthetic marker rows in logs. |
| **Rate Limiting** | **EXISTS (verified)** (service only) | **API Gateway has NO rate limiter** (`git grep -i "rate\|limit" -- api-gateway/src/main/` = 0 rate-limiter classes). `CADM-04` and `CADM-05` enforce in-service sliding-window limits (`Cadm05RateLimiter.java:12-46`, 60 req/min per `(collegeId, userId)` → `429`). Gateway limiter stays carry-over. |
| **Pagination** | **EXISTS (verified)** | `CADM-04` uses default `25`, hard cap `100` (`Cadm04DomainService.java:127`). `CADM-06` will enforce default `25`, hard cap `100` (`CO-15`). |
| **Timeouts** | **EXISTS (verified)** | `HttpURLConnection` timeouts in `IadmCampusSourceAdapter.java:86-87` (`CADM-05`) and `HttpJsonClient.java:55-56` (`IADM-06`: `3000ms` connect, `8000ms` read). `CADM-06` will enforce per-definition execution timeout (`US-018`). |
| **Retry Behaviour** | **NOT FOUND** (for reports) | `CADM-05` has no automatic HTTP retry; only `IADM-06` has manual `POST /exports/{id}/retry` (`Iadm06Controller.java:133`). Per `US-023`, `CADM-06` V1 will offer **no retry button** unless retry semantics are verified/approved. |
| **Export Delivery** | **NOT FOUND** (shared) | `IADM-06` streams CSV from `iadm06` (`GET /exports/{id}/csv`). No shared export delivery service exists; `CADM-06` V1 keeps export disabled (`CO-22`..`CO-25`). |

---

## 10. Storage

- **Existing Stores Checked:**
  - `rpt.*` schema (`20_tables.sql:9524-9704`): **0** Java/frontend readers or writers; designed for multi-module `rpt` definitions/KPIs/snapshots/schedules, not CADM-06's constrained metadata-only settings + run history.
  - Legacy `college-admin-service` (`:8082`): in-memory maps only.
- **Conclusion (`NOT FOUND` suitable store):** No existing store is suitable for `CADM-06`. Per Decision `D-01` (for owner confirmation in the build prompt), the build will create schema **`cadm06`** with **two metadata-only tables** (`college_report_settings` and `report_run_history`) and `ENABLE` + `FORCE ROW LEVEL SECURITY` by `tenant_id` and `college_id`. Neither table may store report result rows, source payloads, or export payloads.

---

## 11. Scheduler & Kafka

- **Scheduler (`NOT FOUND` active):** Only legacy `college-admin-service` (`:8082`, not started) has an in-memory `reportSchedules` map (`CollegeAdminDomainService.java:2390-2407`) with no cron execution engine. No active report scheduler, worker, or queue exists in `services/administration-services/`.
- **Kafka (`NOT FOUND` / Deferred):** No Kafka dependency exists for reporting. Kafka remains deferred; `CADM-06` V1 scheduling is disabled (`US-042`).

---

## 12. Frontend

- **Route Guard (`EXISTS (verified)`):** `frontend/src/middleware.ts:340-425` guards all `/college/*` routes and uses `CAMPX_CADM04_ALLOWLIST` (`lines 355-379`) and `CAMPX_CADM05_ALLOWLIST` (`lines 380-408`) to gate `/college/directory*` and `/college/resources*` (empty = deny all; `R03` Institution Admin and `R28` Auditor explicitly excluded).
- **Shared Layout & Design Components (`EXISTS (verified)`):**
  - `frontend/src/app/(dashboard)/college/college-desk-chrome.tsx` (`CadmDeskKey`, `CADM_DESK_META`)
  - Shared Stitch-aligned design tokens used by `CADM-03`/`04`/`05` (`#F4F7FB` surface, borderless `rounded-2xl` white cards, `#1F6FEB` primary CTAs).
- **Proposed Desk Placement:** `/college/reports` (`frontend/src/app/(dashboard)/college/reports/page.tsx`) + BFF route `frontend/src/app/api/college/reports/route.ts` + `CAMPX_CADM06_ALLOWLIST` guard in `frontend/src/middleware.ts`, with no new Stitch design round needed.

---

## Blockers and Decisions

### Hard Blockers (no new infrastructure / missing contracts)
1. **Candidate Reports `CR-01`, `CR-02`, `CR-03` are BLOCKED:** None has an approved report definition and a verified bounded/aggregate source contract (`HRM-01` does not exist; `CADM-02 /users` is unpaginated with `"OWNER-OPEN"` category; `CADM-04 /overview` has no counts; `CADM-02 /history` reads `audit.events` directly).
   - *Consequence:* Build the **constrained V1 framework** (`CO-01` recommended default) with an **empty real catalogue** (`"No reports published for this scope."`) and the isolated synthetic test fixture (`CADM06_TEST_SYNTHETIC_REPORT`) under an opt-in non-production test profile (`US-010`).
2. **IADM-05 `EXPORT` policy path missing:** `IADM-05` has no `EXPORT` policy propose/publish path. Exports remain **disabled by default** in V1 (`CO-09`, `CO-22`..`CO-25`).
3. **Gateway `X-Department-Id` not forwarded & `ACD-01` (`:8083`) not in default DEV stack:** Head of Department (`R08`) department scope fails closed in live DEV unless `ACD-01` is running; proven via synthetic test fixture (`US-014`).

### Build Decisions for Owner Confirmation (No Blockers to Framework V1)
- **D-01 (Storage):** Approve creating schema `cadm06` with two metadata-only tables (`college_report_settings`, `report_run_history`) and `FORCE ROW LEVEL SECURITY` (no result rows or payloads stored).
- **D-02 (Registry & Service Boundary):** Approve `cadm-06-reporting-service` on port **`8112`**, Gateway prefix **`/api/v1/cadm/06`**, and a code-level approved-definition registry that ships **empty** (`US-008`).
- **D-03 (Synthetic Fixture Isolation):** Approve `CADM06_TEST_SYNTHETIC_REPORT` + stub source confined to automated tests and an opt-in non-production test profile with a visible `TEST FIXTURE - SYNTHETIC DATA` banner (`US-010`).
- **D-04 (Default College State):** Approve that any future published report defaults to **DISABLED** per college until College Admin (`R04`) enables it (`US-029`).
- **D-05 (Allowlist & Permissions):** Approve additive `cadm06.*` permission keys for `R04`, `R05`, `R08`, `R31` only, and `CAMPX_CADM06_ALLOWLIST` defaulting to **empty** in code (set in DEV config for demo only).
- **D-06 (Carry-over items, not blockers):** API Gateway rate limiter (enforced at service level in V1), 8 missing `.env.audit` DEV personas (`R02`, `R07`, `R24`, `R28`, `R34`, `R35`, `R38`, `R39` proven by API tests), and scheduled execution / Kafka (disabled in V1).
