# CADM-09 Timetable Management — Faculty "My Timetable" & Permission Cleanup Report

**Date:** 2026-12-08  
**Environment:** Development (`azulbaxszsqxymqmlwfe`) only — local commits only, not pushed.  
**Registry Before-Step Commit:** `b0a54816` (`docs(registry): mark CADM-09 Faculty read view and permission cleanup starting`)  
**Prior Commits:** `01b82fd3` (build), `3729a8f1` (reconciliation & `US-057`/`US-058`/`US-063` fixes), `72183f28` / `8b6d4673` / `96bb4bcd` (registry).

**Plain-Language Legend:**
- `CADM-09`: Timetable Management (`ACD-05` is its legacy registry alias; `services/academic-services/timetable-management-service` on port `8087`).
- Roles: `R04` College Administrator (`COLLEGE_ADMIN`), `R05` Principal (`PRINCIPAL`), `R08` Head of Department (`HOD`), `R09` Program Coordinator (`PROGRAM_COORDINATOR`), `R10` Faculty (`FACULTY`).
- Permission keys: `acd09.view` / `acd09.view.own` (view timetable / own timetable), `acd09.write.own` (write own timetable entries — removed from `FACULTY` in DEV).
- `RLS`: Row-Level Security (`FORCE ROW LEVEL SECURITY` in PostgreSQL); `OpenAPI`: REST API specification (`openapi.yaml`); `tsc`: TypeScript compiler check (`npx tsc --noEmit`).

---

## 1. Step B Read-Only Reconfirmation

1. **How entries record a faculty (`acd.timetable_entries`):**
   - `acd.timetable_entries` has `employee_id` (`uuid`, nullable, foreign key to `hrm.employees(id)`) and `legacy_faculty_label` (`text`, nullable).
   - All `16` existing DEV rows have `employee_id` populated (`a0000000-0000-0000-0000-000000000091` and `c08a0000-0000-4000-8000-000000000082`); `0` rows have `legacy_faculty_label`.
   - `iam.user_profiles.id` (the trusted `X-User-Id` from Gateway) links via `person_id` to `hrm.employees.person_id` (`hrm.employees.id` = `employee_id`).
   - Who can set it today: `POST /entries` and `PUT /entries/{slotId}` accept optional `facultyId` (`employee_id`) from authorized writers (`R05` Principal in V1).
2. **Existing `/my` and `/faculty/timetable`:**
   - `GET /api/v1/academics/timetables/my` in `TimetableController` is restricted to `STUDENT` (`R25`) only and reads in-memory snapshots.
   - `frontend/src/app/(dashboard)/faculty/timetable/page.tsx` previously rendered a static card: `"Faculty timetable view is not available in this release"`.
3. **Dependencies on `acd09.write.own`:**
   - Codebase scan (`services/**/*.java`, `frontend/src/**`, `api-gateway/**/*.java`, `database/**/*.sql`): **0** references outside `UserSecurityContext.requireScheduleWrite` (line `136`), where `FACULTY` / `R10` is already explicitly blocked in code.
   - PostgreSQL `pg_policies` and `pg_proc`: **0** policies or functions reference `acd09.write.own`.
   - Nothing depends on `acd09.write.own` for `FACULTY` (`R10`).
4. **Faculty (`R10`) view permissions:**
   - `FACULTY` holds `acd09.view` and `acd09.view.own` in both `iam.role_permissions` and `iam.role_template_permissions`. `UserSecurityContext.requireScheduleView` accepts both keys, which is sufficient for a read-only own-timetable view.
5. **Verified read contract for college Faculty (`R10`) list:**
   - **None verified / running:** `CADM-04` (`cadm-04-directory-service`) exposes `GET /api/v1/cadm/04/faculty` (`DIRECTORY_VIEW` held by `R05`), but `Cadm04DomainService.searchFaculty` delegates to `HrmSourceAdapter`, which reports `HELD_NOT_RUNNING` because `FAC-01` (`faculty-service`) is an empty placeholder. `CADM-02` (`cadm-02-user-management-service`) `GET /api/v1/cadm/02/users` does not filter by `FACULTY` (`R10`) role or return `employeeId`.
   - Per Step C rules, the Principal (`R05`) **assignment picker (`US-066`) is recorded as `HELD`** with the missing contract named (`CADM-04` `GET /api/v1/cadm/04/faculty` backed by `FAC-01`/HRM).

---

## 2. Changes Made (Step C)

1. **DEV Permission Cleanup (`US-068`):**
   - Migration: `database/migrations/20261208110000_cadm09_remove_faculty_write_own.sql`
   - Rollback: `database/migrations/20261208110000_rollback__cadm09_remove_faculty_write_own.sql`
   - Removed `acd09.write.own` from `FACULTY` in `iam.role_template_permissions` (`2,372 -> 2,371`) and `iam.role_permissions` (`301,127 -> 301,000`), while keeping `acd09.view` and `acd09.view.own`.

   | Table / Scope | Before Count | Before SHA-256 | After Count | After SHA-256 | Result |
   |---|---|---|---|---|---|
   | `iam.permissions` | `730` | `3826567e088785afb9de2bbb719601ea3d9ffd75d688665efdd1717c36df696d` | `730` | `3826567e088785afb9de2bbb719601ea3d9ffd75d688665efdd1717c36df696d` | **IDENTICAL** |
   | `iam.role_permissions` (full) | `301127` | `8772da4d8fb9e582af98be4e8fb36607987951906617f2f37e9b094ac4171e2c` | `301000` | `ccf6e1ca5651b0122d02849aef92b3b334ae4fbb7809a176fc875875a3cb264d` | `-127` `FACULTY` `acd09.write.own` |
   | `iam.role_permissions` (excl. `FACULTY` + `acd09.write.own`) | `301000` | `ccf6e1ca5651b0122d02849aef92b3b334ae4fbb7809a176fc875875a3cb264d` | `301000` | `ccf6e1ca5651b0122d02849aef92b3b334ae4fbb7809a176fc875875a3cb264d` | **IDENTICAL** |
   | `iam.role_template_permissions` (full) | `2372` | `6c4f8c3baac5590905bbb2c62eb8aa88b42b4f29752bf2d0dc0c73339c482c43` | `2371` | `d47f3fdfdc0803a70c60223115fd6137e6d82373f03a54afb223c0df96d02c32` | `-1` `FACULTY` `acd09.write.own` |
   | `iam.role_template_permissions` (excl. `FACULTY` + `acd09.write.own`) | `2371` | `d47f3fdfdc0803a70c60223115fd6137e6d82373f03a54afb223c0df96d02c32` | `2371` | `d47f3fdfdc0803a70c60223115fd6137e6d82373f03a54afb223c0df96d02c32` | **IDENTICAL** |

2. **Backend Read-Only `GET /faculty/my` (`US-064`, `US-065`):**
   - Added `PostgresCadm09Operations.getFacultyMyTimetable(UserSecurityContext ctx)`: resolves `employee_id` strictly from trusted `X-User-Id` (`iam.user_profiles.id` -> `hrm.employees.person_id`, never client params or free-text labels), queries only `PUBLISHED` timetables and versions under `SET LOCAL ROLE authenticated` + `FORCE ROW LEVEL SECURITY` + college isolation.
   - Wired `GET /faculty/my` in `TimetableController` (also denying `FACULTY`/`R10` on `/faculty/{otherId}` when allowlist is enforced) and documented `/faculty/my` in `services/academic-services/timetable-management-service/openapi.yaml`.
3. **Frontend `/faculty/timetable` (`US-064`, `US-067`):**
   - Repaired `frontend/src/app/(dashboard)/faculty/timetable/page.tsx` to call `GET /api/v1/academics/timetables/faculty/my` via `fetchFromGateway`, rendering a read-only weekly grid (`ASSIGNED`), empty state (`"No classes are assigned to you in the published timetable."`), unavailable state (`"Your timetable is not available yet because faculty assignments are not recorded for this college."`), access denied, service unavailable, and the required availability notice: `"Assignments are shown as recorded in the timetable. They are not checked against faculty availability."`.

---

## 3. Verification & Test Totals

| Check | Result | Notes |
|---|---|---|
| `timetable-management-service` unit & security suite (`-Dtest=!Live*`) | **81 run, 0 failures, 0 errors, 0 skipped** | Run before & after permission patch; verifies `GET /faculty/my` (`200`), `/faculty/{otherId}` (`403`), and all Faculty write/publish/clone/delete denials (`403`) |
| `api-gateway` timetable & rate-limiter suite (`TimetableGatewayRouteTest,GatewayTimetableIntegrationTest,GatewayRateLimiterTest`) | **19 run, 0 failures, 0 errors, 0 skipped** | Verifies Gateway routing and `timetable-bulk` rate limiter |
| Frontend TypeScript (`cd frontend; npx tsc --noEmit`) | **0 errors** | Verified after `/faculty/timetable` repair |
| DEV DB Live RLS Isolation Check (`SET LOCAL ROLE authenticated`) | **PASS** | Faculty A (`faculty.campx@gmail.com`, `empId=a000...0091`): **`12`** published entries; Faculty B (`faculty.a1@demo.campxsync.test`, `empId=a000...0095`): **`0`** entries; Cross-college (`bbbb...bbbb`): **`0`** entries |

---

## 4. Amended & Added Stories (68 Total: 15 Demo-verified, 42 API-ready, 3 Partial, 8 HELD)

| Story ID | Story Name | Class | Evidence |
|---|---|---|---|
| `US-012` (amended) | Faculty (R10) sees own published timetable, never writes | **API-ready** | `/faculty/my` + `/faculty/timetable` + DEV DB RLS proof (`12` / `0` / `0`) |
| `US-063` (amended) | Faculty's existing own-write grant is blocked and removed | **API-ready** | Code guards + DEV migration `20261208110000_cadm09_remove_faculty_write_own.sql` |
| `US-064` | Faculty (R10) sees their own published timetable | **API-ready** | `PostgresCadm09Operations.getFacultyMyTimetable` + `/faculty/timetable` |
| `US-065` | Faculty can never write, publish, see drafts or see another faculty member's classes | **API-ready** | `Cadm09SecurityAndLifecycleTest` + DEV DB RLS proof |
| `US-066` | Principal (R05) assigns a faculty member to an entry | **HELD** | Missing verified contract: `CADM-04` `/faculty` is `HELD_NOT_RUNNING` pending `FAC-01` |
| `US-067` | Faculty gets truthful states with no blank page | **API-ready** | `/faculty/timetable` (`ASSIGNED`/`EMPTY`/`UNAVAILABLE`/`accessDenied`/`serviceUnavailable`) + `tsc` `0` |
| `US-068` | Faculty's write-own permission is removed with hash proof | **API-ready** | `20261208110000_cadm09_remove_faculty_write_own.sql` + rollback + SHA-256 hash table |

---

## 5. Findings Register Housekeeping & Carry-Over

- Updated `docs/audits/rbac-implementation/FINDINGS_REGISTER_OPEN.md` (`Last Updated: 2026-12-08`):
  - `FINDING-CADM09-01`, `02` marked **Fixed in DEV, accepted by owner**.
  - `FINDING-CADM09-03` marked **RESOLVED in DEV**.
  - `FINDING-CADM09-05` split into `FINDING-CADM09-05A` (Gateway `department_id` forwarding — **MEDIUM**) and `FINDING-CADM09-05B` (idempotency retention purge — **LOW**).
  - `FINDING-ACD01-BULK-02` updated (`acd01-bulk` rate limiter verified per `GATEWAY_RATE_LIMITER_REPORT.md`).
  - `FINDING-ACD01-BULK-03` updated (Principal `R05` is `CADM-08` course-import operator; `R04` not granted course write).
  - `FINDING-IADM-SEC-02` checked (`timetable-management-service` and `attendance-service` have `0` `getHttpContext`/`setAttribute` calls; other controllers left unchanged).
- **Carry-over items:**
  1. `US-066` Principal faculty assignment picker (`HELD` until `CADM-04` `/faculty` / `FAC-01` is running).
  2. Headed `1440x900` Playwright run for the updated `/faculty/timetable` grid when the full DEV stack (`:3000` / `:8080` / `:8087`) is started (`check_stack.ps1` showed stack stopped during this pass).
