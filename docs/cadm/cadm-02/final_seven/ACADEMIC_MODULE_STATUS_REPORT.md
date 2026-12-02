# Academic Module Status Report (Seven Services)

**Date:** 2026-12-02  
**Mode:** Read-only (no code, database, Git, service starts, or test runs)  
**Scope:** Exactly the seven directories under `services/academic-services/`  
**Rule:** Paths and names quoted as found; **NOT FOUND** where missing; no inference of missing contracts.

---

## Plain-language glossary (codes, abbreviations, story IDs)

| Code / ID | Plain-language label |
|---|---|
| **ACD** | Academic Module (Academics domain microservices) |
| **ACD-01** | Course Management Service |
| **ACD-02** | Curriculum Management Service |
| **ACD-03** | Subject Management Service |
| **ACD-04** | Batch Management Service |
| **ACD-05** | Timetable Management Service |
| **ACD-06** | Attendance Management Service (not in these seven directories; lives under `services/attendance-services/`) |
| **ACD-07** | Academic Calendar Service |
| **ACD-08** | Learning Resources (not in these seven; gateway targets port 8090 elsewhere) |
| **ACD-09** | Assessment Mapping Service |
| **ACD-10** | Reporting / Analytics (not in these seven; lives under `services/analytics-services/`) |
| **CADM-01** | College Configuration / College Admin (department master ownership) |
| **CADM-02** | User Management |
| **HOD** | Head of Department (role name string used in some academic RBAC checks) |
| **R08** | RBAC role code for Head of Department in combined RBAC / CADM-02 |
| **DEPARTMENT_HEAD** | Academic-service role string for department head (parallel to HOD) |
| **DEPT_HEAD** | Assessment-mapping role string for department head |
| **ACADEMIC_ADMIN** | Academic administrator role string |
| **REGISTRAR** | Registrar role string |
| **FACULTY** | Faculty role string |
| **STUDENT** | Student role string |
| **HMAC** | Hash-based Message Authentication Code — gateway→service request signing |
| **RLS** | PostgreSQL Row Level Security |
| **Outbox** | Transactional / in-memory list of domain events awaiting relay |
| **DLQ** | Dead-letter queue for unprocessable events |
| **DAG** | Directed Acyclic Graph (prerequisite cycle prevention) |
| **FK** | Foreign-key validation lookup |
| **BFF** | Backend-for-Frontend (Next.js API routes) |
| **ACD01-STORY-nn** | Course Management user-story row ID in `docs/audit/ACD_IMPLEMENTATION_TRACEABILITY.csv` |
| **ACD02-… / ACD03-…** | Same pattern for other ACD modules in that CSV |
| **D-02** | Owner decision: Academic Modules authoritative for HOD→department scope |
| **D-04** | Owner decision: conditional R08 seed blocked until Academic Modules contract exists |
| **`acd` schema** | Academic PostgreSQL schema |
| **`core` schema** | Platform/core schema (tenants, colleges, departments, persons, rooms) |
| **`stu` schema** | Student schema |
| **`hrm` schema** | Human Resources / employee schema |
| **`iam` schema** | Identity and Access Management schema |
| **`sys` schema** | System/outbox schema |
| **`audit` schema** | Audit-events schema |

---

## Inventory of the seven services

| # | Directory | ACD code | Default port | Gateway config comment |
|---|---|---|---|---|
| 1 | `services/academic-services/course-management-service` | ACD-01 | 8083 | Academic Tier (ACD-01) Course Management |
| 2 | `services/academic-services/curriculum-service` | ACD-02 | 8084 | Academic Tier (ACD-02) Curriculum Management |
| 3 | `services/academic-services/subject-management-service` | ACD-03 | 8085 | Academic Tier (ACD-03) Subject Management |
| 4 | `services/academic-services/batch-management-service` | ACD-04 | 8086 | Academic Tier (ACD-04) Batch Management |
| 5 | `services/academic-services/timetable-management-service` | ACD-05 | 8087 | Academic Tier (ACD-05) Timetable Management |
| 6 | `services/academic-services/academic-calendar-service` | ACD-07 | 8089 | Academic Tier (ACD-07) Academic Calendar |
| 7 | `services/academic-services/assessment-mapping-service` | ACD-09 | 8091 | Academic Tier (ACD-09) Assessment Mapping |

**Gateway route source (all routes below):** `api-gateway/src/main/java/com/campx/gateway/config/GatewayConfig.java`

**Cross-cutting finding:** `hod-department-scope` API / HOD→`departmentIds[]` contract — **NOT FOUND** in any of the seven services (also documented in `docs/cadm/cadm-02/final_seven/ACADEMIC_SERVICES_HOD_DEPARTMENT_AUDIT.md` and `docs/cadm/cadm-02/final_seven/ACADEMIC_MODULES_CONTRACT_ESCALATION.md`).

**Department master ownership:** None of the seven owns `core.departments`. Production writer found in college-admin (`services/administration-services/college-admin-service/.../PostgresDepartmentRepository.java`); gateway `/v1/departments` → port **8082**.

---

# 1. ACD-01 — Course Management Service

**Directory:** `services/academic-services/course-management-service`  
**Application:** `.../CourseManagementApplication.java` — *"Standalone entrypoint for launching ACD-01: Course Management Service."*  
**Domain:** `.../CourseDomainService.java` — lifecycle state machine, outbox events, 7-role RBAC matrix (class javadoc).  
**Port:** **8083** (`DEFAULT_PORT`)  
**README:** **NOT FOUND**

### Gateway routes

| Gateway path | Upstream |
|---|---|
| `/api/v1/courses` | `http://localhost:8083/api/v1/courses` |
| `/api/v1/academics/courses` | `http://localhost:8083/api/v1/academics/courses` |
| `/v1/courses` | `http://localhost:8083/api/v1/courses` |
| `/v1/course-catalog` | `http://localhost:8083/api/v1/courses/catalog` |

### Endpoints (from `CourseController.java`; `/api/v1/academics/courses/**` normalized to `/api/v1/courses/**`)

| Method | Path | What it does |
|---|---|---|
| GET | `/api/v1/courses/search` | Search courses |
| GET | `/api/v1/courses/catalog` | Published catalog |
| GET | `/api/v1/courses/events/outbox` | List outbox events |
| GET/POST | `/api/v1/courses/events/inbox` | List / process inbox |
| GET | `/api/v1/courses/events/dead-letter` | List dead-letter events |
| POST | `/api/v1/courses/events/dead-letter/{id}/replay` | Replay DLQ event |
| GET | `/api/v1/courses/idempotency-records` | List idempotency records |
| POST | `/api/v1/courses/events/department-sync` | Inbound department sync |
| POST | `/api/v1/courses/bulk/import` | Bulk import |
| GET | `/api/v1/courses/bulk/export` | Bulk export |
| GET | `/api/v1/courses/accreditation/expiring` | Expiring accreditations |
| GET | `/api/v1/courses/archive` | Archived courses |
| POST | `/api/v1/courses` | Create course |
| GET | `/api/v1/courses` | List courses |
| GET/PUT/DELETE | `/api/v1/courses/{id}` | Get / update / delete |
| GET | `/api/v1/courses/{id}/credits` | Credit information |
| POST/GET | `/api/v1/courses/{id}/versions` | Create / list versions |
| POST/GET/DELETE | `/api/v1/courses/{id}/prerequisites` [/`{prereqId}`] | Prerequisites |
| POST | `.../submit`, `approve`, `publish`, `activate`, `suspend`, `deactivate`, `archive` | Lifecycle transitions |
| PUT | `.../status` | Status update |
| POST/GET | `.../batch-offerings` | Batch offerings; close/status sub-routes |
| POST/GET | `.../accreditation` | Accreditation |
| POST/GET | `.../attendance-policy`, `.../evaluation-policy` | Policies |
| POST/GET | `.../documents` | Documents |
| GET | `.../history` | Change history |
| POST/GET | `.../department/reassign`, `.../department/history` | Department reassignment |
| POST/GET | `.../curriculum` | Curriculum links |
| POST/GET | `.../subjects` | Subject mappings |

Service `/metrics` / `/actuator/health` in controller: **NOT FOUND**.

### Database tables

| Table | Schema owner | Access in this service |
|---|---|---|
| `acd.courses` | `acd` | Read/write via `PostgresCourseRepository` |
| `acd.course_program_map` | `acd` | Read/write |
| `acd.programs` | `acd` | Read (existence check) |
| `core.departments` | `core` | Read (FK validate only) |

**Persistence mode:** `campx.persistence.mode` / `CAMPX_PERSISTENCE_MODE`; `postgres` → `PostgresCourseRepository`, else `InMemoryCourseRepository`. Default when unset: **inmemory**.  
**Hybrid note:** Even in postgres mode, versions/prerequisites/catalog/offerings/policies/outbox remain in `ConcurrentHashMap` stores inside `CourseDomainService` — not all aggregates are JDBC-backed.

### Events

**Publishes (outbox):** `CourseCreated`, `CourseUpdated`, `CourseVersionCreated`, `CourseSubmitted`, `CourseApproved`, `CoursePublished`, `CourseCatalogUpdated`, `CourseActivated`, `CourseSuspended`, `CourseDeactivated`, `CourseArchived`, `CoursePrerequisiteAdded`, `CoursePrerequisiteRemoved`, `CourseOfferingCreated`, `CourseOfferingStatusChanged`, `CourseDepartmentReassigned`, `CourseCurriculumLinked`, `CourseSubjectMapped` (and DLQ replay variants).  
**Consumes:** department-sync inbox (`DepartmentCreated` / `DepartmentDeactivated` / `DepartmentRetired` patterns in controller).  
**HTTP calls to other services (main):** **NOT FOUND**.

### Access rules

- Gateway HMAC via `GatewayHmacVerifier` on requests.
- `enforceRbac(...)` defined for roles including `ACADEMIC_ADMIN`, `COLLEGE_ADMIN`, `PRINCIPAL`, `DEAN`, `DEPARTMENT_HEAD`/`HOD`, `REGISTRAR`, `FACULTY`, `STUDENT` — **definition not invoked from other `src/main` callers** (tests call it).
- HOD branch comment allows view/edit of department courses; `targetDepartmentId` unused in that branch.
- Postgres path: `UserSecurityContext` + RLS claims from `X-User-Id` / `X-Tenant-Id`.
- Non-postgres mode seeds hardcoded department IDs (`DEP_CS`, `DEP_EC`, `DEP_MECH`, `DEP_MATH`).

### Completeness

| Source | Claim |
|---|---|
| `docs/audit/ACD_IMPLEMENTATION_TRACEABILITY.csv` | **66** ACD-01 rows, all `status=PASS` |
| `services/.../course-management-service/GAP_ANALYSIS.md` | **NOT FOUND** |
| Stubs | In-memory maps; `InMemoryCourseRepository`; seeded `CS101` in non-postgres; hardcoded departments |
| TODO/FIXME in `src/main` | **NOT FOUND** |

**Evidence caution:** Traceability PASS rows are repository claims; AGENTS.md treats PASS without `docs/demos/<Story-ID>/DEMO.md` as **NOT VERIFIED**. This report did not re-run tests.

### Tests (files only; not executed)

| File | Kind |
|---|---|
| `CourseDomainServiceTest.java` | Unit |
| `CourseControllerIntegrationTest.java` | HTTP integration |
| `CoursePersistenceAndTenantIsolationRegressionTest.java` | Unit (mocked repository) |
| `security/DownstreamSecurityTest.java` | HTTP security |
| `config/TestEnvironmentGuardTest.java` | Unit |
| `repository/PostgresCourseRepositoryTest.java` | Live Postgres |
| `repository/PostgresCourseRestrictedIdentityRlsIntegrationTest.java` | Live Postgres + RLS |
| `repository/StagingPrerequisitesExecutionTest.java` | Live Postgres / staging guard |

**Existing report counts:** `services/academic-services/course-management-service/TEST_RESULTS.md` (dated **22 September 2026**) — **19/19** passed (11 domain + 5 HTTP + 3 gateway). Gateway tests live under `api-gateway/.../GatewayCourseIntegrationTest.java`.

### Design / story documents claimed

| Path | Status |
|---|---|
| `docs/user-stories/ACD-01_Course_Management_User_Stories.csv` | Exists |
| `docs/architecture/ACD-01_*.md` | **NOT FOUND** |
| `services/academic-services/course-management-service/API_GATEWAY_ROUTES.md` | Exists |
| `docs/audit/ACD_IMPLEMENTATION_TRACEABILITY.csv` (ACD-01 rows) | Exists |

---

# 2. ACD-02 — Curriculum Management Service

**Directory:** `services/academic-services/curriculum-service`  
**Application:** `.../CurriculumManagementApplication.java` — *"Bootstrap entry point for standalone execution of ACD-02 Curriculum Management Service."*  
**Domain:** `.../CurriculumDomainService.java` — approval workflows, DAG cycle detection, outbox, data governance.  
**Port:** **8084**  
**README:** **NOT FOUND**

### Gateway routes

| Gateway path | Upstream |
|---|---|
| `/api/v1/curricula/metrics` | `http://localhost:8084/metrics` |
| `/api/v1/curricula` | `http://localhost:8084/api/v1/curricula` |
| `/api/v1/academics/curricula` | `http://localhost:8084/api/v1/academics/curricula` |
| `/api/v1/active` | `http://localhost:8084/api/v1/curricula/active` |
| `/v1/curricula` | `http://localhost:8084/api/v1/curricula` |
| `/v1/curriculum-catalog` | `http://localhost:8084/api/v1/curricula/active` |

### Endpoints (`CurriculumController.java`)

| Method | Path | What it does |
|---|---|---|
| GET | `/actuator/health` | Health |
| GET | `/metrics`, `/api/v1/curricula/metrics` | Metrics |
| GET | `/api/v1/curricula/active` (aliases `/api/v1/active`, `/v1/curriculum-catalog`) | Active catalog |
| GET | `/api/v1/curricula/events/outbox` | Outbox |
| GET | `/api/v1/curricula/events/dead-letter` | DLQ |
| POST | `/api/v1/curricula/events/inbox` | Inbound events |
| POST/GET | `/api/v1/curricula` | Create / search |
| GET/DELETE | `/api/v1/curricula/{id}` | Get / delete |
| GET | `.../compliance-view` | Compliance view |
| POST | `.../submit`, `review`, `approve`, `publish`, `retire`, `annual-revision` | Workflow |
| GET | `.../history` | History |
| POST/GET | `.../prerequisites` | Prerequisites |
| GET | `.../syllabus` | Syllabus shortcut |
| POST/GET | `.../versions` | Versions |
| GET/PUT | `.../versions/{v}` | Version detail / draft update |
| POST | `.../versions/{v}/semesters` | Add semester |
| POST/GET/DELETE | `.../versions/{v}/subjects` [/`{mappingId}`] | Subject mappings |
| PUT/GET | `.../versions/{v}/syllabus` | Syllabus update/get |
| POST/GET | `.../versions/{v}/outcomes` | Outcomes |

### Database tables

| Finding | Detail |
|---|---|
| `*Repository.java` under `src/main` | **NOT FOUND** |
| SQL / JDBC in main | **NOT FOUND** |
| Persistence | **In-memory only** — `ConcurrentHashMap` stores in `CurriculumDomainService` |
| `CAMPX_PERSISTENCE_MODE` | **NOT FOUND** in curriculum main |

Cross-module course/subject validation uses in-memory `courseReferenceRegistry` / `subjectReferenceRegistry` — **not** live HTTP to ACD-01/03.

### Events

**Publishes:** `CurriculumCreated`, `CurriculumVersionCreated`, `CurriculumSubjectMapped`, `CurriculumSubjectUnmapped`, `CurriculumSyllabusUpdated`, `CurriculumOutcomeUpdated`, `CurriculumPrerequisiteUpdated`, `CurriculumSubmitted`, `CurriculumApproved`, `CurriculumPublished`, `CurriculumRetired`.  
**Consumes (inbox):** `SubjectDeactivated`; `CourseDeactivated` / `CourseArchived`.  
**Outbound HTTP:** optional `OutboxRelayService` POST to `brokerUrl` when configured; default constructor uses `brokerUrl = null`.

### Access rules

- Headers: `X-Tenant-Id` (default `TENANT-001`), `X-User-Id`, `X-User-Role` (default **`ACADEMIC_ADMIN`** if missing), `X-Department-Id`, `X-API-Key` → `EXTERNAL_API` read-only.
- Roles in `getRolePermissions`: `ACADEMIC_ADMIN`, `DEPARTMENT_HEAD`, `CURRICULUM_COMMITTEE`, `REGISTRAR`, `FACULTY`, `ACCREDITATION_TEAM`, `STUDENT`, `EXTERNAL_API`.
- Department scope: `DEPARTMENT_HEAD` + `X-Department-Id` must match curriculum `departmentId` on get.
- Gateway HMAC in controller: **NOT FOUND**.

### Completeness

| Source | Claim |
|---|---|
| `docs/audit/ACD_IMPLEMENTATION_TRACEABILITY.csv` | **67** ACD-02 rows, all `PASS` |
| `services/academic-services/curriculum-service/GAP_ANALYSIS.md` (23 Sep 2026) | **50** full / **11** partial / **10** not implemented of 71 stories (~70% full) |
| Notable partials (GAP) | Hardcoded syllabus module in `handleUpdateSyllabus`; outbox broker relay in-memory; External API / sensitivity / observability gaps listed |
| Stubs | All data in ConcurrentHashMap; default tenant/role hardcoding |
| TODO/FIXME in `src/main` | **NOT FOUND** |

Traceability `PASS` **conflicts** with local `GAP_ANALYSIS.md` partial/not-implemented counts — report both; do not reconcile by invention.

### Tests

| File | Kind |
|---|---|
| `CurriculumDomainServiceTest.java` | Unit |
| `CurriculumControllerIntegrationTest.java` | HTTP integration |
| `CurriculumE2ELifecycleTest.java` | E2E lifecycle |
| `CrossModuleContractTest.java` | Cross-module contract (in-process) |

**Existing report counts:** `.../curriculum-service/TEST_RESULTS.md` (dated **23 September 2026**) — **48/48** (26 domain + 14 HTTP + 1 E2E + 4 cross-module + 3 gateway).

### Design / story documents

| Path | Status |
|---|---|
| `docs/user-stories/ACD-02_Curriculum_Management_User_Stories.csv` | Exists |
| `docs/architecture/ACD-02_*.md` | **NOT FOUND** |
| `services/academic-services/curriculum-service/API_GATEWAY_ROUTES.md` | Exists |
| `services/academic-services/curriculum-service/GAP_ANALYSIS.md` | Exists |

---

# 3. ACD-03 — Subject Management Service

**Directory:** `services/academic-services/subject-management-service`  
**Application:** `.../SubjectManagementApplication.java` — *"Bootstrap entry point for standalone execution of ACD-03 Subject Management Service."*  
**README:** `.../README.md` — single source of truth for reusable subject definitions, prerequisites, versions, outbox.  
**Port:** **8085**  
**Boot:** Requires `campx.persistence.mode` or `CAMPX_PERSISTENCE_MODE` or fails fast.

### Gateway routes

| Gateway path | Upstream |
|---|---|
| `/api/v1/subjects/metrics` | `http://localhost:8085/metrics` |
| `/api/v1/academics/subjects/metrics` | `http://localhost:8085/metrics` |
| `/api/v1/subjects` | `http://localhost:8085/api/v1/subjects` |
| `/api/v1/academics/subjects` | `http://localhost:8085/api/v1/academics/subjects` |
| `/v1/subjects` | `http://localhost:8085/api/v1/subjects` |
| `/v1/subject-catalog` | `http://localhost:8085/api/v1/academics/subjects/catalog` |

### Endpoints (`SubjectController.java`; academics path normalized to `/api/v1/subjects`)

| Method | Path | What it does |
|---|---|---|
| GET | `/actuator/health`, `/metrics` | Ops |
| POST | `/api/v1/subjects/events/department-sync` | Department sync |
| POST | `/api/v1/subjects/import` | Bulk import |
| GET | `/api/v1/subjects/export` | Export |
| GET | `/api/v1/subjects/catalog` | Published catalog |
| GET | `/api/v1/subjects`, `/search` | Search/list |
| GET | `/api/v1/subjects/category/{category}` | Filter by category |
| GET | `/api/v1/subjects/department/{deptId}` | List by department ID (consumes ID; does not resolve HOD) |
| POST | `/api/v1/subjects` | Create |
| GET/PUT/DELETE | `/api/v1/subjects/{id}` | CRUD |
| POST/GET | `.../versions` | Versions |
| GET/PUT | `.../versions/{v}` | Version get/update |
| GET | `.../versions/diff` | Diff |
| PUT/GET | `.../versions/{v}/course-outcomes`, `co-po-matrix`, `syllabus-units`, `resolution` | Academic structure |
| POST | `.../versions/{v}/publish` | Publish version |
| POST/GET/DELETE | `.../equivalences` | Equivalences |
| PUT/GET | `.../metadata` | Metadata |
| POST/GET/DELETE | `.../prerequisites` | Prerequisites |
| POST | `.../deactivate`, `reactivate`, `deprecate`, `retire` | Lifecycle |
| PUT | `.../status` | Status |
| GET | `.../history` | History |

### Database tables

| Table | Schema | Access |
|---|---|---|
| `acd.subjects` | `acd` | Read/write (`PostgresSubjectRepository`) |
| `core.departments` | `core` | Read (`resolveDepartmentId`) |

**Mode:** `postgres`/`relational` → Postgres; else in-memory. Versions/prerequisites/metadata/outbox remain ConcurrentHashMap in domain even when subject master is Postgres.

### Events

**Publishes:** `SubjectCreated`, `SubjectUpdated`, `SubjectVersionCreated`, `SubjectVersionPublished`, `SubjectVersionSuperseded`, `SubjectCourseOutcomesUpdated`, `SubjectCoPoMatrixUpdated`, `SubjectSyllabusUpdated`, `SubjectResolutionUpdated`, prerequisite add/remove, lifecycle (`SubjectDeactivated`, `SubjectReactivated`, `SubjectDeprecated`, `SubjectRetired`), `SubjectEquivalenceCreated` / revoke.  
**Consumes:** department-sync.  
**Outbound:** optional outbox relay HTTP when `brokerUrl` set.

### Access rules

- HMAC on non-health/metrics paths.
- `checkRole` allow-lists: create/edit often `ACADEMIC_ADMIN`, `SUPER_ADMIN`, `DEPARTMENT_HEAD`; publish/retire include `REGISTRAR`; students/parents catalog-only; auditor history; `EXTERNAL_API` via `X-API-Key` read-only.
- `X-Department-Id` used on create if body omits department; search filter by `departmentId`.
- Pre-seeded `activeDepartments` and mock API key `campx_test_key_123` in domain service.

### Completeness

| Source | Claim |
|---|---|
| Traceability CSV | **66** ACD-03 rows, all `PASS` |
| Service `GAP_ANALYSIS.md` | **NOT FOUND** |
| Stubs | In-memory secondary collections; mock API key; seeded departments |
| TODO/FIXME `src/main` | **NOT FOUND** |

### Tests

| File | Kind |
|---|---|
| `SubjectDomainServiceTest.java` | Unit |
| `SubjectControllerIntegrationTest.java` | HTTP integration |
| `SubjectCrossModuleContractTest.java` | Cross-module contract |

**TEST_RESULTS.md:** **NOT FOUND**.

### Design / story documents

| Path | Status |
|---|---|
| `docs/user-stories/ACD-03_Subject_Management_User_Stories.csv` | Exists |
| `docs/architecture/ACD-03_SUBJECT_MANAGEMENT_SPECIFICATION.md` | Exists |
| `services/academic-services/subject-management-service/README.md` | Exists |
| `.../API_GATEWAY_ROUTES.md` | **NOT FOUND** (routes listed in README §3) |

---

# 4. ACD-04 — Batch Management Service

**Directory:** `services/academic-services/batch-management-service`  
**Application:** `.../BatchManagementApplication.java` — *"Main application bootstrap for ACD-04 Batch Management Service."*  
**Domain:** capacity, roster, split/merge, event reliability.  
**Port:** **8086**  
**Boot:** Requires persistence mode env/property.  
**README:** **NOT FOUND**

### Gateway routes

| Gateway path | Upstream |
|---|---|
| `/api/v1/batches/metrics` | `http://localhost:8086/metrics` |
| `/api/v1/academics/batches/metrics` | `http://localhost:8086/metrics` |
| `/api/v1/batches` | `http://localhost:8086/api/v1/academics/batches` |
| `/api/v1/academics/batches` | `http://localhost:8086/api/v1/academics/batches` |
| `/v1/batches` | `http://localhost:8086/api/v1/academics/batches` |
| `/v1/batch-catalog` | `http://localhost:8086/api/v1/academics/batches` |

### Endpoints (`BatchController.java`; bases `/api/v1/academics/batches` and `/api/v1/batches`)

| Method | Path (relative) | What it does |
|---|---|---|
| GET | `/actuator/health`, `/metrics` | Ops |
| POST | `/` | Create batch |
| GET | `/`, `/search` | Search/list |
| POST | `/merge` | Merge request |
| POST | `/events/approval-decision` | Consume approval decision |
| POST | `/events/student-status` | Consume student status |
| POST | `/events/course-deactivated` | Consume course deactivated |
| POST | `/events/curriculum-published` | Consume curriculum published |
| POST | `/events/curriculum-retired` | Consume curriculum retired |
| GET/PUT | `/{id}` | Detail / update |
| POST | `/{id}/open`, `/close`, `/reopen`, `/archive` | Lifecycle |
| PUT | `/{id}/capacity` | Capacity |
| POST/DELETE | `/{id}/capacity-override` [/`{overrideId}`] | Overrides |
| POST/GET | `/{id}/sections` | Sections |
| POST | `/{id}/sections/{sectionId}/faculty` | Assign faculty |
| POST/DELETE | `/{id}/students` [/`{studentId}`] | Roster assign/remove |
| GET | `/{id}/roster`, `/{id}/history` | Roster / history |
| POST | `/{id}/split` | Split request |

### Database tables

| Table | Schema | Access |
|---|---|---|
| Batch master / sections / rosters (domain maps) | N/A (in-memory) | ConcurrentHashMap — comment *"simulating MongoDB collections"* |
| `acd.batches` | `acd` | Read (relational assign path) |
| `acd.batch_students` | `acd` | Read/write |
| `stu.students` | `stu` | Read |
| `core.persons` | `core` | Read (join) |
| `audit.events` | `audit` | Write |

**Mode:** `postgres`/`relational` → `PostgresBatchAssignmentRepository`; `in_memory`/`mock` → `InMemoryBatchAssignmentRepository`. Deployed env forbids in-memory assignment repo.

### Events

**Publishes:** `BatchCreated`, `BatchUpdated`, `BatchSectionCreated`, `FacultyAssignedToSection`, `BatchCapacityUpdated`, `CapacityOverrideGranted`/`Revoked`, `StudentAddedToBatch`/`Removed`, `BatchOpened`/`Activated`/`Closed`/`Reopened`/`Archived`, split/merge request and approved events.  
**Consumes:** approval-decision, student-status, course-deactivated, curriculum-published/retired.  
**Outbound HTTP to peers:** **NOT FOUND**.

### Access rules

- HMAC + `assertRole` per route; headers `X-Tenant-Id`, `X-User-Id`, `X-User-Role`, `X-College-Id`.
- Create/update/open/sections: `ACADEMIC_ADMIN`, `DEPARTMENT_HEAD`, `SUPER_ADMIN` (typical).
- Close/reopen/capacity-override: include `REGISTRAR`.
- Archive: `REGISTRAR`, `SUPER_ADMIN`.
- Student assign/remove: `COLLEGE_ADMIN`, `PRINCIPAL`, `DEAN`, `ACADEMIC_ADMIN`, `DEPARTMENT_HEAD`, `HOD`, `SUPER_ADMIN`.
- Search: optional `departmentId` query filter — **no automatic HOD multi-dept scoping**.
- Postgres RLS via `UserSecurityContext`; `departmentId` from headers always **null** in that helper (college via `X-College-Id` only).

### Completeness

| Source | Claim |
|---|---|
| Traceability CSV | **63** ACD-04 rows, all `PASS` |
| Service GAP_ANALYSIS | **NOT FOUND** |
| Stubs | In-memory batch domain; mock upstream course/curriculum/student registries |
| TODO/FIXME `src/main` | **NOT FOUND** |

### Tests

| File | Kind |
|---|---|
| `BatchServiceTest.java` | Unit/domain |
| `BatchControllerIntegrationTest.java` | HTTP integration |
| `BatchAssignmentRelationalTest.java` | Relational + HTTP |
| `BatchSecurityAndRuntimeModeTest.java` | Security / persistence mode |

**TEST_RESULTS.md:** **NOT FOUND**.

### Design / story documents

| Path | Status |
|---|---|
| `docs/user-stories/ACD-04_Batch_Management_User_Stories.csv` | Exists |
| `docs/architecture/ACD-04_BATCH_MANAGEMENT_SPECIFICATION.md` | Exists |
| Service README / API md | **NOT FOUND** |

---

# 5. ACD-05 — Timetable Management Service

**Directory:** `services/academic-services/timetable-management-service`  
**Application:** `.../TimetableManagementApplication.java` — *"Main application bootstrap for ACD-05 Timetable Management Service."*  
**Domain:** weekly timetable lifecycle.  
**Port:** **8087**  
**README:** **NOT FOUND**  
**Persistence-mode gate in Application:** **NOT FOUND** (default ctor uses Postgres repository).

### Gateway routes

| Gateway path | Upstream |
|---|---|
| `/api/v1/timetables/metrics` | `http://localhost:8087/metrics` |
| `/api/v1/academics/timetables/metrics` | `http://localhost:8087/metrics` |
| `/api/v1/timetables` | `http://localhost:8087/api/v1/academics/timetables` |
| `/api/v1/academics/timetables` | `http://localhost:8087/api/v1/academics/timetables` |
| `/api/v1/export` | `http://localhost:8087/api/v1/academics/timetables/export` |
| `/v1/timetables` | `http://localhost:8087/api/v1/academics/timetables` |
| `/v1/timetable-catalog` | `http://localhost:8087/api/v1/academics/timetables` |

### Endpoints (`TimetableController.java`)

| Method | Path (under `/api/v1/academics/timetables`) | What it does |
|---|---|---|
| GET | `/actuator/health`, `/metrics` | Ops |
| POST | `/events` | Ingest domain events |
| POST/GET | `/entries` | Relational slot create / list |
| POST/GET | `/` | Create draft / search |
| GET | `/my` | Student own timetable |
| GET | `/batch/{batchId}` | Batch published view |
| GET | `/faculty/{facultyId}` | Faculty schedule |
| GET | `/room/{roomId}` | Room utilization |
| GET | `/department/{departmentId}` | Department timetables (consumes ID) |
| GET | `/export` | Export |
| GET/PUT/DELETE | `/{id}` | Detail / update / delete draft |
| POST/GET/PUT/DELETE | `/{id}/entries`… | Entry CRUD / bulk |
| POST | `/{id}/validate`, `/publish`, `/clone`, `/ad-hoc-sessions`, `/export` | Lifecycle |
| GET | `/{id}/conflicts`, `/{id}/versions` | Conflicts / versions |

### Database tables

| Table | Schema | Access |
|---|---|---|
| Document-style TT state | N/A | In-memory maps in domain |
| `acd.timetables` | `acd` | Read/write |
| `acd.timetable_versions` | `acd` | Read/write |
| `acd.timetable_entries` | `acd` | Read/write |
| `acd.section_faculty` | `acd` | Write |
| `acd.subjects` | `acd` | Read (join) |
| `acd.course_sections` | `acd` | Read (join) |
| `hrm.employees` | `hrm` | Read (join) |
| `core.persons` | `core` | Read (join) |
| `core.rooms` | `core` | Read (join) |
| `sys.outbox_events` | `sys` | Write (versioned events) |
| `stu.students`, `stu.student_iam_links` | `stu` | Read (membership port) |
| `acd.batch_students` | `acd` | Read (membership) |

### Events

**Publishes (in-memory):** `TimetableCreated`, `TimetableArchived`, entry add/update/remove, `TimetableValidated`, `TimetableConflictDetected`, `TimetableSuperseded`, `TimetablePublished`, `TimetableChanged`, `TimetableExported`.  
**Publishes (Postgres outbox):** `timetable.created.v1`, `timetable.version_published.v1`, `timetable.slot_changed.v1`.  
**Consumes:** `BatchCreated`/`Updated`, `SubjectUpdated`, `FacultyAvailabilityChanged`, `AcademicCalendarPublished`.  
**Outbound HTTP:** **NOT FOUND**. HMAC verifier class exists but is **not wired** in controller.

### Access rules

- `isAuthorized()` matrix: `STUDENT` → `GET /my` only; `FACULTY` limited GET; `DEPARTMENT_HEAD` broad; `REGISTRAR` GET + publish; missing headers default `TENANT-001` / `ACADEMIC_ADMIN`.
- Department path filter and search query only — no HOD→departmentIds API.
- `/my` uses `X-College-Id` + membership port; ignores client-supplied `batchId` as authority.

### Completeness

| Source | Claim |
|---|---|
| Traceability CSV | **66** ACD-05 rows, all `PASS` |
| Service GAP_ANALYSIS | **NOT FOUND** |
| Stubs | In-memory document model + upstream ref maps; `InMemoryTimetableRepository` / `FakeStudentBatchMembershipPort` for tests |
| TODO/FIXME `src/main` | **NOT FOUND** |

### Tests

| File | Kind |
|---|---|
| `TimetableServiceTest.java` | Unit |
| `TimetableControllerIntegrationTest.java` | HTTP integration |
| `MyTimetableSecurityTest.java` | Security |
| `TimetableRelationalServiceTest.java` | Relational |
| `repository/LivePostgresTimetablePersistenceTest.java` | Live Postgres |
| `identity/LiveTimetableCatalogAuditTest.java` | Identity/catalog audit |

**TEST_RESULTS.md:** **NOT FOUND**.

### Design / story documents

| Path | Status |
|---|---|
| `docs/user-stories/ACD-05_Timetable_Management_User_Stories.csv` | Exists |
| `docs/architecture/ACD-05_*.md` | **NOT FOUND** |
| `docs/architecture/SERVICE_INVENTORY.md` | Exists (mentions ACD-05) |
| Service README / API md | **NOT FOUND** |

---

# 6. ACD-07 — Academic Calendar Service

**Directory:** `services/academic-services/academic-calendar-service`  
**Application:** `.../AcademicCalendarApplication.java` — *"Bootstrap entry point for CampXSync ACD-07 Academic Calendar Service."*  
**Domain:** calendar lifecycle, terms, holidays/events.  
**Port:** **8089**  
**README:** **NOT FOUND**

### Gateway routes

| Gateway path | Upstream |
|---|---|
| `/api/v1/calendars/metrics` | `http://localhost:8089/metrics` |
| `/api/v1/academics/calendars/metrics` | `http://localhost:8089/metrics` |
| `/api/v1/calendars`, `/api/v1/academics/calendars` | `http://localhost:8089/api/v1/academics/calendars` |
| `/api/v1/terms`, `/api/v1/academics/terms` | `http://localhost:8089/api/v1/academics/terms` |
| `/api/v1/events`, `/api/v1/academics/events` | `http://localhost:8089/api/v1/academics/events` |
| `/v1/calendars`, `/v1/calendar-catalog` | calendars upstream |
| `/v1/calendar-terms` | terms upstream |
| `/v1/calendar-events` | events upstream |

### Endpoints (`CalendarController.java`; normalized `/calendars`, `/terms`, `/events`)

| Method | Path | What it does |
|---|---|---|
| POST/GET | `/calendars` | Create / list |
| GET | `/calendars/current` | Current published |
| GET/PUT/DELETE | `/calendars/{id}` | Detail / update / cancel |
| POST/GET | `/calendars/{id}/terms` | Terms |
| GET/PUT/DELETE | `/terms/{id}` | Term item |
| POST/GET | `/calendars/{id}/events` | Calendar events |
| GET/PUT/DELETE | `/events/{id}` | Event item |
| POST | `/calendars/{id}/validate` | Validate |
| GET | `/calendars/{id}/impact` | Impact analysis |
| POST | `/calendars/{id}/submit`, `/approval`, `/publish` | Workflow |
| POST | `/calendars/{id}/versions` | Clone version |
| GET | `/calendars/{id}/effective-date`, `/history`, `/analytics`, `/export` | Date / audit / analytics / export |
| POST | `/events` | External event ingestion |
| GET | `/actuator/health`, `/metrics` | Ops |

### Database tables

| Finding | Detail |
|---|---|
| Repository / JDBC | **NOT FOUND** |
| Persistence | **100% in-memory** ConcurrentHashMap in `CalendarDomainService` |
| Spec collections named in stories | Referenced as Mongo-style names in docs; **no JDBC implementation in this tree** |

### Events

**Publishes:** `AcademicCalendarCreated`, `HolidayDeclared`, `AcademicEventScheduled`, `AcademicCalendarPublished`.  
**Consumes:** `CampusUpdated`, `InstitutionConfigurationChanged`.  
**Outbound HTTP:** **NOT FOUND**.

### Access rules

- Full mutate: `SUPER_ADMIN`, `ACADEMIC_ADMIN`, `ADMIN`, `COLLEGE_ADMIN`, `PRINCIPAL`, `DEAN`, `REGISTRAR`.
- `HOD` / `MANAGEMENT` / `DEAN` (management branch) / `FACULTY` / `STUDENT`: GET-oriented.
- Tenant via `X-Tenant-Id` (default `TENANT-001`); **no department/college header enforcement**.
- Campus via payload/query (`campusId`, `institutionId`).

### Completeness

| Source | Claim |
|---|---|
| Traceability CSV | **64** ACD-07 rows, all `PASS` |
| Service GAP_ANALYSIS | **NOT FOUND** |
| Stubs | All in-memory; seeded API keys |
| TODO/FIXME `src/main` | **NOT FOUND** |

### Tests

| File | Kind |
|---|---|
| `CalendarServiceTest.java` | Unit/domain |
| `CalendarControllerIntegrationTest.java` | HTTP integration |
| `service/CalendarValidationEngineTest.java` | Validation unit |

**TEST_RESULTS.md:** **NOT FOUND**.

### Design / story documents

| Path | Status |
|---|---|
| `docs/user-stories/ACD-07_Authoritative_User_Stories.csv` | Exists |
| `docs/user-stories/ACD-07_academic_calendar_user_stories.csv` | Exists |
| `docs/architecture/ACD-07_*.md` | **NOT FOUND** |
| Service README / API md | **NOT FOUND** |

---

# 7. ACD-09 — Assessment Mapping Service

**Directory:** `services/academic-services/assessment-mapping-service`  
**Application:** `.../AssessmentMappingApplication.java` — *"Entry point for the ACD-09 Assessment Mapping Service."*; log line: *"Authoritative Assessment Structure, Weightage Reconciler & Outcome Mapping Engine"*.  
**Port:** **8091**  
**README:** **NOT FOUND**

### Gateway routes

| Gateway path | Upstream |
|---|---|
| `/api/v1/assessments/metrics` | `http://localhost:8091/metrics` |
| `/api/v1/academics/assessments/metrics` | `http://localhost:8091/metrics` |
| `/api/v1/assessments` | `http://localhost:8091/api/v1/academics/assessments` |
| `/api/v1/academics/assessments` | `http://localhost:8091/api/v1/academics/assessments` |
| `/v1/assessments` | `http://localhost:8091/api/v1/academics/assessments` |
| `/v1/assessment-catalog` | same |
| `/v1/assessment-mappings` | same |

### Endpoints (`AssessmentController.java`; normalized `/assessments…`)

| Method | Path | What it does |
|---|---|---|
| GET | `/health`, `/assessments/health` | Health |
| GET | `/metrics`, `/assessments/metrics` | Metrics |
| GET | `/assessments/analytics/coverage` | Coverage analytics |
| GET | `/assessments/analytics/balance` | Balance insights |
| GET | `/assessments/export` | Export |
| POST | `/assessments/events/consume` | Consume external events |
| POST | `/assessments/admin/dlq/replay` | Replay DLQ |
| POST/GET | `/assessments` | Create / list |
| GET | `/assessments/subject/{subjectId}` | Effective map for subject |
| GET/PUT | `/assessments/{id}` | Get / update |
| GET/POST | `/assessments/{id}/components` | Components |
| PUT/DELETE | `/assessments/{id}/components/{componentId}` | Component update/delete |
| GET/POST | `/assessments/{id}/mappings` | Outcome mappings |
| DELETE | `/assessments/{id}/mappings/{mappingId}` | Delete mapping |
| GET/POST | `/assessments/{id}/validate` | Validate |
| POST | `/assessments/{id}/submit-review`, `/approve`, `/publish`, `/retire` | Lifecycle |
| GET | `/assessments/{id}/history` | History |
| POST | `/assessments/templates/{templateId}/clone` | Clone template |

### Database tables

| Finding | Detail |
|---|---|
| `repository/` package | **NOT FOUND** |
| Postgres/SQL in main | **NOT FOUND** |
| Runtime | **In-memory only** (`ConcurrentHashMap` / lists) |
| Spec (`ACD-09_ASSESSMENT_MAPPING_SPECIFICATION.md`) | Claims MongoDB `assessment_mapping_db`; code uses in-memory “collections” |

### Events

**Publishes:** `AssessmentStructureCreated`, `AssessmentMappingUpdated`, `AssessmentMappingPublished`, `AssessmentStructureRetired`.  
**Consumes:** `SubjectPublished`, `CurriculumPublished`, `CourseUpdated`.  
**HTTP to ACD-01/02/03:** **NOT FOUND** — `CourseReferenceClient` / `CurriculumReferenceClient` / `SubjectReferenceClient` are in-memory sets/heuristics.

### Access rules

- Role string checks (`ACADEMIC_ADMIN`, `FACULTY`, `DEPT_HEAD`, `SYSTEM_OPERATOR`, etc.); approve/publish/retire stricter.
- Tenant mismatch rejected; `departmentId` stored (default `DEPT-DEFAULT`) but **not** ABAC-enforced against actor department.
- No `X-Department-Id`; no HMAC in this service.
- Missing headers default to `TENANT-001` / `admin-1` / `ACADEMIC_ADMIN`.

### Completeness

| Source | Claim |
|---|---|
| Traceability CSV | **70** ACD-09 rows, all `PASS` |
| Service GAP_ANALYSIS | **NOT FOUND** |
| Stubs | In-memory persistence vs Mongo spec; stub reference clients |
| TODO/FIXME | **NOT FOUND** |

### Tests

| File | Kind |
|---|---|
| `AssessmentServiceTest.java` | Unit (~14 `@Test`) |
| `AssessmentControllerIntegrationTest.java` | HTTP integration (embedded port **8097**) |

**TEST_RESULTS.md:** **NOT FOUND**.

### Design / story documents

| Path | Status |
|---|---|
| `docs/user-stories/ACD-09_assessment_mapping_user_stories.csv` | Exists |
| `docs/architecture/ACD-09_ASSESSMENT_MAPPING_SPECIFICATION.md` | Exists |
| Service README | **NOT FOUND** |

---

# Cross-service data consumption (who owns what)

| Data | Schema / owner | Consumed by (among the seven) | How |
|---|---|---|---|
| Departments | `core.departments` — **CADM-01 / college-admin** | Course (FK), Subject (FK); Timetable (tests seed only) | `SELECT id FROM core.departments…` |
| Colleges | `core.colleges` — **core / college-admin** | Course tests only in these seven | Test SQL |
| Tenants | `core.tenants` — **core** | Course tests / guards | Test SQL |
| Persons | `core.persons` — **core** | Batch (join), Timetable (join via employee) | Read joins |
| Rooms | `core.rooms` — **core** | Timetable | Read join |
| Students | `stu.students` (+ `stu.student_iam_links`) — **STM / student** | Batch (validate/join), Timetable membership | Read |
| Employees / faculty | `hrm.employees` — **HRM** | Timetable | Read join |
| IAM roles / assignments | `iam.*` — **CADM-02 / IAM** | Course & Timetable **tests** only in production greps of these seven | Test / RLS assertion SQL |
| Programs | `acd.programs` | Course | Read |
| Courses | `acd.courses` | Course (own); others via events/in-memory refs | Own write; peers consume events or stubs |
| Subjects | `acd.subjects` | Subject (own); Timetable join; Curriculum/Assessment via registries/events | Own write |
| Batches / batch_students | `acd.batches`, `acd.batch_students` | Batch; Timetable membership | Own / shared acd |
| Timetables | `acd.timetables*` | Timetable | Own |
| Curriculum aggregates | in-memory only in ACD-02 | Batch/Assessment consume **events** or stub registries | No shared PG table in ACD-02 main |
| Assessment aggregates | in-memory only in ACD-09 | — | No shared PG table |

**Inter-service HTTP between the seven (main sources):** **NOT FOUND** (integration is event inbox endpoints + in-memory registries).

---

# Gaps and dependencies (including CADM-01 / CADM-02)

### Critical for CADM-02 (User Management) Final Seven

| Gap | Finding |
|---|---|
| HOD → `departmentIds[]` read contract | **NOT FOUND** in all seven (`hod-department-scope`, R08 mapping API) |
| Owner decision D-02 Option A | Academic Modules must publish the contract; CADM-02 must not invent it |
| Current CADM-02 interim | `iam.role_assignments.department_id` for roles `HOD`/`R08` — labelled interim; not Academic Modules SoT |
| D-04 R08 seed | Blocked until contract exists (`ACADEMIC_MODULES_CONTRACT_ESCALATION.md`) |

Related docs:

- `docs/cadm/cadm-02/final_seven/ACADEMIC_MODULES_CONTRACT_ESCALATION.md`
- `docs/cadm/cadm-02/final_seven/ACADEMIC_SERVICES_HOD_DEPARTMENT_AUDIT.md`
- `docs/cadm/cadm-02/partial_closure/ACADEMIC_MODULES_CONTRACT_REQUEST.md` (request, not delivered contract)

### CADM-01 (College Configuration) dependencies **on** Academic Module

| Need | Finding |
|---|---|
| Department CRUD ownership | **Not** in Academic Module — college-admin owns `core.departments` |
| What Academic Module needs **from** CADM-01 | Valid `core.departments` IDs for course/subject FK validation; department-sync event consumers exist on Course and Subject (`.../events/department-sync`) |
| What CADM-01 would need **from** Academic Module for HOD scope | Same missing HOD→departmentIds contract (Academic Modules side) — **NOT FOUND** |

### Persistence / production readiness gaps (observed in code)

| Service | Gap |
|---|---|
| ACD-02 Curriculum | No Postgres repository; all in-memory |
| ACD-07 Calendar | No Postgres repository; all in-memory |
| ACD-09 Assessment | No Postgres repository; all in-memory; Mongo per spec not implemented |
| ACD-01 Course | Hybrid — only `acd.courses` (+ program map) in Postgres; rest in maps |
| ACD-03 Subject | Hybrid — only `acd.subjects` master in Postgres; rest in maps |
| ACD-04 Batch | Batch domain in-memory; only `acd.batch_students` (+ audit) relational |
| ACD-05 Timetable | Hybrid document maps + Postgres relational path |
| Cross-service validation | Mostly in-memory registries, not live peer HTTP |
| Traceability vs GAP | CSV marks ACD-01…10 stories `PASS`; curriculum `GAP_ANALYSIS.md` still lists partials/not-implemented — treat CSV as **claim**, not live verification |

### Out of scope of the seven but present on gateway / start_stack

| Component | Port | Location |
|---|---|---|
| ACD-06 Attendance | 8088 | `services/attendance-services/` (not under `academic-services/`) |
| ACD-08 Learning Resources | 8090 | Gateway routes present; service directory under these seven: **NOT FOUND** |
| ACD-10 Analytics | 8092 | `services/analytics-services/` |

---

# Design / user-story documents by service (existence checklist)

| Service | User stories CSV | Architecture spec | Service-local docs | Traceability |
|---|---|---|---|---|
| ACD-01 | `docs/user-stories/ACD-01_Course_Management_User_Stories.csv` | **NOT FOUND** | `API_GATEWAY_ROUTES.md`, `TEST_RESULTS.md` | `docs/audit/ACD_IMPLEMENTATION_TRACEABILITY.csv` |
| ACD-02 | `docs/user-stories/ACD-02_Curriculum_Management_User_Stories.csv` | **NOT FOUND** | `API_GATEWAY_ROUTES.md`, `GAP_ANALYSIS.md`, `TEST_RESULTS.md` | same CSV |
| ACD-03 | `docs/user-stories/ACD-03_Subject_Management_User_Stories.csv` | `docs/architecture/ACD-03_SUBJECT_MANAGEMENT_SPECIFICATION.md` | `README.md` | same CSV |
| ACD-04 | `docs/user-stories/ACD-04_Batch_Management_User_Stories.csv` | `docs/architecture/ACD-04_BATCH_MANAGEMENT_SPECIFICATION.md` | **NOT FOUND** | same CSV |
| ACD-05 | `docs/user-stories/ACD-05_Timetable_Management_User_Stories.csv` | **NOT FOUND** (see `SERVICE_INVENTORY.md`) | **NOT FOUND** | same CSV |
| ACD-07 | `ACD-07_Authoritative_User_Stories.csv`, `ACD-07_academic_calendar_user_stories.csv` | **NOT FOUND** | **NOT FOUND** | same CSV |
| ACD-09 | `docs/user-stories/ACD-09_assessment_mapping_user_stories.csv` | `docs/architecture/ACD-09_ASSESSMENT_MAPPING_SPECIFICATION.md` | **NOT FOUND** | same CSV |

**Shared inventory:** `docs/architecture/SERVICE_INVENTORY.md`  
**Shared audit machine output:** `docs/audit/ACD_IMPLEMENTATION_TRACEABILITY.csv` (669 rows `PASS` across ACD-01…ACD-10 including modules outside these seven)

---

## Existing automated-test report counts only (not re-run)

| Report path | Service | Count claimed |
|---|---|---|
| `services/academic-services/course-management-service/TEST_RESULTS.md` (22 September 2026) | ACD-01 | **19/19** |
| `services/academic-services/curriculum-service/TEST_RESULTS.md` (23 September 2026) | ACD-02 | **48/48** |
| `docs/audits/rbac-implementation/PHASE4_REPORT.md` §11 | ACD-01 `course-management-service` | **46** passed, 0 failed |
| `docs/audits/rbac-implementation/PHASE4_REPORT.md` §11 | ACD-04 `batch-management-service` | **50** passed, 0 failed |
| `docs/audits/rbac-implementation/PHASE4_REPORT.md` §11 | ACD-07 `academic-calendar-service` | **22** passed, 0 failed |
| Service-local `TEST_RESULTS.md` for ACD-03, ACD-04, ACD-05, ACD-07, ACD-09 | — | **NOT FOUND** |
| PHASE4 §11 rows for ACD-02, ACD-03, ACD-05, ACD-09 | — | **NOT FOUND** |

**Conflict (do not reconcile):** ACD-01 `TEST_RESULTS.md` claims **19/19**; PHASE4 §11 claims **46** passed for the same service directory. Both quoted as found; neither re-verified in this read-only pass.

---

## Bottom line for CADM-02 Final Seven

The seven Academic Module services implement course, curriculum, subject, batch, timetable, calendar, and assessment APIs with gateway routes on ports **8083–8087, 8089, 8091**. Persistence ranges from Postgres-hybrid to fully in-memory. **None** of them expose the D-02-required HOD→`departmentIds[]` scope-resolution contract. Department master data is owned by **CADM-01 / college-admin** (`core.departments`), not by these seven services.

**STOP** — report complete; no code, database, Git, or stack changes made.
