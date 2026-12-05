# G-R04-02 — CADM-09 / `adm09.*` Timetable Bypass Prevention

**Date:** 2026-12-06  
**DEV:** `azulbaxszsqxymqmlwfe`

## Findings

| Item | Evidence |
|---|---|
| CADM-09 as separate Java service | **Not present** — `MODULE_STATUS_REGISTRY.csv` marks CADM-09 Not started; timetable ownership is ACD-05 `:8087` |
| Catalogue keys | `adm09.*` (8) still exist in `iam.permissions`; COLLEGE_ADMIN on tenant `a000…0001` holds `adm09.write` / `adm09.manage` |
| Academic write authority | V1.1 retained: timetable writes authorize via **`acd09.*`**; faculty allocation via **`acd05.*`** |
| Bypass removal | Java `UserSecurityContext.rejectAdm09Bypass` + `requireScheduleWrite` refuse `adm09.*` even when granted; unit test `GAuth01TimetablePermissionFamilyTest` |
| BFF | `/api/college/timetable*` forwards JWT via `fetchFromGateway`; does not evaluate `adm09.*` |

## Required outcome status

| Requirement | Status |
|---|---|
| No independent CADM-09 authorization bypass for timetable writes | **PASS** (code + unit evidence; no CADM-09 write service path found) |
| Scheduling follows `acd09.*` | **PASS** on Postgres write/view paths |
| Faculty allocation follows `acd05.*` | **PASS** on `ensureSectionFacultyAssignment` |
| Unauthorized/bypass attempts denied | **PASS** (`adm09.*` rejected) |
| Approved read-only intact | **PASS** (`acd09.view*` desk bootstrap) |

## Residual

Catalogue still contains `adm09.*` grants for COLLEGE_ADMIN (legacy CADM-09 numbering). Grant narrowing is owner cutover / IAM cleanup — not performed without approval.
