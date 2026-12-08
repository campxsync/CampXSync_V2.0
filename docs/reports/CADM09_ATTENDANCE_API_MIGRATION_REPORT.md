# CADM-09 & ACD-06 — Attendance Migration to Timetable API Report

**Date:** 2026-12-08  
**Environment:** Development (`azulbaxszsqxymqmlwfe`) only — local commits only, not pushed.  
**Registry Before-Step Commit:** `3daa42a6` (`docs(registry): mark ACD-06 and CADM-09 Attendance API migration starting`)  
**Prior Commits:** `01b82fd3` (CADM-09 build), `3729a8f1` (reconciliation), `0af0d8f3` (Faculty My Timetable & permission cleanup), `72183f28` / `8b6d4673` / `96bb4bcd` / `b0a54816` / `70008344` (registry).

**Plain-Language Legend:**
- `CADM-09`: Timetable Management (`ACD-05` legacy alias; `services/academic-services/timetable-management-service` on port `8087`).
- `ACD-06`: Attendance Management (`services/attendance-services/attendance-service` on port `8088`).
- Roles: `R04` College Administrator (`COLLEGE_ADMIN`), `R05` Principal (`PRINCIPAL`), `R10` Faculty (`FACULTY`).
- `RLS`: Row-Level Security (`FORCE ROW LEVEL SECURITY` in PostgreSQL); `HMAC`: Gateway-signed identity (`GatewayHmacProtocol`); `OpenAPI`: REST API specification (`openapi.yaml`); `tsc`: TypeScript compiler check (`npx tsc --noEmit`).

---

## 1. Step B Read-Only Baseline

1. **What Attendance read from timetable data:**
   - Single SQL call site in `services/attendance-services/attendance-service/src/main/java/com/campx/academic/attendance/repository/PostgresAttendanceRepository.java` (`generateStudentReport`, line `804`):
     `LEFT JOIN acd.timetable_entries te ON te.id = s.timetable_entry_id`
   - Columns & filter used: `te.id` and `te.subject_id = ?` (only when `subjectId != null`), to filter `acd.attendance_sessions` by subject.
   - DEV `acd.attendance_sessions` stats: `14` active sessions (`6` with `timetable_entry_id`).
2. **Dependent Attendance behaviour & sample baseline output:**
   - `GET /api/v1/academics/attendance/report` (used by `/college/attendance` report BFF).
   - Sample DEV baseline for `subjectId = a0000000-0000-0000-0000-000000000038`: **`3` student rows** (`STU-DEV-2026-0001`: `4` total / `3` attended; `STU-DEV-2026-0002`: `1` total / `1` attended; `STU-DEV-2026-0003`: `0` total / `0` attended).
3. **Baseline latency (DEV DB):** **`136 ms`**.
4. **Inter-service identity forwarding:**
   - Services forward the signed-in user's trusted identity headers (`X-User-Id`, `X-Tenant-Id`, `X-College-Id`, `X-User-Role`) signed with `GatewayHmacProtocol` (`X-Gateway-Timestamp`, `X-Gateway-Signature` using `GatewayHmacSecurityConfig.getInternalSecret()`). No service-account bypass.

---

## 2. Step C Changes

1. **Published Batched Read Contract in `CADM-09` (`US-069`, `US-072`, `US-073`):**
   - Endpoint: `GET /api/v1/academics/timetables/attendance-entries?subjectId={uuid}[&sectionId={uuid}]` (`TimetableController.java`, `PostgresCadm09Operations.listAttendanceEntriesBySubject`, `openapi.yaml`).
   - Returns **only** `PUBLISHED` timetables and versions (`tv.status = 'PUBLISHED' AND t.status = 'PUBLISHED' AND te.deleted_at IS NULL`) with minimal fields (`id`, `timetableVersionId`, `sectionId`, `subjectId`, `dayOfWeek`, `startTime`, `endTime`).
   - Enforces `GatewayHmacVerifier`, `FirstReleaseAllowlist`, permission check (`acd09.view`, `acd09.view.all`, `acd09.view.own`, `acd08.view`, or `acd08.write`), `resolveEffectiveCollegeId`, and `FORCE ROW LEVEL SECURITY`.
2. **Attendance Client Migration (`US-069`, `US-071`, `US-073`):**
   - Added `TimetableEntriesClient.java` in `attendance-service` (`fetchEntryIdsBySubject`), making **1 batched HTTP call** per report carrying the signed-in user's trusted identity + HMAC signature.
   - Fails closed: `401`/`403` -> `AttendanceForbiddenException` (`HTTP 403`), unreachable/`5xx` -> `DependencyUnavailableException` (`HTTP 503`), never returning an empty or successful-looking result.
   - Removed `LEFT JOIN acd.timetable_entries te ON te.id = s.timetable_entry_id` from `PostgresAttendanceRepository.generateStudentReport`; now filters with `s.timetable_entry_id = ANY(?)` (or `1 = 0` when empty).
   - Updated `AttendanceController.java` `/report` to forward `X-College-Id` in `UserSecurityContext`.
3. **Removed RLS Bypass Policy (`US-070`):**
   - Migration: `database/migrations/20261208120000_cadm09_drop_attendance_timetable_rls_policy.sql` (reversible via `20261208120000_rollback__cadm09_drop_attendance_timetable_rls_policy.sql`).
   - Dropped `timetable_entries_acd06_attendance_select` from `acd.timetable_entries`. Verified via `pg_policies` that `timetable_entries_acd06_attendance_select` is removed (`0` `acd08.*` policies remain).

---

## 3. Before / After Regression, Latency, Hashes & Test Totals

| Check | Before | After | Result |
|---|---|---|---|
| Sample Attendance report (`subjectId = a000...0038`) | `3` students (`4/3`, `1/1`, `0/0`) | `3` students (`4/3`, `1/1`, `0/0`) | **IDENTICAL** |
| DEV report query latency | `136 ms` | `195 ms` (batched `12` entry IDs + report) | **PASS** (`+59 ms`) |
| `iam.permissions` | `730` (`3826567e...df696d`) | `730` (`3826567e...df696d`) | **IDENTICAL** |
| `iam.role_permissions` | `301,000` (`ccf6e1ca...cb264d`) | `301,000` (`ccf6e1ca...cb264d`) | **IDENTICAL** |
| `iam.role_template_permissions` | `2,371` (`d47f3fdf...02c32`) | `2,371` (`d47f3fdf...02c32`) | **IDENTICAL** |

- `timetable-management-service` unit & security suite (`-Dtest=!Live*`): **81 run, 0 failures, 0 errors, 0 skipped**
- `api-gateway` timetable & rate-limiter suite (`TimetableGatewayRouteTest,GatewayTimetableIntegrationTest,GatewayRateLimiterTest`): **19 run, 0 failures, 0 errors, 0 skipped**
- `attendance-service` (`AttendanceTimetableClientTest,AttendanceServiceTest`): **24 run, 0 failures, 0 errors, 0 skipped** *(Note: pre-existing `AttendanceControllerIntegrationTest.testHealthAndMetricsEndpoints` returned `401` in the Step B baseline before any edits and was left untouched per ground rules.)*
- Frontend TypeScript (`npx tsc --noEmit`): **0 errors**

---

## 4. Added Stories (`US-069`–`US-073`) & Findings Register

- Added `US-069`–`US-073` (all **API-ready**) to `docs/user-stories/CADM09_USER_STORIES.csv` (**73 stories total:** `15` Demo-verified, `47` API-ready, `3` Partial, `8` HELD).
- Marked `FINDING-CADM09-04` **RESOLVED in DEV** in `docs/audits/rbac-implementation/FINDINGS_REGISTER_OPEN.md`.
- **Carry-over:** None for Attendance direct DB access (fully removed). Pre-existing `AttendanceControllerIntegrationTest.testHealthAndMetricsEndpoints` (`401`) remains outside scope.
