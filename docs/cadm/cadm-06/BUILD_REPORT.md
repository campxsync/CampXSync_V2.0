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

| Story ID | Plain-Language Title | Status | Reconciled Status | Exact Evidence (Headed Step or Named Test) |
|---|---|---|---|---|
| `US-001` | Step 0 read-only inspection report | `Demo-verified` | `API-ready` | Downgraded (no headed step): `docs/cadm/cadm-06/STEP0_REPORT.md` |
| `US-002` | Assess source contracts for CR-01, CR-02, CR-03 | `Demo-verified` | `API-ready` | Downgraded (no headed step): `docs/cadm/cadm-06/STEP0_REPORT.md` §5–6 |
| `US-003` | Reporting service skeleton, startup and health | `API-ready` | `API-ready` | `cadm-06-reporting-service` (`:8112`), `GatewayConfig.java`, `start_stack.ps1` |
| `US-004` | Additive permission keys and route allowlist guard | `API-ready` | `API-ready` | `S0_MIGRATION_AND_HASH_PROOF.md`, `middleware.ts`, `Cadm06FoundationTest` |
| `US-005` | Trusted request context (college, actor, department) | `API-ready` | `API-ready` | `Cadm06FoundationTest.trustedScopeRejectsClientWideningAndMissingClaims` |
| `US-006` | Metadata-only storage for college settings and run history | `API-ready` | `API-ready` | `20261204200000_cadm06_foundation_keys_and_schema.sql`, `FORCE RLS` proof |
| `US-007` | Shared audit wiring | `API-ready` | `API-ready` | `Cadm06FoundationTest.auditFailsClosedWhenUnavailable`, live `audit.events` read-back |
| `US-008` | Approved report definition registry (ships empty) | `API-ready` | `API-ready` | `Cadm06S1RegistryAndScopeTest.realRegistryShipsEmptyAndRefusesIncompleteDefinitions` |
| `US-009` | See the real empty catalogue message | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `03_empty_catalogue` (`02_r04_empty_dashboard.png`) |
| `US-010` | Test-only synthetic report and stub source, fully isolated | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `05_synthetic_banner` + `Cadm06S1RegistryAndScopeTest.syntheticFixtureIsolatedFromRealCatalogueAndRefusesProd` |
| `US-011` | Empty allowlist denies everyone | `Demo-verified` | `API-ready` | Downgraded (no headed step): `Cadm06S1RegistryAndScopeTest.emptyAllowlistDeniesAllFourEligibleRolesAndEmptyCatalogueMessageReturned` |
| `US-012` | Only eligible roles get in; all others are denied | `Partial` | `Partial` | Headed: `01_r03_denied`, `02_r10_denied`, `03_empty_catalogue`, `14_r05_viewer_and_own_history`, `15_r08_hod_withheld_live`, `16_r31_registrar_desk`; API test: `Cadm06S1RegistryAndScopeTest.allElevenIneligibleRolesAreDenied` (8 missing `.env.audit` personas) |
| `US-013` | College scope fails closed and cannot be widened | `API-ready` | `API-ready` | `Cadm06FoundationTest.trustedScopeRejectsClientWideningAndMissingClaims`, live `FORCE RLS` proof (`collegeB=0` rows) |
| `US-014` | Department report only when source proves department scope | `Demo-verified` | `Demo-verified` | Headed: `15_r08_hod_withheld_live` (`08_r08_hod_withheld.png`); API test: `Cadm06S2RunHistoryAndPerfTest.synchronousRunPagingStatesAndHistoryVisibility` |
| `US-015` | Find reports through Available Reports and dashboard cards | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `14_r05_viewer_and_own_history` (`07_r05_principal.png`) |
| `US-016` | Parameters validated against the definition | `API-ready` | `API-ready` | `Cadm06S1RegistryAndScopeTest.parameterValidatorRejectsUnknownMalformedOutOfRangeAndInjection` |
| `US-017` | Run an approved report (bounded synchronous) | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `06_synthetic_success_run` (`04_synthetic_success.png`) |
| `US-018` | Timeout and size bound, no silent background | `API-ready` | `API-ready` | `Cadm06S2RunHistoryAndPerfTest.synchronousRunPagingStatesAndHistoryVisibility` (`TIMED_OUT`, `100` cap) |
| `US-019` | Results screen with paging (25 default, 100 max) | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `06_synthetic_success_run` + `Cadm06S2RunHistoryAndPerfTest` |
| `US-020` | No-data state | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `07_synthetic_no_data` |
| `US-021` | Source unavailable state | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `08_synthetic_unavailable` |
| `US-022` | Partial result only when the source says so | `API-ready` | `API-ready` | `Cadm06S2RunHistoryAndPerfTest.synchronousRunPagingStatesAndHistoryVisibility` (`PARTIAL_SOURCE_DATA`) |
| `US-023` | Clear message when a run fails (no retry button) | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `08_synthetic_unavailable` + `Cadm06SafeErrors.java` |
| `US-024` | Run history record is metadata only | `API-ready` | `API-ready` | `cadm06.report_run_history` schema (`D-01`), `PostgresCadm06Repository.java` |
| `US-025` | College Admin sees all college run history | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `12_r04_history_all` (`06_r04_history.png`) |
| `US-026` | Viewers see only their own run history | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `14_r05_viewer_and_own_history` + `Cadm06S2RunHistoryAndPerfTest` |
| `US-027` | Read-only and no direct database access to other domains | `API-ready` | `API-ready` | `PostgresCadm06Repository.java` (`cadm06.*` only) |
| `US-028` | Service rate limit, page caps and measured list speed | `Partial` | `Partial` | `Cadm06S2RunHistoryAndPerfTest.serviceRateLimitAndMeasuredP95For25Results` (`429`, unit `29ms`); `RESULTS.json` `13_live_p95_25_rows` (`1898ms`); warm `p95=895ms` (Gateway limiter carry-over) |
| `US-029` | Enable or disable a published report for my college | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `09_r04_enable_toggle` |
| `US-030` | Cannot enable what the owner has not published | `Demo-verified` | `API-ready` | Downgraded (no headed step): `Cadm06S3ControlsAndProhibitionsTest.enableDisableDefaultsDisabledAndRefusesOwnerDisabled` |
| `US-031` | Arrange dashboard cards and restore default | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `04_r04_catalogue_and_arrangement` |
| `US-032` | View report availability and configuration | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `04_r04_catalogue_and_arrangement` (`03_r04_catalogue.png`) |
| `US-033` | College reporting dashboard | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `03_empty_catalogue` (`02_r04_empty_dashboard.png`) |
| `US-034` | College Admin manage limits enforced on the server (10 prohibitions) | `API-ready` | `API-ready` | `Cadm06S3ControlsAndProhibitionsTest.tenCollegeAdminProhibitionsReturnNotFoundOrDenied` |
| `US-035` | Report detail and approved parameters | `Demo-verified` | `API-ready` | Downgraded (no headed step): `GET /api/v1/cadm/06/reports/{code}` & `/synthetic/definition` |
| `US-036` | HELD: College User Account Register (`CR-01`) | `HELD` | `HELD` | Blocked in Step 0 (`STEP0_REPORT.md` §6) |
| `US-037` | HELD: Student & Faculty Directory Summary (`CR-02`) | `HELD` | `HELD` | Blocked in Step 0 (`STEP0_REPORT.md` §6) |
| `US-038` | HELD (optional): User Administration Activity Summary (`CR-03`) | `HELD` | `HELD` | Blocked in Step 0 (`STEP0_REPORT.md` §6) |
| `US-039` | Export gate: denied unless every check passes | `API-ready` | `API-ready` | `Cadm06S4ExportScheduleAndLogTest.exportGateAlwaysDeniesRealAndDefaultSynthetic` |
| `US-040` | Export Review screen shows a controlled denial | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `10_export_denial` (`05_export_denial.png`) |
| `US-041` | Audit of privileged actions and denials | `Demo-verified` | `API-ready` | Downgraded (no headed step): `DurableAuditWriter.java` + live `audit.events` read-back |
| `US-042` | Scheduled Reports shows Not enabled | `Demo-verified` | `Demo-verified` | `RESULTS.json` step `11_schedule_not_enabled` (`Cadm06S4ExportScheduleAndLogTest.schedulesDisabledAndRefused`) |
| `US-043` | No report data in logs | `API-ready` | `API-ready` | `Cadm06S4ExportScheduleAndLogTest.noSyntheticRowMarkersAppearInLogsOrErrors` + `0` markers in `cadm-06.log` |
| `US-044` | Headed demo film and evidence pack | `Demo-verified` | `Demo-verified` | `docs/cadm/cadm-06/evidence/headed/RESULTS.json` (16/16 PASS, `.webm` + 9 PNGs) |
| `US-045` | Build defaults, status report and carry-over list | `Demo-verified` | `API-ready` | Downgraded (no headed step): `BUILD_DEFAULTS.md` & `BUILD_REPORT.md` |

**Reconciled Totals (45 stories):** **18 `Demo-verified`**, **22 `API-ready`**, **2 `Partial`** (`US-012`, `US-028`), **3 `HELD`** (`US-036`, `US-037`, `US-038`). *(Note: original summary line wrote `27 Demo-verified` by mistake; the original table had 25 `Demo-verified`, of which 7 without headed steps were downgraded to `API-ready` in the `Reconciled Status` column.)*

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

---

## 8. Reconciliation Verification Proofs (Checks `a`–`g` & Cold vs Warm `p95`)

| Check | Direct Proof |
|---|---|
| **(a) Fixture absent with profile OFF & refused in production** | `mvn test -pl services/administration-services/cadm-06-reporting-service "-Dtest=Cadm06S1RegistryAndScopeTest#syntheticFixtureIsolatedFromRealCatalogueAndRefusesProd"` → **1/1 PASS** (`GET /available` excludes `CADM06_TEST_SYNTHETIC_REPORT`; `campx.env=production` throws `CADM06_FIXTURE_FORBIDDEN_IN_PROD`). |
| **(b) `cadm06.report_run_history` metadata-only** | `information_schema.tables` in schema `cadm06`: `["college_report_settings", "report_run_history"]` (zero result tables). `report_run_history` has 17 metadata columns (`id`, `tenant_id`, `college_id`, `department_id`, `report_code`, `definition_version`, `actor_user_id`, `actor_role`, `scope_type`, `run_state`, `source_status`, `row_count`, `duration_ms`, `correlation_id`, `error_code`, `started_at`, `completed_at`). Live sample row (26 runs total): `id=ee94f3b9-483e-4d63-9712-6222efcc1e94`, `report_code=CADM06_TEST_SYNTHETIC_REPORT`, `actor_role=R04`, `scope_type=COLLEGE`, `run_state=COMPLETED`, `source_status=SYNTH_ACTIVE`, `row_count=30`, `duration_ms=136`. |
| **(c) Live shared-audit rows read back** | `audit.events` read-back: Run = `6227242e-4a31-4757-9d80-c755a64d5222` (`CADM06_REPORT_RUN`, `SUCCESS`); Enable/disable = `031a3fdf-dc0d-4b22-b9a0-38122b843000` (`CADM06_SETTINGS_UPDATED`, `SUCCESS`, `enabled=true`); Denial = `dc184f3c-b88b-4556-b4dd-5f8a627a1653` (`CADM06_EXPORT_DENIED`, `DENIED`, `reason=export_disabled_v1`). |
| **(d) Zero synthetic markers in logs** | `Select-String -Path "docs/cadm/cadm-06/evidence/headed/logs/cadm-06.log", "docs/cadm/cadm-06/evidence/headed/logs/cadm-06.err" -Pattern "SYNTH_MARKER_CADM06_ROW_"` → **`MATCH_COUNT=0`**; `Cadm06S4ExportScheduleAndLogTest.noSyntheticRowMarkersAppearInLogsOrErrors` → **PASS**. |
| **(e) BFF & service ignore/deny client-supplied `collegeId` / `departmentId`** | Gateway `GET /api/v1/cadm/06/overview?collegeId=b0000000-...0099` as `R04` → **`403 CADM06_SCOPE_VIOLATION`** (`"Cross-college access is not permitted."`); BFF `POST /api/college/reports` (`action=synthetic-run`, `departmentId=b0000000-...0099`) as `R08` → **`400 CADM06_INVALID_PARAMETER`** (`"Unknown parameter: departmentId"`). |
| **(f) Eleven-role denial matrix** | Headed browser (`RESULTS.json`): `01_r03_denied` (`R03` Institution Admin), `02_r10_denied` (`R10` Faculty). API test (`Cadm06S1RegistryAndScopeTest.allElevenIneligibleRolesAreDenied`): all 11 roles (`R01, R02, R03, R07, R10, R24, R28, R34, R35, R38, R39`) return **`403 CADM06_ROLE_NOT_ALLOWLISTED`**. |
| **(g) HOD (`R08`) department denial on synthetic fixture** | `Cadm06S2RunHistoryAndPerfTest.synchronousRunPagingStatesAndHistoryVisibility` → **1/1 PASS** (`X-Test-Department-Id` != `?departmentId=` returns **`403 CADM06_DEPARTMENT_SCOPE_DENIED`**). |
| **Cold vs Warm 25-row `p95` (BFF → Gateway → CADM-06 → Supabase DEV)** | **Cold (1st run):** `1096ms`. **Warm (3 runs):** `879ms, 844ms, 895ms` → **Warm `p95 = 895ms`** (well under `2000ms` target). |
