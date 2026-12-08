# CADM-09 Timetable Management — Reconciliation Report (63-Story List)

**Date:** 2026-12-08  
**Environment:** Development (`azulbaxszsqxymqmlwfe`) only — local commits only, not pushed.  
**Prior Build & Registry Commits:**
- Prior registry before-step commit: `72183f28` (`docs(registry): mark CADM-09 in progress and ACD-05 as alias before rebuild`)
- Prior build commit: `01b82fd3` (`feat(cadm-09): rebuild timetable-management-service with forced RLS, allowlist, HMAC, and repaired UI`)
- Prior registry after-step commit: `8b6d4673` (`docs(registry): update CADM-09 and ACD-05 final DEV build status`)

**Plain-Language Legend (Codes, Roles, Policies, Abbreviations):**
- `CADM-09`: Timetable Management module (`ACD-05` is its legacy registry alias; both refer to `services/academic-services/timetable-management-service` on port `8087`).
- `ACD-03`: Subject Management; `ACD-04`: Batch Management; `ACD-06`: Attendance Management (`attendance-service` `:8088`); `ACD-07`: Academic Calendar (`academic-calendar-service` `:8089`); `CADM-04`: Organization / Department scope service (`:8110`); `CADM-07`: Audit & Compliance (`:8113`); `CADM-08`: Integration & Data Sync (`:8114`); `FAC-01`: Faculty Service (empty placeholder).
- Roles: `R01` Platform Administrator (`PLATFORM_ADMIN`), `R04` College Administrator (`COLLEGE_ADMIN`), `R05` Principal (`PRINCIPAL`), `R07` Dean (`DEAN`), `R08` Head of Department (`HOD`), `R09` Program Coordinator (`PROGRAM_COORDINATOR`), `R10` Faculty (`FACULTY`), `R25` Student (`STUDENT`), `R26` Parent / Guardian (`PARENT`), `R28` Auditor (`AUDITOR`), `R31` Registrar (`REGISTRAR`).
- `RLS`: Row-Level Security (PostgreSQL database-enforced tenant and college isolation; `FORCE ROW LEVEL SECURITY` ensures even table owners cannot bypass policies).
- `HMAC`: Hash-based Message Authentication Code (`GatewayHmacVerifier` using `X-Gateway-Timestamp` and `X-Gateway-Signature` headers).
- `tsc`: TypeScript compiler check (`npx tsc --noEmit`).
- `HTTP 401`: Unauthorized (missing or invalid identity/signature); `HTTP 403`: Forbidden (authenticated role/permission denied); `HTTP 409`: Conflict (stale optimistic-locking `row_version` or idempotency payload mismatch); `HTTP 422`: Unprocessable Entity (bulk-add validation errors); `HTTP 429`: Too Many Requests (API Gateway rate limit exceeded).

---

## Executive Summary & Test Totals

| Check | Result | Scope / Notes |
|---|---|---|
| `timetable-management-service` unit & security suite (`mvn test -pl services/academic-services/timetable-management-service "-Dtest=!Live*"`) | **81 run, 0 failures, 0 errors, 0 skipped** | Includes new `US-057`, `US-058`, `US-063` tests in `Cadm09SecurityAndLifecycleTest` |
| `api-gateway` timetable & rate-limiter suite (`mvn test -pl api-gateway "-Dtest=TimetableGatewayRouteTest,GatewayTimetableIntegrationTest,GatewayRateLimiterTest"`) | **19 run, 0 failures, 0 errors, 0 skipped** | Verifies Gateway routing, `timetable-bulk` rate-limit group, and header forwarding |
| Frontend TypeScript check (`cd frontend; npx tsc --noEmit`) | **0 errors** (exit `0`) | Full frontend typecheck after all edits |
| IAM Permission Data (`iam.permissions`, `iam.role_permissions`) | **Unchanged** (`730` permissions; `301,127` role-permission rows) | Verified on DEV DB (`azulbaxszsqxymqmlwfe`); zero IAM mutations |

---

## Answers 1 to 11 (With Direct Evidence)

### 1. Story Classes (All 63 Stories)
Reconciled counts across `docs/user-stories/CADM09_USER_STORIES.csv` (`63` stories total):
- **Demo-verified:** `16` (`US-001`, `US-002`, `US-008`, `US-009`, `US-010`, `US-011`, `US-012`, `US-014`, `US-020`, `US-023`, `US-024`, `US-026`, `US-035`, `US-036`, `US-037`, `US-059`).
  - *Reclassification note:* `US-011` (Dean `R07`, Head of Department `R08`, and Program Coordinator `R09` parked) and `US-012` (Faculty `R10` sees neutral notice and no data) were counted as `HELD` in the earlier 56-story report, but both are runtime guards that were built and directly demonstrated in the headed Playwright run (`docs/cadm/cadm-09/evidence/headed/RESULTS.json`: `06_parked_denied.png`, `05_r10_faculty_neutral.png`, and `HTTP 403` API denials). They are reclassified to **Demo-verified**. `US-059` (Principal `R05` creates first draft from screen) is also **Demo-verified** (`02_r05_draft_created.png`).
- **API-ready:** `37` (`US-003`..`US-007`, `US-015`..`US-019`, `US-021`, `US-022`, `US-025`, `US-027`..`US-032`, `US-034`, `US-039`..`US-043`, `US-046`, `US-052`..`US-058`, `US-060`..`US-063`).
- **Partial:** `3` (`US-013` Dean `R07` persona evidence partial; `US-033` bulk cap `100` measured on DEV PostgreSQL and set as agent default pending owner confirmation; `US-038` calendar-day validity built while subject-period rules remain `HELD`).
- **HELD:** `7` (`US-044` Student read, `US-045` Parent read, `US-047` Faculty allocation and clash checks, `US-048` Room allocation and clash checks, `US-049` Head of Department scoped desk, `US-050` Substitutions, `US-051` Timetable import via CADM-08). Agree with the expected 7 `HELD` stories.

*(Full 63-row per-story table is in Section 2 below and in `docs/user-stories/CADM09_USER_STORIES.csv`.)*

---

### 2. Fixed-Tenant Default (`US-057`)
- **Gap found in reconciliation:** `TimetableController.java` still initialized `currentTenantId = "TENANT-001"` and `currentUserId = "admin-1"` and fell back to `"TENANT-001"` / `"admin-1"` when `X-Tenant-Id` or `X-User-Id` was missing (which remained active whenever `GatewayHmacVerifier` was in non-strict/unit mode or on the `X-API-Key` branch).
- **Fix applied:** `TimetableController.java` (`handle`) now initializes `currentTenantId = "UNAUTHENTICATED"` and `currentUserId = "UNKNOWN"`, and after operational health/metrics endpoints (`/actuator/health`, `/metrics`), refuses any missing/blank `X-Tenant-Id` or missing/blank `X-User-Id` (when `X-API-Key` is absent) with `HTTP 401` (`CADM09_MISSING_IDENTITY`).
- **Per-legacy-route test:** `Cadm09SecurityAndLifecycleTest.testMissingIdentityHeadersRefusedOnEveryLegacyRoute_US057` tests all `17` legacy routes (`GET /`, `POST /`, `PUT /{id}`, `DELETE /{id}`, `POST /{id}/entries`, `POST /{id}/entries/bulk`, `POST /{id}/validate`, `POST /{id}/publish`, `POST /{id}/clone`, `POST /{id}/ad-hoc-sessions`, `GET /my`, `GET /batch/{id}`, `GET /faculty/{id}`, `GET /room/{id}`, `GET /department/{id}`, `GET /export`, `POST /events`) with missing `X-Tenant-Id` and missing `X-User-Id`, asserting `HTTP 401` (`CADM09_MISSING_IDENTITY`) on every route.

---

### 3. Signed-Header Verification (`US-058`)
- **Verification:** `TimetableController.java` (`handle`) invokes `hmacVerifier.verify(exchange, method, fullPath, bodyBytes)` on every non-operational route before allowlist checking, rate limiting, idempotency lookup, or route dispatch. In DEV `scripts/dev/start_stack.ps1`, `-Dcampx.internal.auth.enabled=true` is passed on both initial launch and supervisor respawn.
- **Test evidence:** `Cadm09SecurityAndLifecycleTest.testHmacVerifierCalledAndRefusesBadOrMissingSignatureOnEveryRoute_US058` exercises both CADM-09 PostgreSQL routes (`/desk`, `/contexts`, `/period-templates`, `/drafts`, `/entries`, `/versions/{id}/validate`, `/versions/{id}/publish`, `/{id}/clone`) and legacy routes (`GET /`, `POST /`, `/{id}/publish`, `/my`, `/events`) against `PORT_HMAC_STRICT` (`GatewayHmacVerifier(true, ...)`), asserting `HTTP 401` on both missing signatures and invalid signatures.

---

### 4. Existing DEV Rows (`US-062`)
- **Before migration counts (from `CADM09_STEP0_REPORT.md`):** `1` published timetable (`a0000000-0000-0000-0000-000000000036`, `"Fall 2026 Class Timetable"`), `1` published version, `16` entry rows (`13` active, `3` soft-deleted), `0` conflict rows.
- **Migration mapping (`database/migrations/20261208100000_cadm09_foundation_schema_and_forced_rls.sql`):**
  - `acd.timetables` already carried `tenant_id = a0000000-0000-0000-0000-000000000001` and `college_id = a0000000-0000-0000-0000-000000000002` (`DEV_TEST_COLLEGE`).
  - `acd.timetable_versions.college_id` was backfilled by joining `acd.timetables` (`WHERE tv.timetable_id = t.id AND tv.tenant_id = t.tenant_id`).
  - `acd.timetable_entries.college_id` and `acd.timetable_conflicts.college_id` were backfilled by joining `acd.timetable_versions` (`WHERE te.timetable_version_id = tv.id AND te.tenant_id = tv.tenant_id`).
- **After migration DEV DB read-back (2026-12-08):**
  - `acd.timetables`: original `a0000000-0000-0000-0000-000000000036` (`PUBLISHED`, `deleted_at IS NULL`) preserved intact under `college_id = a0000000-0000-0000-0000-000000000002` (plus `2` synthetic test rows from the headed proof: `8989f53d-...` soft-deleted draft, `c349f61f-...` published restart-proof row).
  - `acd.timetable_versions`: `3` total (`1` original + `2` synthetic), `0` with `college_id IS NULL`.
  - `acd.timetable_entries`: `16` total (`13` active, `3` soft-deleted), `0` with `college_id IS NULL`, `16` with `period_slot_id IS NULL` (legacy entries preserve their existing `start_time`/`end_time`).
  - `acd.timetable_conflicts`: `0`.
  - **Result:** Zero rows lost, zero rows silently reassigned, and zero rows left inaccessible (`null_college = 0`).

---

### 5. Attendance Policy (`US-061`)
- **Policies on `acd.timetable_entries`:**
  1. `timetable_entries_acd06_attendance_select` (`PERMISSIVE FOR SELECT TO authenticated`): allows `SELECT` when `tenant_id = core.current_tenant_id()` AND `(iam.has_permission('acd08.view') OR iam.has_permission('acd08.write'))`.
  2. `timetable_entries_college_isolation` (`AS RESTRICTIVE FOR ALL TO authenticated`): requires `coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = '' OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'`.
  - Because `timetable_entries_college_isolation` is `AS RESTRICTIVE`, whenever `request.jwt.claims` carries a `college_id`, Attendance (`ACD-06`) is strictly limited to that college.
- **Cross-college negative test (DEV DB under `SET LOCAL ROLE authenticated`):**
  - Faculty user (`acd08.view` grant) with `college_id = a0000000-0000-0000-0000-000000000002`: reads **`13`** active `acd.timetable_entries`.
  - Same Faculty user with cross-college `college_id = bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb`: reads **`0`** `acd.timetable_entries`.
- **How Attendance reads data today:** `PostgresAttendanceRepository.java` (in `attendance-service` `:8088`, lines `85`, `191-195`, `804`) executes a direct PostgreSQL `LEFT JOIN acd.timetable_entries` (it does not call `CADM-09` over HTTP).
- **Exact condition for removing the policy later:** `timetable_entries_acd06_attendance_select` can be dropped only after `ACD-06` Attendance (`PostgresAttendanceRepository`) is migrated off direct SQL joins onto a published `CADM-09` HTTP read contract and verified by Attendance integration/headed tests.

---

### 6. Entry Times (`OD-27`, `OD-28`)
- **Why `start_time` and `end_time` are stored alongside `period_slot_id` and `day_of_week`:**
  1. **Backward compatibility with existing consumers:** `ACD-06` Attendance (`PostgresAttendanceRepository`) and legacy `/desk` & `/entries` queries read `start_time` and `end_time` directly from `acd.timetable_entries`, and the existing `16` DEV rows have `period_slot_id IS NULL`.
  2. **Overlap exclusion constraint:** PostgreSQL constraint `ex_tte_section` enforces non-overlapping `(tenant_id, timetable_version_id, section_id, day_of_week, int4range(epoch(start_time), epoch(end_time)))` directly at the database layer.
- **Copied from template at save time & drift prevention:**
  - In `PostgresCadm09Operations.bulkAddEntries` (lines `554-564`), when `periodSlotId` is provided, `start_time` and `end_time` are looked up from `acd.timetable_period_slots` for the caller's `(tenant_id, college_id)` and copied onto the `acd.timetable_entries` row.
  - When a period template is later edited (`PostgresCadm09Operations.updatePeriodTemplate`, lines `145-169`), `template_version` is incremented and old `acd.timetable_period_slots` rows are soft-deleted (`deleted_at = now()`) while new slot rows are inserted; existing draft/published `acd.timetable_entries` retain their copied `start_time`/`end_time` values, and `PUBLISHED`/`SUPERSEDED` versions are immutable (`TimetableImmutableException`), preventing silent drift.

---

### 7. Faculty (`R10`) Write Denial (`US-063`)
- **Gap found in reconciliation:**
  1. `FirstReleaseAllowlist.resolveEnforced()` previously returned `false` when `campx.cadm09.allowlist.enforced` and `CAMPX_CADM09_ALLOWLIST_ENFORCED` were unset, meaning `new FirstReleaseAllowlist()` with no settings allowed all roles instead of denying everyone.
  2. `UserSecurityContext.requireScheduleWrite` accepted `acd09.write.own`, which `FACULTY` (`R10`) still holds in DEV `iam.role_permissions`.
- **Fixes applied:**
  1. `FirstReleaseAllowlist.resolveEnforced()` now returns `true` by default when no property/env is set, so an unconfigured allowlist denies everyone.
  2. `TimetableController.handle()` now explicitly rejects `FACULTY` / `R10` on any non-`GET` method with `HTTP 403` (`ACD_TIMETABLE_FORBIDDEN`) regardless of allowlist membership.
  3. `UserSecurityContext.requireScheduleWrite` and `requirePublishPermission` now explicitly throw `TimetableForbiddenException` for `FACULTY` / `R10` even though `iam.role_permissions` still grants `FACULTY` `acd09.write.own`.
- **Test evidence:** `Cadm09SecurityAndLifecycleTest.testDefaultAllowlistDeniesEveryoneAndFacultyWritesDeniedInServiceCode_US063` verifies both that `new FirstReleaseAllowlist()` with no properties denies all roles (`PRINCIPAL`, `R05`, `COLLEGE_ADMIN`, `R04`, `FACULTY`, `R10`, `SUPER_ADMIN`) and that `FACULTY` and `R10` are denied (`403`) on all 9 write routes even when explicitly allowlisted.

---

### 8. Bulk Limit and Rate Group (`US-033`, `US-034`)
- **Measured synthetic timings on DEV PostgreSQL (`azulbaxszsqxymqmlwfe`, rolled back cleanly):** Executing the 3 bounded preload queries (`acd.course_sections`, `acd.subjects`, `acd.timetable_period_slots`) plus version insert and batch `acd.timetable_entries` insert in a single transaction:
  - `10` rows: **`228 ms`**
  - `50` rows: **`245 ms`**
  - `100` rows: **`272 ms`**
  - `150` rows: **`263 ms`**
  - `200` rows: **`308 ms`**
- **Conservative agent default:** `PostgresCadm09Operations.DEFAULT_MAX_BULK_ROWS = 100` (`272 ms` measured vs `10,000 ms` Gateway timeout — over `36x` headroom), recorded in `docs/reports/CADM09_BUILD_DEFAULTS.md` as an **agent default pending owner confirmation** (`US-033` classified `Partial` until owner confirms).
- **Gateway rate-limit group (`US-034`):** `GatewayRateLimiter.GROUP_TIMETABLE_BULK = "timetable-bulk"` registered in `DATA_MOVEMENT_GROUPS` (fail-closed) with default `10` requests/minute and burst `3`, matching `/api/v1/timetables/*/entries/bulk` and `/api/v1/academics/timetables/*/entries/bulk`; verified by `GatewayRateLimiterTest` (`15/15` passing).

---

### 9. Idempotency Keys (`US-030`)
- **Storage & scope:** Stored in PostgreSQL table `acd.timetable_idempotency_keys` (`FORCE ROW LEVEL SECURITY`) with unique index `uq_timetable_idempotency_scope` on `(tenant_id, college_id, endpoint_path, idempotency_key)`. `PostgresCadm09Operations.checkIdempotency` compares the SHA-256 `request_hash`; matching payloads replay the stored `response_body`, while mismatched payloads throw `IdempotencyConflictException` (`HTTP 409`).
- **Purge / expiry:** Nothing currently purges `acd.timetable_idempotency_keys` (no TTL or background cleanup job). No expiry was invented; retention duration remains a **carry-over decision pending owner confirmation** (`docs/reports/CADM09_BUILD_DEFAULTS.md`).

---

### 10. Security Findings Recorded (`docs/audits/rbac-implementation/FINDINGS_REGISTER_OPEN.md`)
- `FINDING-CADM09-01` (**RESOLVED**): Legacy timetable routes defaulted missing `X-Tenant-Id` and `X-User-Id` headers to `TENANT-001` and `admin-1` (`US-057`).
- `FINDING-CADM09-02` (**RESOLVED**): `GatewayHmacVerifier` existed in `timetable-management-service` but was never called (`US-058`).
- `FINDING-CADM09-03` (**MITIGATED IN SERVICE CODE / IAM DATA OPEN**): `FACULTY` (`R10`) still holds `acd09.write.own` in DEV `iam.role_permissions`; blocked in `FirstReleaseAllowlist`, `TimetableController`, and `UserSecurityContext` (`US-063`).
- `FINDING-CADM09-04` (**OPEN / MITIGATED BY RESTRICTIVE RLS**): `ACD-06` Attendance (`PostgresAttendanceRepository`) directly SQL-joins `acd.timetable_entries` (`US-061`).
- `FINDING-CADM09-05` (**OPEN / CARRY-OVER**): API Gateway does not forward `department_id` (`US-049` parked), and `acd.timetable_idempotency_keys` has no automatic retention purge (`US-030`).

---

### 11. Registry Comparison (`docs/MODULE_STATUS_REGISTRY.csv`)
- **Prior registry (`8b6d4673`) vs reconciled build:** Row `18` (`CADM-09`) and row `33` (`ACD-05`) previously reported `56` stories (`15 Demo-verified / 30 API-ready / 2 Partial / 9 HELD`) and `78/78` unit tests.
- **Corrective registry update:** Updated `docs/MODULE_STATUS_REGISTRY.csv` rows `18` and `33` (keeping the registry's own columns and status words `Built in DEV` / `Built in DEV (alias for CADM-09)`) to reflect the reconciled **63-story** counts (`16 Demo-verified / 37 API-ready / 3 Partial / 7 HELD`) and **`81/81`** unit/security test total, referencing `docs/reports/CADM09_RECONCILIATION_REPORT.md`.

---

## Per-Story Reconciliation Table (63 Stories)

| Story ID | Story Name | Reconciled Class | Evidence |
|---|---|---|---|
| `US-001` | One service identity for Timetable Management | **Demo-verified** | `docs/MODULE_STATUS_REGISTRY.csv` (`CADM-09` canonical, `ACD-05` alias); `:8087` headed proof |
| `US-002` | Timetable data survives a restart | **Demo-verified** | `RESULTS.json` restart proof (`c349f61f-773f-4d55-869b-62220fa7ff56`) + DEV DB read-back |
| `US-003` | College isolation enforced in the database | **API-ready** | `20261208100000_cadm09_foundation_schema_and_forced_rls.sql` (`FORCE RLS` on 7 tables) + live RLS check |
| `US-004` | Existing service, port and paths keep working | **API-ready** | `TimetableGatewayRouteTest`, `GatewayTimetableIntegrationTest` (`19/19`), `TimetableControllerIntegrationTest` (`81/81`) |
| `US-005` | Every current consumer is listed and regression-tested | **API-ready** | `CADM09_STEP0_REPORT.md` consumer inventory + Attendance RLS check (`13`/`0`) + Gateway/unit suites |
| `US-006` | OpenAPI contract for every timetable endpoint | **API-ready** | `services/academic-services/timetable-management-service/openapi.yaml` |
| `US-007` | Existing data inventoried, nothing migrated silently | **API-ready** | `CADM09_STEP0_REPORT.md` + DEV DB read-back (`1` timetable, `1` version, `16` entries, `legacy_faculty/room_label`) |
| `US-008` | Allowlist is empty by default | **Demo-verified** | `testEmptyAllowlistDeniesAllRoles_US008` + `testDefaultAllowlistDeniesEveryoneAndFacultyWritesDeniedInServiceCode_US063` |
| `US-009` | Principal (R05) manages and publishes | **Demo-verified** | `RESULTS.json` R05 Create Draft + `02_r05_draft_created.png` + `Cadm09SecurityAndLifecycleTest` |
| `US-010` | College Admin (R04) is view-only | **Demo-verified** | `RESULTS.json` R04 (`hasCreate=false`, `bffPost=403`) + `04_r04_view_only.png` + `testCollegeAdminIsViewOnlyOnAllChangingEndpoints_US010_US016` |
| `US-011` | Dean, HOD and Program Coordinator are parked | **Demo-verified** | `RESULTS.json` HOD/COORDINATOR `/access-denied` + `06_parked_denied.png` + `testParkedAndUnlistedRolesDeniedByAllowlist_US011_US013` |
| `US-012` | Faculty (R10) sees a neutral notice, no data | **Demo-verified** | `RESULTS.json` R10 neutral notice + `bffPost=403` + `05_r10_faculty_neutral.png` + `testFacultyNeutralNoticeAndWriteDenial_US012_US016` |
| `US-013` | Every other role is denied | **Partial** | `testParkedAndUnlistedRolesDeniedByAllowlist_US011_US013` + `RESULTS.json` API denial matrix (Dean `R07` persona partial) |
| `US-014` | College comes only from trusted context | **Demo-verified** | `GatewayHmacVerifier` + `UserSecurityContext.fromHeaders` + `testHmacVerifierAcceptsValidGatewaySignature_US014` |
| `US-015` | Publish is separate from edit | **API-ready** | `UserSecurityContext.requirePublishPermission` (`acd09.approve` only, rejects `adm09.*`) |
| `US-016` | Every changing endpoint checks role, college and scope | **API-ready** | `testCollegeAdminIsViewOnlyOnAllChangingEndpoints_US010_US016` + `PostgresCadm09Operations` `requireScheduleWrite` |
| `US-017` | Principal (R05) manages period and slot templates | **API-ready** | `PostgresCadm09Operations.listPeriodTemplates/createPeriodTemplate/updatePeriodTemplate` |
| `US-018` | Changing a period affects only future drafts | **API-ready** | `PostgresCadm09Operations.updatePeriodTemplate` (increments `template_version`; entries keep own `start_time`/`end_time`) |
| `US-019` | Working days and terms come from Academic Calendar (ACD-07) | **API-ready** | `PostgresCadm09Operations` ACD-07 effective-date & terms read integration |
| `US-020` | Context selector handles zero, one or many contexts | **Demo-verified** | `RESULTS.json` R05 `/college/timetable` context selector + `01_r05_desk.png` |
| `US-021` | Timetable list shows only authorised contexts | **API-ready** | `PostgresCadm09Operations.listAuthorizedContexts` (`tenant_id` + `college_id` + `FORCE RLS`) |
| `US-022` | Draft grid shows batch, subject, period and day | **API-ready** | `frontend/src/app/(dashboard)/college/timetable/timetable-grid.tsx` + `/desk` API |
| `US-023` | The screen is never blank | **Demo-verified** | `RESULTS.json` R05/R04/R10/HOD/Coordinator screens + `01..06_*.png` |
| `US-024` | Faculty and room 'not checked' notices | **Demo-verified** | `RESULTS.json` R05 not-checked notices + `01_r05_desk.png` |
| `US-025` | Version history | **API-ready** | `PostgresCadm09Operations.listVersions` + `/college/timetable` version history UI |
| `US-026` | Create a saved draft | **Demo-verified** | `RESULTS.json` R05 Create Draft + `02_r05_draft_created.png` + `PostgresCadm09Operations.createDraft` |
| `US-027` | Add, edit and remove entries | **API-ready** | `TimetableController` `/entries` POST/PUT/DELETE + `PostgresTimetableRepository` + `audit.events` |
| `US-028` | Delete a draft (drafts only) | **API-ready** | `PostgresCadm09Operations.deleteDraft` (rejects `PUBLISHED`/`SUPERSEDED`) |
| `US-029` | Stale edits are rejected | **API-ready** | `PostgresCadm09Operations` `row_version` optimistic locking -> `HTTP 409` `TimetableStaleVersionException` |
| `US-030` | Repeat-safe changes | **API-ready** | `PostgresCadm09Operations` `checkIdempotency`/`saveIdempotency` + `acd.timetable_idempotency_keys` |
| `US-031` | Entries use only authoritative batches and subjects | **API-ready** | `PostgresCadm09Operations.bulkAddEntries` preloads `acd.course_sections` (`ACD-04`) & `acd.subjects` (`ACD-03`) |
| `US-032` | Bulk-add is all-or-nothing | **API-ready** | `PostgresCadm09Operations.bulkAddEntries` single transaction + `HTTP 422` per-entry errors |
| `US-033` | Bulk limits are measured | **Partial** | `DEFAULT_MAX_BULK_ROWS = 100`; DEV PG timing `228–308 ms` for `10–200` rows vs `10,000 ms` Gateway timeout (pending owner confirm) |
| `US-034` | Gateway rate group for bulk-add | **API-ready** | `GatewayRateLimiter.GROUP_TIMETABLE_BULK` (`10/min`, burst `3`, fail-closed) + `GatewayRateLimiterTest` (`15/15`) |
| `US-035` | Batch or section overlap is detected | **Demo-verified** | `RESULTS.json` `BATCH_SECTION_OVERLAP` `PASSED` + `03_r05_validation.png` |
| `US-036` | Validation shows what ran and what did not | **Demo-verified** | `RESULTS.json` 5-state validation summary + `03_r05_validation.png` |
| `US-037` | Faculty and room checks always 'not checked' | **Demo-verified** | `RESULTS.json` Faculty & Room `not checked` + `01_r05_desk.png` + `03_r05_validation.png` |
| `US-038` | Subject-period rules and calendar-day validity | **Partial** | `ACD-07` calendar-day check built (`03_r05_validation.png`); subject-period rules `HELD` (no approved rule) |
| `US-039` | Publish a validated draft | **API-ready** | `PostgresCadm09Operations.publishVersion` (`confirm=true` + `acd09.approve`) + `RESULTS.json` restart proof publish |
| `US-040` | Republishing supersedes the old version | **API-ready** | `PostgresCadm09Operations.publishVersion` supersedes prior `PUBLISHED` version + `uq_timetable_versions_one_published` |
| `US-041` | Clone the effective version into a new draft | **API-ready** | `PostgresCadm09Operations.cloneToDraft` + `POST /{id}/clone` |
| `US-042` | No emergency edit of a published version | **API-ready** | `PostgresCadm09Operations` `TimetableImmutableException` on `PUBLISHED`/`SUPERSEDED` versions |
| `US-043` | Lifecycle events go to the shared audit store | **API-ready** | `PostgresCadm09Operations.writeAuditEvent` -> `audit.events` (no row payload copy) |
| `US-044` | Student sees current published timetable of own batch | **HELD** | Student module student-to-batch HTTP membership contract missing |
| `US-045` | Parent sees a linked student's timetable | **HELD** | Parent visibility rules & `R26` DEV persona absent |
| `US-046` | Drafts and superseded versions never reach students or parents | **API-ready** | `TimetableController` `/my` `STUDENT`-only + `MyTimetableSecurityTest` |
| `US-047` | Faculty allocation and clash checks | **HELD** | `FAC-01` (`faculty-service`) empty (`.gitkeep` only) |
| `US-048` | Room allocation, capacity and clash checks | **HELD** | No room-owning service (`core.rooms` `0` rows) |
| `US-049` | Department-scoped Head of Department desk | **HELD** | Gateway does not forward `department_id` |
| `US-050` | Substitutions | **HELD** | Requires `FAC-01` authoritative faculty source |
| `US-051` | Timetable import through Integration & Data Sync (CADM-08) | **HELD** | Requires `CADM-09` destination contract in `CADM-08` |
| `US-052` | No faculty, room or exam store is created here | **API-ready** | Code & schema scan: no faculty, room, or exam store created in `CADM-09` |
| `US-053` | Safe errors with a correlation reference | **API-ready** | `TimetableController` RFC 7807 `sendError` with `X-Trace-Id` + `StructuredLogEntry` without payloads |
| `US-054` | Test data is isolated and cleaned up safely | **API-ready** | `CADM09_TEST_SYNTHETIC_*` fixtures isolated; UI drafts deleted via `DELETE /drafts/{id}` |
| `US-055` | Conformance checklist and registry updated before and after | **API-ready** | `PLATFORM_ARCHITECTURE_BASELINE_CHECKLIST.md` + `docs/MODULE_STATUS_REGISTRY.csv` (`72183f28`, `8b6d4673`, reconciliation commit) |
| `US-056` | No Kafka, no second service, no parallel audit store | **API-ready** | Code scan: no Kafka, no second service, no parallel audit store |
| `US-057` | Missing or untrusted identity headers fail closed | **API-ready** | `TimetableController` refuses missing `X-Tenant-Id`/`X-User-Id` (`401`); `testMissingIdentityHeadersRefusedOnEveryLegacyRoute_US057` |
| `US-058` | The Gateway-signed identity is actually verified | **API-ready** | `TimetableController` calls `hmacVerifier.verify` on every non-operational route; `testHmacVerifierCalledAndRefusesBadOrMissingSignatureOnEveryRoute_US058` |
| `US-059` | Principal (R05) can create first timetable draft from screen | **Demo-verified** | `RESULTS.json` R05 Principal Create Draft via UI + `02_r05_draft_created.png` |
| `US-060` | Every lifecycle call is saved to the database | **API-ready** | `PostgresCadm09Operations` persists all lifecycle ops to PG + `RESULTS.json` restart proof |
| `US-061` | Attendance keeps working | **API-ready** | `timetable_entries_acd06_attendance_select` + `timetable_entries_college_isolation`; DEV RLS check `13` own / `0` cross-college |
| `US-062` | Existing DEV timetable rows preserved, not silently reassigned | **API-ready** | DEV DB read-back: `1` timetable (`a000...0036`), `1` version, `16` entries (`13` active, `3` soft-deleted) all mapped to `a000...0002` |
| `US-063` | Faculty's existing own-write grant is blocked | **API-ready** | `FirstReleaseAllowlist` default `enforced=true` + Controller & `UserSecurityContext` deny `FACULTY`/`R10` writes; `testDefaultAllowlistDeniesEveryoneAndFacultyWritesDeniedInServiceCode_US063` |
