# HRM-01 Employee Information Service — Step 0 Read-Only Inspection Report

**Date:** 2026-12-08  
**Branch:** `feature/java-backend-integration` (tip `56073064`)  
**Target Environment:** Development Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`) — **read-only verified** (`BEGIN READ ONLY` / `ROLLBACK`; zero writes, zero schema/IAM/registry changes).  

## Executive Summary
1. **Branch & DB Verified:** Inspected `feature/java-backend-integration` (`56073064`) and queried DEV Supabase `azulbaxszsqxymqmlwfe` (PostgreSQL 17.11) read-only; no banned (`kpwdvvcschankgggitnj`) or forbidden (`ekspahbsbwdpraaqfqui`) refs used.
2. **Runtime & Port:** No `HRM-01` Java service exists yet (`FAC-01` `services/faculty-services/faculty-service` has `0` Java files). Ports `8080`–`8114` are occupied; **port `8115`** (`services/hrm-services/hrm-01-employee-info-service`, Java 1.8 + JDK HTTP server + `campx-logger`) is proposed.
3. **Live DEV Schema Exists:** `Scripts_V3.0` is applied in `azulbaxszsqxymqmlwfe`: `hrm.employees` (`3` rows), `hrm.designations` (`0`), `hrm.employee_assignments` (`0`), `hrm.employment_events` (`0`), `core.persons` (`22` rows, `FORCE RLS=true`), and `core.person_*` tables (`0` rows) exist.
4. **RLS Gap:** All `hrm.*` and `core.person_*` (except `core.persons`) tables have `rowsecurity=true` but **`relforcerowsecurity=false`**; `campx_app_server` has `rolbypassrls=false`.
5. **Legacy Bypass:** `frontend/src/app/(dashboard)/college/faculty/page.tsx` and `frontend/src/app/api/college/faculty/route.ts` query `hrm.employees` and `core.persons` directly via `@/lib/db` (documented V2.1 deviation `S-01`).
6. **RBAC & Personas:** `iam.permissions` already defines `hrm01.*` and `core.pii.*`; live DEV grants `R04` `view/view.all/review/core.pii.read` (no `write`/`manage`), while `R17` (`HR_MANAGER`) and `R18` (`HR_OFFICER`) have `0` DEV user assignments.
7. **Unblocks & Gate G1:** Implementing `HRM-01` unblocks `CADM-04` (`US-011`, `US-018`, `US-036` `HELD`) and `CADM-09` (`US-066` `HELD`). **STOP at Gate G1** for owner sign-off on `HRM01-OD-01`–`HRM01-OD-06`.

---

## Tasks A–L Inspection Findings

| Task | Finding | Evidence Path / DEV DB Query | Classification |
|---|---|---|---|
| **A. Service Identity, Port & Registry (`US-001`)** | `HRM-01` is absent from `docs/MODULE_STATUS_REGISTRY.csv`. `FAC-01` (`services/faculty-services/faculty-service`) is an empty placeholder (`0` Java files). Ports `8080`–`8114` are occupied in `GatewayConfig.java` and `start_stack.ps1`. Propose **port `8115`**, module `services/hrm-services/hrm-01-employee-info-service`, Gateway prefix `/api/v1/hrm/01`. | `docs/MODULE_STATUS_REGISTRY.csv` L1–46; `pom.xml` L15–24; `GatewayConfig.java` L55–274; `scripts/dev/start_stack.ps1` L94 | `NEW (proposed)` (Registry/Service) / `EXISTS (verified)` (`FAC-01` empty) |
| **B. What Exists Today** | Zero `HRM-01` endpoints, DTOs, duplicate checks, idempotency, or `openapi.yaml` exist. `CADM-04` has a fail-closed `HrmSourceAdapter` returning `HELD_NOT_RUNNING`. | `services/administration-services/cadm-04-directory-service/`; `frontend/src/app/(dashboard)/college/directory/faculty/page.tsx` L8–44 | `NOT CLAIMED` |
| **C. Frontend, Legacy Faculty SQL & Env Fallback** | `/college/faculty` (`page.tsx`) and `/api/college/faculty` (`route.ts`) query `hrm.employees`, `core.persons`, `core.departments`, `iam.user_profiles`, `iam.roles`, `iam.role_assignments`, and `audit.events` directly via `@/lib/db`. `middleware.ts` L31 and `.env.example` target `azulbaxszsqxymqmlwfe` with zero `kpwdvvcschankgggitnj` or `ekspahbsbwdpraaqfqui` references. | `frontend/src/app/(dashboard)/college/faculty/page.tsx` L7–64; `frontend/src/app/api/college/faculty/route.ts` L50–393; `frontend/src/middleware.ts` L31; `frontend/.env.example` L2–11 | `EXISTS (verified)` |
| **D. Bootstrap `hrm` Schema & Live DEV RLS** | `Scripts_V3.0/20_tables.sql` & `60_rls.sql` are applied live in `azulbaxszsqxymqmlwfe`: `hrm.employees` (`3` rows), `hrm.designations` (`0`), `hrm.employee_assignments` (`0`), `hrm.employment_events` (`0`), `core.persons` (`22`, `FORCE RLS=true`), `core.person_*` (`0`). All `hrm.*` tables have `rowsecurity=true` and `relforcerowsecurity=false`. `campx_app_server` has `rolsuper=false, rolbypassrls=false`. | `database/migrations/Scripts_V3.0/20_tables.sql` L7665–7770; `60_rls.sql` L1515–1519; DEV DB `pg_tables`/`pg_class`/`pg_roles`/`pg_policies` | `EXISTS (verified)` (schema/RLS) / `NEW (proposed)` (`FORCE RLS` + new tables) |
| **E. Identifiers & Lifecycle Status** | Zero PostgreSQL sequences exist in `hrm` or `core`; `core.number_sequences` table exists (`0` rows). `hrm.employees.employee_no` is `text not null` with `uq_employees_tenant_id_employee_no`. `ck_employees_status` allows `ACTIVE`, `ON_LEAVE`, `SUSPENDED`, `NOTICE_PERIOD`, `EXITED`, `RETIRED` (Blueprint §6.4 also lists `DRAFT`, `PENDING_VERIFICATION`, `PROBATION`, `DECEASED`, `ARCHIVED`). | `information_schema.sequences`; `20_tables.sql` L7701–7714; `HRM-01 Blueprint V1.0` §6.2, §6.4 | `EXISTS (verified)` / `OWNER-OPEN` (`HRM01-OD-02`, `OD-03`) |
| **F. Upstream Masters** | `core.tenants` (`127` rows, owned by `IADM-01` `:8099`), `core.colleges` (`14` rows, `IADM-01`), `core.campuses` (`4` rows, `IADM-01` / consumed by `CADM-05` `:8111`), `core.departments` (`59` rows, `ADM-02` `:8082` / `CADM-04` read), `hrm.designations` (`0` rows, `hrm` schema), `iam.user_profiles` (`38` rows, `ADM-01`/`IADM-03`/`CADM-02`). | DEV DB `row_counts`; `docs/MODULE_STATUS_REGISTRY.csv` | `EXISTS (verified)` / `OWNER-OPEN` (`HRM01-OD-04`) |
| **G. Downstream Consumers & `CADM-04`/`CADM-09` Unblock** | `CADM-04` (`:8110`) holds `US-011`, `US-018`, `US-036` waiting on `HRM-01`. `CADM-09` (`:8087`) holds `US-066` (Principal faculty picker) waiting on `CADM-04` `/faculty` backed by `HRM-01`; `CADM-09` `/faculty/my` joins `iam.user_profiles.person_id` → `hrm.employees.person_id`. `core.departments.head_employee_id` references `hrm.employees.id`. | `docs/cadm/cadm-04/STEP0_REPORT.md` L100–171; `docs/reports/CADM09_FACULTY_VIEW_REPORT.md` L18–35, L80; `core.departments` columns | `EXISTS (verified)` (blockers documented) |
| **H. Roles, Permissions & R04 Scope** | `iam.permissions` defines `hrm01.manage`, `hrm01.review`, `hrm01.view`, `hrm01.view.all`, `hrm01.view.own`, `hrm01.write`, `hrm01.write.own`, `core.pii.*`. Live `iam.role_permissions` grants `R04` (`COLLEGE_ADMIN`) `view/view.all/review/core.pii.read` (no `write`/`manage`). `R17` (`HR_MANAGER`) and `R18` (`HR_OFFICER`) have `0` DEV `iam.role_assignments`. Legacy `EMPLOYEE` and `ACADEMIC_ADMIN` templates exist (`0` assignments). | DEV DB `iam.permissions`, `iam.role_template_permissions`, `iam.role_permissions`, `iam.role_assignments` | `EXISTS (verified)` / `OWNER-OPEN` (`HRM01-OD-01`) |
| **I. Field Sensitivity & Privacy** | `core.person_identifiers` already has `masked_value`, `value_ciphertext (bytea)`, `value_hash (bytea)`. `core.persons` holds DOB, gender, blood_group, marital_status, email, phone. T1–T4 mapping proposed; app-level KMS/encryption key facility not yet verified. | DEV DB `information_schema.columns` (`core.person_identifiers`, `core.persons`) | `EXISTS (verified)` (columns) / `OWNER-OPEN` (`HRM01-OD-05`) |
| **J. Gateway & Security Boundary** | `ReverseProxyHandler` + `GatewayHmacProtocol` strip inbound `x-user-id`, `x-tenant-id`, `x-user-role`, `x-college-id`, `x-gateway-timestamp`, `x-gateway-signature`, verify JWT/JWKS, and forward HMAC-signed claims (`X-Gateway-Timestamp`, `X-Gateway-Signature`). `GatewayRateLimiter` provides per-JVM token-bucket rate limiting. | `api-gateway/.../ReverseProxyHandler.java`; `logger/.../GatewayHmacProtocol.java` L24–42; `api-gateway/.../GatewayRateLimiter.java` | `EXISTS (verified)` |
| **K. Shared Platform Contracts** | `campx-logger` provides `CampXLogger`, `SecurityMasker`, `PostgresAuditRepository` (`audit.events` `1,691` rows, `audit.change_log`), `GatewayHmacVerifier`. `doc.*` tables exist (`documents`, `document_links`, etc.). Health probes use `/health` or `/actuator/health`. | `logger/src/main/java/com/campx/...`; DEV DB `audit.events`, `doc.*`; `scripts/dev/start_stack.ps1` L829–905 | `EXISTS (verified)` |
| **L. Pattern Conformance (`CADM-01`..`08` & Stitch)** | Empty-default `CAMPX_HRM01_ALLOWLIST` in `middleware.ts` + non-prod override in `start_stack.ps1`; `FORCE ROW LEVEL SECURITY`; `YYYYMMDDHHMMSS_*.sql` + paired `*rollback*.sql`; Stitch packs in `docs/design/stitch/` (`faculty_roster`, `cadm_faculty_directory` exist); JUnit 4 + live RLS tests. | `frontend/src/middleware.ts` L412–585; `database/migrations/20261207180000_*`; `docs/design/stitch/` | `EXISTS (verified)` |

---

## Classification of `Owner-open` & `Inventory-verify` Stories (`HRM01_USER_STORIES.csv`)

| Story ID | Story Name | CSV Class | Step 0 Classification & Gate |
|---|---|---|---|
| `US-002` | Read-only DEV schema, migration and grant inventory before changes | `Inventory-verify` | **Satisfied at Gate G0** by this report (`azulbaxszsqxymqmlwfe` read-only query). |
| `US-064` | Expose platform-standard health, readiness and observability endpoints | `Inventory-verify` | **Inventory verified:** `/health` (JDK HTTP server convention per `stm-06`/`stm-04`) + `/metrics` (`campx-logger`). |
| `US-015` | College Admin (`R04`) constrained to approved directory scope pending `HRM01-OD-01` | `Owner-open` | **Blocked at Gate G1** (`HRM01-OD-01`); live DEV already restricts `R04` to `hrm01.view`/`view.all`/`review`/`core.pii.read` (no `write`/`manage`). |
| `US-018` | Enforce T1–T4 field sensitivity tiers and mask T4 government identifiers | `Owner-open` | **Blocked at Gate G1** (`HRM01-OD-05`); `core.person_identifiers` already has `masked_value`/`value_ciphertext`/`value_hash`. |
| `US-019` | Segregation of duties prevents self-approval of high-risk employee changes | `Owner-open` | **Blocked at Gate G1** (`HRM01-OD-06`); requires owner confirmation of dual-control thresholds. |
| `US-021` | Allocate unique institutional employee number within tenant scope | `Owner-open` | **Blocked at Gate G1** (`HRM01-OD-02`); `core.number_sequences` exists (`0` rows), no `hrm` sequence yet. |
| `US-033` | Controlled correction workflow for verified employee identity/profile facts | `Owner-open` | **Blocked at Gate G1** (`HRM01-OD-06`); requires owner confirmation of correction approval rules. |
| `US-034` | Record employee assignment referencing authoritative org and designation masters | `Owner-open` | **Blocked at Gate G1** (`HRM01-OD-04`); `core.departments`, `core.colleges`, `core.campuses`, `hrm.designations` verified. |
| `US-040` | Enforce approved employment lifecycle vocabulary and state machine | `Owner-open` | **Blocked at Gate G1** (`HRM01-OD-03`); `ck_employees_status` currently has 6 states vs Blueprint §6.4's 10 candidate states. |
| `US-041` | Require verification, approval and reason evidence for status changes | `Owner-open` | **Blocked at Gate G1** (`HRM01-OD-03`, `HRM01-OD-06`). |

---

## Consumer & `CADM-04` / `CADM-09` Unblock Table

| Consumer | Current State | Contract Needed from `HRM-01` | Unblocked Stories / Flows |
|---|---|---|---|
| **CADM-04 (`:8110`)** | `HrmSourceAdapter` returns `HELD_NOT_RUNNING`; `/college/directory/faculty` shows fail-closed banner | `GET /api/v1/hrm/01/directory` (T1/T2 allowlisted projection, paginated, college-scoped, no T3/T4 PII) | `CADM-04` `US-011`, `US-018`, `US-036` |
| **CADM-09 (`:8087`)** | `/faculty/my` joins `iam.user_profiles` → `hrm.employees`; Principal faculty picker (`US-066`) `HELD` | `CADM-04` `/faculty` backed by `HRM-01` T1/T2 faculty projection (`employeeId`, `employeeNo`, `displayName`, `departmentId`) | `CADM-09` `US-066` |
| **Legacy `/college/faculty`** | Direct `@/lib/db` SQL on `hrm.employees` & `core.persons` (`S-01` deviation) | Gateway-backed `POST`/`GET`/`DELETE` `/api/v1/hrm/01/employees` | Retires `@/lib/db` in `college/faculty` |
| **`HRM-02`..`09`, `ACD`, `FIN-06`** | Not built (`FIN-06` via `HRM-05`) | `GET /api/v1/hrm/01/employees/{id}/context` & `POST /api/v1/hrm/01/employees/context:batch` | `US-042`–`US-051` |

---

## IAM Permission Comparison (`Matrix v3.0 §11.5` vs Live DEV `azulbaxszsqxymqmlwfe`)

| Role Code | Role Name | Matrix v3.0 §11.5 | Live DEV `iam.role_permissions` (`127` tenants) | DEV `iam.role_assignments` | Gap / Action Needed |
|---|---|---|---|---|---|
| `R17` (`HR_MANAGER`) | HR Manager | **M** | `core.pii.read`, `core.pii.write`, `hrm01.manage`, `hrm01.review`, `hrm01.view`, `hrm01.view.all`, `hrm01.write` | **0** users | Seed DEV `R17` test persona |
| `R18` (`HR_OFFICER`) | HR Officer | **W** | `core.pii.read`, `core.pii.write`, `hrm01.view`, `hrm01.view.all`, `hrm01.write` | **0** users | Seed DEV `R18` test persona |
| `R05` (`PRINCIPAL`) | Principal | **V** | `hrm01.view`, `hrm01.view.all` | **1** user | Aligned |
| `R08` (`HOD`) | Head of Department | **V** | `hrm01.view`, `hrm01.view.all` | **1** user | Aligned (dept scope enforced in Java/RLS) |
| `R04` (`COLLEGE_ADMIN`) | College Admin | **M** (with `OD-01` limit) | `core.pii.read`, `hrm01.review`, `hrm01.view`, `hrm01.view.all` | **4** users | Live DEV has **no** `write`/`manage`; confirm in `HRM01-OD-01` |
| `R10` (`FACULTY`) | Faculty | **V** (self) | `hrm01.view` | **3** users | `hrm01.view.own` exists in `iam.permissions` but not granted to `FACULTY` |
| `R28` (`AUDITOR`) | Auditor | **V / AU** | `hrm01.view` | **2** users | Aligned |
| `EMPLOYEE` / `ACADEMIC_ADMIN` | Legacy templates | Retire | `hrm01.view` (+ `core.pii.read` on `ACADEMIC_ADMIN`) | **0** users | Retire per `US-007` |

---

## Proposed `docs/MODULE_STATUS_REGISTRY.csv` Wording for `HRM-01`
> `HRM-01,Employee Information,Not started,Step 0 read-only inspection complete; proposed port :8115 (/api/v1/hrm/01/*) in services/hrm-services/hrm-01-employee-info-service; DEV tables hrm.employees (3 rows)/designations/employee_assignments/employment_events exist (FORCE RLS pending),docs/reports/HRM01_STEP0_REPORT.md; docs/reports/HRM01_SCHEMA_RLS_PROPOSAL.md,Gate G1 owner decisions HRM01-OD-01..06 pending; no Java service or OpenAPI yet; R17/R18 DEV personas absent; legacy /college/faculty uses @/lib/db,2026-12-08`

---

## Owner Decision Checklist (`HRM01-OD-01` to `HRM01-OD-06`) — Gate G1

| ID | Decision Required | Recommended Default (for Gate G1 Sign-Off) |
|---|---|---|
| `HRM01-OD-01` | **R04 (`COLLEGE_ADMIN`) `HRM-01` boundary:** Keep Matrix `M` narrowed in practice, or allow limited writes? | **Keep live DEV posture (`V` / directory read via `CADM-04` + `hrm01.view.all`, zero `HRM-01` master `write`/`manage`)**; `R17` (`HR_MANAGER`) owns `HRM-01` writes/approvals. |
| `HRM01-OD-02` | **Employee number format & sequence:** Auto-generated sequence vs manual/hybrid? | **Tenant-scoped sequence via `core.number_sequences`** (`EMP-{YYYY}-{NNNNNN}` default) with optional controlled manual override during migration, enforced unique by `uq_employees_tenant_id_employee_no`. |
| `HRM01-OD-03` | **Employment status vocabulary & transitions:** Keep 6 DB states or expand to Blueprint's 10? | **Expand `ck_employees_status`** to `('DRAFT', 'PENDING_VERIFICATION', 'ACTIVE', 'PROBATION', 'ON_LEAVE', 'SUSPENDED', 'NOTICE_PERIOD', 'EXITED', 'RETIRED', 'DECEASED', 'ARCHIVED')` preserving existing `ACTIVE`/`EXITED` DEV rows. |
| `HRM01-OD-04` | **Authoritative masters:** Who owns designations, work locations, reporting manager? | `core.tenants`/`core.colleges`/`core.campuses` (`IADM-01`), `core.departments` (`ADM-02`/`CADM-04`), **`hrm.designations` owned by `HRM-01`**, `work_location` as campus + optional room/building ref, direct `reporting_manager_id` only (`US-059` tree traversal `HELD`). |
| `HRM01-OD-05` | **Field sensitivity (`T1`–`T4`) & encryption:** Confirm tier mapping & T4 encryption/masking? | **Adopt T1–T4 tiers:** T1/T2 in directory (`CADM-04`); T3 (`R17`/`R18`/self); T4 (`core.person_identifiers` `value_ciphertext` + `masked_value` only, never in search/logs/audit). Automated retention/erasure (`US-057`) stays `HELD`. |
| `HRM01-OD-06` | **Dual-control & SoD thresholds:** Which changes require `R17` independent approval? | **`R18` (`HR_OFFICER`)** may draft/update operational profile/contacts/qualifications; **identity corrections (`US-033`), status transitions (`US-041`), and transfers/promotions** require distinct `R17` (`HR_MANAGER`) approval (`requester_id != approver_id`). |
