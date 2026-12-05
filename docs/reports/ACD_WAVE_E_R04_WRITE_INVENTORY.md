# ACD Wave E / G-R04-01 — R04 Write Inventory (complete)

**Date:** 2026-12-06 (G-R04-01 completion pass)  
**DEV project:** `azulbaxszsqxymqmlwfe`  
**Owner Decisions V1.1:** responsibility boundaries — R05/R07 academic administration; R08 department ops; R09 assigned-program ops; R10 assigned academic ops. **Not** automatic grants; every mutation still requires catalogue keys via `iam.has_permission`.  
**Decision 6:** Hold R04 write cutover until replacement desks E2E-ready **and** explicit owner cutover approval. **No R04 write path disabled in this pass.**

## Matrix letter key (ACD §11.1)

| Letter | Meaning |
|---|---|
| V | View |
| W | Write |
| M | Manage |
| A | Approve / administer planning |
| RV | Review / view (no capture write) |

## Operation inventory

| Existing operation | UI path | BFF / API | Java service | Matrix replacement | Required keys | Replacement desk status | R04 still writes? | Cutover |
|---|---|---|---|---|---|---|---|---|
| Batch list/view | `/college/batches` | SSR → `GET /api/v1/academics/batches` | batch `:8086` | R04 V; R08 M; R09 M; R05 domain admin | `acd07.view*` | **Ready** — R05/R08 opened + headed `ACD-G-R04-01-R08-BATCHES` | No (view UI) | N/A view |
| Batch create/update | No dedicated UI control | API `POST/PUT …/batches` (no college BFF create yet) | batch `:8086` | R08 M / R09 M / R10 W.own | `acd07.write\|manage\|write.own` | **Partial** — API+Java ready; create UI/BFF still missing | API temp R04 deviation only | Held |
| Student assign-batch | `/college/students` | `POST /api/college/students/assign-batch` → `POST …/batches/{id}/students` | batch `:8086` | R08 M / R09 M / R05 | `acd07.write\|manage\|write.own` | **Ready** — R05/R08 BFF+UI; R09 persona/desk **OWNER-OPEN** | Yes (temp) | Held |
| Student remove-from-batch | No UI | `DELETE …/batches/{id}/students/{studentId}` | batch `:8086` | R08 M / R09 M | `acd07.write\|manage` | **OWNER-OPEN** UI | API allows | Held |
| Timetable desk view | `/college/timetable` | SSR `/desk` | timetable `:8087` | R04 V; R05 A; R08 M | `acd09.view*` | **Ready** — R05/R08 | View | N/A |
| Timetable slot create | `/college/timetable` | `POST /api/college/timetable/entries` | `POST …/entries` | R05 A / R08 M (+ `acd05` if section_faculty) | `acd09.write\|manage\|write.own`; `acd05.write*` when allocating | **Ready** — R05/R08 BFF+UI; demo `ACD-G-R04-01-R05-TIMETABLE` | Yes (temp) | Held |
| Timetable root publish | No UI caller | `POST /api/college/timetable` | timetables root | R05 A / R08 M | `acd09.write\|manage` | **OWNER-OPEN** UI workflow | If called via R04 BFF | Held |
| Attendance session view | `/college/attendance` | Gateway sessions | attendance `:8088` | R04 V; R08 RV; R09/R10 W | `acd08.view*` | **Ready** — R05/R08 view | View | N/A |
| Attendance session create / mark / submit | `/faculty/attendance` | sessions + records BFFs | attendance `:8088` | R10 W; R09 W; R05 domain admin | `acd08.write\|manage\|write.own` | **Ready** — R10 faculty desk; Java accepts `write.own`; demo `ACD-G-R04-01-R10-ATTENDANCE` | R04 may still use faculty BFF | Held |
| Attendance correction | `/college/attendance` | `POST …/corrections` | attendance `:8088` | R09/R10 W; R05; **not R08** (RV) | `acd08.write*` | **Partial** — R05/R10/R04; HOD UI/BFF write denied | Yes (temp) | Held |
| Attendance report | `/college/attendance` tab | `GET …/report` (no `@/lib/db`) | attendance `:8088` | V / RV | `acd08.view*` | **Ready** | No write | N/A |

## DEV catalogue grants (role_permissions, distinct)

| Role | acd07 | acd08 | acd09 | acd05 |
|---|---|---|---|---|
| COLLEGE_ADMIN (R04) | view/review only | view only | write+manage+view | view/review |
| PRINCIPAL (R05) | write+manage+view | write+manage+view | write+manage+view | write+manage+view |
| DEAN (R07) | write+manage+view | write+manage+view | write+manage+view | write+manage+view |
| HOD (R08) | write+manage+view | **view/review only** (no write) | write+manage+view | write+view |
| FACULTY (R10) | view + write.own | view + write.own | view + write.own | view only |
| PROGRAM_COORDINATOR (R09) | write+manage+view | write+view | write+view | write+view |

## Gaps remaining (honest)

| Gap | Why blocked / open |
|---|---|
| R09 Program Coordinator desk + test persona | No `test-session` persona / nav / middleware bucket for coordinator; grants exist in IAM |
| R07 Dean distinct college academic desk | Dean currently folds to `faculty` UI role; faculty attendance works; dedicated college admin desk not separated |
| Batch master create UI/BFF | Java POST exists; no `/api/college/batches` create surface |
| Department/program scope enforcement in UI | Java/RLS expected to enforce; FE does not yet filter by HOD department assignment |
| R04 write retirement | **Requires explicit owner cutover approval** (Decision 6) |

## Notes

- Temporary COLLEGE_ADMIN write deviation remains logged in Java when `acd07/08` write keys are absent (R04 catalogue is view-heavy on those families).
- G-R04-02 unchanged: `adm09.*` must never authorize timetable writes.
- Subject filter on attendance report uses `acd.timetable_entries.subject_id`.
