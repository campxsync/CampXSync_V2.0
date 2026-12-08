# CampXSync RBAC Open Findings Register

**Status:** ACTIVE  
**Last Updated:** 2026-12-08  
**Context:** Captured during Phases 0–4 of Enterprise RBAC (IADM & CADM) and CADM-08/CADM-09 implementation in DEV.  
**IADM Wave companion:** Also see `docs/iadm/FINDINGS.md` (SEC-01 fixed; SEC-02 partial; RBAC-01 platform role_template gap).

---

## 1. Resolved Findings (Phase 4)

### FINDING-RBAC-01: Ambiguous Test User Role in Dev Database (Conflated Dev Admin Identity)
- **Impacted Components:** `api-gateway` (`JdbcIdentityResolver.java`), `plat.platform_admins`, `iam.role_assignments`.
- **Description:** Test user `ba77b8f7-ab32-46bd-85d2-5aade3526880` was present in `plat.platform_admins` as `SUPER_ADMIN` and in `iam.role_assignments` as `COLLEGE_ADMIN` and `INSTITUTION_ADMIN`. Because `JdbcIdentityResolver` checks `plat.platform_admins` first, all calls by this user resolved to `SUPER_ADMIN`, masking tenant college admin authorization rules.
- **Resolution (Phase 4 Task 4.7):** Applied migration `20261120000400_rbac_phase4_verification_and_patch.sql`:
  1. Removed `ba77b8f7` from `plat.platform_admins`. The dedicated platform admin `54e8308c-ada3-4065-a9fe-51814af6b971` serves as the sole platform admin.
  2. Removed duplicate `INSTITUTION_ADMIN` assignment from `ba77b8f7`, making it solely `COLLEGE_ADMIN`.
  3. Seeded dedicated R03 Institution Admin persona `c03a0000-0000-4000-8000-000000000003` (`institution.admin.demo@campxsync.test`) with pure `INSTITUTION_ADMIN` role.
- **Status:** **RESOLVED** [CONFIRMED: `verify_phase4_rbac.sql:28-40`].

### FINDING-RBAC-04: IADM-04 Billing Endpoints Lack Authorization Annotations
- **Impacted Components:** `services/administration-services/institute-admin-service` (`InstituteAdminController.java`).
- **Description:** Identified in Phase 0.5: billing endpoints (plans, subscriptions, invoices, transactions) executed without checking caller role or permissions, allowing any administrative tier caller to invoke them.
- **Resolution (Phase 4 Task 4.3):**
  1. Patched `InstituteAdminController.java`: enforced `adm01.manage` on all billing routes (`handleCreateSubscription`, `handleListSubscriptions`, `handleTransitionSubscription`, `handleIssueInvoice`, `handleListInvoices`, `handleReconcileTransaction`, `handleListTransactions`).
  2. Enforced platform-admin only (`PLATFORM_ADMIN`, `SUPER_ADMIN`, `R01`, `R02`) for creating and publishing commercial plans (`handleCreatePlan`, `handlePublishPlan`).
  3. Deployed comprehensive test suite `BillingRbacSecurityHttpTest.java` verifying 403 Forbidden for College Admin and Principal, 200/201 for Institution Admin holding `adm01.manage`, and 403 for non-platform admin creating plans.
- **Status:** **RESOLVED** [CONFIRMED: `BillingRbacSecurityHttpTest.java` 4/4 passing].

---

## 2. Open Findings

### FINDING-RBAC-02: Hardcoded Route Destination Scheme in GatewayConfig
- **Impacted Components:** `api-gateway` (`GatewayConfig.java`).
- **Description:** While most services map to `http://localhost:<PORT>`, ports 8096 (Lifecycle) and 8098 (Documents) were hardcoded to `http://127.0.0.1:<PORT>`. Tests checking exact URLs required adjustment.
- **Severity:** LOW.
- **Current State:** Mitigated in tests; recommendation is to normalize all routes to use configurable host property (e.g., `${DOWNSTREAM_HOST:localhost}`).
- **Owner Decision Pointer:** Architecture standard.

### FINDING-RBAC-03: Hardcoded Non-Existent Tenant in Legacy Integration Test
- **Impacted Components:** `services/administration-services/institute-admin-service/src/test/.../PostgresCollegeRepositoryIntegrationTest.java`.
- **Description:** Test had hardcoded tenant UUID `0c914bb2-f63b-472c-a99a-39977112935d` which did not exist in dev database.
- **Severity:** LOW.
- **Current State:** Resolved in test scope by querying dynamic staging tenant via `TestEnvironmentGuard.verifySafeStagingTenant(...)`.

### FINDING-RBAC-05: Unrouted Roles in Frontend Routing Table
- **Impacted Components:** `frontend/src/middleware.ts`, `frontend/src/lib/auth/resolve-role.ts`.
- **Description:** Frontend portal currently recognises 5 core desk paths (`/college/lifecycle`, `/college/documents`, `/faculty/advisees`, `/student/lifecycle`, `/student/documents`). The other 34 enterprise roles fail closed to login/unauthorized.
- **Severity:** LOW.
- **Current State:** Fail-closed is secure and approved in Matrix §22.3 / §22.5.
- **Recommended Fix:** Add dedicated portal desk views as subsequent waves onboard new roles.
- **Owner Decision Pointer:** Matrix §22.5 Accepted Risks.

### FINDING-RBAC-06: Direct Database Connection (`@/lib/db`) in Frontend BFF Routes
- **Impacted Components:** `frontend/src/app/api/**`.
- **Description:** Architectural deviation where several Next.js BFF routes query PostgreSQL directly rather than routing through API Gateway (`:8080`).
- **Severity:** MEDIUM.
- **Current State:** Tracked in activity report; non-blocking for RBAC Phase 4.
- **Recommended Fix:** Transition remaining BFF routes to call API Gateway (`:8080`).
- **Owner Decision Pointer:** `AGENTS.md` §1 & Session Standing Rule.

### FINDING-RBAC-07: Single Platform Admin Appointing Institution Admin (Two-Person Quorum Pending)
- **Impacted Components:** `database/migrations/20261120000300_rbac_phase3_code_alignment.sql` (`plat.assign_institution_admin`).
- **Description:** Matrix §21.7 proposes a two-person quorum for appointing R03 Institution Admin. Current implementation executes via single platform administrator function `plat.assign_institution_admin(...)`.
- **Severity:** LOW.
- **Current State:** **FIXED in DEV** 2026-11-21 (IADM-03-US-009). Quorum table `plat.institution_admin_quorum_requests` + `plat.platform_admin_track`; IADM-03 request/decide APIs; IADM-01 `appoint-admin` opens quorum only (no single-signer assign). Live test `Iadm03QuorumLiveDevTest` PASS. Spoof hole previously FIXED (`20261121000100`).
- **Owner policy (OWNER-DEC-TP-01):** Quorum = one **R01** + one **R02**, requestor ≠ approver, appoint and remove.
- **Owner Decision Pointer:** OWNER-DEC-TP-01; `docs/iadm/FINDINGS.md`.

### FINDING-IADM-SEC-02: HttpContext attribute leakage outside AttendanceController
- **Impacted Components:** SubjectController (fixed), AnalyticsController (fixed); InstituteAdminController, CollegeAdminController, CourseController, CurriculumController (open in `docs/iadm/FINDINGS.md`).
- **Description:** JDK HttpServer shares HttpContext attributes across requests. Curriculum stores `tenantId`/`userId` (HIGH).
- **Severity:** HIGH (Curriculum); MEDIUM (others).
- **Current State:** Checked 2026-12-08: `timetable-management-service` and `attendance-service` have **0** `getHttpContext`/`setAttribute` calls (not affected). For the other controllers named in the register (`CourseController`, `CurriculumController`, `InstituteAdminController`, `CollegeAdminController`), current scan shows 0 `getHttpContext`/`setAttribute` calls; status left unchanged per register (`docs/iadm/FINDINGS.md`).
- **Owner Decision Pointer:** IADM kickoff Step 0.2.

### FINDING-ACD01-BULK-01: Course bulk import historically lacked a visible role gate
- **Impacted Components:** ACD-01 Course Management (`CourseController.handleBulkImportCourses`), path `POST /api/v1/courses/bulk/import`.
- **Description:** Before CADM-08 destination-contract hardening (2026-12-07), the bulk import handler had no `requireAcd03PermissionInPostgres` / role check. Single-course create relies on PostgreSQL RLS (`acd03.write` on `courses_insert`); the bulk path did not mirror that Java gate. **Do not reproduce** the ungated path — describe only.
- **Severity:** HIGH for productionising CADM-08 imports.
- **Current State:** **MITIGATED in DEV** — validate and commit bulk handlers now require permission key `acd03.write` (same family as course write). Evidence: `CourseController.handleBulkCoursesInternal`.
- **Owner Decision Pointer:** Prompt 5 ACD-01 bulk-import contract; `docs/reports/ACD01_BULK_IMPORT_CONTRACT_REPORT.md`.

### FINDING-ACD01-BULK-02: Bulk course paths lacked explicit API Gateway registration
- **Impacted Components:** API Gateway (`GatewayConfig`), ACD-01 bulk paths.
- **Description:** Before hardening, only the prefix `/api/v1/courses` was registered; `courses/bulk/import` was reachable via longest-prefix match but not explicitly listed. CADM-08 needs a published Gateway contract.
- **Severity:** MEDIUM (ingress existed via prefix; contract clarity missing).
- **Current State:** **MITIGATED in DEV** — explicit routes for `/api/v1/courses/bulk/validate` and `/api/v1/courses/bulk/import` (and academics aliases) added in `GatewayConfig`. The Gateway rate limiter for the `acd01-bulk` group now exists and is verified (see `docs/reports/GATEWAY_RATE_LIMITER_REPORT.md`).
- **Owner Decision Pointer:** Prompt 5; `docs/reports/GATEWAY_RATE_LIMITER_REPORT.md`.

### FINDING-ACD01-BULK-03: College Admin (R04) lacks `acd03.write` while CADM-08 non-prod allowlist includes R04
- **Impacted Components:** IAM role templates; CADM-08 allowlist R04+R05; ACD-01 bulk gate.
- **Description:** DEV `iam.role_template_permissions` grants `acd03.write` to ACADEMIC_ADMIN, DEAN (R07), HOD (R08), PRINCIPAL (R05), PROGRAM_COORDINATOR (R09) — **not** COLLEGE_ADMIN (R04) or REGISTRAR (R31). CADM-08 non-prod allowlist is R04+R05.
- **Severity:** MEDIUM (blocks R04-as-importer assumption).
- **Current State:** **RESOLVED by owner decision** — Principal (`R05`) is the course-import operator in `CADM-08`; College Admin (`R04`) is not granted course write.
- **Owner Decision Pointer:** Owner resolution recorded in `CADM08_COURSE_IMPORT_ADAPTER_REPORT.md`.

### FINDING-CADM09-01: Legacy timetable routes defaulted missing tenant and user headers to TENANT-001 and admin-1
- **Impacted Components:** Timetable Management (`CADM-09` / `ACD-05`, `TimetableController.java`).
- **Description:** Step 0 (`US-057`) found that missing `X-Tenant-Id` and `X-User-Id` headers defaulted to `TENANT-001` and `admin-1` when internal HMAC auth was disabled or on legacy routes.
- **Severity:** HIGH.
- **Current State:** **Fixed in DEV, accepted by owner** — `TimetableController.handle()` refuses missing/empty `X-Tenant-Id` or `X-User-Id` with HTTP `401` (`CADM09_MISSING_IDENTITY`) on every non-operational route; verified by `testMissingIdentityHeadersRefusedOnEveryLegacyRoute_US057` across all 17 legacy routes.
- **Owner Decision Pointer:** `US-057` (`CADM09_RECONCILIATION_REPORT.md`).

### FINDING-CADM09-02: Gateway-signed identity verifier (`GatewayHmacVerifier`) existed in service but was never called
- **Impacted Components:** Timetable Management (`CADM-09` / `ACD-05`, `TimetableController.java`, `GatewayHmacVerifier.java`).
- **Description:** Step 0 (`US-058`) found `GatewayHmacVerifier` was present in `timetable-management-service` but never invoked by `TimetableController`, allowing direct calls to `:8087` to bypass Gateway signature verification.
- **Severity:** CRITICAL.
- **Current State:** **Fixed in DEV, accepted by owner** — `TimetableController.handle()` invokes `hmacVerifier.verify(...)` on every non-operational route before allowlist, rate limiter, or route dispatch; verified by `testHmacVerifierCalledAndRefusesBadOrMissingSignatureOnEveryRoute_US058`.
- **Owner Decision Pointer:** `US-058` (`CADM09_RECONCILIATION_REPORT.md`).

### FINDING-CADM09-03: Faculty (R10) still held `acd09.write.own` in DEV IAM permission data
- **Impacted Components:** `iam.role_permissions` & `iam.role_template_permissions` (DEV), Timetable Management (`FirstReleaseAllowlist.java`, `TimetableController.java`, `UserSecurityContext.java`).
- **Description:** DEV `iam.role_permissions` granted `FACULTY` (`R10`) the `acd09.write.own` permission key, contradicting the RBAC matrix and `CADM-09` read-only Faculty posture.
- **Severity:** MEDIUM.
- **Current State:** **RESOLVED in DEV** — `FirstReleaseAllowlist` defaults to `enforced = true`, `TimetableController` and `UserSecurityContext` deny `FACULTY`/`R10` writes in code (accepted by owner), and migration `20261208110000_cadm09_remove_faculty_write_own.sql` removed `acd09.write.own` from `FACULTY` in `iam.role_template_permissions` (`2372 -> 2371`) and `iam.role_permissions` (`301127 -> 301000`) with before/after SHA-256 hash proof while retaining `acd09.view` and `acd09.view.own`.
- **Owner Decision Pointer:** `US-063`, `US-068` (`CADM09_FACULTY_VIEW_REPORT.md`).

### FINDING-CADM09-04: Attendance (ACD-06) directly SQL-joined `acd.timetable_entries`
- **Impacted Components:** Attendance Service (`ACD-06`, `PostgresAttendanceRepository.java`, `TimetableEntriesClient.java`), `acd.timetable_entries` RLS policy `timetable_entries_acd06_attendance_select`.
- **Description:** `PostgresAttendanceRepository` previously performed a direct PostgreSQL `LEFT JOIN acd.timetable_entries` in `generateStudentReport` rather than calling a `CADM-09` HTTP API, requiring a narrow `SELECT` policy (`timetable_entries_acd06_attendance_select`).
- **Severity:** MEDIUM.
- **Current State:** **RESOLVED in DEV** — Added batched `CADM-09` endpoint `GET /api/v1/academics/timetables/attendance-entries`, migrated `PostgresAttendanceRepository.generateStudentReport` to `TimetableEntriesClient` (forwarding the signed-in user's trusted identity + HMAC, fail-closed `403`/`503`), removed the SQL join, and dropped `timetable_entries_acd06_attendance_select` via `20261208120000_cadm09_drop_attendance_timetable_rls_policy.sql`. Verified identical report output (`3` rows) and `0` remaining `acd08` bypass policies.
- **Owner Decision Pointer:** `US-069`–`US-073` (`CADM09_ATTENDANCE_API_MIGRATION_REPORT.md`).

### FINDING-CADM09-05A: API Gateway does not forward `department_id`
- **Impacted Components:** API Gateway (`ReverseProxyHandler.java`), Head of Department (`R08`) desk (`US-049`), and other department-scoped modules.
- **Description:** Platform dependency: API Gateway does not forward `department_id` in trusted headers, keeping the Head of Department (`R08`) timetable desk (`US-049`) and other department-scoped work parked or dependent on service-to-service `CADM-04` lookups.
- **Severity:** MEDIUM.
- **Current State:** **OPEN / PLATFORM DEPENDENCY** — `R08` parked by allowlist in `CADM-09`.
- **Owner Decision Pointer:** `US-049` (`CADM09_RECONCILIATION_REPORT.md`).

### FINDING-CADM09-05B: `acd.timetable_idempotency_keys` has no automatic retention purge
- **Impacted Components:** Timetable Management (`acd.timetable_idempotency_keys`).
- **Description:** `acd.timetable_idempotency_keys` stores durable idempotency records without an automatic expiry or purge job.
- **Severity:** LOW.
- **Current State:** **OPEN / CARRY-OVER** — Retention policy pending owner confirmation.
- **Owner Decision Pointer:** `US-030` (`CADM09_BUILD_DEFAULTS.md`).
