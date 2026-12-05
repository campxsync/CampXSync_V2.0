# Academic Modules Reconciliation (ACD-01 to ACD-10)

**Date:** 2026-12-05  
**Mode (this wording pass):** documents only — story CSV technology wording, reconciliation re-label, change log. No product code, migration, permission, or schema changes. Local commits only; nothing pushed.  
**Outputs:** `docs/reports/ACD_RECONCILIATION.csv`, `docs/reports/ACD_WORDING_CHANGE_LOG.csv`, this report  
**Allowed statuses:** Demo-verified | Screen-ready | API-ready | Test-verified (technical story) | Partial | HELD | Not built  

---

## Wording pass (MongoDB → Supabase PostgreSQL) — before / after

### Inventory (Task 1) — Mongo / Mongo-specific hits in authoritative story CSVs

| Module | Plain-language name | Authoritative CSV | Mongo-related story rows |
|---|---|---|---|
| ACD-01 | Course Management | `ACD-01_Course_Management_User_Stories.csv` | **13** |
| ACD-02 | Curriculum Management | `ACD-02_Curriculum_Management_User_Stories.csv` | **7** |
| ACD-03 | Subject Management | `ACD-03_Subject_Management_User_Stories.csv` | **7** |
| ACD-04 | Batch Management | `ACD-04_Batch_Management_User_Stories.csv` | **5** |
| ACD-05 | Timetable Management | `ACD-05_Timetable_Management_User_Stories.csv` | **4** |
| ACD-06 | Attendance Management | `ACD-06_Attendance_Management_User_Stories.csv` | **0** |
| ACD-07 | Academic Calendar | `ACD-07_Authoritative_User_Stories.csv` | **11** |
| ACD-08 | Learning Resources | `ACD-08_learning_resources_user_stories_REFINED.csv` | **49** |
| ACD-09 | Assessment Mapping | `ACD-09_assessment_mapping_user_stories.csv` | **10** |
| ACD-10 | Academic Reporting and Analytics | `ACD-10_Reporting_Analytics_User_Stories.csv` | **9** |
| **Total** | | | **115** |

**Stale twin CSVs (not edited):** `ACD-07_academic_calendar_user_stories.csv`, `ACD-08_learning_resources_user_stories.csv`.

### Runtime evidence (Task 2) — PostgreSQL capable?

| Module | Default / required persistence | Verdict for reword |
|---|---|---|
| ACD-01 | `PostgresCourseRepository`; stack `-Dcampx.persistence.mode=postgres`; table `acd.courses` | Reword only where behaviour is actually on Postgres (not ConcurrentHashMap satellites) |
| ACD-02 | In-memory domain only; no `Postgres*Repository` | **No reword** — leave Mongo text; keep Partial |
| ACD-03 | `PostgresSubjectRepository`; `executeInTransaction`; `acd.subjects` | Reword verified |
| ACD-04 | `PostgresBatchAssignmentRepository`; `acd.batches`, `acd.batch_students` | Reword verified |
| ACD-05 | `PostgresTimetableRepository`; `LivePostgresTimetablePersistenceTest`; `acd.timetables*` | Reword verified |
| ACD-06 | `PostgresAttendanceRepository`; Live Postgres tests | No Mongo hits |
| ACD-07 | In-memory only | **No reword** |
| ACD-08 | In-memory only | **No reword** |
| ACD-09 | In-memory only | **No reword** |
| ACD-10 | Hybrid `PostgresAnalyticsDashboardRepository` | CSV tech wording updated; Partial remains where journey has no module college page |

### Stories reworded per module (Task 3)

| Module | Reworded | Left unchanged (Mongo text kept) |
|---|---|---|
| ACD-01 | **3** (US-025 department_id on `acd.courses`; US-043 tags in `metadata` JSONB; US-064 E2E persist path) | **10** (catalog/archive/accreditation/policies/documents/idempotency/history — ConcurrentHashMap or missing table) |
| ACD-02 | 0 | 7 (in-memory service) |
| ACD-03 | **7** | 0 |
| ACD-04 | **5** | 0 |
| ACD-05 | **4** | 0 |
| ACD-06 | 0 | 0 |
| ACD-07 | 0 | 11 (in-memory) |
| ACD-08 | 0 | 49 (in-memory) |
| ACD-09 | 0 | 10 (in-memory) |
| ACD-10 | **9** (CSV wording only) | 0 Mongo rows left; Partial for UI gap stays |

Phrase-level evidence: `docs/reports/ACD_WORDING_CHANGE_LOG.csv`.

### Overall status totals — before vs after wording re-label

| Status | Before wording pass | After wording + honesty pass |
|---|---|---|
| Demo-verified | 0 | **0** |
| Screen-ready | 196 | **196** |
| API-ready | 243 | **262** (+19) |
| Test-verified (technical story) | 48 | **48** |
| Partial | **182** | **163** (−19) |
| HELD | 0 | **0** |
| Not built | 0 | **0** |
| **Total** | 669 | **669** |

Promotion rule: Partial → API-ready only when Mongo wording was the sole Partial reason **and** Task 2 named Postgres evidence. Ten ACD-01 promotions were **demoted back to Partial** after honesty review (in-memory satellites / missing `course_archive` / `course_catalog`). No-page Partials unchanged.

---

## Plain-language module names

| Code | Plain-language name | Port | Service directory (as in repo) |
|---|---|---|---|
| **ACD-01** | Course Management | **8083** | `services/academic-services/course-management-service` |
| **ACD-02** | Curriculum Management | **8084** | `services/academic-services/curriculum-service` |
| **ACD-03** | Subject Management | **8085** | `services/academic-services/subject-management-service` |
| **ACD-04** | Batch Management | **8086** | `services/academic-services/batch-management-service` |
| **ACD-05** | Timetable Management | **8087** | `services/academic-services/timetable-management-service` |
| **ACD-06** | Attendance Management | **8088** | `services/attendance-services/attendance-service` |
| **ACD-07** | Academic Calendar | **8089** | `services/academic-services/academic-calendar-service` |
| **ACD-08** | Learning Resources | **8090** | `services/lms-services/learning-resource-service` |
| **ACD-09** | Assessment Mapping | **8091** | `services/academic-services/assessment-mapping-service` |
| **ACD-10** | Academic Reporting and Analytics | **8092** | `services/analytics-services/analytics-service` |

No ACD module name was invented. Where a registry path disagrees with the repo (Attendance under `attendance-services/`, Learning Resources under `lms-services/`), the **repo path** is used above.

**Other abbreviations used in this report**

| Abbreviation | Plain language |
|---|---|
| API Gateway | Shared ingress on port **8080** |
| Head of Department (R08) | Role code R08; also called HOD in ACD-01 tests |
| College Admin (R04) | College administration role |
| CADM-05 | Campus Resources (college facilities) — owns `/college/resources` |
| CADM-06 | College Reporting and Analytics — owns `/college/reports` |
| HMAC | Gateway request signature headers (`X-Gateway-Timestamp`, `X-Gateway-Signature`) |

---

## Story sources (CSVs under `docs/user-stories/`)

| Module | CSV used for this reconciliation | Story count |
|---|---|---|
| ACD-01 | `ACD-01_Course_Management_User_Stories.csv` | 66 |
| ACD-02 | `ACD-02_Curriculum_Management_User_Stories.csv` | 67 |
| ACD-03 | `ACD-03_Subject_Management_User_Stories.csv` | 66 |
| ACD-04 | `ACD-04_Batch_Management_User_Stories.csv` | 63 |
| ACD-05 | `ACD-05_Timetable_Management_User_Stories.csv` | 66 |
| ACD-06 | `ACD-06_Attendance_Management_User_Stories.csv` | 82 |
| ACD-07 | **`ACD-07_Authoritative_User_Stories.csv`** (preferred over `ACD-07_academic_calendar_user_stories.csv`, same story family) | 64 |
| ACD-08 | **`ACD-08_learning_resources_user_stories_REFINED.csv`** (preferred over non-REFINED twin) | 65 |
| ACD-09 | `ACD-09_assessment_mapping_user_stories.csv` | 70 |
| ACD-10 | `ACD-10_Reporting_Analytics_User_Stories.csv` | 60 |
| **Total** | | **669** |

ACD-01…06 story CSVs have **no implementation-status column**. Statuses below are assigned from **live repo evidence**, not from `docs/audit/ACD_IMPLEMENTATION_TRACEABILITY.csv` (that audit marks all 669 as PASS and cites `/college/departments` as Course Management UI — that page has **no** course API usage and is treated as **over-claimed**).

---

## Overall status totals (current)

| Status | Count | Meaning in this pass |
|---|---|---|
| Demo-verified | **0** | No `scripts/demo/acd*.mjs` and no `docs/demos/ACD-*` headed packs found |
| Screen-ready | **196** | Module-owned page exists (Batch / Timetable / Attendance); no headed ACD demo |
| API-ready | **262** | Gateway + Java service + named tests; includes +19 after verified Mongo→PG wording |
| Test-verified (technical story) | **48** | Technical story type / gateway-isolation / uniqueness style; named automated test |
| Partial | **163** | In-memory / Mongo gap left in story text, ACD-01 satellite behaviour gaps, or **no** module `/college/*` page |
| HELD | **0** | — |
| Not built | **0** | All ten Java services exist in the repo |

---

## Per-module matrix (startup, pages, registry)

| Module | In `start_stack.ps1`? | Module-owned `/college/*` page? | `MODULE_STATUS_REGISTRY.csv` “Built in DEV” supported? |
|---|---|---|---|
| Course Management (ACD-01) | **Yes** (:8083) | **No** (`/college/courses` absent) | **Yes** for Java service; registry note “not in start_stack” is **stale**. UI claim via departments page is **not** supported. |
| Curriculum Management (ACD-02) | **No** | **No** | **Yes** for Java :8084; gap “no `/college/curricula`” is accurate. |
| Subject Management (ACD-03) | **Yes** (:8085) | **No** | **Yes** for Java :8085; gap “no `/college/subjects`” is accurate. |
| Batch Management (ACD-04) | **No** | **Yes** — `/college/batches` | **Yes** for Java + page; service still **not** in default startup. |
| Timetable Management (ACD-05) | **No** | **Yes** — `/college/timetable` (also `/faculty/timetable`, `/student/timetable`) | **Yes** for Java + pages; not in default startup. |
| Attendance Management (ACD-06) | **Yes** (:8088) | **Yes** — `/college/attendance` (also `/faculty/attendance`) | **Yes** for Java + page; registry **path** is wrong (`academic-services/…` vs real `attendance-services/…`). |
| Academic Calendar (ACD-07) | **No** | **No** | **Yes** for Java :8089; no `/college/calendars`. |
| Learning Resources (ACD-08) | **No** | **No** | **Yes** for Java :8090 under **`lms-services`**; registry path under `academic-services` is wrong. **`/college/resources` is Campus Resources (CADM-05), not ACD-08.** |
| Assessment Mapping (ACD-09) | **No** | **No** | **Yes** for Java :8091; no `/college/assessments`. |
| Academic Reporting and Analytics (ACD-10) | **Yes** (:8092) | **No** | **Yes** for Java :8092. **`/college/reports` is College Reporting (CADM-06), not ACD-10.** |

### Modules with no standalone `/college/*` page (special attention)

| Module | What exists instead | Carry-over |
|---|---|---|
| Curriculum Management (ACD-02) | Java API only | College UI for curricula |
| Subject Management (ACD-03) | Java API only (in startup) | College UI for subjects |
| Academic Calendar (ACD-07) | Java API only | College UI for calendars; MongoDB wording in stories |
| Learning Resources (ACD-08) | Java API only; do not confuse with CADM-05 `/college/resources` | College UI for learning resources |
| Assessment Mapping (ACD-09) | Java API only | College UI for assessments |

---

## Status counts by module (after wording pass)

| Module | Demo | Screen-ready | API-ready | Test-verified | Partial | HELD | Not built | Total |
|---|---|---|---|---|---|---|---|---|
| ACD-01 Course Management | 0 | 0 | **53** | 3 | **10** | 0 | 0 | 66 |
| ACD-02 Curriculum Management | 0 | 0 | 58 | 2 | 7 | 0 | 0 | 67 |
| ACD-03 Subject Management | 0 | 0 | **64** | 2 | **0** | 0 | 0 | 66 |
| ACD-04 Batch Management | 0 | 56 | **5** | 2 | **0** | 0 | 0 | 63 |
| ACD-05 Timetable Management | 0 | 61 | **4** | 1 | **0** | 0 | 0 | 66 |
| ACD-06 Attendance Management | 0 | 79 | 0 | 3 | 0 | 0 | 0 | 82 |
| ACD-07 Academic Calendar | 0 | 0 | 0 | 18 | 46 | 0 | 0 | 64 |
| ACD-08 Learning Resources | 0 | 0 | 6 | 8 | 51 | 0 | 0 | 65 |
| ACD-09 Assessment Mapping | 0 | 0 | 66 | 2 | 2 | 0 | 0 | 70 |
| ACD-10 Academic Reporting and Analytics | 0 | 0 | 6 | 7 | 47 | 0 | 0 | 60 |

Evidence for each story row is in `ACD_RECONCILIATION.csv` (named test class, gateway route family, and/or page route).

### Before → after Partial (module)

| Module | Partial before | Partial after | Notes |
|---|---|---|---|
| ACD-01 | 13 | 10 | 3 verified rewords promoted; 10 behaviour gaps remain |
| ACD-02 | 7 | 7 | In-memory; Mongo text unchanged |
| ACD-03 | 7 | 0 | All Mongo Partial reasons were wording-only |
| ACD-04 | 5 | 0 | All Mongo Partial reasons were wording-only |
| ACD-05 | 4 | 0 | All Mongo Partial reasons were wording-only |
| ACD-06 | 0 | 0 | — |
| ACD-07 | 46 | 46 | In-memory + no `/college/calendars` |
| ACD-08 | 51 | 51 | In-memory + no learning-resources college page |
| ACD-09 | 2 | 2 | No-page / residual gaps |
| ACD-10 | 47 | 47 | CSV wording updated; Partial stays (no ACD-10 college page) |

---

## Spot check (Task 6)

**Method:** Deterministic sample — sort Story IDs ascending; Mulberry32 PRNG seeded by SHA-256(`ACD-spot-2026-12-05|<module>`) first 4 bytes; draw 5 unique indices. Full sample: `docs/reports/_acd_spot_check.json`.

| Module | Hit rate | Upper bound? |
|---|---|---|
| ACD-01 Course Management | 5/5 | No (for this draw) |
| ACD-02 Curriculum Management | 5/5 | No (for this draw) |
| ACD-03 Subject Management | 5/5 | No (for this draw) |
| ACD-04 Batch Management | 5/5 | **Yes (module-level caution)** — e.g. ACD-04-US-050 (SLO alerts) is Screen-ready via `/college/batches` but page cannot cover that AC; sample missed it |
| ACD-05 Timetable Management | 5/5 | No (for this draw) |
| ACD-06 Attendance Management | 5/5 | **Yes (module-level caution)** — e.g. ACD-06-US-062 (encrypt) and ACD-06-US-069 (disaster recovery) are Screen-ready; page evidence does not cover those ACs |
| ACD-07 Academic Calendar | 5/5 | No (for this draw) — Partial notes correctly cite no module college page |
| ACD-08 Learning Resources | 5/5 | No (for this draw) |
| ACD-09 Assessment Mapping | 5/5 | No (for this draw) |
| ACD-10 Academic Reporting and Analytics | 5/5 | No (for this draw) |

**Do not fix Screen-ready over-claim in this pass** — listed as carry-over.

---

## Course Management (ACD-01) — department scope (input to Head of Department decision)

### What ACD-01 exposes

| Item | Value |
|---|---|
| Endpoint | `GET /api/v1/courses/hod-department-scope` (alias under `/api/v1/academics/courses/…`) |
| Host | Course Management service on port **8083** |
| Identity claims / headers | Gateway-verified **`X-User-Id`**, **`X-Tenant-Id`**, **`X-User-Role`**, **`X-College-Id`** (+ HMAC when internal auth is on) |
| Response | `{ tenantId, collegeId, userId, departmentIds: [...] }` |
| Derivation | `core.departments.head_employee_id` → `hrm.employees` → `iam.user_profiles` for the caller |
| Automated evidence | `HodDepartmentScopeTest`, `PostgresHodDepartmentScopeTest` |
| Contract write-up | `docs/cadm/cadm-02/final_seven/ACADEMIC_MODULES_HOD_DEPARTMENT_SCOPE_CONTRACT.md` |

Other department filters on Course Management (query/body, **not** a trusted department header): `?departmentId=` on search/export; create/update JSON `departmentId`; `POST /api/v1/courses/events/department-sync`.

### Does the API Gateway forward a department id?

**No.** `ReverseProxyHandler` injects `X-User-Id`, `X-Tenant-Id`, `X-User-Role`, optional **`X-College-Id`**, and HMAC headers. There is **no** `X-Department-Id` (or equivalent) forwarded to downstream academic services. Identity resolution may know a department internally, but that value is **not** placed on proxied academic requests.

**Implication for the Head of Department (R08) department-scope owner decision:** consumers (for example College User Management / Directory) must call the ACD-01 **hod-department-scope** endpoint (or an equivalent published contract) and must **not** trust a client-supplied department id. Gateway does not currently push department scope as a header.

---

## How statuses were assigned (honesty rules)

1. **Demo-verified** requires a named headed 1440×900 step. None found for ACD modules → **0**.
2. **Screen-ready** only when a **module-owned** page exists (Batch, Timetable, Attendance). `/college/resources` and `/college/reports` were **not** counted for ACD-08 / ACD-10.
3. **Test-verified (technical story)** only for clearly technical stories with a named module test class.
4. **Partial** when story text still mandates MongoDB collections, or when a user journey has no module college page.
5. **Not built** was unused because all ten Java services are present; gaps are UI/startup/Mongo wording, not missing services.
6. The audit file’s universal **PASS** was **not** reused.

---

## Carry-over (no fix rounds)

1. **Headed ACD demos** — none; blocks Demo-verified for all ten modules.
2. **College UI gaps** — Curriculum (ACD-02), Subject (ACD-03), Calendar (ACD-07), Learning Resources (ACD-08), Assessment (ACD-09), Academic Analytics (ACD-10).
3. **Default startup gaps** — Curriculum (8084), Batch (8086), Timetable (8087), Calendar (8089), Learning Resources (8090), Assessment (8091) not launched by `start_stack.ps1`.
4. **Remaining Mongo wording** — ACD-02 / ACD-07 / ACD-08 / ACD-09 (in-memory services); ACD-01 US-012/028/032/034/037/038/040/045/054/058 (ConcurrentHashMap or missing tables). Do not claim PostgreSQL until repositories exist.
5. **Screen-ready upper bound** — Batch (ACD-04) and Attendance (ACD-06) module-level Screen-ready includes technical stories a college page cannot prove (SLO/encrypt/DR examples above).
6. **Registry accuracy** — stale ACD-01 startup note; wrong directories for Attendance and Learning Resources; CADM pages mistaken for ACD-08/ACD-10.
7. **Gateway department header** — still absent; HOD scope is pull-from-ACD-01, not push-via-Gateway.
8. **Stale twin CSVs** — `ACD-07_academic_calendar_user_stories.csv`, `ACD-08_learning_resources_user_stories.csv` (authoritative twins edited only).

---

## Evidence index (module-level)

| Module | Named tests (examples) | Gateway prefixes | Page routes |
|---|---|---|---|
| ACD-01 | `HodDepartmentScopeTest`, `CourseControllerIntegrationTest`, `GatewayCourseIntegrationTest` | `/api/v1/courses` | (none) |
| ACD-02 | `CurriculumControllerIntegrationTest`, `CurriculumE2ELifecycleTest` | `/api/v1/curricula` | (none) |
| ACD-03 | `SubjectControllerIntegrationTest`, `SubjectCrossModuleContractTest` | `/api/v1/subjects` | (none) |
| ACD-04 | `BatchControllerIntegrationTest`, `BatchAssignmentRelationalTest` | `/api/v1/batches` | `/college/batches` |
| ACD-05 | `TimetableControllerIntegrationTest`, `MyTimetableSecurityTest` | `/api/v1/timetables` | `/college/timetable` |
| ACD-06 | `AttendanceControllerIntegrationTest`, `LivePostgresAttendancePersistenceTest` | `/api/v1/attendance` | `/college/attendance` |
| ACD-07 | `CalendarControllerIntegrationTest`, `CalendarValidationEngineTest` | `/api/v1/calendars`, `/terms`, `/events` | (none) |
| ACD-08 | `ResourceControllerIntegrationTest`, `ResourceAccessPolicyTest` | `/api/v1/resources`, `/versions` | (none; CADM-05 owns `/college/resources`) |
| ACD-09 | `AssessmentControllerIntegrationTest`, `AssessmentServiceTest` | `/api/v1/assessments` | (none) |
| ACD-10 | `AnalyticsControllerIntegrationTest`, `LivePostgresAnalyticsDashboardTest` | `/api/v1/analytics`, `/dashboards`, `/kpis`, `/reports` | (none; CADM-06 owns `/college/reports`) |
