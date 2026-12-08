# CADM-09 Timetable Management — Build Defaults

**Date:** 2026-12-08  
**Environment:** DEV (`azulbaxszsqxymqmlwfe`)  
**Status:** Every item below is an **agent default, pending owner confirmation**.

| Decision ID | Topic | Agent Default Applied (Pending Owner Confirmation) |
|---|---|---|
| `OD-27` | Time representation | Entries store `period_slot_id` (nullable FK to `acd.timetable_period_slots`) plus `day_of_week` (`1..7`) and `start_time`/`end_time`; display times derive from the template (`OD-27`). |
| `OD-28` | Period template lifecycle | Period/slot templates (`acd.timetable_period_templates`, `acd.timetable_period_slots`) start empty with no pre-filled periods, durations, or times; created/edited by Principal (`R05`) only; template edits increment `template_version` and never rewrite immutable published timetable entries. |
| `OD-29` | Publisher role & separation | Principal (`R05`) is the sole V1 writer and sole publisher; publish requires `acd09.approve` (separate from `acd09.write`) and explicit `confirm=true`. |
| `OD-30` | Scope-limited role exceptions | No college-level exception granted for Dean (`R07`), Head of Department (`R08`), or Program Coordinator (`R09`); all three are parked by the empty-by-default allowlist (`CAMPX_CADM09_ALLOWLIST`). |
| `OD-31` | Faculty (`R10`) view | Faculty (`R10`) sees only the neutral notice `"Faculty timetable view is not available in this release"` and zero timetable entries/grid/drafts/published data; writes blocked by allowlist + controller guard despite `acd09.write.own` in IAM. |
| `OD-37` | Bulk-add atomicity | All-or-nothing single PostgreSQL transaction in `PostgresCadm09Operations.bulkAddEntries`; any invalid entry returns HTTP `422` with per-entry errors (`{index, field, code, message}`) and commits `0` rows. |
| `OD-38` | Optimistic concurrency | `row_version` integer column on `acd.timetables`, `acd.timetable_versions`, `acd.timetable_entries`, `acd.timetable_period_templates`, `acd.timetable_period_slots`; stale writes rejected with HTTP `409`. |
| `OD-39` | Bulk-add row limit & Gateway rate limit | Service bulk-add cap `DEFAULT_MAX_BULK_ROWS = 100` rows per request (no per-row cross-service calls; bounded 3-query preload); Gateway rate-limit group `timetable-bulk` configured at `10` requests/minute, burst `3` (fail-closed data-movement group). |
| `OD-40` | Urgent change to published version | Clone effective `PUBLISHED` version into a new `DRAFT` version (`POST /{id}/clone`), edit, validate, and republish (`POST /versions/{id}/publish` -> supersedes prior `PUBLISHED`); no emergency direct-edit path. |
| `OD-42` | Service identity, port, and paths | Retained `timetable-management-service`, port `8087`, and existing `/api/v1/academics/timetables/*` & `/api/v1/timetables/*` paths. |
| `OD-43` | Permission keys & allowlist guard | Reused existing `acd09.*` IAM keys without modifying IAM data; placed empty-by-default `FirstReleaseAllowlist` (`CAMPX_CADM09_ALLOWLIST`) in front of `acd09.*` (DEV `start_stack.ps1` sets `R04,R05,R10,COLLEGE_ADMIN,PRINCIPAL,FACULTY`). |
| `OD-44` | Legacy faculty & room labels | Added read-only `legacy_faculty_label` and `legacy_room_label` columns on `acd.timetable_entries`; existing `employee_id`/`room_id` preserved untouched and never used in V1 validation. |
| Idempotency | Retention of `acd.timetable_idempotency_keys` | Key scope `(tenant_id, college_id, endpoint_path, idempotency_key)`; no invented expiry; rows retained until owner confirms retention policy (carry-over). |
