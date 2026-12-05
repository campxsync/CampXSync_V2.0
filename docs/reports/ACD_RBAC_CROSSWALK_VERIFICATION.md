# ACD RBAC Crosswalk Verification (READ-ONLY)

**Date:** 2026-12-05  
**Branch:** `feature/java-backend-integration` (unchanged; no Git operations)  
**Mode:** Evidence-backed investigation only. No code, migration, grant, schema, or catalogue changes. No database connection for this pass.  
**Stop:** Report for owner review. Do not implement RBAC changes without explicit owner approval.

### Classification legend

| Tag | Meaning |
|---|---|
| **VERIFIED** | Supported by repository file evidence in this pass |
| **CSV-REPORTED** | Present in Part-B permission map (live-holdings snapshot) but not re-queried against DEV DB here |
| **MATRIX-DEFINED** | Specified in Enterprise RBAC Matrix v3.0 |
| **INFERENCE** | Reasoned interpretation; not independently proven as owner intent |
| **OWNER-DECISION REQUIRED** | Cannot be settled without owner approval |

### Authoritative sources used

| # | Path | Status |
|---|---|---|
| 1 | `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` | **Found and used** |
| 2 | `docs/audits/rbac-coverage/Part-B_permission-map.csv` (+ companion `.md`) | **Found and used** |
| 3 | Catalogue seed `database/migrations/Scripts_V3.0/80_seed.sql` | Used as file-level catalogue definition (not live DB) |
| 4 | RLS `database/migrations/Scripts_V3.0/60_rls.sql` + `V20261011_01__fix_acd01_courses_rls_policies.sql` | Used for key→table enforcement evidence |
| 5 | Java ACD services, API Gateway routes, frontend college pages/BFFs | Used for application-layer auth behaviour |

Owner-supplied copies named `CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0(20261205-113227).md` and `Part-B_permission-map.csv` were treated as the same families as (1) and (2); the **repository paths above** were the files inspected.

---

## 1. Executive summary

**VERIFIED:** Repository Academic services are numbered Course→Curriculum→Subject→Batch→Timetable→Attendance→Calendar→Learning Resources→Assessment→Analytics (ports 8083–8092). The Enterprise Matrix §11.1 and Part-B `acd01`…`acd10` keys use a **different** functional numbering (Academic Structure→Program→Course/Curriculum→Subject→Faculty Allocation→Student Academic Profile→Section/Batch→Attendance→Academic Planning→Monitoring).

**VERIFIED:** Part-B and seed catalogue both list **exactly 73** `acd*` keys; keys match 1:1 between CSV and `80_seed.sql` (no CSV-only / seed-only ACD keys). Seed stores only `(code, module, action)` — plain-language meanings come from Part-B / matrix labels, not from the seed.

**VERIFIED:** Application-layer ACD Java controllers and domain services authorize primarily by **role name strings** (`ACADEMIC_ADMIN`, `COLLEGE_ADMIN`, `DEPARTMENT_HEAD`, …), **not** by `acdNN.*` permission keys. Frontend college desks gate on `college_admin` (and faculty where noted). Gateway routes by path prefix; it does not check `acd*` keys in the handlers inspected.

**VERIFIED:** PostgreSQL RLS policies **do** reference `acd*` / `lms07*` keys. That is the main place permission keys are enforced for academic tables — but only when JDBC runs as `authenticated` with JWT claims. Role-name Java checks can still allow a caller that RLS later rejects (documented in prior RBAC audits).

**OWNER DECISIONS (documentation):** Crosswalk and related policy choices were **accepted as Owner Decisions V1.1** on 2026-12-05 (see section **Owner Decisions V1.1 — Accepted** below). Acceptance is a **design baseline only** — it does **not** mean runtime enforcement, migrations, grants, or Java checks have been implemented.

**Do not rename keys or change grants from this report alone.**

---

## 2. Repository ACD service inventory

**VERIFIED** from service directories, `GatewayConfig.java` (≈L14–23, L97–167), `start_stack.ps1`, and `ACD_RECONCILIATION_REPORT.md`.

| Repo ID | Plain-language service name | Directory | Default port | Gateway prefixes (examples) | College UI |
|---|---|---|---|---|---|
| **ACD-01** | Course Management | `services/academic-services/course-management-service` | 8083 | `/api/v1/courses`, `/api/v1/academics/courses` | None |
| **ACD-02** | Curriculum Management | `services/academic-services/curriculum-service` | 8084 | `/api/v1/curricula` | None |
| **ACD-03** | Subject Management | `services/academic-services/subject-management-service` | 8085 | `/api/v1/subjects` | Partial via `/college/batches` |
| **ACD-04** | Batch Management | `services/academic-services/batch-management-service` | 8086 | `/api/v1/batches`, `/api/v1/academics/batches` | `/college/batches` |
| **ACD-05** | Timetable Management | `services/academic-services/timetable-management-service` | 8087 | `/api/v1/timetables`, `/api/v1/academics/timetables` | `/college/timetable` (+ faculty/student) |
| **ACD-06** | Attendance Management | `services/attendance-services/attendance-service` | 8088 | `/api/v1/attendance`, `/api/v1/academics/attendance` | `/college/attendance` (+ faculty) |
| **ACD-07** | Academic Calendar | `services/academic-services/academic-calendar-service` | 8089 | `/api/v1/calendars`, `/terms`, `/events` | None |
| **ACD-08** | Learning Resources | `services/lms-services/learning-resource-service` | 8090 | `/api/v1/resources`, `/api/v1/academics/resources` | None (**not** `/college/resources` = CADM-05) |
| **ACD-09** | Assessment Mapping | `services/academic-services/assessment-mapping-service` | 8091 | `/api/v1/assessments` | None |
| **ACD-10** | Academic Reporting and Analytics | `services/analytics-services/analytics-service` | 8092 | `/api/v1/analytics`, `/dashboards`, `/kpis` | None (**not** `/college/reports` = CADM-06) |

**VERIFIED — metrics namespace ≠ permission namespace:** Attendance metrics emit `acd06_*` (`Attendance` `MetricsCollector`); Learning Resources metrics emit `acd08_*` (`Resource` `MetricsCollector`). Those prefixes follow **repo** IDs, while Part-B `acd06` / `acd08` mean **Student Academic Profile** / **Attendance** under the matrix. Treat metric names as operational labels only.

---

## 3. Permission map findings and counts

**Source:** `docs/audits/rbac-coverage/Part-B_permission-map.csv`  
**Companion narrative:** `docs/audits/rbac-coverage/Part-B_permission-map.md`

| Metric | Value | Class |
|---|---|---|
| Total permission rows (incl. `*`) | **571** | CSV-REPORTED / file-count **VERIFIED** |
| ACD-related rows (`acd*`) | **73** | **VERIFIED** |
| `matrix_target_service` values for ACD | ACD-01…ACD-10 (one family per prefix) | **VERIFIED** |
| All ACD `matrix_R03_action` | **REMOVE** (73/73) | **VERIFIED** |
| ACD `matrix_R04_action` | REMOVE M/W **10**; KEEP (V/E scoped) **25**; N/A **38** | **VERIFIED** |
| CSV-reported holders among ACD keys | R03 **35** YES; R04 **35** YES; R05 **27** YES; R07 **27** YES | **CSV-REPORTED** (snapshot of live templates at audit time) |

### Exact ACD key families (**VERIFIED** from CSV + seed)

| Prefix | Count | Part-B plain-language module label | Actions present |
|---|---|---|---|
| `acd01` | 7 | Academic Structure | manage, review, view, view.all, view.own, write, write.own |
| `acd02` | 8 | Program Management | + **approve** |
| `acd03` | 8 | Course & Curriculum | + **approve** |
| `acd04` | 7 | Subject Management | (no approve) |
| `acd05` | 8 | Faculty Allocation | + **approve** |
| `acd06` | 7 | Student Academic Profile | (no approve) |
| `acd07` | 7 | Section & Batch Management | (no approve) |
| `acd08` | 7 | Attendance Management | (no approve) |
| `acd09` | 8 | Academic Planning | + **approve** |
| `acd10` | 6 | Academic Monitoring & Analytics | manage, review, view, view.all, view.own, write (**no write.own**) |

**No `acd*.export` keys** in CSV or seed (**VERIFIED**). Matrix Export (E) for College Admin on Monitoring is role-letter posture only (**MATRIX-DEFINED**).

**Duplicates / ambiguity inside CSV:** No duplicate `permission_key` values among the 73 ACD rows (**VERIFIED**). Ambiguity is **cross-system numbering**, not duplicate CSV rows.

**Related non-ACD keys that collide with repo “academic” surfaces:**

| Key family | Part-B target | Relevance |
|---|---|---|
| `adm09.*` (8 keys) | CADM-09 Timetable Management | Matrix §9 lists CADM-09 Timetable; repo Timetable is ACD-05 on :8087 |
| `lms07.*` (7 keys) | LMS-07 Resources Management | RLS on `lms.resources` uses these; repo Learning Resources (ACD-08) |

---

## 4. Permission catalogue findings

**Authoritative file-level catalogue for this pass:** `database/migrations/Scripts_V3.0/80_seed.sql` insert into `iam.permissions` (L5–79 for `acd*`).

| Check | Result | Class |
|---|---|---|
| 73 `acd*` codes in seed | Yes | **VERIFIED** |
| Seed vs Part-B ACD key set | Identical (0 csv-only, 0 seed-only) | **VERIFIED** |
| Seed columns | `code`, `module` (`acd01`…), `action` only — **no** human description column | **VERIFIED** |
| Plain-language meanings | From Part-B `plain_language_meaning` / matrix names | **CSV-REPORTED** / **MATRIX-DEFINED** |
| Live DEV grant state | Not re-queried this pass | **CSV-REPORTED** via Part-B holders only |
| `acd08.manage.own` | Referenced in `60_rls.sql` attendance delete policies; **absent** from seed/CSV 73 keys | **VERIFIED** gap (RLS references undefined key) |
| Learning resource keys | `lms07.*` in seed (≈L503–509), not `acd08.*` | **VERIFIED** |

**Inventory narrative:** `docs/iadm/iadm-03/IAM_INVENTORY.md` also states **73** `acd*` keys (**VERIFIED** citation).

Phase-2 narrow script `database/migrations/20261120000200_rbac_phase2_narrow_r04_r03.sql` seeds PRINCIPAL/DEAN with broad `acd*` grants (**VERIFIED** as file intent; live apply state not checked).

---

## 5. Code-level authorization findings

### 5.1 Java services — role names, not permission keys

| Repo service | Mechanism | Permission keys in main auth path? | Evidence |
|---|---|---|---|
| Course Management (ACD-01) | `CourseDomainService.enforceRbac(role, action, …)` role allow-list; HOD scope endpoint role check | **No** `acd01` string checks in main service | `CourseDomainService.java` ≈L1179–1244; `CourseController.java` ≈L635–699 |
| Curriculum (ACD-02) | Defaults / headers to `ACADEMIC_ADMIN` | No key checks found | `CurriculumController.java` ≈L73 |
| Subject (ACD-03) | `checkRole(...)` on mutations | No key checks | `SubjectController.java` many lines ≈L232–671 |
| Batch (ACD-04) | `assertRole(...)` including `COLLEGE_ADMIN` on assignment paths | No key checks | `BatchController.java` ≈L249–518, L592 |
| Timetable (ACD-05) | Role string helpers (`COLLEGE_ADMIN`, `DEPARTMENT_HEAD`, …) | No key checks | `TimetableController.java` ≈L101, L529–559 |
| Attendance (ACD-06) | Role string checks | No key checks; metrics prefix `acd06_` only | `AttendanceController.java` ≈L111, L645; `MetricsCollector` |
| Calendar (ACD-07) | Postgres: `acd01.*` roots/events + `acd09.*` terms (G-CAL-01); in-memory role allow-list retained | Java `UserSecurityContext` + RLS | Wave C closure 2026-12-05 |
| Learning Resources (ACD-08) | Postgres: `lms07.*` on `lms.resources` (G-LR-01); `acd08.*` rejected | Java `UserSecurityContext` + RLS | Wave C closure 2026-12-05 |
| Assessment (ACD-09) | Defaults to `ACADEMIC_ADMIN` | No key checks found | `AssessmentController.java` ≈L77, L102 |
| Analytics (ACD-10) | Role strings (`OPERATOR`, `ACADEMIC_ADMIN`, `COLLEGE_ADMIN`) | No `acd10` key checks | `AnalyticsDomainService` / `ExportService` / `UserSecurityContext` |

**Tests** for Course RLS simulate `acd01.*` identities (`CoursePersistenceAndTenantIsolationRegressionTest`) — that proves **intended RLS key usage for courses**, not controller key enforcement (**VERIFIED**).

### 5.2 Frontend

| Surface | Guard | Uses `acd*` keys? |
|---|---|---|
| `/college/batches`, `/college/timetable`, `/college/attendance` | `resolveUserRole` → require `college_admin` (attendance BFF also `faculty`) | **No** (**VERIFIED**) |
| BFFs under `api/college/attendance/*`, `api/college/timetable/*` | Role string checks; forward `X-User-Role` | **No** |

**Mismatch with matrix:** Matrix §7 / §10 / §11.1 target College Admin (R04) to **View** (not Manage) on ACD modules; college desks currently treat `college_admin` as the operating role for Timetable/Batch/Attendance writes via UI (**VERIFIED** UI behaviour vs **MATRIX-DEFINED** ceiling).

### 5.3 Gateway

`GatewayConfig.java` maps path prefixes to localhost ports. Identity forwarding is header-based (`X-User-Id`, `X-Tenant-Id`, `X-User-Role`, optional college). **No** ACD permission-key evaluation found in gateway route table setup (**VERIFIED** for config class; not a full gateway audit).

### 5.4 RLS — where keys actually appear

| Tables (examples) | Keys in `60_rls.sql` | Aligns to matrix label? |
|---|---|---|
| `core.academic_years`, `core.calendars*` | `acd01.*` | Academic Structure — **yes** (matrix ACD-01) |
| `acd.programs` | `acd02.*` | Program Management — **yes** |
| `acd.curricula*` | `acd03.*` | Course/Curriculum — **yes** |
| `acd.courses*` in **baseline** `60_rls.sql` ≈L474–477 | **`acd03.*`** | Course under Course/Curriculum — **yes for matrix ACD-03** |
| `acd.courses*` in **`V20261011_…` fix** | **`acd01.*`** | Comment claims “Course Management”; **conflicts** with baseline and with matrix naming of acd01 |
| `acd.subjects*` | `acd04.*` | Subject Management — **yes** |
| `acd.section_faculty` | `acd05.*` | Faculty Allocation — **yes** |
| `stu.students` (academic profile fields path) | `acd06.*` | Student Academic Profile — **yes** (STM also owns student identity) |
| `acd.batches`, `batch_students`, `course_sections` | `acd07.*` | Section/Batch — **yes** |
| `acd.attendance_*` | `acd08.*` | Attendance — **yes** |
| `acd.timetables*`, `calendar_terms`, `assessment_*` | `acd09.*` | Academic Planning — **yes for matrix**; **not** repo Timetable ID |
| `lms.resources` | **`lms07.*`** | LMS Resources — **not** `acd08` |

**Whether `V20261011` is applied on DEV** was not verified in this pass (no DB connect). Repo still contains both baseline `acd03` course policies and the fix migration → **OWNER-DECISION / environment verification** item.

---

## 6. Complete repository-to-matrix ACD crosswalk

Matrix role posture from §11.1 + ownership §7 (**MATRIX-DEFINED**): Domain admin = **R07 Dean + R05 Principal**; R04 = operational View (V/E on ACD-10), not module Manage.

| Repository ACD ID | Actual repository service name | Matrix ACD ID | Matrix functional name | Matching permission keys | Matrix role posture (abbrev.) | Actual code usage | Finding |
|---|---|---|---|---|---|---|---|
| ACD-01 | Course Management | **Ambiguous: ACD-03** (Course/Curriculum) **and/or ACD-01** (Academic Structure) | Course/Curriculum vs Academic Structure | Baseline RLS `acd03.*` on `acd.courses`; fix migration + Course RLS tests use `acd01.*`; Part-B labels `acd01`=Structure, `acd03`=Course & Curriculum | R05 A / R08 M / R09 W / R10 W / R25 V / R04 V (for ACD-03); Structure row differs (R05 M, R08 W) | Java **role names**; RLS keys contested | **OWNER-DECISION REQUIRED** — which prefix owns `acd.courses` |
| ACD-02 | Curriculum Management | **ACD-03** | Course/Curriculum | `acd03.*` on `acd.curricula*` (**VERIFIED** RLS) | As ACD-03 above | Java role names; no key checks; service often not in stack | **Confirmed functional match** to matrix ACD-03 (curriculum half); **number mismatch** |
| ACD-03 | Subject Management | **ACD-04** | Subject Management | `acd04.*` (**VERIFIED** RLS + Part-B) | R05 V / R08 M / R09 W / R10 W / R25 V / R04 V | Java `checkRole`; no `acd04` in Java | **Confirmed mismatch of IDs**; keys follow matrix |
| ACD-04 | Batch Management | **ACD-07** | Section/Batch Management | `acd07.*` (**VERIFIED** RLS) | R05 V / R08 M / R09 M / R10 W / R25 V / R04 V | Java `assertRole` incl. COLLEGE_ADMIN | **Confirmed ID mismatch**; keys follow matrix |
| ACD-05 | Timetable Management | **ACD-09** (RLS) **and CADM-09** (matrix §9 / `adm09.*`) | Academic Planning / CADM Timetable | Timetable tables → `acd09.*`; CADM-09 catalogue → `adm09.*` | ACD-09: R05 A / R08 M / …; CADM-09: R04 **M** | Java role names; college UI = college_admin; SSR may bypass gateway | **OWNER-DECISION REQUIRED** — ACD vs CADM ownership of :8087 |
| ACD-06 | Attendance Management | **ACD-08** | Attendance Management | `acd08.*` (**VERIFIED** RLS) | R05 V / R08 RV / R09 W / R10 W / R25 V / R04 V | Java role names; metrics wrongly `acd06_*` | **Confirmed ID mismatch**; RLS keys correct for attendance |
| ACD-07 | Academic Calendar | **Split: ACD-01** (`core.calendars*`) **+ ACD-09** (`acd.calendar_terms`) | Academic Structure + Academic Planning | `acd01.*` + `acd09.*` | Structure vs Planning postures differ | Java role names; no Postgres wiring in service yet | **OWNER-DECISION REQUIRED** — single owner key family |
| ACD-08 | Learning Resources | **None in ACD-01…10** — catalogue **LMS-07** | LMS Resources Management (§11.2) | **`lms07.*`** (RLS + Part-B); **not** `acd08.*` | LMS domain admin R07+R05 (**MATRIX-DEFINED** §7) | Java role names; metrics mislabelled `acd08_*` | **Confirmed:** repo ACD-08 ≠ matrix ACD-08; use LMS keys |
| ACD-09 | Assessment Mapping | **ACD-09** (shared with planning/timetable in RLS) | Academic Planning | `acd09.*` on `assessment_*` (**VERIFIED**) | R05 A / R08 M / R09 W / R10 W / R25 V / R04 V | Java role names; in-memory service | **Partial ID match**; key family shared with timetable/calendar_terms |
| ACD-10 | Academic Reporting and Analytics | **ACD-10** | Academic Monitoring & Analytics | `acd10.*` (catalogue); dashboard repo does not check keys in Java | R05 V / R08 RV / R09 RV / R10 V / R25 V / R04 **V/E** | Java role names; no college page | **Closest same-number match**; Export has no `acd10.export` key |

### Matrix services with no dedicated repo ACD microservice

| Matrix ID | Name | Where capability lives today | Class |
|---|---|---|---|
| ACD-02 | Program Management | `acd.programs` RLS `acd02.*`; college **Departments & Programs** UI (CADM), not an ACD Java service | **VERIFIED** table/RLS; **INFERENCE** UI ownership |
| ACD-05 | Faculty Allocation | `acd.section_faculty` RLS `acd05.*`; written from Timetable paths | **VERIFIED** |
| ACD-06 | Student Academic Profile | `stu.students` RLS `acd06.*`; STM owns identity/lifecycle | **VERIFIED** / **MATRIX-DEFINED** note in §11.1 |

---

## 7. Gaps, conflicts and unresolved questions

> **Note (2026-12-05):** Design choices listed as **OWNER-DECISION REQUIRED** in this historical section are **superseded for design** by **Owner Decisions V1.1 — Accepted** below. Implementation, DEV verification, and grant/UI cutover remain open (see `ACD_RBAC_IMPLEMENTATION_GATES.md`). Evidence in §§1–6 is unchanged.

### Confirmed mappings (functional, despite ID skew)

- Repo Subject (ACD-03) ↔ matrix Subject (ACD-04) ↔ keys `acd04.*`  
- Repo Batch (ACD-04) ↔ matrix Section/Batch (ACD-07) ↔ keys `acd07.*`  
- Repo Attendance (ACD-06) ↔ matrix Attendance (ACD-08) ↔ keys `acd08.*`  
- Repo Curriculum (ACD-02) ↔ matrix Course/Curriculum (ACD-03) for curricula tables ↔ `acd03.*`  
- Repo Learning Resources (ACD-08) ↔ **LMS-07** ↔ keys `lms07.*`  
- Repo Analytics (ACD-10) ↔ matrix Monitoring (ACD-10) ↔ keys `acd10.*` (same number)

### Confirmed mismatches

1. **Same number ≠ same module** for ACD-01…09 (except Analytics / partial Assessment).  
2. **Metrics prefixes** (`acd06_*` attendance, `acd08_*` learning resources) follow repo IDs, contradicting Part-B meanings.  
3. **Course RLS dual source:** `60_rls.sql` uses `acd03.*`; `V20261011_…` + Course tests use `acd01.*`; migration comment incorrectly calls `acd03` “Subject Management” (Subject is `acd04`).  
4. **Timetable dual ownership:** CADM-09 / `adm09.*` vs ACD-09 / `acd09.*` on `acd.timetables*`.  
5. **Java/FE authorize by role name;** catalogue keys mostly unused in app code → matrix ceilings not enforced at controller/UI.  
6. **R04 college desks** operate Timetable/Batch/Attendance as admin UI while matrix targets R04 View-only on ACD.

### Missing permission definitions

- `acd08.manage.own` referenced in attendance RLS delete policies but **not** in seed/CSV 73 keys (**VERIFIED**).  
- No `acd*.export` keys while matrix gives R04 **E** on ACD-10 (**MATRIX-DEFINED** vs catalogue).

### Missing code-level authorization checks

- No Java ACD service main path checks `iam` permission keys.  
- No frontend ACD desk checks `acd*` / `lms07*` keys.  
- Learning Resources does not reference `lms07.*` in Java despite RLS expecting them when Postgres-backed.

### Conflicting / ambiguous mappings

- Courses: `acd01` vs `acd03`.  
- Calendar: `acd01` (core calendars) vs `acd09` (terms).  
- Assessment + Timetable + calendar_terms sharing `acd09`.  
- Part-B `owning_service_module` column uses matrix IDs (ACD-01…10), not repo service folders.

### Items requiring owner decisions

1. **Adopt the official crosswalk table** (section 6) as policy — especially Course keys (`acd01` vs `acd03`).  
2. **Timetable ownership:** keep under Academic Planning keys (`acd09`), move to CADM-09 (`adm09`), or dual-key SoD.  
3. **Learning Resources:** confirm LMS-07 (`lms07.*`) as the permanent family (recommended by RLS/catalogue evidence).  
4. **Whether to implement permission-key checks in Java/BFF** or continue role-name checks + RLS only.  
5. **R04 operating college academic desks** vs View-only ceiling — product exception or enforce domain admins (R05/R07/R08/R09/R10).  
6. **Confirm DEV apply state** of `V20261011` course RLS fix (out of scope without DB connect).  
7. **Fix or ignore** `acd08.manage.own` dangling RLS reference.  
8. **Metric rename** (optional hygiene) so Prometheus names do not imply permission prefixes.

---

## 8. Recommended next steps (not verified facts; do not implement yet)

Separated deliberately from findings:

1. Owner signs the crosswalk (section 6) including Course and Timetable decisions.  
2. After approval, a **separate** implementation task may: align docs/`ACD_BUILD_PLAN.md` B1, annotate services with `matrix_ref` / `permission_prefix`, and only then consider grant narrowing or controller key checks.  
3. Environment verification pass (read-only SQL) to confirm which course RLS policies are live.  
4. Do **not** invent new `acd*` keys for Learning Resources; prefer existing `lms07.*`.  
5. Do **not** assume repo ACD-NN maps to `acdNN.*` in future stories or demos.

---

## 9. Evidence appendix

| Topic | Path / symbol | Lines / notes |
|---|---|---|
| Matrix §7 ownership | `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` | ≈L185–191 |
| Matrix §9 CADM-09 Timetable | same | ≈L238 |
| Matrix §10 R04 loses ACD M | same | ≈L246–249 |
| Matrix §11.1 Academic | same | ≈L261–274 |
| Part-B CSV | `docs/audits/rbac-coverage/Part-B_permission-map.csv` | headers L1; `acd*` L3–75 region |
| Part-B narrative | `docs/audits/rbac-coverage/Part-B_permission-map.md` | §1–3 |
| Catalogue seed | `database/migrations/Scripts_V3.0/80_seed.sql` | L5–79 `acd*`; L503–509 `lms07*` |
| RLS programs/curricula/subjects | `database/migrations/Scripts_V3.0/60_rls.sql` | ≈L429–447 |
| RLS courses baseline `acd03` | same | ≈L474–477 |
| RLS batches `acd07` | same | ≈L504–512 |
| RLS section_faculty `acd05` | same | ≈L529–532 |
| RLS timetables `acd09` | same | ≈L544–560 |
| RLS attendance `acd08` | same | ≈L566–580 |
| RLS assessment `acd09` | same | ≈L581–590 |
| RLS calendars `acd01` | same | ≈L35–53 |
| RLS students `acd06` | same | ≈L117–120 |
| RLS learning resources `lms07` | same | ≈L621–623 |
| Course RLS fix migration | `database/migrations/V20261011_01__fix_acd01_courses_rls_policies.sql` | L1–13 comment; policies use `acd01.*` |
| Gateway ACD routes | `api-gateway/src/main/java/com/campx/gateway/config/GatewayConfig.java` | ≈L14–23, L97–167 |
| Course role RBAC | `.../course/service/CourseDomainService.java` | `enforceRbac` ≈L1179–1244 |
| Batch role asserts | `.../batch/controller/BatchController.java` | ≈L474, L518 |
| Attendance role check | `.../attendance/controller/AttendanceController.java` | ≈L645 |
| FE college_admin gates | `frontend/src/app/(dashboard)/college/{batches,timetable,attendance}/page.tsx` | role !== `college_admin` redirect |
| IAM inventory 73 keys | `docs/iadm/iadm-03/IAM_INVENTORY.md` | ≈L122 |
| Repo vs matrix earlier note | `docs/reports/ACD_BUILD_PLAN.md` blocker B1 | prior plan |

---

## Owner Decisions V1.1 — Accepted

**Accepted:** 2026-12-05 (owner disposition V1.1, including residual clarifications).  
**Status:** Design/documentation baseline only. **Not implemented** in code, grants, RLS, gateway, or UI.  
**Companion gates:** `docs/reports/ACD_RBAC_IMPLEMENTATION_GATES.md`.  
**Build plan alignment:** `docs/reports/ACD_BUILD_PLAN.md` (B1–B4 and related prerequisites).

Historical sections 1–9 above remain the verification evidence. This section records **decisions and gates**, not runtime proof.

### Official crosswalk (design baseline)

Repository numbering and matrix numbering remain independent. Functional matrix determines permission families.

| Repository service | Matrix functional domain | Canonical permission family |
|---|---|---|
| ACD-01 Course Management | ACD-03 Course/Curriculum | `acd03.*` |
| ACD-02 Curriculum Management | ACD-03 Course/Curriculum | `acd03.*` |
| ACD-03 Subject Management | ACD-04 Subject Management | `acd04.*` |
| ACD-04 Batch Management | ACD-07 Section/Batch | `acd07.*` |
| ACD-05 Timetable Management | ACD-09 Academic Planning (+ Faculty Allocation for section faculty) | `acd09.*` (+ `acd05.*` when touching `section_faculty`) |
| ACD-06 Attendance Management | ACD-08 Attendance Management | `acd08.*` |
| ACD-07 Academic Calendar | ACD-01 Structure and ACD-09 Planning | `acd01.*` / `acd09.*` (operation split below) |
| ACD-08 Learning Resources | LMS-07 Resources Management | `lms07.*` |
| ACD-09 Assessment Mapping | ACD-09 Academic Planning | `acd09.*` |
| ACD-10 Analytics | ACD-10 Monitoring & Analytics | `acd10.*` |

**Also retained:** Timetable academic write authority is ACD-09 (`acd09.*`); CADM-09 may expose workflow UI but must not authorize the same write via independent `adm09.*` bypass. R04 View-only ceiling on ACD remains authoritative (matrix §7 / §10 / §11.1).

### Decision 1 — Faculty Allocation (`acd05.*`) separate from Timetable (`acd09.*`)

| | |
|---|---|
| **Decision** | Faculty assignment / reassignment / removal → `acd05.*`. Timetable create / modify / schedule → `acd09.*`. Combined operations that change both must satisfy **both** relevant permissions. |
| **Rationale** | `acd.section_faculty` already uses `acd05.*` in RLS; collapsing into `acd09` would weaken the matrix Faculty Allocation boundary. |
| **Implementation implications** | Timetable service (repo ACD-05) must evaluate `acd05.*` on allocation paths and `acd09.*` on timetable paths; dual-check combined mutations. |
| **Outstanding gates** | Java permission checks not yet present; RLS already encodes the split — **PARTIALLY** at DB only. |

### Decision 2 — Program Management (`acd02.*`) outside current ACD wave

| | |
|---|---|
| **Decision** | `acd.programs` remains matrix ACD-02 / `acd02.*`. Departments & Programs UI may expose it. CADM is **not** automatically academic domain owner. No new ACD microservice or ownership transfer authorized. |
| **Rationale** | Capability exists in catalogue/RLS; not one of the ten current ACD implementation services. |
| **Implementation implications** | Do not invent Program Management work in Waves A–E without a separate ownership document. |
| **Outstanding gates** | Explicit service/data ownership doc before any Program Management implementation. |

### Decision 3 — Student Academic Profile (`acd06.*`) ≠ Attendance

| | |
|---|---|
| **Decision** | `acd06.*` = Student Academic Profile. STM owns identity/lifecycle. Attendance (repo ACD-06) uses `acd08.*` only. Repo number 06 is irrelevant to the prefix. |
| **Rationale** | Matrix and RLS already separate profile (`stu.students` / `acd06`) from attendance (`acd08`). |
| **Implementation implications** | Never authorize attendance with `acd06.*`; never treat Attendance metrics `acd06_*` as permission keys. |
| **Outstanding gates** | Attendance Java still role-name based; profile/STM boundary documentation when touching student rows. |

### Decision 4 — Academic Calendar operation-level split

| Operation | Permission family |
|---|---|
| Calendar root and identity | `acd01.*` |
| Academic-year calendar structure | `acd01.*` |
| Working-day definitions | `acd01.*` |
| Institutional calendar events and holidays | `acd01.*` |
| Academic term/semester definitions | `acd09.*` |
| Term dates and academic planning | `acd09.*` |
| Term-to-program/course planning | `acd09.*` |

| | |
|---|---|
| **Decision** | Calendar service must not treat all tables as one permission family. Schema wiring prefers existing `core.calendars*` + `acd.calendar_terms` (see Build Plan B3). |
| **Rationale** | Matches RLS split (`core.calendars*` → `acd01`; `acd.calendar_terms` → `acd09`). |
| **Implementation implications** | Per-operation key selection in Java; B3 schema wiring still required. |
| **Outstanding gates** | B3 schema ownership apply; Java auth; persistence. |

### Decision 5 — Shared `acd09.*` (and shared `acd03.*`) scope invariant

| | |
|---|---|
| **Decision** | Every Java permission check must evaluate trusted actor, permission/action, tenant/college, and **resource-relevant** scope (department/program/course/subject/section as applicable). Missing or unverifiable scope → **deny**. RLS must independently enforce DB boundaries. **Also:** shared `acd03.*` (Course + Curriculum) must not let a course write authorize a curriculum write (or reverse). Shared `acd09.*` must not let an assessment write authorize a timetable write (or reverse). |
| **Rationale** | Multiple services share families; without resource-type + scope checks, one grant becomes a planning/course super-key. |
| **Implementation implications** | Authorization API must accept resource type/id and scope dimensions; deny closed by default. |
| **Outstanding gates** | Shared helper selection/build; per-service wiring; scope tests. |

### Decision 6 — R04 View-only and desk replacement cutover

| | |
|---|---|
| **Decision** | Matrix View-only ceiling for R04 on ACD remains authoritative. Replacement desks for R05/R07/R08/R09/R10 must be built, scoped, and E2E-tested **before** cutting over R04 write paths. **Hold enforcement cutover** if operators would lose access. Until cutover criteria are met, existing R04 academic write paths remain a **documented temporary deviation** from the matrix — not a permanent policy and not silent elevation. |
| **Rationale** | Product rollout dependency must not weaken the matrix or strand academic operations. |
| **Implementation implications** | Nav + desks for operational roles; then remove R04 write; `adm09` must not restore R04 academic write via CADM. |
| **Outstanding gates** | Desk rollout; E2E; cutover approval; grant narrowing. |

### Decision 7 — Shared IAM authorization mechanism

| | |
|---|---|
| **Decision** | One shared authorization **contract** across academic services. Reuse existing mechanism if suitable; otherwise introduce **one** shared helper/library (not ten forks). Do not invent class/package names in this decision pack — establish from repository inspection (see Implementation Gates + IAM inspection in that report). |
| **Rationale** | CADM/IADM already call `iam.has_permission(?)` via per-service `UserSecurityContext`; ACD mostly lacks that pattern. |
| **Implementation implications** | Wave A blocked on choosing/adopting the shared contract; ACD must not keep pure role-name allow-lists as the security decision. |
| **Outstanding gates** | Owner approval if a new shared library is introduced; gateway STOP if cross-service gateway changes needed. |

### Decision 8 — Trusted identity

| | |
|---|---|
| **Decision** | Client-supplied identity/role headers are never authorization authority. Prefer verified identity / trusted internal assertion; strip or replace untrusted inbound identity headers at the gateway; evaluate permissions from verified claims. |
| **Rationale** | Security requirement; external header override must fail. |
| **Implementation implications** | Gateway already defines strip+reinject for identity headers (`GatewayHmacProtocol.STRIPPED_INBOUND_HEADERS`); ACD services must verify HMAC and must not fall back to unverified client headers. Further gateway changes may be a STOP-and-confirm implementation boundary. |
| **Outstanding gates** | Per-ACD HMAC enforcement audit; audience/issuer where signed assertions used; no default-admin header fallbacks. |

### Decision 9 — In-memory modules still need Java authorization

| | |
|---|---|
| **Decision** | Java authorization before or alongside persistence for Curriculum, Calendar, Learning Resources, Assessment Mapping (and any other in-memory path). RLS cannot protect ConcurrentHashMap data. |
| **Rationale** | Defense-in-depth RLS only applies when JDBC runs under `authenticated` with claims. |
| **Implementation implications** | Auth wiring in Waves B/C (and A satellites) cannot wait for “Postgres later.” |
| **Outstanding gates** | Auth on in-memory code paths; then persistence. |

### Decision 10 — Course RLS correction sequence (hard gate)

| | |
|---|---|
| **Decision** | Canonical course family = **`acd03.*`**. Treat `V20261011` `acd01.*` course RLS fix as inconsistent with the approved mapping; **do not delete/rewrite it yet**. Strict sequence: (1) read-only DEV policy verification → (2) identify live `acd01` vs `acd03` → (3) prepare corrective migration if needed → (4) review/approve → (5) apply only approved non-production → (6) retarget tests to `acd03.*` → (7) regression + tenant-isolation. **Never change tests first.** |
| **Rationale** | Matrix Course/Curriculum = ACD-03; baseline `60_rls.sql` uses `acd03.*` for courses. |
| **Implementation implications** | Blocks aligning Course RLS tests and Wave A course auth assumptions until DEV verified. |
| **Outstanding gates** | Runtime DEV verification (authorized separately); migration approval. |

### Decision 11 — Analytics export fail-closed

| | |
|---|---|
| **Decision** | Do not invent `acd10.export`. **Interim: no authorized ACD-10 export path for any role** until an explicit matrix/capability decision. R04 = View only. R05/R07 must not assume export from domain-admin status. CADM-06 export is not a substitute for ACD-10. UI must not invent workaround export routes. |
| **Rationale** | Matrix E letter is not a catalogue key; inventing keys or UI bypasses is forbidden. |
| **Implementation implications** | Hide/disable ACD-10 export until capability approved; document deny. |
| **Outstanding gates** | Future matrix decision for export capability; then key/grant design. |

### Decision 12 — `ACADEMIC_ADMIN` transitional alias only

| | |
|---|---|
| **Decision** | Not a canonical RBAC role and grants no independent permissions. Map existing accounts account-specifically and scope-aware to verified canonical roles. No blanket map to R05/R07. Remove authorization authority after workflows migrate. No new feature may use `ACADEMIC_ADMIN` as its security decision. |
| **Rationale** | Prevents permission-key checks while retaining a role-name bypass. |
| **Implementation implications** | Remove `ACADEMIC_ADMIN` from allow-lists as primary gate; migrate callers. |
| **Outstanding gates** | Account mapping inventory; removal after cutover. |

### Decision 13 — Record decisions without rewriting history

| | |
|---|---|
| **Decision** | Update this verification report and `ACD_BUILD_PLAN.md`; keep original findings/evidence; separate decisions from implementation claims. |
| **Rationale** | Documentation closure before coding. |
| **Implementation implications** | This section and Build Plan B1 updates; gates report created. |
| **Outstanding gates** | None for documentation; implementation remains unauthorized until a separate task. |

### Additional retained defects (from verification; not newly invented)

| Finding | Disposition |
|---|---|
| `acd08.manage.own` referenced in RLS, not in catalogue | Do not invent the key; investigate/correct policy; fail closed for affected op |
| Metrics `acd06_*` / `acd08_*` use repo IDs | Observability hygiene only; not authorization |
| 73 `acd*` keys match seed | Preserve catalogue; no wholesale renumbering |

---

## Finish

**Report path:** `docs/reports/ACD_RBAC_CROSSWALK_VERIFICATION.md`

**Documentation pass (2026-12-05):** Owner Decisions V1.1 recorded. **Implementation not authorized** by this documentation update. Separate task required for code, migrations, grants, or gateway changes.

**Consistency correction (same day):** Detailed per-module RBAC rows in `ACD_BUILD_PLAN.md` and progressive wave wording in `ACD_RBAC_IMPLEMENTATION_GATES.md` were aligned to this V1.1 crosswalk. Historical evidence in §§1–9 above is unchanged; do not read pre-V1.1 “OWNER-DECISION REQUIRED” rows in §6–§7 as current design.

**G-AUTH-02 precision note:** Shared-family resource-type enforcement (G-AUTH-02) applies to Course/Curriculum (`acd03.*`), Assessment/Timetable schedule/Calendar term-planning (`acd09.*`), and combined Timetable+faculty ops (`acd09.*` + `acd05.*`). **Subject Management (`acd04.*`) uses G-AUTH-01 only** — it is not grouped under G-AUTH-02. See `ACD_RBAC_IMPLEMENTATION_GATES.md`.
