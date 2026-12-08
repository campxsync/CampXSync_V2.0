# CADM-08 Import Contract Candidates Report

**Prompt:** CADM-08 Integration & Data Sync — Prompt 4 (read-only)  
**Date:** 2026-12-07  
**Environment:** DEV only (Supabase ref `azulbaxszsqxymqmlwfe`)  
**Scope:** First import destination choice — Academic modules (ACD) vs Student module (STM / STU). No code, database, configuration, registry, or git changes.  
**Plain-language labels:** College Admin (**R04**), Principal (**R05**), Registrar (**R31**), Head of Department / HOD (**R08**), Program Coordinator (**R09**), Faculty (**R10**), row-level security (**RLS**), OpenAPI (published HTTP contract), TypeScript compiler check (`tsc`).

---

## Summary (≤10 lines)

1. **CADM-02** (College User Management) still has **no** usable bulk-import contract; **CADM-04** (Student & Faculty Administrative Directory) still **denies** `/import` and `/bulk` with `CADM04_BULK_DISABLED`.
2. Evidence does **not** support “Student first” as the lowest-change first CADM-08 destination: STM has strong **single-row** write APIs (especially STM-01 enroll) but **no** bulk/import endpoint.
3. ACD already exposes bulk-style writes for **courses** (`POST /api/v1/courses/bulk/import`) and **subjects** (`POST /api/v1/subjects/import`); timetable has bulk entries plus a separate validate call.
4. College Admin (**R04**) write cutover **ACD-G-R04-01** removed R04 writes for batches / attendance / timetable (`acd07`/`acd08`/`acd09`); **Waves A–C** (courses, subjects, curricula, calendar, etc.) remain an explicit exception — R04 may still write there.
5. CADM-08 V1 is college-level only (Gateway does not forward department id); courses/subjects need `departmentId` as a **payload** field, not Gateway department auth — fit is acceptable if authorisation stays college-scoped.
6. Student / applicant records carry personal data (including possible minors); IADM-05 Data Governance & Privacy owns classification/privacy/export keys, with the privacy legal gate still closed for publish — higher bar than academic catalogue rows.
7. **Recommended first destination record type:** Academic courses (**ACD-01** Course Management), then subjects (**ACD-03**), then student matriculation records (**STM-01**) if the owner accepts PII governance and a new bulk surface.
8. No owner blocker for new infrastructure was found for publishing a destination contract on an existing ACD service; remaining work is contract hardening (validate-only + commit, OpenAPI, limits, role keys), not a new tool.

---

## Reconfirm: CADM-02 and CADM-04

| Module | Bulk-import contract for CADM-08 | Evidence |
|---|---|---|
| CADM-02 College User Management | **NOT FOUND** — invite/lifecycle/overview APIs only; no `/import` or bulk path in main controller scan | `docs/MODULE_STATUS_REGISTRY.csv` (CADM-02); `docs/reports/CADM08_STEP0_REPORT.md` §D; `Cadm02Controller.java` (no bulk/import routes) |
| CADM-04 Student & Faculty Administrative Directory | **EXISTS (verified) as deny** — any path containing `/bulk` or ending `/import` returns HTTP 403 `CADM04_BULK_DISABLED` | `services/administration-services/cadm-04-directory-service/src/main/java/com/campx/cadm/directory/controller/Cadm04Controller.java:80-89` |

---

## R04 write cutover meaning for ACD imports (ACD-G-R04-01)

| Fact | Label | Evidence |
|---|---|---|
| Cutover applied in DEV | College Admin (**R04**) lost write on batches (`acd07`), attendance (`acd08`), timetable (`acd09`); keeps view | `docs/handoff/CURSOR_R04_CUTOVER_HANDOFF.md` §1; `docs/reports/ACD_WAVE_E_R04_WRITE_INVENTORY.md` top matrix |
| Waves A–C exception | Courses, subjects, curricula, assessments, academic calendar, learning resources, analytics — **R04 may still write** (out of G-R04-01 scope) | Same handoff §1 table “Waves A–C”; inventory “Wave A–C desks … unchanged” |
| Implication for CADM-08 | First import into **courses/subjects** can still target College Admin (**R04**) / Principal (**R05**) college desks without fighting the cutover. First import into **batches / timetable slots** cannot rely on R04 write. | Derived from cited cutover docs + CADM-08 non-prod allowlist context (Prompt 3: R04+R05) |

---

## Comparison table (candidate record types)

Legend for cells: **EXISTS (verified)** / **NOT FOUND** / **TBC**, each with evidence path. Twelve inspection points are columns.

| Candidate record type | 1. Existing write APIs | 2. Bulk / batch support | 3. Validate-only (dry-run) | 4. Repeat safety (idempotency) | 5. Partial failure behaviour | 6. Limits & speed | 7. Authorisation & college scope | 8. Department scope | 9. Sensitivity (IADM-05) | 10. Ownership & error semantics | 11. Audit | 12. Tests & module status |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| **Academic: courses (ACD-01)** | **EXISTS (verified):** `POST /api/v1/courses` creates draft course; fields include `courseCode`, `courseName`, `departmentId`, `totalCredits`, type/category; validation BR-01..04 (code, name, credits>0, department). Bulk handler parses same fields. OpenAPI for course service: **NOT FOUND** (code-only). Evidence: `CourseController.java:227-230,205-208,1068-1101`; `CourseDomainService.java:200-265`. | **EXISTS (verified):** `POST /api/v1/courses/bulk/import` array body; per-row create via `bulkImportCourses`. Evidence: `CourseController.java:205-208`; `CourseDomainService.java:1779-1807`. Gateway registration of this path: **NOT FOUND** in `services/api-gateway` scan. | **NOT FOUND** separate validate-only for bulk. Would need a validate call that runs the same row rules without `createDraftCourse` persist. | **NOT FOUND** on bulk path (no `Idempotency-Key` handling in `handleBulkImportCourses`). Single-create path has in-memory idempotency maps elsewhere in service (**TBC** whether wired to bulk). Duplicate `courseCode` in tenant → conflict on create. Evidence: bulk handler `CourseController.java:1068+`; uniqueness in `createDraftCourse` BR-01. | **EXISTS (verified):** non-aborting; bad rows recorded in `errors[]` with `rowIndex`/`courseCode`/`error`; good rows imported. Evidence: `CourseDomainService.java:1784-1805`; unit test `CourseDomainServiceTest.testBulkImportCoursesWithRowLevelErrorIsolation`. | Measured latency for bulk: **NOT FOUND**. Gateway read timeout documented 10 000 ms for course routes: `course-management-service/API_GATEWAY_ROUTES.md` (504 / `GATEWAY_DOWNSTREAM_TIMEOUT`). Request size / max rows: **NOT FOUND**. | **TBC** on bulk handler (no `checkRole` in `handleBulkImportCourses`). Create-course comments list HOD / **R08** / `DEPARTMENT_HEAD` / `COLLEGE_ADMIN` (**R04**) / `SUPER_ADMIN`. College/tenant from headers (`X-Tenant-Id`) + security context. Principal (**R05**) / Registrar (**R31**) on course bulk: **NOT FOUND** as explicit codes on this path. Wave A–C: R04 write still allowed. Evidence: `CourseController.java:635,699-701`; cutover handoff. | **EXISTS (verified)** as payload: `departmentId` mandatory on create. Gateway does **not** need to forward department id for CADM-08 college-level auth if role is college-scoped. HOD-only enforcement on bulk: **NOT FOUND**. | **EXISTS (verified) low:** catalogue/academic metadata, not person PII. IADM-05 speaks to classification/privacy/export catalogues; no course-row classification binding found for import. Evidence: IADM-05 keys in `docs/iadm/iadm-03/IAM_INVENTORY.md`; privacy publish still legal-gated `docs/iadm/IADM-05_S4_Report.md`. | **EXISTS (verified):** course-management-service owns validation + persistence (`createDraftCourse` → repository in postgres mode). Errors: validation/conflict messages; bulk returns aggregate JSON. Unique key: tenant-scoped `courseCode`. | **EXISTS (verified) service-local:** `recordHistory` + logger audit on create; transactional shared `audit.log_event` for course bulk: **TBC** / not confirmed on bulk path. Evidence: `CourseDomainService.java` history/outbox around create. | **EXISTS (verified):** unit test bulk row isolation; module status **Built in DEV** (`docs/MODULE_STATUS_REGISTRY.csv` ACD-01). OpenAPI publish status: **NOT FOUND**. |
| **Academic: subjects (ACD-03)** | **EXISTS (verified):** subject create via domain `createSubject`; import path uses same. Fields include `subjectCode`, name, `departmentId`, type/classification/credits. OpenAPI: **NOT FOUND**. Evidence: `SubjectDomainService.java:137-170`; `SubjectController.java:241-255`. | **EXISTS (verified):** `POST /api/v1/subjects/import`; parses subject list; returns `BulkImportResult`. Evidence: `SubjectController.java:241-255`; `SubjectDomainService.java:1417-1436`; model `SubjectModels.BulkImportResult`. | **NOT FOUND** validate-only endpoint for import. | **EXISTS (verified):** `Idempotency-Key` + body hash; cached response replay. Duplicate key: `subjectCode` uniqueness within tenant/institution (`ensureSubjectCodeUnique` / postgres create). Evidence: `SubjectController.java:243-254`; `SubjectDomainService.java:172-173`. | **EXISTS (verified):** non-aborting; per-row `RowError(rowNumber, subjectCode, errorCode, message)`; successful ids collected. Evidence: `SubjectDomainService.java:1421-1435`. | Limits/latency figures: **NOT FOUND**. | **EXISTS (verified) narrow:** import requires role string `ACADEMIC_ADMIN` or `SUPER_ADMIN` only. Mapping of College Admin (**R04**), Principal (**R05**), Registrar (**R31**) → those strings: **NOT FOUND** on this path (likely **blocked** for R04/R05 unless role aliasing exists elsewhere — **TBC**). College from `X-Tenant-Id` / context. | **EXISTS (verified)** payload `departmentId` + active-department check; cross-list depts validated. Gateway department id: not required if college role authorised. | Low catalogue sensitivity — same as courses (not student PII). IADM-05 binding for subject rows: **NOT FOUND**. | Owner: subject-management-service. Errors: `SubjectException` codes into row errors. Unique: `subjectCode` (+ tenant/institution). | History/outbox on single create: **EXISTS (verified)** patterns in service; shared audit on bulk: **TBC**. | Tests: live postgres + security header tests exist; dedicated bulk-import test class name: **NOT FOUND** in `src/test` name scan. Status: **Built in DEV** (registry ACD-03). |
| **Academic: timetable entries (ACD-05)** | **EXISTS (verified):** entry create + `POST …/entries/bulk`; fields `batchId`, `subjectId`, `facultyId`, `dayOfWeek`, `period`, room, etc. Evidence: `TimetableDomainService.java:645-662,706+`; `TimetableController.java:485-573`. | **EXISTS (verified):** bulk entries array with per-index errors. | **EXISTS (verified):** `POST …/{id}/validate` returns conflicts without being the bulk commit (validate timetable conflicts). Evidence: `TimetableController.java:508-519`. Note: validates timetable state, not a CADM-08 CSV dry-run of a file. | **EXISTS (verified):** mutating requests honour `Idempotency-Key` cache. Evidence: `TimetableController.java:101,180-185`. | **EXISTS (verified):** per-index errors; successes added independently. Evidence: `bulkAddEntries`. | Limits/latency: **NOT FOUND**. | **EXISTS (verified) post-cutover:** schedule write needs `acd09.write\|manage\|write.own`; College Admin (**R04**) **cannot** write (403). Writers: Principal (**R05**), HOD (**R08**), Dean (**R07**), Program Coordinator (**R09**). Evidence: cutover handoff §1; inventory. | **EXISTS (verified) risk:** HOD department scope used in timetable desks; Gateway does not forward department id → CADM-08 V1 college-only **poor fit** for HOD-scoped writes. | Medium: references faculty/batch/student cohorts indirectly; not full student PII in slot rows, but operationally sensitive. IADM-05 specific rule: **NOT FOUND**. | Owner: timetable-management-service. Unique slot identity: timetable + day/period + resource conflicts. | `recordAudit` on entry mutations: **EXISTS (verified)** in domain service. | Status **Built in DEV** (registry ACD-05); cutover demos exist. |
| **Academic: batches / sections (ACD-04 Batch Management)** | **EXISTS (verified):** `POST` create batch (relational + legacy); fields include `batchCode`, `departmentId`, course/term links. Idempotency-Key on create. Evidence: `BatchController.java:154,254-266`. | **NOT FOUND** bulk/import endpoint. | **NOT FOUND**. | **EXISTS (verified):** `Idempotency-Key` on create. | N/A (single-row). | **NOT FOUND**. | **EXISTS (verified):** R04 write **retired**; `requireBatchWrite` / `acd07.*`. R04 cannot be CADM-08 writer for batches. Evidence: cutover handoff; `BatchController` comments ACD-G-R04-01. | **EXISTS (verified)** `departmentId` on batch; HOD scope relevant. | Low–medium (cohort metadata; student assignment is separate and more sensitive). | Owner: batch-management-service. | Audit on assign/remove paths documented in cutover; create audit: **TBC**. | Status **Built in DEV** (registry ACD-04). |
| **Academic: calendars / terms (ACD-07)** | **EXISTS (verified):** `POST /calendars`, add terms/events; validate/submit/publish workflow. Evidence: `CalendarController.java:233-236,305+,364+`. | **NOT FOUND** bulk term/event import. | **EXISTS (verified):** `POST …/calendars/{id}/validate`. | Idempotency on calendar writes: **TBC**. | N/A bulk. | **NOT FOUND**. | Role checks present in calendar service (**TBC** exact R04/R05/R31 matrix vs Wave A–C exception). Wave A–C lists calendar as R04-write exception. | Typically college/institution scoped; department requirement: **TBC**. | Low (institutional dates). | Owner: academic-calendar-service. | History endpoints exist; shared audit: **TBC**. | Status **Built in DEV** (registry ACD-07); no standalone college UI noted. |
| **Student: student records / matriculation (STM-01)** | **EXISTS (verified):** `POST /api/v1/students` enroll; fields: names, DOB, gender, email, phone, `enrollmentNo`, `admissionNo`, `collegeId`, `programId`, academic year, optional guardian/batch. Validation: name, email, collegeId required. **OpenAPI published:** `services/student-services/student-service/openapi.yaml` (`post /api/v1/students`). Evidence: `StudentController.java:129-131,272-288`; `EnrollStudentRequest.java`; `StudentDomainService.java:363-426,2226-2246`. | **NOT FOUND** bulk/import endpoint (controller/domain scan; Step 0 report). | **NOT FOUND** validate-only enroll. | **EXISTS (verified):** optional `Idempotency-Key` replays stored response; business duplicates reject on `enrollmentNo` and primary email (**409** `StudentConflictException`). Evidence: `StudentDomainService.java:367-397`. OpenAPI documents 409; Idempotency-Key parameter on enroll: **TBC** (header used in code; not seen in the OpenAPI excerpt scanned). | N/A (single-row). For a future batch: behaviour **NOT FOUND**. | Rate-limit tests exist (`StudentAuditAndRateLimitTest`); numeric import limits: **NOT FOUND**. | Tenant from trusted headers via `UserSecurityContext.fromHeaders`. Staff gate on enroll itself: **TBC** (no `hasPrivilegedStaffAccess` call at start of `enrollStudent`; helper exists for other reads and includes admin/registrar/**R04**). Registrar (**R31**) / Principal (**R05**): **TBC** exact permission keys for enroll. College id from **request body** `collegeId` (must align with trusted college scope — cross-check **TBC**). | Department id not required for enroll; optional `batchId` delegates to academics. CADM-08 college-only: **compatible**. | **EXISTS (verified) high:** `core.persons` demographics, DOB (minors possible), email/phone, guardians. IADM-05: `core.pii.*` keys exist; privacy/consent publish still **legal-gated** (`IADM05_LEGAL_GATE`); classification catalogue DEMO ONLY. Evidence: enroll mapping comments; `IAM_INVENTORY.md` core.pii; `IADM-05_S4_Report.md`. | Owner: student-service (**STM-01**). Errors: 400 validation, 409 conflict, 403 security. Unique: tenant + `enrollmentNo`; also primary email. | **EXISTS (verified):** shared audit append `STUDENT_ENROLLED` + transactional outbox `student.enrolled.v1` with tenant/college in payload. Evidence: `PostgresStudentRepository.java:95-135`. | **EXISTS (verified):** broad unit suite (37 test files per registry); status **Demo-verified** (registry STM-01). |
| **Student: applicants / admissions (STM-02)** | **EXISTS (verified):** `POST …/applications` → `createDraftApplication`; intakes create; submit/resubmit. Evidence: `ApplicationController.java:110-119`; `ApplicationDomainService.java:177+`. | **NOT FOUND** bulk applicant import. | **NOT FOUND** dry-run create. | Handover path uses idempotency keys: **EXISTS (verified)** for handover; draft application idempotency: **TBC**. Evidence: `HandoverOrchestrationService.java`. | N/A bulk. | **NOT FOUND**. | Admissions permission evaluator for intake config roles: **EXISTS (verified)** administrative roles; R04/R05/R31 matrix for application create: **TBC**. Evidence: `AdmissionsPermissionEvaluator.java`. | Intake carries college/program; department: **TBC**. | **EXISTS (verified) high:** applicant personal data. IADM-05 same PII/privacy bar as students. | Owner: admissions-service (`:8094`). | Audit/outbox: **TBC** on draft create (handover has durable idempotency). | Status **Built in DEV**; “Not included in start_stack.ps1 default startup” (registry STM-02). |
| **Student: course enrolments (STM-03)** | **EXISTS (verified)** enrollment-service APIs under `/api/v1/enrollment/*` (registry). | Bulk/import: **NOT FOUND** in enrollment-service name/pattern scan for CADM-08-ready import. | **NOT FOUND**. | Idempotency mentions exist in service tree: **TBC** exact enroll commit behaviour. | **NOT FOUND** for batch import. | **NOT FOUND**. | Role matrix: **TBC** in this pass. | Often section/department coupled — Gateway department gap risk: **TBC**. | Student-linked → high sensitivity. | Owner: enrollment-service. | **TBC**. | Status **Demo-verified** (registry STM-03); not in default start_stack. |

---

## Ranking — top three for first CADM-08 import

Criteria used (evidence only): smallest change, lowest sensitivity, clearest owner, safest repeat behaviour, least dependence on Gateway department id and rate limiter.

| Rank | Candidate | Why (evidence-based) |
|---|---|---|
| **1** | **Academic: courses (ACD-01)** | Smallest change: bulk endpoint + per-row partial success already exist (`CourseController` / `bulkImportCourses`) and are unit-tested. Lowest sensitivity among realistic college loads (catalogue, not PII). Clear owner: course-management-service / ACD-01. College Admin (**R04**) write still allowed under Wave A–C exception to ACD-G-R04-01 — aligns with CADM-08 non-prod R04+R05 allowlist. Department id is payload data, not Gateway-forwarded auth. Gaps to close are contract-shaped (validate-only, OpenAPI, idempotency, explicit auth on bulk, Gateway route proof), not a greenfield API. |
| **2** | **Academic: subjects (ACD-03)** | Same catalogue-class sensitivity and existing bulk + **stronger** repeat safety (`Idempotency-Key` + body hash) and typed `BulkImportResult` row errors. Clear owner: subject-management-service. Weaker for CADM-08 V1 personas: import `checkRole` allows only `ACADEMIC_ADMIN` / `SUPER_ADMIN` — College Admin (**R04**) / Principal (**R05**) / Registrar (**R31**) mapping **NOT FOUND** on that path. |
| **3** | **Student: student records (STM-01)** | Clearest published OpenAPI, durable postgres path, shared audit + outbox, and explicit duplicate keys (`enrollmentNo`, email) with `Idempotency-Key` replay. College-level fit (no Gateway department id). Rejected as #1 because: **no** bulk API (largest new surface), **high** personal-data sensitivity (IADM-05 / possible minors), and privacy publish still legal-gated — more governance than ACD catalogue. |

**Working assumption “Student first”:** not selected as first destination on this evidence. Prefer ACD catalogue (courses) first; STM-01 remains the leading *student-domain* candidate once a bulk+validate contract and privacy handling are published.

**Explicitly not top-three for V1:** timetable entries and batches (R04 write cutover + department-scope pressure); admissions applicants (PII + no bulk + service not in default stack).

---

## Top candidate — contract the owning module must publish (requirements, not code)

**Owner module:** ACD-01 Course Management (course-management-service, port **8083** per registry).  
**Record type:** academic courses (catalogue drafts).

### R1 — Validate-only call (no persistence)

- **Method/path (requirement):** `POST /api/v1/courses/bulk/validate` (or equivalent versioned path registered on API Gateway **8080**).
- **Behaviour:** Accept the same row schema as commit; run all create validations (mandatory fields, credits, department existence/active, tenant-scoped `courseCode` uniqueness check as of request time) **without** inserting/updating rows.
- **Response:** HTTP 200 with per-row results only; database row counts unchanged.
- **Auth:** Same permission keys / roles as commit (see R5).

### R2 — Commit call (separate from validate)

- **Method/path (requirement):** Keep or formalise `POST /api/v1/courses/bulk/import` as the commit endpoint (Gateway-routed, HMAC as other ACD routes).
- **Behaviour:** Persist only after validation rules pass per row; must not be the only entry point if CADM-08 always validates first.
- **Ordering rule:** CADM-08 may call validate then commit; commit must still re-validate (TOCTOU-safe).

### R3 — Per-row result format (both validate and commit)

Each row result **shall** include at least:

| Field | Meaning |
|---|---|
| `rowIndex` (or `rowNumber`) | 0- or 1-based index matching the submitted array (document which) |
| `courseCode` | Natural key from the row (may be null if missing) |
| `status` | `VALID` \| `INVALID` (validate) or `CREATED` \| `REJECTED` \| `DUPLICATE` (commit) |
| `courseId` | Present on `CREATED`; absent otherwise |
| `errorCode` | Stable machine code (e.g. `COURSE_CODE_CONFLICT`, `ACD_INVALID_DEPARTMENT`) |
| `message` | Safe human text (no secrets) |

Envelope **shall** include `totalSubmitted`, `successCount`, `failedCount`, and `idempotencyReplayed` (boolean).

Partial success on commit may remain (current behaviour) **only if** documented; otherwise owner may require all-or-nothing — **must be stated in OpenAPI**. Current code is partial-success (**EXISTS**).

### R4 — Repeat-safety key

- Require header `Idempotency-Key` on **both** validate and commit (validate may be optional but commit **mandatory**).
- Scope: `tenantId + Idempotency-Key` (+ operation name `IMPORT_COURSES` / `VALIDATE_COURSES`).
- Identical key + identical body hash → replay prior HTTP status and body.
- Identical key + different body → conflict error (do not silently apply).
- Business duplicate without idempotency header: reject row with `COURSE_CODE_CONFLICT` (tenant-scoped `courseCode`).

### R5 — Authorisation & college scope

- College taken only from trusted Gateway identity (`X-Tenant-Id` / college claims), never from an untrusted client college override for authorisation.
- Publish which permission keys authorise import (recommend aligning to existing course write keys used by Wave A–C desks).
- Document explicitly that College Admin (**R04**) and Principal (**R05**) **may** call these endpoints in DEV under current Wave A–C exception; Registrar (**R31**) include/exclude must be stated once verified.
- CADM-08 V1 callers remain college-scoped; do not require Gateway `departmentId`.

### R6 — Limits

Publish numeric limits in OpenAPI (placeholders until measured — do **not** invent runtime figures):

- Max rows per request  
- Max request body bytes  
- Server/Gateway timeout (existing course Gateway read timeout reference: 10 000 ms in `API_GATEWAY_ROUTES.md` — confirm whether bulk needs a higher dedicated limit)  
- Whether imports share the general ACD rate-limit group or need a CADM-08 group (CADM-08 Gateway rate-limit group: still carry-over from Step 0)

### R7 — OpenAPI entry

- Add paths for validate + commit to a **published** OpenAPI 3 document for ACD-01 (today: **NOT FOUND** for course-management-service).
- Include schemas for row input, envelope, error codes, security headers (`Idempotency-Key`, tenant/user/role), and examples.
- Register Gateway route documentation alongside the Java paths.

### R8 — Persistence & ownership reminder

- Destination (ACD-01) owns final validation and PostgreSQL persistence; CADM-08 only carries/checks the file and calls these APIs — **no** CADM-08 direct DB writes (design rule unchanged).

---

## Risks

| Risk | Severity | Evidence / note |
|---|---|---|
| Course bulk handler lacks visible role `checkRole` | High for productionising | `handleBulkImportCourses` has no role gate in the scanned handler; create-course has commented allowlist elsewhere |
| Gateway route for `courses/bulk/import` **NOT FOUND** in api-gateway scan | High | Bulk may be loopback-only today; CADM-08 needs Gateway ingress |
| Postgres mode requires tenant context; bulk create without context fails | Medium | `createDraftCourse` throws if postgres and no tenant context |
| Subject import role gate excludes typical CADM-08 personas (R04/R05) | Medium | `checkRole(..., "ACADEMIC_ADMIN", "SUPER_ADMIN")` |
| Student-first import forces IADM-05 privacy / PII / minor handling before first demo | High if STM chosen first | Enroll writes `core.persons`; privacy publish legal-gated |
| Partial-success bulk vs college expectation of atomic import | Medium | Courses/subjects currently continue after row errors |
| Timetable/batch as first import fights ACD-G-R04-01 | High if chosen | R04 write removed |
| No measured bulk latency/size limits | Low–medium | Must publish limits without inventing numbers |
| In-memory vs postgres behaviour differences on ACD catalogue services | Medium | Both course and subject services retain ConcurrentHashMap paths when not in postgres mode |

---

## Carry-over list

1. Prove or add API Gateway registration for ACD-01 bulk validate/commit paths.  
2. Map role strings ↔ codes for course/subject writes: College Admin (**R04**), Principal (**R05**), Registrar (**R31**), HOD (**R08**).  
3. Confirm whether course bulk should emit shared `audit.log_event` with college attribution (STM-01 pattern).  
4. Decide all-or-nothing vs partial-success as the CADM-08 normative rule (document in OpenAPI).  
5. Numeric max rows / body size / dedicated timeout — measure in DEV after contract stub exists.  
6. CADM-08 Gateway rate-limit group registration (Step 0 carry-over).  
7. If STM-01 later promoted: design bulk+validate, IADM-05 classification touchpoint for person rows, and minor/DOB handling.  
8. STM-02 default stack startup if admissions import ever prioritised.  
9. Subject OpenAPI publish + R04/R05 allowlist decision if subjects leapfrog courses.  
10. Calendar/terms bulk only if college demand exceeds catalogue courses.

---

## Owner question

**None for a blocker.** No new infrastructure, dramatic redesign, or new tool is required to choose ACD-01 courses as the first destination and to require that module to publish validate+commit OpenAPI. Proceeding to implement that contract is an ACD-01 / CADM-08 follow-on build prompt, not an owner infrastructure decision.

Optional non-blocking preference (not a STOP): confirm whether Registrar (**R31**) must be a first-class CADM-08 import actor alongside R04/R05.

---

*End of read-only report. Module status registry was not modified.*
