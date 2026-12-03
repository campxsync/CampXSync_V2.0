# CADM-04 Step 0 Evidence Report (CADM-04-US-001)

**Story:** Read-only evidence report before any build (`CADM-04-US-001`)  
**Slice:** S0  
**Date:** 2026-12-03  
**Mode:** PHASE 1 (Step 0) — READ-ONLY (zero writes, zero migrations, zero seeds, zero grants, zero Git operations)  
**Target DB:** Development Supabase project `azulbaxszsqxymqmlwfe` only (never staging or production)  
**Agreement checked:** `docs/AGREEMENT_V2.1.md` (Version: V2.1 – FINAL Agreement)  

---

## Plain-Language Glossary

| Code / Abbreviation | Plain-Language Meaning |
|---|---|
| CADM-04 | Student & Faculty Administrative Directory (College Administration Module service 04) |
| CADM-02 / CADM-03 | College User Management (`:8108`) / College Roles & Access (`:8109`) |
| STU-01 / STM-01 | `student-service` (`:8093`) / Student Identity & Profile authority |
| HRM-01 | Human Resource Management — Employee Information (logical faculty/employee authority) |
| ACD-01 | Course Management Service (`:8083`), hosts `/api/v1/courses/hod-department-scope` |
| IADM-08 | Audit, Health & Operations Oversight (`:8106`), reads `audit.events` |
| R04 / R05 / R08 / R10 / R31 | College Admin / Principal / Head of Department (HOD) / Faculty / Registrar |
| R03 / R28 / R38 | Institution Admin / Auditor / Provisioning & IAM Operator |
| R07 / R34 / R35 / R39 | Dean / Department Staff / Academic Records Officer / Faculty Advisor |
| RLS / FORCE RLS | Row-Level Security / table rule forcing even table owners through RLS policies |
| HMAC | Hash-based Message Authentication Code (`X-Gateway-Timestamp`, `X-Gateway-Signature`) |
| T1 / T2 / T3 / T4 | Directory basic / Operational contact / Restricted personal / Highly restricted |
| CO-01 to CO-11 | Consolidated carry-over items 1 through 11 from Blueprint V1.1 §18 |

---

## Sources Consulted

| Input | Path | Status |
|---|---|---|
| Agreement V2.1 | `docs/AGREEMENT_V2.1.md` | **FOUND** (V2.1 – FINAL Agreement) |
| CADM-04 Detailed Service Blueprint V1.1 | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-04_Student_Faculty_Administrative_Directory_Blueprint_V1.1.md` | **FOUND** (512 lines; includes §18 Carry-Over Register CO-01..CO-11) |
| CADM-04 16-Panel Visual | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-04_Student_Faculty_Administrative_Directory_Blueprint_V1.1_16-Panel.png` | **FOUND** |
| Change log & carry-over file | `CADM-04_v1.1_Change_log_and_Carry_Over.md` | **NOT FOUND as separate file** (CO-01..CO-11 consolidated in Blueprint V1.1 §18) |
| CADM-04 User Stories CSV (53 rows) | `docs/user-stories/CADM-04_Student_Faculty_Directory_User_Stories.csv` | **FOUND** (53 story rows, header + lines 2–54) |
| CADM Architecture Design | `D:\CampXSync\Documentation\CollegeAdminModule\CADM_Architecture_Design.md` | **FOUND** |
| Enterprise RBAC Matrix V3.0 | `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` | **FOUND** |
| CADM-01 / 02 / 03 Blueprints | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CampXSync_CADM-01_Detailed_Blueprint_V1.2.md`, `..._CADM-02_Detailed_Blueprint_V1.1.md`, `CADM-03_Detailed_Blueprint_V1.2.md` | **FOUND** |
| STM-01 User Stories CSV | `D:\CampXSync\Documentation\StudentModule\UserStories\STM-01_Student_Identity_Profile_User_Stories_Architecture_Aligned.csv` | **FOUND** |
| HRM-01 Employee Info Design | `D:\CampXSync\Documentation\HRMS\Microservices\HRM-01.docx` | **FOUND** |
| Service Inventory | `docs/architecture/SERVICE_INVENTORY.md` | **FOUND** |
| Module Status Registry | `docs/MODULE_STATUS_REGISTRY.csv` | **FOUND** (46 rows) |

---

## 1. Git State (Live Source of Truth)
- **Branch:** `feature/java-backend-integration`
- **Ahead/Behind:** Ahead of `origin/feature/java-backend-integration` by **3 commits**:
  - `9d5eacf` = `docs(cadm-03): close US-009 and US-041 on owner acceptance (41 Demo-verified, 1 Test-verified)`
  - `eb1df4e` = `style(cadm-03): align 8 live screens to Stitch 1440x900 metrics and add MATCH_REPORT`
  - `99a4430` = `feat(cadm-03): close partial stories (US-008/013/033/028), rework Stitch UI (US-009), add module registry`
- **Uncommitted changes:** 6 modified tracked files (`docs/cadm/cadm-02/CADM-02_COMPLETION_GAP_ANALYSIS.md`, `docs/cadm/cadm-02/evidence/US035_PERSONA_SECURITY.md`, `docs/cadm/cadm-02/evidence/US036_SYNTHETIC_DATA.md`, `docs/cadm/cadm-02/evidence/US037_HEADED_CHECKLIST.md`, `logger/classpath.txt`, `services/administration-services/iadm-02-platform-config-service/classpath.txt`) plus untracked evidence, `classpath.txt`, Stitch design folders, and demo scripts.
- **Stashes:** 1 stash (`stash@{0}: On design/ui-redesign-pass: pre-merge: set aside doc noise (not redesign)`).

---

## 2. CADM-02 and CADM-03 Service Patterns

| Attribute | CADM-02 (`cadm-02-user-management-service`) | CADM-03 (`cadm-03-roles-access-service`) |
|---|---|---|
| Port | `8108` (`scripts/dev/start_stack.ps1:265-278`) | `8109` (`scripts/dev/start_stack.ps1:285-303`) |
| Gateway Prefix | `/api/v1/cadm/02` (`GatewayConfig.java:73`) | `/api/v1/cadm/03` (`GatewayConfig.java:75`) |
| DB Schema | `iam.user_profiles` + `audit.events` (no `cadm02` schema) | `cadm03` schema with `ENABLE` + `FORCE ROW LEVEL SECURITY` (`20261202180000_cadm03_foundation_keys_and_schema.sql:77-227`) |
| Permission Keys | `cadm02.users.view`, `cadm02.users.manage`, `cadm02.history.view` (`Cadm02PermissionMatrix.java:18-20`) | `cadm03.access.view`, `cadm03.request.submit`, `cadm03.request.approve`, `cadm03.assign.apply`, `cadm03.assign.revoke`, `cadm03.delegate.manage` (`Cadm03PermissionMatrix.java:16-21`) |
| Allowlist Pattern | None (fixed role matrix) | `CAMPX_CADM03_ALLOWLIST` env / `-Dcampx.cadm03.allowlist`, default `""` empty (`FirstReleaseAllowlist.java:18,40`) |

**Pattern CADM-04 should copy:** **CADM-03** — dedicated Java service on next free port (`8110`), gateway prefix `/api/v1/cadm/04`, `cadm04` schema with `FORCE RLS` for findings/referrals/link-requests, additive `cadm04.*` keys within R04 ceiling, `CAMPX_CADM04_ALLOWLIST` / `-Dcampx.cadm04.allowlist` defaulting to empty, and `DurableAuditWriter` to `audit.log_event`.

---

## 3. Legacy Directory Code in `college-admin-service` (`:8082`, ADM-02)
- `CollegeAdminController.java` + `CollegeAdminDomainService.java` + `PostgresDepartmentRepository.java`:
  - No dedicated student/faculty directory search endpoints.
  - Department head lookup queries `hrm.employees` (`PostgresDepartmentRepository.java:146`).
  - Bulk import job model (`ADM02_data_import_jobs`, `CollegeModels.java:390-394`) has `entityType` (`STUDENT, FACULTY, DEPARTMENT`).
  - Legacy `/users` is in-memory `CollegeUser` with `employeeRef` (`CollegeAdminController.java:1063`, `CollegeModels.java:683`).

---

## 4. `student-service` (STU-01, `:8093`)
- **Running status:** Currently **NOT listening** on port `8093` (`netstat -ano` returned 0 listeners; stack is stopped, though configured in `scripts/dev/start_stack.ps1:313-328`).
- **Read/Search endpoints (`StudentController.java:135, 162, 312-370`):**
  - `GET /api/v1/students` (and `/v1/students`, `/v1/student-roster`) → `getRoster`: cursor-paginated (`limit`, `cursor`, `search`, `collegeId`, `programId`, `batchId`, `status`), rate-limited (`RateLimiter.RateLimitScope.TENANT_AND_CALLER`, `"ROSTER_SEARCH"`).
  - `GET /api/v1/students/{id}` → `getStudentById`: returns `StudentProfileResponse`.
- **Fields:**
  - `StudentRosterItem` (`StudentRosterItem.java:11-27`): `id`, `enrollmentNo`, `admissionNo`, `status`, `collegeId`, `programId`, `programName`, `programCode`, `batchId`, `batchName`, `batchCode`, `rollNo`, `displayName`, `firstName`, `lastName`, `primaryEmail`, `createdAt`.
  - `StudentProfileResponse` (`StudentProfileResponse.java:14-56`): includes T1/T2 fields **plus** T3 (`dateOfBirth`, `primaryPhone`, `permanentAddress`, `currentAddress`, `guardians`) and T4 (`identifiers`). CADM-04 must strip T3 and T4 server-side.
- **College scoping:** `PostgresStudentRepository.findRoster` (`line 381, 392-395`) filters by `s.tenant_id = ?` and **optionally** `s.college_id = ?` if `query.getCollegeId()` is provided. CADM-04 must always pass the trusted Gateway `collegeId`.
- **Active-status filter:** `query.getStatus()` is optional (`line 404-407`); CADM-04 must pass `status=ACTIVE` and enforce active-only filtering.
- **Guardian data:** Stored in `stu.guardianships` (`GuardianshipRepository`) and returned in `StudentProfileResponse.guardians`.
- **Correction-intake:** `StudentController.java:172-179, 457-525` has `POST /api/v1/students/{id}/corrections`, `GET .../corrections`, and `PATCH .../corrections/{reqId}` backed by `PostgresCorrectionRequestRepository` (`StudentDomainService.java:328`) for student self-service (`STM01-US-010`/`US-011`). External CADM-04 admin submission is **NOT VERIFIED** for R04/CADM-04 intake; keep `US-043` HELD unless owner approves source-side contract.

---

## 5. HRM-01 Employee Information & `faculty-service`
- **Runtime service:** **NONE.** No HRM-01 Java service exists in the repository.
- **`faculty-service`:** Confirmed empty placeholder (`services/faculty-services/faculty-service/.gitkeep` only, 0 Java files, no `pom.xml`).
- **Database note:** `hrm.employees` exists in Supabase and is currently queried directly by `frontend/src/app/(dashboard)/college/faculty/page.tsx:47` (architecture deviation). Per Blueprint V1.1 §8 and CO-10, CADM-04 must not bypass HRM-01; faculty stories (`US-011`, `US-018`, `US-036`) must be **HELD** with a fail-closed adapter.

---

## 6. Course Management `/api/v1/courses/hod-department-scope`
- **Running status:** Currently **NOT listening** on port `8083` (and not in `start_stack.ps1` default startup per `MODULE_STATUS_REGISTRY.csv:29`).
- **Behaviour (`CourseController.java:638-689`):**
  - Allows `HOD`, `R08`, `DEPARTMENT_HEAD`, `COLLEGE_ADMIN`, `SUPER_ADMIN` (`403` otherwise).
  - Requires valid UUIDs for `userId`, `tenantId`, `collegeId` from Gateway headers (`401` if missing/invalid).
  - Returns `{"tenantId":...,"collegeId":...,"userId":...,"departmentIds":[...]}`.
  - If `departmentIds` is empty, ambiguous, or the service is down, CADM-04 must **fail closed** (return empty/controlled denial).

---

## 7. Person-to-Account Link Capability Today
- `student-service` has `POST /api/v1/students/{id}/iam-link` (`StudentController.java:205, 689`) and `GET /api/v1/students/{id}/link-status` (`line 210`).
- `cadm-02-user-management-service` (`Cadm02SupabaseAuthAdapter.java:137-140`) links `iam.user_profiles` to Supabase Auth (`LINKED_EXISTING`) during invite/user management.
- Neither CADM-02 nor shared IAM exposes a pending "link-request queue" endpoint for CADM-04 to push link requests into. CADM-04 can detect gaps, store link requests/references in `cadm04` with separation of duties (requester ≠ reviewer), and direct R38/R04 to CADM-02/shared IAM to execute.

---

## 8. Shared Audit State
- **Current state:** Durable shared audit persistence **DOES exist** in Supabase via `audit.log_event(...)` and `audit.events`.
- **Evidence:** `cadm-02` (`DurableAuditWriter.java`), `cadm-03` (`DurableAuditWriter.java:67`, `SharedAuditHistoryReader.java:22`), and `iadm-08` (`OpsDomainService.java:120, 181, 212`) all write via `audit.log_event` and read from `audit.events` (with 50 `CADM03_*` rows verified in `/platform/operations` per `MODULE_STATUS_REGISTRY.csv:9`).
- **Note:** The older blueprint remark ("earlier inspection showed no persistence") referred to the legacy `audit-service` placeholder before `audit.log_event` / IADM-08 was built. CADM-04 should reuse `audit.log_event` / `audit.events` (with `CADM04_%` action prefix) and fail closed if `audit.log_event` is unavailable.

---

## 9. Permission Keys
- **Legacy `adm01`–`adm09`:** Present in `iam.permissions` (e.g., `adm02.manage|review|view|view.all|view.own|write|write.own`, `adm05.manage`).
- **CADM-01/02/03:** Additive families `cadm01.*`, `cadm02.*` (3 keys), `cadm03.*` (6 keys).
- **CADM-04 keys:** **NONE** exist today.
- **Current holdings:**
  - **R04 (College Admin):** `cadm02.*` (3 keys), `cadm03.access.view`, `request.submit`, `assign.apply`, `assign.revoke`, `delegate.manage`.
  - **R05 (Principal):** `cadm02.users.view`, `cadm03.access.view`, `cadm03.request.approve`.
  - **R08 (HOD):** `cadm02.users.view` (no `cadm03.*`).
  - **R31 (Registrar):** `cadm02.users.view`, `cadm03.access.view` (delegation-gated `cadm03.*`).
  - **R10 (Faculty):** No `cadm02.*` or `cadm03.*` keys.

---

## 10. API Gateway (`api-gateway`)
- **Routes (`GatewayConfig.java:72-75, 90-93, 235`):** `/api/v1/cadm/02` → `:8108`, `/api/v1/cadm/03` → `:8109`, `/api/v1/college-admin` → `:8082`, `/api/v1/courses` → `:8083`, `/api/v1/students` → `:8093`. No `/api/v1/cadm/04` route exists.
- **Rate limiting:** **No** rate-limiting capability exists in `api-gateway` (`0` matches for `rateLimit`/`throttle`/`429`). (`student-service` has its own in-process `RateLimiter`.)
- **Identity cache:** Confirmed **15 seconds** (`JdbcIdentityResolver.java:57-59`: `CACHE_TTL_MS = 15 * 1000L`).

---

## 11. UI Paths, Stitch Designs, and Existing Tests
- **UI paths:** `/college/students` (`frontend/src/app/(dashboard)/college/students/page.tsx` → `/api/college/students` → Gateway `/api/v1/students`); `/college/faculty` (`frontend/src/app/(dashboard)/college/faculty/page.tsx` → direct `@/lib/db` query to `hrm.employees` — architecture deviation). No `/college/directory` routes exist.
- **Stitch designs:** Legacy single screens `docs/design/stitch/cadm_students/` and `docs/design/stitch/cadm_faculty_directory/` exist; `docs/design/stitch/cadm-03/` has the 8-screen pack pattern (`s01_..` to `s08_..`, `INDEX.md`, `MATCH_REPORT.md`). No `docs/design/stitch/cadm-04/` pack exists yet.
- **Existing tests:** `cadm-01` (9 test classes), `cadm-02` (25 test classes), `cadm-03` (12 test classes), `student-service` (37 test files), `api-gateway` (42 test files). No CADM-04 tests exist.

---

## 12. Module Completion-Status Registry
- **Exists:** `docs/MODULE_STATUS_REGISTRY.csv` (46 rows; row 13 currently lists `CADM-04,College Operations Module 04 (unassigned),Not started,...`).

---

## Decisions Needed Before Phase 2 (D-1 to D-8)

| ID | Topic | Facts | Recommended Default | Effect on Stories |
|---|---|---|---|---|
| **D-1** | Service name, port, gateway prefix, deployment | CADM-01 uses `:8107`, CADM-02 `:8108`, CADM-03 `:8109`. Port `8110` is free. | Separate service `cadm-04-directory-service` on port **`8110`**, gateway prefix **`/api/v1/cadm/04`**, mirroring CADM-03. | Unblocks `US-002` and all S0–S4 stories. |
| **D-2** | Storage for findings, referrals, link requests (CO-11) | No CADM-04 schema exists. CADM-03 uses `cadm03` schema with `FORCE RLS`. | New **`cadm04`** schema (`directory_findings`, `correction_referrals`, `account_link_requests`, `finding_history`) with `ENABLE` + `FORCE RLS` (DEV `azulbaxszsqxymqmlwfe` only, with rollback script). | Unblocks `US-033`–`US-048` (S3). Without a store, S3 falls back to stateless guided referrals only. |
| **D-3** | Permission keys | No `cadm04.*` keys exist; R10 has no `cadm02/03` keys. | Additive **`cadm04.*`** keys (`cadm04.directory.view`, `cadm04.detail.view`, `cadm04.quality.manage`, `cadm04.link.request`, `cadm04.link.review`) within R04 ceiling; existing keys/grants untouched (hash-proved). | Unblocks `US-004`, `US-010`–`US-028`, `US-052`. |
| **D-4** | Source read contracts (`student-service`) | `GET /api/v1/students` (`getRoster`) supports cursor paging, `collegeId`, `status`, `search`, and returns `StudentRosterItem` (T1/T2 only!). `GET /api/v1/students/{id}` returns T3/T4 too. | **No Student Module DDL/code change needed for S1** if CADM-04 calls `GET /api/v1/students` with `status=ACTIVE` & `collegeId` and filters `GET /api/v1/students/{id}` server-side to T1/T2. Propose additive `departmentId` filter on `student-service` only if needed for R08 HOD scoping. | Unblocks `US-006`, `US-010`, `US-016`, `US-017`; `US-013` (HOD) needs department filter on `student-service` or academic batch-department mapping. |
| **D-5** | HRM-01 not running | No HRM-01 Java service exists (`faculty-service` is `.gitkeep` only). | Build fail-closed HRM-01 adapter interface; mark **`US-011`**, **`US-018`**, **`US-036`** as **`HELD`** (not Demo-verified). | Keeps architecture clean; no direct `hrm.employees` DB read from CADM-04. |
| **D-6** | Shared audit (CO-08) | `audit.log_event` + `audit.events` **DO exist** and are used by CADM-02, CADM-03, and IADM-08. | Reuse `audit.log_event` / `audit.events` (`CADM04_%` actions) with **fail-closed** behavior if `audit.log_event` is unavailable (block audited detail reads `US-017`/`US-029` and high-risk mutations). No second audit store. | Unblocks `US-007`, `US-017`, `US-029`, `US-039` with real durable audit. |
| **D-7** | Allowlist setting & initial values | CADM-03 uses `CAMPX_CADM03_ALLOWLIST` / `-Dcampx.cadm03.allowlist`, empty default in code. | **`CAMPX_CADM04_ALLOWLIST`** / `-Dcampx.cadm04.allowlist` defaulting to **`""` (empty)** in Java; set to `R04,R05,R08,R10,R31` in `start_stack.ps1` after approval. | Unblocks `US-004` and `US-028`. |
| **D-8** | Screen & route plan | `/college/students` and `/college/faculty` exist; no `/college/directory` routes or `cadm-04` Stitch pack exist. | Create 8–9 screens under **`/college/directory`** (`/overview`, `/students`, `/students/[id]`, `/faculty`, `/faculty/[id]`, `/quality`, `/corrections`, `/account-links`, `/history`) with a new `docs/design/stitch/cadm-04/` Stitch pack before UI build. | Unblocks S1–S4 UI and `US-051` Stitch alignment. |
