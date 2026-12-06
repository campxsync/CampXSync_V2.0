# Prepared ACD-G-R04-01 cutover patches (NOT applied at end of readiness pass)

## Scope
- Retire Decision-6 temporary `COLLEGE_ADMIN` (R04 College Admin) write deviation for acd07/acd08/acd09.
- BFF `role-policy.ts`: remove `college_admin` from write helpers (keep view).
- E1: student removal calls `requireBatchWrite`; remove `COLLEGE_ADMIN` from DELETE allowlist.
- E2: timetable root BFF allows only `platform_admin`; legacy `createDraft` requires `assertScheduleWrite` / `acd09.*`.

## Files to apply (from `prepared/` → live)

| Prepared artifact | Live path |
|---|---|
| `BatchUserSecurityContext.java` | `services/academic-services/batch-management-service/.../security/UserSecurityContext.java` |
| `AttendanceUserSecurityContext.java` | `services/attendance-services/attendance-service/.../security/UserSecurityContext.java` |
| `TimetableUserSecurityContext.java` | `services/academic-services/timetable-management-service/.../security/UserSecurityContext.java` |
| `BatchDomainService.java` | `.../batch/service/BatchDomainService.java` |
| `BatchController.java` | `.../batch/controller/BatchController.java` |
| `PostgresBatchAssignmentRepository.java` | `.../batch/repository/PostgresBatchAssignmentRepository.java` |
| `TimetableController.java` | `.../timetable/controller/TimetableController.java` |
| `TimetableDomainService.java` | `.../timetable/service/TimetableDomainService.java` |
| `TimetableRepository.java` | `.../timetable/repository/TimetableRepository.java` |
| `PostgresTimetableRepository.java` | `.../timetable/repository/PostgresTimetableRepository.java` |
| `InMemoryTimetableRepository.java` | `.../timetable/repository/InMemoryTimetableRepository.java` |
| `role-policy.ts` | `frontend/src/lib/auth/role-policy.ts` |
| `timetable-route.ts` | `frontend/src/app/api/college/timetable/route.ts` |

## SQL
- Apply: `database/migrations/20261206090000_acd_g_r04_01_cutover_r04_write_retire.sql`
- Rollback grants: `database/migrations/20261206090000_rollback__acd_g_r04_01_cutover_r04_write_retire.sql`
- Restore Java/BFF from `pre/` after rollback.

## G-R04-02
Do **not** change adm09 rejection logic in timetable `requireScheduleWrite`.

## Live-only E3 fixes (keep after rollback; not cutover)
- `timetable/.../config/DatabaseConnectionManager.java` — `prepareThreshold=0` for Supabase pooler
- Timetable entry POST response DTO (avoid LocalTime Jackson failure)
- Timetable grid testids + success banner
- DEV seed: HOD college-scoped role_assignment + subject department alignment

## F1 closing-pass defect fixes folded into `prepared/`
- `PostgresBatchAssignmentRepository`: `requireBatchWrite` on **assign**; removal status **`DROPPED`** (not `ENDED`); audit `detail` as `?::jsonb`
- `BatchDomainService`: drop `COLLEGE_ADMIN` from assign allowlist (mirror E1 removal)

## Live-only F1 fixes (keep after rollback; not in prepared package)
- `attendance/.../PostgresAttendanceRepository.java` — `requireAttendanceWrite` on session submit/status + correction request
