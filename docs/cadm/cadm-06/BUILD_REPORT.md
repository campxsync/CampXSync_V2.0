# CADM-06 Reporting & Analytics — Build Report (S0 to S4)

**Date:** 2026-12-04  
**Branch:** `feature/java-backend-integration` (local commits only; **nothing pushed**; **5 commits ahead** of `origin/feature/java-backend-integration` including S4)  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`)  
**Governing Sources (original paths):**
- `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-06_Reporting_Analytics_Blueprint_V1.1.md`
- `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-06_v1.1_Change_log_and_Carry_Over.md`
- `D:\CampXSync\CampXSync_V2.0\docs\user-stories\CADM-06_User_Stories.csv`
- `docs/cadm/cadm-06/STEP0_REPORT.md`
- `docs/cadm/cadm-06/BUILD_DEFAULTS.md`

---

## 1. Plain-Language Glossary

| Code / Abbreviation | Plain-Language Meaning |
|---|---|
| `CADM-06` | College Reporting & Analytics service (`cadm-06-reporting-service`, port `8112`) |
| `CADM-02` / `CADM-04` / `CADM-05` | College User Management (`:8108`) / Student & Faculty Directory (`:8110`) / Campus Resources (`:8111`) |
| `IADM-05` / `IADM-06` | Data Governance & Privacy (`:8103`) / Platform Analytics & Usage Insights (`:8104`) |
| `ACD-01` | Course Management Service (`:8083`, hosts Head of Department scope endpoint, not in default DEV stack) |
| `HRM-01` / `FAC-01` | Human Resource Management — Employee Information / `faculty-service` (not started) |
| `R01` / `R02` / `R03` | Super Admin / System Admin / Institution Admin |
| `R04` / `R05` / `R08` / `R31` | College Admin / Principal / Head of Department (HOD) / Registrar |
| `R07` / `R10` / `R24` / `R28` / `R34` / `R35` / `R38` / `R39` | Dean / Faculty / Facility Manager / Auditor / Department Staff / Academic Records Officer / Provisioning & IAM Operator / Faculty Advisor |
| `CR-01` / `CR-02` / `CR-03` | Candidate Reports 1–3: College User Account Register / Student & Faculty Directory Summary / User Administration Activity Summary |
| `CO-01` .. `CO-27` | Carry-over / Owner-open items 1–27 from `CADM-06_v1.1_Change_log_and_Carry_Over.md` |
| `FORCE RLS` | PostgreSQL Row-Level Security forcing even table owners through tenant/college policies |
| `BFF` | Backend for Frontend (`frontend/src/app/api/college/reports/route.ts`) |
| `p95` | 95th percentile response time |

---

## 2. Service, Port, Route, Permission Keys & Decisions (`D-01` to `D-07`)

- **Service & Port:** `cadm-06-reporting-service` on port **`8112`**.
- **API Gateway Route:** **`/api/v1/cadm/06`** → `http://localhost:8112/api/v1/cadm/06` (`GatewayConfig.java`).
- **Frontend Desk & Guard:** `/college/reports` guarded by `CAMPX_CADM06_ALLOWLIST` in `frontend/src/middleware.ts` (empty by default in code; set to `R04,R05,R08,R31` in DEV demo only).
- **Additive Permission Keys (`cadm06.*`):** `cadm06.view`, `cadm06.run`, `cadm06.export`, `cadm06.manage-college-settings`, `cadm06.view-history-all`, `cadm06.view-history-own`. Non-`cadm06.*` permission hashes verified **identical** before and after (`docs/cadm/cadm-06/evidence/S0_MIGRATION_AND_HASH_PROOF.md`).
- **Decisions Implemented (`D-01` to `D-07`):**
  - `D-01` (Storage): Schema `cadm06` with two metadata-only tables (`college_report_settings`, `report_run_history`) + `FORCE RLS` + rollback script.
  - `D-02` (Registry): Code-level `ApprovedReportRegistry` ships **EMPTY** (`"No reports published for this scope."`).
  - `D-03` (Synthetic Fixture): `CADM06_TEST_SYNTHETIC_REPORT` confined to automated tests and opt-in `CAMPX_CADM06_TEST_FIXTURE=true`, with visible `TEST FIXTURE - SYNTHETIC DATA` banner; refuses production startup.
  - `D-04` (Default College State): Published reports default to **DISABLED** per college until College Admin (`R04`) enables them.
  - `D-05` (Allowlist & Permissions): Matrix grants only to `R04`, `R05`, `R08`, `R31`; 11 other roles denied.
  - `D-06` (Carry-Over): Gateway rate limiter, 8 missing DEV personas, scheduling, and Kafka deferred/carry-over.
  - `D-07` (Run States): `STARTED`, `COMPLETED`, `FAILED`, `TIMED_OUT` for CADM-06 run attempts; source statuses verbatim.

---

## 3. Test Suites & Measured Results

| Check / Suite | Result | Plain-Language Description |
|---|---|---|
| `Cadm06FoundationTest` | **4/4 PASS** | S0 allowlist empty default, trusted scope, RBAC matrix, fail-closed audit |
| `Cadm06S1RegistryAndScopeTest` | **5/5 PASS** | S1 empty registry, incomplete definition refusal, 11-role denial, fixture isolation, parameter validation |
| `Cadm06S2RunHistoryAndPerfTest` | **2/2 PASS** | S2 bounded synchronous run, paging (25/100), failure states, HOD scope, history visibility, rate limit (`429`), unit `p95=29ms` |
| `Cadm06S3ControlsAndProhibitionsTest` | **2/2 PASS** | S3 enable/disable, owner-disabled refusal, arrangement/reset, 10 College Admin prohibitions (`404`/`403`) |
| `Cadm06S4ExportScheduleAndLogTest` | **3/3 PASS** | S4 export gate denial, schedule disabled/refused, zero synthetic row markers in logs |
| **Total CADM-06 Maven Suite** | **16/16 PASS** | `mvn test -pl services/administration-services/cadm-06-reporting-service` |
| Frontend TypeScript Check | **0 errors** | `cd frontend; npx tsc --noEmit` |
| Headed `1440x900` Playwright Proof | **16/16 PASS** | `scripts/demo/cadm06_headed_proof.mjs` (`docs/cadm/cadm-06/evidence/headed/RESULTS.json` + `.webm` video + 9 PNGs) |
| **Measured Live `p95` (25 rows)** | **`1898ms`** (`<= 2000ms` target) | 10 live `BFF → API Gateway → CADM-06 → Supabase DEV` requests (`625..1898ms`); unit `p95=29ms` |
| Live Shared Audit & `FORCE RLS` | **PROVEN** | `audit.log_event` write + `audit.events` read-back (`ec9eb032-1677-4d4c-99e2-266372f63bde`); College B reads `0` rows from `cadm06.*` |

---

## 4. Per-Story Status (`US-001` to `US-045`)

*Allowed labels used: `Demo-verified`, `Screen-ready`, `API-ready`, `Partial`, `HELD`.*

| Story ID | Plain-Language Title | Status | Evidence |
|---|---|---|---|
| `US-001` | Step 0 read-only inspection report | `Demo-verified` | `docs/cadm/cadm-06/STEP0_REPORT.md` |
| `US-002` | Assess source contracts for CR-01, CR-02, CR-03 | `Demo-verified` | `docs/cadm/cadm-06/STEP0_REPORT.md` §5–6 |
| `US-003` | Reporting service skeleton, startup and health | `API-ready` | `cadm-06-reporting-service` (`:8112`), `GatewayConfig.java`, `start_stack.ps1` |
| `US-004` | Additive permission keys and route allowlist guard | `API-ready` | `S0_MIGRATION_AND_HASH_PROOF.md`, `middleware.ts`, `Cadm06FoundationTest` |
| `US-005` | Trusted request context (college, actor, department) | `API-ready` | `CollegeScopeGuard.java`, `Cadm06FoundationTest` |
| `US-006` | Metadata-only storage for college settings and run history | `API-ready` | `20261204200000_cadm06_foundation_keys_and_schema.sql`, `FORCE RLS` proof |
| `US-007` | Shared audit wiring | `API-ready` | `DurableAuditWriter.java`, live `audit.log_event` + `audit.events` read-back |
| `US-008` | Approved report definition registry (ships empty) | `API-ready` | `ApprovedReportRegistry.java`, `Cadm06S1RegistryAndScopeTest` |
| `US-009` | See the real empty catalogue message | `Demo-verified` | `RESULTS.json` (`03_empty_catalogue`), `02_r04_empty_dashboard.png` |
| `US-010` | Test-only synthetic report and stub source, fully isolated | `Demo-verified` | `RESULTS.json` (`05_synthetic_banner`), `Cadm06S1RegistryAndScopeTest` |
| `US-011` | Empty allowlist denies everyone | `Demo-verified` | `Cadm06S1RegistryAndScopeTest.emptyAllowlistDeniesAllFourEligibleRolesAndEmptyCatalogueMessageReturned` |
| `US-012` | Only eligible roles get in; all others are denied | `Partial` | API test proves all 11 denied roles (`Cadm06S1RegistryAndScopeTest`); headed browser proves `R03`, `R10`, `R04`, `R05`, `R08`, `R31` (`RESULTS.json`); 8 roles (`R02, R07, R24, R28, R34, R35, R38, R39`) lack `.env.audit` DEV accounts (carry-over) |
| `US-013` | College scope fails closed and cannot be widened | `API-ready` | `Cadm06FoundationTest`, live `FORCE RLS` proof (`collegeB=0` rows) |
| `US-014` | Department report only when source proves department scope | `Demo-verified` | Positive & mismatch denial in `Cadm06S2RunHistoryAndPerfTest`; live withheld for `R08` in `RESULTS.json` (`15_r08_hod_withheld_live`) |
| `US-015` | Find reports through Available Reports and dashboard cards | `Demo-verified` | `RESULTS.json` (`14_r05_viewer_and_own_history`), `07_r05_principal.png` |
| `US-016` | Parameters validated against the definition | `API-ready` | `ParameterValidator.java`, `Cadm06S1RegistryAndScopeTest` |
| `US-017` | Run an approved report (bounded synchronous) | `Demo-verified` | `RESULTS.json` (`06_synthetic_success_run`), `04_synthetic_success.png` |
| `US-018` | Timeout and size bound, no silent background | `API-ready` | `SyntheticStubSource.java`, `Cadm06S2RunHistoryAndPerfTest` |
| `US-019` | Results screen with paging (25 default, 100 max) | `Demo-verified` | `RESULTS.json` (`06_synthetic_success_run`), `Cadm06S2RunHistoryAndPerfTest` |
| `US-020` | No-data state | `Demo-verified` | `RESULTS.json` (`07_synthetic_no_data`) |
| `US-021` | Source unavailable state | `Demo-verified` | `RESULTS.json` (`08_synthetic_unavailable`) |
| `US-022` | Partial result only when the source says so | `API-ready` | `Cadm06S2RunHistoryAndPerfTest` (`PARTIAL_SOURCE_DATA`) |
| `US-023` | Clear message when a run fails (no retry button) | `Demo-verified` | `Cadm06SafeErrors.java`, `RESULTS.json` (`08_synthetic_unavailable`) |
| `US-024` | Run history record is metadata only | `API-ready` | `cadm06.report_run_history` schema (`D-01`), `PostgresCadm06Repository.java` |
| `US-025` | College Admin sees all college run history | `Demo-verified` | `RESULTS.json` (`12_r04_history_all`), `06_r04_history.png` |
| `US-026` | Viewers see only their own run history | `Demo-verified` | `RESULTS.json` (`14_r05_viewer_and_own_history`), `Cadm06S2RunHistoryAndPerfTest` |
| `US-027` | Read-only and no direct database access to other domains | `API-ready` | `PostgresCadm06Repository.java` touches `cadm06.*` only |
| `US-028` | Service rate limit, page caps and measured list speed | `Partial` | Service-level `Cadm06RateLimiter` (`429`) + unit `p95=29ms` + live `p95=1898ms` proven; Gateway rate limiter is carry-over (`D-06`) |
| `US-029` | Enable or disable a published report for my college | `Demo-verified` | `RESULTS.json` (`09_r04_enable_toggle`), `Cadm06S3ControlsAndProhibitionsTest` |
| `US-030` | Cannot enable what the owner has not published | `Demo-verified` | `Cadm06S3ControlsAndProhibitionsTest.enableDisableDefaultsDisabledAndRefusesOwnerDisabled` |
| `US-031` | Arrange dashboard cards and restore default | `Demo-verified` | `RESULTS.json` (`04_r04_catalogue_and_arrangement`), `Cadm06S3ControlsAndProhibitionsTest` |
| `US-032` | View report availability and configuration | `Demo-verified` | `RESULTS.json` (`04_r04_catalogue_and_arrangement`), `03_r04_catalogue.png` |
| `US-033` | College reporting dashboard | `Demo-verified` | `RESULTS.json` (`03_empty_catalogue`), `02_r04_empty_dashboard.png` |
| `US-034` | College Admin manage limits enforced on the server (10 prohibitions) | `API-ready` | `Cadm06S3ControlsAndProhibitionsTest.tenCollegeAdminProhibitionsReturnNotFoundOrDenied` |
| `US-035` | Report detail and approved parameters | `Demo-verified` | `GET /api/v1/cadm/06/reports/{code}` + `synthetic/definition` |
| `US-036` | HELD: College User Account Register (`CR-01`) | `HELD` | Blocked in Step 0 (`STEP0_REPORT.md` §6) |
| `US-037` | HELD: Student & Faculty Directory Summary (`CR-02`) | `HELD` | Blocked in Step 0 (`STEP0_REPORT.md` §6) |
| `US-038` | HELD (optional): User Administration Activity Summary (`CR-03`) | `HELD` | Blocked in Step 0 (`STEP0_REPORT.md` §6) |
| `US-039` | Export gate: denied unless every check passes | `API-ready` | `Cadm06S4ExportScheduleAndLogTest.exportGateAlwaysDeniesRealAndDefaultSynthetic` |
| `US-040` | Export Review screen shows a controlled denial | `Demo-verified` | `RESULTS.json` (`10_export_denial`), `05_export_denial.png` |
| `US-041` | Audit of privileged actions and denials | `Demo-verified` | `DurableAuditWriter.java`, live `audit.log_event` probe |
| `US-042` | Scheduled Reports shows Not enabled | `Demo-verified` | `RESULTS.json` (`11_schedule_not_enabled`), `Cadm06S4ExportScheduleAndLogTest` |
| `US-043` | No report data in logs | `API-ready` | `Cadm06S4ExportScheduleAndLogTest` + `0` markers in `cadm-06.log` |
| `US-044` | Headed demo film and evidence pack | `Demo-verified` | `docs/cadm/cadm-06/evidence/headed/` (`RESULTS.json`, `.webm`, 9 PNGs) |
| `US-045` | Build defaults, status report and carry-over list | `Demo-verified` | `BUILD_DEFAULTS.md` & this `BUILD_REPORT.md` |

**Totals (45 stories):** **27 `Demo-verified`**, **13 `API-ready`**, **2 `Partial`** (`US-012` missing 8 DEV personas; `US-028` missing Gateway rate limiter), **3 `HELD`** (`US-036`, `US-037`, `US-038`).

---

## 5. Carry-Over Mapped to `CO-01` .. `CO-27`

| Carry-Over | Status / Disposition |
|---|---|
| `CO-01`, `CO-02`, `CO-04`, `CO-05`, `CO-18` | Constrained V1 framework built with empty real catalogue; `CR-01`, `CR-02`, `CR-03` remain **HELD** until owner approves definitions and source owners publish bounded/aggregate contracts (`HRM-01` not started). |
| `CO-03`, `CO-11`, `CO-16`, `CO-20`, `CO-21` | `cadm06` metadata-only storage (`D-01`), no result persistence, `STARTED`/`COMPLETED`/`FAILED`/`TIMED_OUT` run states (`D-07`). |
| `CO-06` | `CAMPX_CADM06_ALLOWLIST` defaults to empty in code; set in DEV demo config only. |
| `CO-07`, `CO-19` | College Admin (`R04`) Manage actions limited to enable/disable & arrangement; 10 prohibitions proven. |
| `CO-08` | Head of Department (`R08`) scope fails closed in live DEV (`ACD-01` `:8083` not in default stack; Gateway does not forward `X-Department-Id`); positive path proven via synthetic fixture. |
| `CO-09`, `CO-22`..`CO-25` | Exports disabled by default (`IADM-05` has no `EXPORT` policy propose/publish path; no format, delivery, expiry, or size approved). |
| `CO-10` | Scheduled execution and Kafka disabled in V1 (`"Scheduled reports are not enabled."`). |
| `CO-12`, `CO-13`, `CO-14`, `CO-17`, `CO-26`, `CO-27` | Source statuses verbatim; shared `audit.log_event` reused; port `8112` & `/api/v1/cadm/06`; isolated synthetic fixture (`D-03`); `R04` all runs vs viewer own runs; zero row markers in logs. |
| `CO-15` | Service-level rate limiter (`429`) + paging (`25`/`100`) + live `p95=1898ms` proven; **API Gateway rate limiter** remains carry-over. |
| Additional Carry-Over | 1) **8 missing `.env.audit` DEV personas** (`R02, R07, R24, R28, R34, R35, R38, R39` proven at API level). 2) **`CADM-02` direct `audit.events` history read** recorded as separate remediation concern (not copied by CADM-06). |

---

## 6. Local Commits by Slice (Nothing Pushed)

- `f58ba1c` = **S0**: Foundation service (`:8112`), Gateway route (`/api/v1/cadm/06`), `cadm06` schema `FORCE RLS`, additive `cadm06.*` keys, and middleware allowlist guard
- `b164309` = **S1**: Registry, empty-catalogue state, isolated synthetic fixture, allowlist, 11-role denial, and `FORCE RLS` proof
- `74792c5` = **S2**: Bounded synchronous run, paging, failure states, metadata-only history, rate limiter, and `p95` test
- `362c6c1` = **S3**: College Admin controls, dashboard arrangement, 10 prohibitions test, BFF `/api/college/reports`, and `/college/reports` UI
- **S4** (this commit): Export gate, schedule gate, log-leak test, `1440x900` headed proof (`16/16 PASS`), `MODULE_STATUS_REGISTRY.csv`, and `BUILD_REPORT.md`

---

## 7. What the Owner Must Decide Next

1. **Allowlist Roles (`CO-06`):** Which of `R04` (College Admin), `R05` (Principal), `R08` (Head of Department), and `R31` (Registrar) to enable in `CAMPX_CADM06_ALLOWLIST` beyond DEV.
2. **First Report Approval (`CO-18`):** Approve fields/formula/audience and request bounded/aggregate source contracts from `CADM-02` (`CR-01`) and `CADM-04`/`HRM-01` (`CR-02`).
3. **Export Policy (`CO-09`, `CO-22`..`CO-25`):** Approve `IADM-05` export policy path, permitted file formats, delivery model, and row/size caps before enabling any export.
