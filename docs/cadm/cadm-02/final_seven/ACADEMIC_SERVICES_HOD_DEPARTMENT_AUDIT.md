# Academic Services — HOD / Department Audit (read-only)

**Date:** 2026-12-02  
**Mode:** Read-only (no code, database, or Git changes)  
**Scope:** CADM-02 interim HOD department resolution; seven services under `services/academic-services/`; related tables/endpoints found elsewhere (labelled)  
**Rule:** Quote paths/names exactly; write **NOT FOUND** when missing; do not invent.

---

## 1. CADM-02 — how `loadActorDepartmentId` gets a HOD’s department (interim IAM)

**File:** `services/administration-services/cadm-02-user-management-service/src/main/java/com/campx/cadm/users/service/Cadm02DomainService.java`  
**Method:** `private static UUID loadActorDepartmentId(java.sql.Connection conn, CollegeScopeGuard.Scope scope)` (approximately lines 993–1011)

### Exact query (as in source)

```sql
SELECT ra.department_id FROM iam.role_assignments ra
INNER JOIN iam.roles r ON r.id = ra.role_id
WHERE ra.user_id = ? AND ra.deleted_at IS NULL
AND (ra.valid_to IS NULL OR ra.valid_to > now())
AND upper(coalesce(r.code, r.name)) IN ('HOD','R08')
AND ra.department_id IS NOT NULL
ORDER BY ra.created_at DESC NULLS LAST LIMIT 1
```

### Exact table / column / bind

| Item | Value |
|---|---|
| Source table | `iam.role_assignments` (alias `ra`) |
| Column returned | `ra.department_id` |
| Join table | `iam.roles` (alias `r`) on `r.id = ra.role_id` |
| Bind parameter `?` | `scope.userId` (`ps.setObject(1, scope.userId)`) |
| Role filter | `upper(coalesce(r.code, r.name)) IN ('HOD','R08')` |
| If no row | method returns `null` |

### Honesty string exposed on list API

Same class sets:

`departmentScopeSource` = `"iam.role_assignments.department_id (interim; Academic Modules NOT FOUND)"`  
when the viewer is a limited-view actor (`Cadm02PermissionMatrix.isLimitedViewActor`).

Schema definition of the column: `database/migrations/Scripts_V3.0/20_tables.sql` — table `iam.role_assignments`, column `department_id uuid`.

---

## 2. Seven Academic Module services — who owns the Department entity?

**Directories under** `services/academic-services/` **(exactly seven):**

| # | Service directory |
|---|---|
| 1 | `services/academic-services/academic-calendar-service` |
| 2 | `services/academic-services/assessment-mapping-service` |
| 3 | `services/academic-services/batch-management-service` |
| 4 | `services/academic-services/course-management-service` |
| 5 | `services/academic-services/curriculum-service` |
| 6 | `services/academic-services/subject-management-service` |
| 7 | `services/academic-services/timetable-management-service` |

### Ownership finding

**None of the seven Academic Module services owns the Department master entity.**

| Question | Finding |
|---|---|
| Department master table | `core.departments` — defined in `database/migrations/Scripts_V3.0/20_tables.sql` |
| Production writer / repository for that table | `services/administration-services/college-admin-service/src/main/java/com/campx/admin/college/repository/PostgresDepartmentRepository.java` (class comment: “PostgreSQL JDBC repository for `core.departments` table”) |
| Domain service wiring | `services/administration-services/college-admin-service/src/main/java/com/campx/admin/college/service/CollegeAdminDomainService.java` (`DepartmentRepository`) |
| HTTP API for department CRUD | `services/administration-services/college-admin-service/src/main/java/com/campx/admin/college/controller/CollegeAdminController.java` — paths `/api/v1/college-admin/departments` and `/api/v1/college-admin/departments/{id}` |
| Gateway route | `api-gateway/src/main/java/com/campx/gateway/config/GatewayConfig.java` — `/api/v1/college-admin` → `http://localhost:8082/api/v1/college-admin`; alias `/v1/departments` → `http://localhost:8082/api/v1/college-admin/departments` |

Within the seven academic services, `core.departments` appears only as:

- **FK validation / lookup** (e.g. `services/academic-services/course-management-service/.../PostgresCourseRepository.java` — `SELECT id FROM core.departments WHERE tenant_id = ? AND id = ? …`; `services/academic-services/subject-management-service/.../PostgresSubjectRepository.java` — same pattern via `resolveDepartmentId`).
- **Test inserts** only (e.g. `PostgresCourseRestrictedIdentityRlsIntegrationTest.java`, `LivePostgresTimetablePersistenceTest.java`).

**NOT FOUND** in any of the seven: a `DepartmentRepository`, production `INSERT INTO core.departments`, or a Department master CRUD controller.

### How the seven use department IDs (consume, do not own)

| Service | Usage found |
|---|---|
| `course-management-service` | Course field `departmentId`; in-memory `activeDepartments`; `POST /api/v1/courses/events/department-sync`; reassign/history on a **course** |
| `curriculum-service` | Reads header `X-Department-Id`; curriculum JSON includes `departmentId` |
| `subject-management-service` | Header `X-Department-Id`; `GET /api/v1/subjects/department/{deptId}`; FK check against `core.departments` |
| `batch-management-service` | Batch `departmentId` / lists of source batch department IDs in domain logic |
| `timetable-management-service` | Path segment `/department/{departmentId}` for department timetables |
| `academic-calendar-service` | **NOT FOUND** (this audit) — no HOD→department scope endpoint located |
| `assessment-mapping-service` | **NOT FOUND** (this audit) — no HOD→department scope endpoint located |

---

## 3. Tables / fields / endpoints linking a staff member to a department they head (HOD / R08)

### 3.1 Inside the seven Academic Module services

| Kind | Result |
|---|---|
| Table owned by an academic service linking user/staff → headed department | **NOT FOUND** |
| Field on an academic entity meaning “this Auth user is HOD of …” | **NOT FOUND** |
| Endpoint that resolves authenticated HOD/R08 → `departmentIds[]` | **NOT FOUND** |
| Endpoint that returns “departments this user heads” | **NOT FOUND** |

Role names `DEPARTMENT_HEAD` / `HOD` appear as **RBAC allow-lists** and caller-supplied `X-Department-Id` / path `{deptId}` enforcement (e.g. `SubjectController.java`, `CourseDomainService.enforceRbac`), not as a scope-resolution feed for CADM-02.

### 3.2 Related linkages found **outside** the seven (for completeness; not Academic Modules contracts)

#### A. `core.departments.head_employee_id` → `hrm.employees`

| Item | Exact reference |
|---|---|
| Column | `core.departments.head_employee_id` — `database/migrations/Scripts_V3.0/20_tables.sql` |
| FK | `database/migrations/Scripts_V3.0/30_foreign_keys.sql` — `fk_departments_head_employee_id` → `hrm.employees (tenant_id, id)` |
| Writer | `PostgresDepartmentRepository.java` — maps API `headUserId` only if UUID exists in `hrm.employees`; non-UUID placeholders (e.g. `"FACULTY_HOD"`) stored as SQL `NULL` |

**College Admin endpoints (not Academic Modules):**

| Method | Path | Request / response shape (as coded) |
|---|---|---|
| `GET` | `/api/v1/college-admin/departments` | Response: `{"departments":[{"id","code","name","collegeId","status"}, …]}` — **does not include** `headUserId` in list |
| `GET` | `/api/v1/college-admin/departments/{depId}` | Response: `{"id","code","name","status","headUserId","collegeId"}` |
| `POST` | `/api/v1/college-admin/departments` | Body fields used: `departmentCode`, `name`, `headUserId` (default `"FACULTY_HOD"`), `collegeId`; create response omits `headUserId` |
| `PUT` | `/api/v1/college-admin/departments/{depId}` | Body: `name`, `status`; response includes `headUserId` |

This links a **department** to an **HR employee id**, not necessarily to an IAM Auth/`iam.user_profiles` HOD (R08) user id.

#### B. `iam.role_assignments.department_id` (CADM-02 interim)

Table `iam.role_assignments`, column `department_id` — used by CADM-02 `loadActorDepartmentId` when role code/name is `HOD` or `R08` (see §1). This is IAM, not Academic Modules.

#### C. `iam.department_access`

Table `iam.department_access` (`user_id`, `department_id`, `access_level`) — `database/migrations/Scripts_V3.0/20_tables.sql`.  
**NOT FOUND** in this audit: an Academic Modules or CADM-02 HTTP endpoint that returns this as HOD department scope for CADM-02.

#### D. `iam.user_profiles.department_id`

Column on `iam.user_profiles` — profile’s home department (used by CADM-02 to **filter** listed users for a limited-view actor), not the authoritative “departments this HOD heads” feed from Academic Modules.

### 3.3 Endpoints that take a department id and return academic entities (not “user’s departments”)

| Service | Method | Path (as in controller) | What it returns |
|---|---|---|---|
| `subject-management-service` | `GET` | `/api/v1/subjects/department/{deptId}` | Subjects for that department (caller supplies `deptId`) |
| `timetable-management-service` | (under timetables routes) | path starts with `/department/{departmentId}` | Department timetables for supplied `departmentId` |
| `course-management-service` | `GET` | course `{id}` department history handler | `CourseDepartmentAssociation` history for a **course**, not for a user |

**NOT FOUND:** any endpoint under the seven services whose request is “authenticated user id” and whose response is that user’s headed department UUID list.

---

## 4. Shape CADM-02 would need from Academic Modules vs what exists

### Required shape (from CADM-02’s own contract request; not a delivered API)

**File:** `docs/cadm/cadm-02/partial_closure/ACADEMIC_MODULES_CONTRACT_REQUEST.md`

| Item | Stated need |
|---|---|
| Method | `GET` (read-only) |
| Suggested path | `/api/v1/academic/.../hod-department-scope` (exact path owned by Academic Modules) |
| Inputs | Authenticated `userId` (or personId), `tenantId`, `collegeId` from gateway claims — **not** client-supplied college overrides |
| Success body | `{ tenantId, collegeId, userId, departmentIds: UUID[], validFrom?, validTo?, sourceRevision? }` |
| Empty | `departmentIds: []` |

### Does anything found already provide that?

| Candidate | Provides CADM-02 needed shape? |
|---|---|
| Any endpoint in the seven Academic Module services | **NOT FOUND** — no HOD→`departmentIds[]` resolution API |
| `GET /api/v1/college-admin/departments/{id}` (`headUserId`) | **No** — returns one department’s head employee/user string; does not resolve Auth HOD→`departmentIds[]`; wrong module ownership for D-02 Option A |
| `GET /api/v1/subjects/department/{deptId}` / timetable `/department/{departmentId}` | **No** — require caller-supplied department id; return subjects/timetables |
| CADM-02 interim `iam.role_assignments.department_id` | Returns a single `department_id` UUID for HOD/R08, but is **IAM interim**, explicitly labelled NOT Academic Modules |
| `iam.department_access` | Table exists; **NOT FOUND** as a published Academic Modules gateway contract returning `departmentIds[]` for CADM-02 |

**Conclusion:** Nothing found in the seven Academic Module services already provides the HOD department-scope read contract CADM-02 needs to replace the interim IAM source.

---

## 5. Sources inspected (exact)

- `services/administration-services/cadm-02-user-management-service/src/main/java/com/campx/cadm/users/service/Cadm02DomainService.java`
- `services/academic-services/*` (seven directories listed in §2)
- `services/administration-services/college-admin-service/.../PostgresDepartmentRepository.java`
- `services/administration-services/college-admin-service/.../CollegeAdminController.java`
- `api-gateway/src/main/java/com/campx/gateway/config/GatewayConfig.java`
- `database/migrations/Scripts_V3.0/20_tables.sql`
- `database/migrations/Scripts_V3.0/30_foreign_keys.sql`
- `docs/cadm/cadm-02/partial_closure/ACADEMIC_MODULES_CONTRACT_REQUEST.md`

**End of audit.**
