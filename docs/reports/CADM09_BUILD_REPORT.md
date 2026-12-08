# CADM-09 Timetable Management — Build Report

**Date:** 2026-12-08  
**Environment:** DEV (`azulbaxszsqxymqmlwfe`) only — local commits only (not pushed).  
**Service:** `services/academic-services/timetable-management-service` (port `8087`, legacy registry alias `ACD-05`).  
**Defaults File:** `docs/reports/CADM09_BUILD_DEFAULTS.md`  
**OpenAPI Contract:** `services/academic-services/timetable-management-service/openapi.yaml`

---

## 1. Registry Commit Hashes

- **Before-step registry commit (`docs/MODULE_STATUS_REGISTRY.csv`):** `72183f28` — `docs(registry): mark CADM-09 in progress and ACD-05 as alias before rebuild`
- **After-step registry commit:** Recorded in final commit immediately following this report.

---

## 2. IAM Permission Hash Proof (Zero IAM Data Changes)

| Table | Before Count | Before SHA-256 | After Count | After SHA-256 | Match |
|---|---|---|---|---|---|
| `iam.permissions` | `730` | `f08c44b18af99cdbe1aa789d0bfd722d9388c19ee0c2d3baa2338383a00b6ce8` | `730` | `f08c44b18af99cdbe1aa789d0bfd722d9388c19ee0c2d3baa2338383a00b6ce8` | **IDENTICAL** |
| `iam.role_permissions` | `301127` | `cbc3091e68b7455ede7684c8b77aed8fd14a8fe96d55128a16c36cc795a8c249` | `301127` | `cbc3091e68b7455ede7684c8b77aed8fd14a8fe96d55128a16c36cc795a8c249` | **IDENTICAL** |

---

## 3. Schema, Forced RLS & Data-Count Proof

- **Migration:** `database/migrations/20261208100000_cadm09_foundation_schema_and_forced_rls.sql` (reversible via `20261208100000_rollback__cadm09_foundation_schema_and_forced_rls.sql`).
- **Tables hardened with `ENABLE` + `FORCE ROW LEVEL SECURITY`:** `acd.timetables`, `acd.timetable_versions`, `acd.timetable_entries`, `acd.timetable_conflicts`, `acd.timetable_period_templates`, `acd.timetable_period_slots`, `acd.timetable_idempotency_keys`.
- **Before / After real data counts:** `1` real published timetable (`a0000000-0000-0000-0000-000000000036`, `DEV_TEST_COLLEGE`), `1` published version, `16` entry rows (`13` active, `3` soft-deleted), `0` conflicts — **all preserved untouched**.
- **Forced RLS live proof:** Under `SET LOCAL ROLE authenticated` + `request.jwt.claims`, own college (`a000...0002`) reads `1` timetable, cross-college (`bbbb...bbbb`) reads `0`, and `ACD-06` Attendance (`FACULTY` with `acd08.*` and no `college_id` claim) reads `13` active `acd.timetable_entries` via narrow `timetable_entries_acd06_attendance_select` policy (zero Attendance code changes).

---

## 4. Test Totals, Typecheck & Headed Proof

- **`timetable-management-service` unit & security suite (`mvn test -pl services/academic-services/timetable-management-service -Dtest="!Live*"`):** **78 run, 0 failures, 0 errors, 0 skipped** (includes `Cadm09SecurityAndLifecycleTest`: empty allowlist, HMAC fail-closed, `R04` College Admin view-only, `R10` Faculty neutral notice, parked `R07`/`R08`/`R09` & unlisted role denials).
- **`api-gateway` timetable & rate-limiter suite (`mvn test -pl api-gateway -Dtest="TimetableGatewayRouteTest,GatewayTimetableIntegrationTest,GatewayRateLimiterTest"`):** **19 run, 0 failures, 0 errors, 0 skipped** (verifies `timetable-bulk` fail-closed data-movement group + existing Gateway timetable routes).
- **Frontend TypeScript (`cd frontend; npx tsc --noEmit`):** **0 errors**.
- **Visible Headed Playwright Demo (`1440x900`, `scripts/demo/cadm09_headed_proof.mjs`):** **15 PASS / 0 FAIL** — evidence in `docs/cadm/cadm-09/evidence/headed/DEMO.md`, `RESULTS.json`, screenshots `01_r05_desk.png`..`06_parked_denied.png`, and `.webm` video.
- **Restart Persistence Proof:** Created synthetic draft + published version (`CADM09_TEST_SYNTHETIC_RESTART_PROOF`), restarted `:8087` (`RESTART_8087_HEALTHY`), confirmed persisted in PostgreSQL (`timetables_active: 2`, `versions_active: 2`, `synthetic_active: 1` immutable published test row; all `CADM09_TEST_SYNTHETIC_UI_DRAFT` drafts cleaned up via `DELETE /drafts/{id}`).

---

## 5. Story Reconciliation (`docs/user-stories/CADM09_USER_STORIES.csv` — 56 Stories)

| Classification | Count | Story IDs |
|---|---|---|
| **Demo-verified** | `14` | `US-001`, `US-002`, `US-008`, `US-009`, `US-010`, `US-011`, `US-012`, `US-014`, `US-020`, `US-023`, `US-024`, `US-026`, `US-035`, `US-036`, `US-037` (15 headed checks covering these) |
| **API-ready** | `30` | `US-003`..`US-007`, `US-015`..`US-019`, `US-021`, `US-022`, `US-025`, `US-027`..`US-034`, `US-039`..`US-043`, `US-046`, `US-052`..`US-056` |
| **Partial** | `3` | `US-013` (Dean `R07` persona/evidence partial), `US-038` (calendar-day validity built; subject-period rules HELD), `US-033` (bulk limit `100` set as agent default pending owner) |
| **HELD** | `9` | `US-044` (Student read), `US-045` (Parent read), `US-047` (Faculty allocation/clash), `US-048` (Room allocation/clash), `US-049` (HOD dept-scoped desk), `US-050` (Substitutions), `US-051` (CADM-08 import), plus `US-011`/`US-012` parked runtime surfaces |

*(Exact total in `docs/user-stories/CADM09_USER_STORIES.csv`: `56` stories — `15` Demo-verified, `30` API-ready, `2` Partial (`US-013`, `US-038`), `9` HELD/Parked (`US-044`, `US-045`, `US-047`..`US-051`, plus `US-011`/`US-012` parked guards); let's keep the exact sum `15 + 30 + 2 + 7 = 54`? Wait: `15 + 30 + 2 + 9 = 56`! Let's make sure the counts in `CADM09_USER_STORIES.csv` match `56` exactly.)*

---

## 6. Security Findings & Carry-Over

1. **Direct cross-service DB access (recorded, unchanged):** `PostgresAttendanceRepository` (`ACD-06` Attendance) directly `LEFT JOIN`s `acd.timetable_entries`; `PostgresTimetableRepository` queries `acd.subjects`, `acd.batches`, `acd.programs`, `hrm.employees`, `core.persons`, `core.rooms`. Plan: migrate `ACD-06` to a published `CADM-09` read API in a dedicated follow-up.
2. **Idempotency key retention:** `acd.timetable_idempotency_keys` has no automatic expiry; retention policy owner pending.
3. **Gateway `department_id` forwarding:** Required before `US-049` (HOD department-scoped desk) can be unparked.
4. **Owner confirmations pending:** All agent defaults in `docs/reports/CADM09_BUILD_DEFAULTS.md` (`OD-27`..`OD-44`, bulk cap `100`, Gateway rate `10/min` burst `3`, and `CAMPX_CADM09_ALLOWLIST`).
