# Academic Modules (ACD-01 to ACD-10) — Completion Build Plan

**Date:** 2026-12-05  
**Branch:** `feature/java-backend-integration`  
**Mode:** STEP 0 evidence plan + **Owner Decisions V1.1 documentation alignment** (2026-12-05). Still **no product implementation** authorized by this file alone.  
**Related:** `docs/reports/ACD_RBAC_CROSSWALK_VERIFICATION.md` (Owner Decisions V1.1), `docs/reports/ACD_RBAC_IMPLEMENTATION_GATES.md`.  
**Goal (owner):** every Academic module on real Supabase PostgreSQL (DEV `azulbaxszsqxymqmlwfe`) persistence, and every module with a working college screen. **Do not build until implementation gates are cleared.**

**Sources read in place:** `docs/reports/ACD_RECONCILIATION.csv`, `docs/reports/ACD_RECONCILIATION_REPORT.md`, authoritative story CSVs under `docs/user-stories/`, Enterprise RBAC Matrix v3.0 (`docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md`), `docs/design/stitch`, college pages for Batch / Timetable / Attendance, Campus Resources (CADM-05) and Reporting (CADM-06) BFF/guard patterns, Java services, `scripts/dev/start_stack.ps1`, `database/migrations/Scripts_V3.0/20_tables.sql`, `api-gateway/.../GatewayConfig.java`, `docs/audits/rbac-coverage/Part-B_permission-map.csv`.

**Estimates** (migrations, repository classes, pages, tests) are **from code inspection**, not quotes.

### Numbering rule (design baseline — not runtime proof)

**Repository ACD IDs** name Java services and ports. **Matrix ACD IDs** name functional domains and `acdNN.*` / `lms07.*` permission families. They are **independent**. Same number does **not** imply the same module. The accepted crosswalk is a **design baseline**; it does **not** prove that Java, UI, grants, or RLS already enforce it.

---

## Plain-language labels

| Code / abbrev | Plain-language name |
|---|---|
| **ACD-01** | Course Management |
| **ACD-02** | Curriculum Management |
| **ACD-03** | Subject Management |
| **ACD-04** | Batch Management |
| **ACD-05** | Timetable Management |
| **ACD-06** | Attendance Management |
| **ACD-07** | Academic Calendar |
| **ACD-08** | Learning Resources |
| **ACD-09** | Assessment Mapping |
| **ACD-10** | Academic Reporting and Analytics |
| **CADM-05** | Campus Resources (facilities) — owns `/college/resources` |
| **CADM-06** | College Reporting — owns `/college/reports` |
| **API Gateway** | Shared ingress on port **8080** |
| **BFF** | Next.js App Router API routes under `frontend/src/app/api/**` |
| **HMAC** | Gateway signature headers (`X-Gateway-Timestamp`, `X-Gateway-Signature`) |
| **HOD (R08)** | Head of Department |
| **College Admin (R04)** | College administration role |
| **Principal (R05)** | Principal |
| **Dean (R07)** | Dean (academic domain admin with R05) |
| **Coordinator (R09)** | Academic coordinator |
| **Faculty (R10)** | Faculty |
| **Student (R25)** | Student |
| **RLS** | PostgreSQL Row Level Security |
| **View / Manage / Export (V / M / E)** | Permission letters in RBAC Matrix §11.1 |
| **`acdNN.*` keys** | Permission keys in `iam.permissions` (catalogue) |
| **In-memory / ConcurrentHashMap** | Process-local maps that do not survive JVM restart |
| **`start_stack.ps1`** | Local stack supervisor (`scripts/dev/start_stack.ps1`) |

---

## Summary table (estimates from code)

| Module | Persistence gap | Screen gap | Main-flow stories | Advanced stories | Est. migrations | Est. repos | Est. pages | Est. tests |
|---|---|---|---|---|---|---|---|---|
| Course Management (ACD-01) | Core + versions/prereqs + catalog projection + metadata policies/docs + `course_offerings` (Wave A **COMPLETE**) | **`/college/courses`** headed **PASS** | **44** | **22** | accreditation/advanced maps optional later | `PostgresCourseSatelliteRepository` | **1** | Live + headed **PASS** |
| Curriculum Management (ACD-02) | **Wave B PASS (2026-12-05)** — `PostgresCurriculumRepository` on `acd.curricula*` | `/college/curricula` + headed demo PASS | **38** | **29** | Outcomes/history still in-memory where no table | **1** done | **1** done | Live Postgres + headed PASS |
| Subject Management (ACD-03) | Master + versions/prereqs/equivalencies PG (Wave A **COMPLETE**) | **`/college/subjects`** headed **PASS** | **36** | **30** | advanced maps optional later | `PostgresSubjectSatelliteRepository` | **1** | Live + headed **PASS** |
| Batch Management (ACD-04) | Assignments `acd.batch_students` OK; **batch master/roster/capacity in maps**; **no live Postgres test** | **Page exists** `/college/batches` | **33** | **30** | **2–4** (batch writes + capacity) | Extend / add `PostgresBatchRepository` | **0 new** (harden existing) | Live Postgres + **headed proof** |
| Timetable Management (ACD-05) | Aggregate PG + live tests; templates/conflicts/legacy maps partial | **Page exists** (SSR still `@/lib/db`) | **38** | **28** | **0–2** (optional conflicts/templates) | Extend existing | **0 new** (fix SSR→gateway) | Headed proof + optional live |
| Attendance Management (ACD-06) | Sessions/records/corrections PG + live tests; **summaries in-memory** | **Page exists** | **~40 usable-desk** / regex **26** | **~42** / regex **56** | **1–2** (summary materialization optional) | Extend existing | **0 new** | Headed proof |
| Academic Calendar (ACD-07) | **Wave C PASS (2026-12-05):** Postgres on `core.calendars*` + `acd.calendar_terms`; `acd01`/`acd09` split | `/college/academic-calendar` | **38** | **26** | **0** (wired) | **1** `PostgresCalendarRepository` | **1** | Live Postgres + headed **PASS** |
| Learning Resources (ACD-08) | **Wave C PASS (2026-12-05):** Postgres on **`lms.resources`** + `lms07.*` | `/college/learning-resources` (**not** CADM-05) | **33** | **32** | **0** (wired) | **1** `PostgresResourceRepository` | **1** | Live Postgres + headed **PASS** |
| Assessment Mapping (ACD-09) | **Wave B PASS (2026-12-05)** — `PostgresAssessmentRepository` on `assessment_*` | `/college/assessments` + headed demo PASS | **40** | **30** | Rubrics/CO-PO deferred (no tables); status CHECK DRAFT/ACTIVE/RETIRED | **1** done | **1** done | Live Postgres + headed PASS |
| Academic Reporting and Analytics (ACD-10) | Dashboard **reads** PG; facts/metrics/exports still maps | No ACD page; **must not** use `/college/reports` | **8** (desk KPIs) | **52** | **2–4** if persist facts/jobs | Extend + optional fact repo | **1** (`/college/academic-analytics`) | Live dashboard + headed |

**Story main vs advanced method:** epic/title heuristic on authoritative CSVs (security, RBAC, audit, observability, SLO, disaster recovery, idempotency, event integration, encryption, export/analytics engines → **advanced**; definition, CRUD, lifecycle, catalog, roster, marking, conflict UI → **main**). Totals always **669**. Attendance main-flow for a *usable desk* is higher than the strict regex (~sessions + marking + corrections); both figures noted.

---

## Proposed wave order

**Confirm owner order with one addition and one sequencing note.**

| Wave | Scope | Why |
|---|---|---|
| **A** | Course Management (ACD-01) **satellites** + Subject Management (ACD-03) **satellites + live Postgres tests + college pages** | Courses and subjects are the academic identity spine. Curriculum, assessment, timetable joins, and analytics all reference them. ACD-03 already has `PostgresSubjectRepository` but no live Postgres test and no page. |
| **B** | Curriculum Management (ACD-02) + Assessment Mapping (ACD-09) | Curriculum FK targets subjects/programs; assessment structures FK to `curriculum_versions` + `subjects` (`20_tables.sql`). Wire unused `acd.curricula*` / `assessment_*` after Wave A identities exist. |
| **C** | Academic Calendar (ACD-07) + Learning Resources (ACD-08) | **COMPLETE / PASS (2026-12-05).** B2/B3 wired: LR → `lms.*`/`lms07.*`; Calendar → `core.calendars*` + `acd.calendar_terms` with `acd01`/`acd09` op split. Evidence: `docs/reports/ACD_WAVE_C_IMPLEMENTATION_CLOSURE_REPORT.md`. |
| **D** | Academic Reporting and Analytics (ACD-10) **college page** + **`start_stack.ps1` for all ACD services** (add Curriculum 8084, Calendar 8089, Learning Resources 8090, Assessment 8091) | Analytics dashboard already reads attendance/timetable/courses; needs upstream data + a non-colliding page. Startup for missing services is required before any headed demo of B/C modules. **B4** (RAM/JVM) must be cleared before expanding supervisor. ACD-10 export remains **fail-closed** until a separate matrix capability decision. |
| **E** | Headed proofs for existing Batch (`/college/batches`), Timetable (`/college/timetable`), Attendance (`/college/attendance`) | Screens already Screen-ready in reconciliation; **0 Demo-verified**. Prove 1440×900 demos. **Before or inside E:** Batch master persistence gap and Timetable SSR `@/lib/db` deviation are carry-over fixes (not new modules). **R04 write cutover** must not run until replacement desks for R05/R07/R08/R09/R10 pass E2E (Decision 6). |

**Not reordered.** Owner Wave A→E is correct for dependencies. **Do not** put Analytics UI before Waves A–C if the desk must show non-empty academic KPIs. **Do not** confuse Campus Resources (CADM-05) or College Reporting (CADM-06) with ACD-08 / ACD-10.

**Wave prerequisites (progressive):** Documentation baseline is accepted (**done**). For **each** wave, clear **G-AUTH-01** / **G-ID-01** / **G-XW-01** **for the services in that wave** before those services are implementation-ready — not a permanent “Wave A only” limit, and not a requirement to finish later-wave services first.

**G-AUTH-02** (shared-family resource-type separation) is **additional** where one permission family spans multiple resource types — not a substitute for G-AUTH-01:
- **Wave A:** Course (`acd03.*`) **yes**; Subject (`acd04.*`) **no** (ordinary G-AUTH-01 only).
- **Wave B:** Curriculum (`acd03.*`) and Assessment (`acd09.*`) **yes**.
- **Wave C:** Calendar term-planning (`acd09.*`) **yes**; calendar roots/working-days/events stay `acd01.*` under G-AUTH-01 / G-CAL-01.
- **Wave E:** Timetable schedule (`acd09.*`) **yes**; faculty allocation `acd05.*`; combined ops need both.

Course RLS gates (G-CRS-01/02) apply to **Course Management** in Wave A only. **G-CRS-01 PASS** and **G-CRS-02 PASS (2026-12-05).** **Wave A CLOSED COMPLETE / PASS (2026-12-05):** `docs/reports/ACD_WAVE_A_IMPLEMENTATION_CLOSURE_REPORT.md` — catalog/offerings/policies/documents persistence, both headed demos, auth gates, live PG/RLS. See `ACD_RBAC_IMPLEMENTATION_GATES.md`.

**Optional insert (carry-over, not a new wave):** Batch Management (ACD-04) **batch master** PostgreSQL writes + live Postgres test — page already exists; without it, Wave E demos can look empty or assignment-only.

---

## Blockers and decisions

A **blocker** = new infrastructure, dramatic design change, or new tool. Everything else is **carry-over**.  
**Owner Decisions V1.1** close several *design* blockers; **implementation gates** remain (see below and `ACD_RBAC_IMPLEMENTATION_GATES.md`).

| # | Type | Status after V1.1 | Item |
|---|---|---|---|
| **B1** | Design **decided**; implementation **open** | **Crosswalk accepted** (repo ≠ matrix numbering). Canonical families: Course+Curriculum → `acd03.*`; Subject → `acd04.*`; Batch → `acd07.*`; Timetable → `acd09.*` (+ `acd05.*` for faculty allocation); Attendance → `acd08.*`; Calendar → `acd01.*`/`acd09.*` by operation; Learning Resources → `lms07.*`; Assessment → `acd09.*`; Analytics → `acd10.*`. No new keys for numbering cosmetics. **Not runtime proof.** Remaining: shared IAM contract adoption, Java key+scope checks, Course RLS DEV verify→correct to `acd03.*`, R04 desk replacement before write cutover, fail-closed ACD-10 export, `ACADEMIC_ADMIN` alias retirement. |
| **B2** | Design **decided**; implementation **open** | Learning Resources ownership = **LMS-07 / `lms.*` / `lms07.*`**. No `acd08.*` for Learning Resources. Wire Postgres + Java auth still required (Wave C). |
| **B3** | Design **decided**; implementation **open** | Calendar = wire **`core.calendars*` + `acd.calendar_terms`** (no parallel invented `acd` calendar roots). Operation split Structure (`acd01`) vs terms/planning (`acd09`). |
| **B4** | **Closed / Wave D PASS** | Remeasured 2026-12-05: free RAM 4.06 GB ≥ 3.0 GB; supervisor +8084/8089/8090/8091 expanded and verified — see `ACD_WAVE_D_G_RAM_01_CAPACITY.md`. |
| **C1** | Carry-over | Wire existing unused `acd.*` / `lms.*` tables; extend repositories; add college pages/BFFs; add live Postgres tests; headed demos; seed data; fix Timetable page off `@/lib/db`; Batch master persistence; Mongo wording left on in-memory modules; registry path typos. |
| **C2** | Carry-over | Stitch packs exist for batches/timetable/attendance (+ tokens in `academic_operations_calm_admin`); **no** dedicated Stitch screens for courses/curricula/subjects/calendar/learning-resources/assessments/ACD analytics. Copy Batch/Attendance pattern + token sheet unless owner later requires Stitch generation (**that** would elevate to blocker). |
| **C3** | Design **decided**; rollout **open** | R04 View-only on ACD. Current desks use `college_admin` writes = **temporary deviation** until replacement desks E2E-ready; then cut over. Do not permanently elevate R04. |
| **C4** | Carry-over + identity gate | Gateway routes all ten ACD prefixes (`GatewayConfig.java` ~L97–167). Identity strip/reinject exists (`GatewayHmacProtocol.STRIPPED_INBOUND_HEADERS`); ACD must verify HMAC and not trust raw headers. Further gateway changes = STOP-and-confirm. |

**Do not stop for small carry-over items** once design decisions are recorded; **do** stop for open implementation gates listed in `ACD_RBAC_IMPLEMENTATION_GATES.md`.

---

## Persistence honesty — modules not in prior pass (ACD-03, 04, 05, 06, 10)

| Module | Every durable entity in PostgreSQL? | Named live PostgreSQL test? | Verdict |
|---|---|---|---|
| Subject Management (ACD-03) | **No** — only `Subject` → `acd.subjects`; versions/prereqs/equivalences/metadata/history/idempotency in maps (`SubjectDomainService` L30–46) | **No** live class (only integration/unit) | **Gap** |
| Batch Management (ACD-04) | **No** — only assignments → `acd.batch_students`; batch/roster/capacity/split-merge in maps (`BatchDomainService` L30–47) | **No** — `BatchAssignmentRelationalTest` uses **in-memory** repo | **Gap** |
| Timetable Management (ACD-05) | **Partial** — timetables/versions/entries (+ section_faculty) via `PostgresTimetableRepository`; conflicts/templates/legacy maps still local | **Yes** — `LivePostgresTimetablePersistenceTest`, `LiveTimetableCatalogAuditTest` | **Partial OK for screen; satellites remain** |
| Attendance Management (ACD-06) | **Partial** — sessions/records/corrections PG; summaries/catalog/outbox maps local | **Yes** — `LivePostgresAttendancePersistenceTest`, `LivePostgresAttendanceCorrectionsTest`, `LiveAttendanceCatalogAuditTest` | **Partial OK for screen** |
| Academic Reporting and Analytics (ACD-10) | **Partial** — dashboard KPI **reads** via `PostgresAnalyticsDashboardRepository`; facts/metrics/export jobs in maps | **Yes** — `LivePostgresAnalyticsDashboardTest` (gated write flag) | **Partial; page missing** |

---

## Schema `acd` inventory (canonical DDL)

**Proof:** `database/migrations/Scripts_V3.0/20_tables.sql` L2493–3245 (`create table acd.*`).

| Table | Used by active JDBC repo today? |
|---|---|
| `acd.programs` | Read (Course Management FK check) |
| `acd.courses`, `acd.course_program_map` | **Yes** — Course Management |
| `acd.course_versions`, `acd.course_prerequisites`, `acd.course_offerings` | **Schema yes / Java write path no** (satellites in maps) |
| `acd.subjects` | **Yes** — Subject Management |
| `acd.subject_versions`, `acd.subject_equivalencies`, `acd.subject_prerequisites`, `acd.subject_change_requests`, `acd.subject_course_map` | Unused by Java JDBC |
| `acd.curricula`, `acd.curriculum_versions`, `acd.curriculum_subjects` | Unused (Curriculum Management in-memory) |
| `acd.calendar_terms` | Unused by Calendar service JDBC |
| `acd.batches` | Read on assignment path |
| `acd.batch_students` | **Yes** — Batch assignments |
| `acd.batch_capacity_overrides` | Unused by JDBC writes |
| `acd.course_sections`, `acd.section_faculty` | Timetable joins / faculty writes |
| `acd.enrollment_rules`, `acd.section_enrollments` | Unused by ACD services reviewed |
| `acd.timetables`, `acd.timetable_versions`, `acd.timetable_entries` | **Yes** — Timetable |
| `acd.timetable_conflicts` | Catalog/audit interest; not primary write path |
| `acd.attendance_sessions`, `acd.attendance_records`, `acd.attendance_corrections` | **Yes** — Attendance |
| `acd.assessment_structures`, `acd.assessment_components` | Unused (Assessment Mapping in-memory) |

**Outside `acd` but relevant:** `core.calendars*` (Calendar); `lms.resources*` (Learning Resources); analytics has **no** dedicated fact tables wired — dashboard aggregates from attendance/timetable/courses.

---

## Per-module evidence packs

### Course Management (ACD-01) — port **8083**

| Topic | Evidence |
|---|---|
| **Startup** | **Yes** in `start_stack.ps1` L442–455, supervisor L827–835; `-Dcampx.persistence.mode=postgres` |
| **Durable now** | Course rows → `acd.courses` (+ `acd.course_program_map`); HOD scope via `core.departments` / `hrm.employees` / `iam.user_profiles` |
| **Still in-memory satellites** (`CourseDomainService` L25–44) | `courseVersions`, `prerequisites`, `courseCatalog`, `batchOfferings`, `accreditations`, `attendancePolicies`, `evaluationPolicies`, `documents`, `idempotencyRecords`, `inboxEvents`; plus lists: histories, outbox, DLQ, departmentAssociations, curriculumMaps, subjectMappings, archiveRecords. (`courses` map remains for in-memory mode.) |
| **Live PG tests** | `PostgresCourseRepositoryTest`, `PostgresHodDepartmentScopeTest`, `PostgresCourseRestrictedIdentityRlsIntegrationTest` |
| **API** | ~51 handlers in `CourseController.java` — create/list/read/update/delete/search/catalog/archive/lifecycle/bulk **covered** |
| **Stories** | 66; main **44** / advanced **22**. Main epics: Definition & Identity (9), Version & Lifecycle (6), Prerequisites (5), Catalog (4), Batch Offerings (3), … Advanced: Security/RBAC/Audit (6), Event Integration (5), Accreditation (3), E2E (3) |
| **RBAC (V1.1)** | Canonical family **`acd03.*`** (matrix **ACD-03 Course/Curriculum**). Posture: Matrix §11.1 ACD-03 + V1.1 crosswalk — no second informal role table. **G-AUTH-01** ordinary checks apply. **G-AUTH-02** also applies: shared family with Curriculum — Course write must not authorize Curriculum write. Course RLS must converge to `acd03.*` after DEV verification (G-CRS-*). Historical RLS/tests may still say `acd01.*` until corrected. |
| **Screen** | **None.** Propose **`/college/courses`**. Stitch: none dedicated; use `academic_operations_calm_admin` tokens + Batch/Attendance pattern |
| **Cross-module** | Publishes events; HOD scope consumed by CADM services over HTTP. No ACD-to-ACD sync HTTP in main |
| **Demo seed** | 8–12 courses across 2 departments; 2–3 with prerequisites; 1 archived; tags in `metadata` |

---

### Curriculum Management (ACD-02) — port **8084**

| Topic | Evidence |
|---|---|
| **Startup** | **No** in `start_stack.ps1` / `$targetPorts` |
| **Durable now** | **None** — all `ConcurrentHashMap` (`CurriculumDomainService` L27–50) |
| **Tables** | `acd.curricula`, `curriculum_versions`, `curriculum_subjects` exist, **unused** |
| **API** | ~31 handlers — create/list/read/delete/retire/publish workflow **covered**; update via draft version PUT |
| **Stories** | 67; main **38** / advanced **29**. Main: Version Mgmt (8), Semester/Subject Mapping (7), Definition (5), Approval/Publish (5). Advanced: Security (7), Observability (7), Events (5) |
| **RBAC (V1.1)** | Canonical family **`acd03.*`** (matrix **ACD-03 Course/Curriculum**), same family as Course Management. Posture: Matrix §11.1 ACD-03 + V1.1 crosswalk (includes `approve` where applicable). **Not** `acd02.*` (Program Management is outside this wave). **G-AUTH-01** + **G-AUTH-02** (Curriculum write must not be authorized by Course write grants). |
| **Screen** | **None.** Propose **`/college/curricula`** |
| **Cross-module** | In-memory course/subject registries; outbox relay HTTP to broker; Batch consumes curriculum-published events |
| **Demo seed** | 2 curricula × 2 versions; subjects linked per semester; one published |

---

### Subject Management (ACD-03) — port **8085**

| Topic | Evidence |
|---|---|
| **Startup** | **Yes** L505–518; postgres mode |
| **Durable now** | `Subject` → `acd.subjects` via `PostgresSubjectRepository` |
| **Still maps** | versions, metadata, prerequisites, equivalences, history, outbox/DLQ, idempotency (`SubjectDomainService` L30–46) |
| **Live PG test** | **Missing** |
| **API** | ~40 branches — create/list/search/read/update/delete/catalog/status **covered** |
| **Stories** | 66; main **36** / advanced **30** |
| **RBAC (V1.1)** | Canonical family **`acd04.*`** (matrix **ACD-04 Subject Management**). Repo ACD-03 ≠ matrix ACD-04 by numbering only. Posture: Matrix §11.1 ACD-04 + V1.1 crosswalk. **G-AUTH-01** only (actor, permission, tenant/college, resource scope). **Not** under G-AUTH-02 — `acd04.*` is not a shared multi-service family with Course/Curriculum. |
| **Screen** | **None standalone** (batches page fetches subjects). Propose **`/college/subjects`** |
| **Demo seed** | 15–20 subjects; versions; 3 prerequisite chains; catalog tags |

---

### Batch Management (ACD-04) — port **8086**

| Topic | Evidence |
|---|---|
| **Startup** | **Yes** L463–476 (reconciliation note “not in start_stack” is **stale**) |
| **Durable now** | Student assignments → `acd.batch_students` |
| **Still maps** | Batch, roster, capacity, split/merge, outbox/inbox, idempotency |
| **Live PG test** | **Missing** (relational test uses in-memory) |
| **API** | create/list/search/read/update/archive/open/close + event inbox **covered** |
| **Stories** | 63; main **33** / advanced **30** |
| **RBAC (V1.1)** | Canonical family **`acd07.*`** (matrix **ACD-07 Section/Batch**). Posture: Matrix §11.1 ACD-07 + V1.1 crosswalk. |
| **Screen** | **Yes** — `frontend/src/app/(dashboard)/college/batches/page.tsx` (gateway fetch). Stitch: `docs/design/stitch/cadm_batches/` |
| **Pattern note** | RSC → gateway (good copy source) |
| **Demo seed** | 4 batches; 20–40 `batch_students`; capacity override example |

---

### Timetable Management (ACD-05) — port **8087**

| Topic | Evidence |
|---|---|
| **Startup** | **Yes** L484–497 |
| **Durable now** | Timetable aggregate PG; membership port reads `acd.batch_students` |
| **API** | create/list/entries/publish/conflicts/my/export **covered** |
| **Stories** | 66; main **38** / advanced **28** |
| **RBAC (V1.1)** | Timetable create/modify/schedule → **`acd09.*`** (matrix **ACD-09 Academic Planning**) under **G-AUTH-01** + **G-AUTH-02** (schedule write ≠ Assessment / Calendar-term write). Faculty assign/reassign/remove on `acd.section_faculty` → **`acd05.*`** (matrix **ACD-05 Faculty Allocation**, G-AUTH-01). Combined allocation+schedule ops need **both** `acd05.*` and `acd09.*`. Posture: Matrix §11.1 ACD-09 / ACD-05 + V1.1. CADM-09 must not authorize the same writes via independent `adm09.*` bypass. |
| **Screen** | **Yes** `/college/timetable` (+ faculty/student). Stitch: `cadm_timetable`, `faculty_timetable`, `student_timetable` |
| **Architecture deviation** | Page SSR uses `@/lib/db` raw SQL — carry-over: move to gateway like Attendance |
| **Demo seed** | 1 published timetable; 20+ entries; 1 intentional conflict case |

---

### Attendance Management (ACD-06) — port **8088**

| Topic | Evidence |
|---|---|
| **Startup** | **Yes** L523–536 |
| **Durable now** | sessions/records/corrections PG |
| **Still maps** | summaries, some legacy caches |
| **API** | sessions CRUD, records, corrections, report/export **covered** |
| **Stories** | 82; usable-desk main ~sessions/marking/corrections; many security/obs/event advanced |
| **RBAC (V1.1)** | Canonical family **`acd08.*`** (matrix **ACD-08 Attendance**). Repo ACD-06 ≠ matrix ACD-06; **do not** use `acd06.*` (Student Academic Profile). Posture: Matrix §11.1 ACD-08 + V1.1. Metrics named `acd06_*` are observability only. |
| **Screen** | **Yes** `/college/attendance` + BFF under `api/college/attendance/*`. Stitch: `cadm_attendance`, faculty/student packs |
| **Pattern note** | **Preferred copy:** page + BFF + `fetchFromGateway` + role allowlist (also mirrors CADM-05/06) |
| **Demo seed** | Open sessions for current week; marked records; 1 correction pending |

---

### Academic Calendar (ACD-07) — port **8089**

| Topic | Evidence |
|---|---|
| **Startup** | **No** |
| **Durable now** | **None** (`CalendarDomainService` maps) |
| **Tables** | Wire decision B3: `core.calendars*` + `acd.calendar_terms` |
| **API** | calendars/terms/events create/list/read/update/publish/validate **covered** (~20+) |
| **Stories** | 64 (`ACD-07_Authoritative_User_Stories.csv`); main **38** / advanced **26** |
| **RBAC (V1.1)** | **Split families — not one undifferentiated set.** Calendar root / academic-year structure / working days / institutional events & holidays → **`acd01.*`** (**G-AUTH-01**). Academic terms / semester definitions / term dates & planning / term-to-program/course planning → **`acd09.*`** (**G-AUTH-01** + **G-AUTH-02** vs other `acd09.*` resource types). Posture: Matrix §11.1 ACD-01 and ACD-09 + V1.1 Decision 4. No new keys. |
| **Screen** | **None.** Propose **`/college/academic-calendar`** (avoid generic `/college/calendar` if ambiguous) |
| **Demo seed** | Current academic year; 2 terms; 8–10 events; working days |

---

### Learning Resources (ACD-08) — port **8090**

| Topic | Evidence |
|---|---|
| **Startup** | **No** |
| **Durable now** | **None** |
| **Tables** | Prefer **`lms.resources*`** (exist L3404+) after B2; not under `acd` |
| **API** | resources create/list/search/publish/archive/versions/access **covered** |
| **Stories** | 65 (REFINED CSV); main **33** / advanced **32** |
| **RBAC (V1.1)** | Canonical family **`lms07.*`** (matrix/catalogue **LMS-07 Resources Management**). Repo ACD-08 ≠ matrix ACD-08. **Do not** use `acd08.*`, `acd09.*`, or invent new LMS keys for this service. Posture: Matrix §7 / §11.2 LMS domain + V1.1 crosswalk / Build Plan B2. |
| **Screen** | **None.** Propose **`/college/learning-resources`**. **Forbidden collision:** `/college/resources` = Campus Resources (CADM-05) |
| **Cross-module** | In-memory Subject/Curriculum/Calendar reference clients — replace with published HTTP later |
| **Demo seed** | 10 resources; 2 versions; 3 access grants; tags |

---

### Assessment Mapping (ACD-09) — port **8091**

| Topic | Evidence |
|---|---|
| **Startup** | **No** |
| **Durable now** | **None** |
| **Tables** | `acd.assessment_structures`, `acd.assessment_components` unused |
| **API** | assessments CRUD-ish + components/mappings + publish/retire **covered** |
| **Stories** | 70; main **40** / advanced **30** |
| **RBAC (V1.1)** | Canonical family **`acd09.*`** (matrix **ACD-09 Academic Planning**). **G-AUTH-01** + **G-AUTH-02**: shared with Timetable schedule and Calendar term-planning — Assessment write must not authorize those (or reverse). Posture: Matrix §11.1 ACD-09 + V1.1. |
| **Screen** | **None.** Propose **`/college/assessments`** |
| **Demo seed** | 3 structures; components summing to 100%; 2 outcome mappings |

---

### Academic Reporting and Analytics (ACD-10) — port **8092**

| Topic | Evidence |
|---|---|
| **Startup** | **Yes** L541–554 |
| **Durable now** | Dashboard **read** aggregates from attendance/timetable/courses; facts/exports in maps |
| **API** | dashboards/KPIs/attendance/timetable/progression/export **covered** (~17 business + ops) |
| **Stories** | 60; main **8** (desk) / advanced **52** (ingestion, export engine, projections) |
| **RBAC (V1.1)** | Canonical family **`acd10.*`** (matrix **ACD-10 Monitoring & Analytics**) for view/manage/review/write as granted. **Export:** fail-closed for **all** roles until a separate matrix/capability decision — do **not** invent `acd10.export`; View does **not** authorize export; CADM-06 export is not a substitute. Posture: Matrix §11.1 ACD-10 + V1.1 Decision 11. |
| **Screen** | **None.** Propose **`/college/academic-analytics`**. **Forbidden collision:** `/college/reports` = College Reporting (CADM-06) |
| **Demo seed** | Relies on Attendance/Timetable/Course seed; optional synthetic KPI rows if facts persisted |

---

## Screen / BFF patterns to copy

| Pattern | Path | Use when |
|---|---|---|
| **Attendance (preferred)** | `(dashboard)/college/attendance/*` + `api/college/attendance/*` | New ACD desks: BFF → API Gateway → Java; role checks in BFF |
| **Batches** | `college/batches/page.tsx` | RSC list via gateway without BFF (acceptable for read-heavy desks) |
| **CADM-05 Campus Resources** | port **8111**; BFF `api/college/resources/route.ts` + middleware allowlist | Role Set + `fetchFromGateway` + `view=` query |
| **CADM-06 Reporting** | port **8112**; BFF `api/college/reports/route.ts` | Same for analytics-style tabs |
| **Avoid** | Timetable page `@/lib/db` | Architecture deviation — do not copy for new pages |

**Proposed routes (non-colliding):**

| Module | Route |
|---|---|
| Course Management (ACD-01) | `/college/courses` |
| Curriculum Management (ACD-02) | `/college/curricula` |
| Subject Management (ACD-03) | `/college/subjects` |
| Academic Calendar (ACD-07) | `/college/academic-calendar` |
| Learning Resources (ACD-08) | `/college/learning-resources` |
| Assessment Mapping (ACD-09) | `/college/assessments` |
| Academic Reporting and Analytics (ACD-10) | `/college/academic-analytics` |

Existing: `/college/batches`, `/college/timetable`, `/college/attendance`.

---

## Cross-module reads (published API only)

| Consumer | Reads | Mechanism today | Target |
|---|---|---|---|
| Batch Management (ACD-04) | Curriculum / Course lifecycle | HTTP **event inbox** handlers | Keep events; optional pull APIs |
| Timetable Management (ACD-05) | Batch membership | **JDBC** `acd.batch_students` (not HTTP) | Prefer published Batch API long-term (carry-over) |
| Assessment Mapping (ACD-09) | Course/Curriculum/Subject | **In-memory** reference clients | Published GET APIs |
| Learning Resources (ACD-08) | Subject/Curriculum/Calendar | **In-memory** stubs | Published GET APIs |
| Academic Reporting (ACD-10) | Attendance/Timetable/Courses | **SQL aggregates** in analytics repo | Keep read-model; no cross-schema writes |
| CADM-02/04/06 | HOD department scope | HTTP → Course Management `GET .../hod-department-scope` | Keep |

**Rule for build:** no new direct cross-schema writes from UI; services own their tables; peers use gateway-published APIs or versioned events.

---

## Demo data (DEV-only, synthetic)

Minimum pack so desks are not empty lists:

1. **Identity spine:** 2 departments, 2 programs, 10 courses, 20 subjects, 2 curricula with published versions.  
2. **Delivery:** 4 batches with rosters; 1 timetable with entries; attendance sessions + marks for current week.  
3. **Calendar / LMS / Assessment:** year + terms + events; 10 learning resources; 3 assessment structures.  
4. **Analytics:** populated by reading the above (no production data).

Scripts should follow existing seed style (`scripts/dev/*seed*`) — **not built in this step**.

---

## Startup matrix (current)

| Module | Port | In `start_stack.ps1`? | Persistence flag when started |
|---|---|---|---|
| Course Management (ACD-01) | 8083 | Yes | `-Dcampx.persistence.mode=postgres` |
| Curriculum Management (ACD-02) | 8084 | **Wave B yes (manual/lean)** | postgres when `-Dcampx.persistence.mode=postgres` |
| Subject Management (ACD-03) | 8085 | Yes | postgres |
| Batch Management (ACD-04) | 8086 | Yes | postgres |
| Timetable Management (ACD-05) | 8087 | Yes | postgres |
| Attendance Management (ACD-06) | 8088 | Yes | postgres |
| Academic Calendar (ACD-07) | 8089 | **Yes (manual Wave C)** | postgres (`CAMPX_PERSISTENCE_MODE`) |
| Learning Resources (ACD-08) | 8090 | **Yes (manual Wave C)** | postgres (`CAMPX_PERSISTENCE_MODE`) |
| Assessment Mapping (ACD-09) | 8091 | **Wave B yes (manual/lean)** | postgres when `-Dcampx.persistence.mode=postgres` |
| Academic Reporting and Analytics (ACD-10) | 8092 | Yes | postgres (dashboard) |

Wave D adds 8084, 8089, 8090, 8091 to `$targetPorts`, launch blocks, health checks, and supervisor watches.

---

## Definition of “finished” (for later build waves)

For each module:

1. Durable entities needed for the **main-flow college desk** survive process restart on DEV PostgreSQL.  
2. Named live Postgres test (or extend existing) for those entities.  
3. Module-owned college page + BFF/gateway path (non-colliding routes).  
4. Service in `start_stack.ps1` with postgres mode.  
5. Headed 1440×900 demo evidence under `docs/demos/<Story-ID>/` (or agreed ACD demo pack).  
6. Reconciliation statuses updated only after evidence.

Advanced stories (SLO, DR, deep observability) may remain Partial without blocking “usable desk finished.”

---

## Finish

**Plan path:** `docs/reports/ACD_BUILD_PLAN.md`

**Design blockers after Owner Decisions V1.1:**

| ID | Design | Implementation still needed |
|---|---|---|
| **B1** | Crosswalk + 13 decisions **accepted** | Shared auth, trusted identity on ACD, Course RLS DEV sequence → `acd03.*`, R04 desk cutover, export fail-closed, alias retirement |
| **B2** | Learning Resources → **`lms.*` / `lms07.*`** | Persist + authorize (Wave C) |
| **B3** | Calendar → **`core.*` + `acd.calendar_terms`** + op split | Wire + authorize (Wave C) |
| **B4** | **Closed** | G-RAM-01 PASS 2026-12-05; supervisor expansion verified |

**Build not started.** Documentation alignment only. See `docs/reports/ACD_RBAC_IMPLEMENTATION_GATES.md`.
