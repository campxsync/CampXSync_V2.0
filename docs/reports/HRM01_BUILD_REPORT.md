# HRM-01 Employee Information Service — Build & 65-Story Reconciliation Report

**Date:** 2026-12-08  
**Branch:** `feature/java-backend-integration`  
**Target Environment:** Development Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`)  
**Pre-Build Registry Commit:** `3bb76ef3` (`docs(registry): register HRM-01 Employee Information In Progress (DEV) on port 8115`)  
**Post-Build Registry Commit:** `2d855726` (`docs(registry): mark HRM-01 Built in DEV on port 8115 with 65-story reconciliation`)  

---

## 1. Delivered Architecture & Artifacts

- **Java 1.8 Service (`:8115`):** `services/hrm-services/hrm-01-employee-info-service` (JDK built-in `HttpServer`, `campx-logger`, RFC 7807 `problem+json`, HikariCP with `SET LOCAL ROLE authenticated` + `request.jwt.claims` + `prepareThreshold=0`). Registered in root `pom.xml` and `services/hrm-services/pom.xml`.
- **API Gateway (`:8080`):** `GatewayConfig.java` routes `/api/v1/hrm/01` → `http://localhost:8115/api/v1/hrm/01`; `Hrm01SecurityContext` verifies `GatewayHmacVerifier` signatures (`X-Gateway-Timestamp`, `X-Gateway-Signature`).
- **OpenAPI Contract:** `services/hrm-services/hrm-01-employee-info-service/openapi.yaml` (`US-005`).
- **Health & Observability:** `GET /health` (DB liveness/readiness), `GET /metrics`, structured `CampXLogger` + `PostgresAuditRepository` (`audit.events`).
- **Stitch MCP Design Pack (`2415155082611659132`):**
  - `46264880be4646efa696a0caa4989cad`: HR Manager (`R17`) / HR Officer (`R18`) Employee Master Desk
  - `08b0498d6f14439bb347f23485758369`: Principal (`R05`) / HOD (`R08`) / College Admin (`R04`) Scoped Staff Directory
  - `1e9d37dace324a4c81e99e8764fb1a71`: Employee / Faculty (`R10`) Self-Service Profile
  - Saved under `docs/design/stitch/hrm-01/README.md`.
- **Frontend & Legacy Cutover (Zero `@/lib/db`):**
  - `frontend/src/app/(dashboard)/college/hrm/page.tsx` + `hrm-desk-client.tsx` (truthful states: `loaded`, `empty`, `access-denied`, `validation-error`, `service-unavailable`)
  - `frontend/src/app/(dashboard)/faculty/profile/page.tsx` (self-service profile)
  - `frontend/src/app/api/college/hrm/route.ts` (BFF proxy via `fetchFromGateway`)
  - **Cutover:** `frontend/src/app/(dashboard)/college/faculty/page.tsx` and `frontend/src/app/api/college/faculty/route.ts` cut over off `@/lib/db` onto Gateway `:8080` → `HRM-01` `:8115`.
  - **Middleware Allowlist:** `CAMPX_HRM01_ALLOWLIST` in `frontend/src/middleware.ts` defaults to `""` (deny all); non-prod allowlist set in `scripts/dev/start_stack.ps1`.

---

## 2. DEV Database (`azulbaxszsqxymqmlwfe`) Migrations & IAM SHA-256 Proof

Executed via PostgreSQL client (`pg`) strictly against verified DEV `azulbaxszsqxymqmlwfe` (note: Supabase MCP tool was not present in the session toolset; all DDL/queries ran via verified `azulbaxszsqxymqmlwfe` connection):

1. `database/migrations/20261208180000_hrm01_foundation_schema_and_force_rls.sql` (+ paired rollback):
   - Created `hrm.employee_document_refs` (zero `bytea`/BLOB), `hrm.employee_idempotency_keys`, `hrm.employee_change_requests` (`ck_emp_cr_sod`: `approver_id <> requester_id`).
   - Expanded `ck_employees_status` to 11 states per `HRM01-OD-03`.
   - Enabled `FORCE ROW LEVEL SECURITY` on all 7 `hrm.*` tables and all 7 `core.persons`/`core.person_*`/`core.addresses` tables (`rlsCheck` verified `rowsecurity=true, relforcerowsecurity=true` on all 14 tables).
2. `database/migrations/20261208181000_hrm01_iam_r10_view_own_and_dev_personas.sql` (+ paired rollback + `20261208181000_snapshot__hrm01_iam_and_schema.json`):
   - Preserved existing `3` `hrm.employees` and `22` `core.persons` rows (`3 -> 5` and `22 -> 24` with synthetic `SYNTH-HRM01-R17` and `SYNTH-HRM01-R18` personas).
   - `iam.permissions`: `730 -> 730` (SHA-256 `c314cd008b37afce6525a720577687c218477e923df7e0400091cdff65566c0d`, **IDENTICAL**).
   - `iam.role_template_permissions`: `2371 -> 2372` (`+1` `FACULTY` `hrm01.view.own`).
   - `iam.role_permissions`: `301000 -> 301127` (`+127` `FACULTY` `hrm01.view.own` across 127 tenants).

---

## 3. Verification & Test Results

| Check | Result | Scope / Notes |
|---|---|---|
| `Hrm01UnitAndSecurityTest` | **4 run, 0 failures, 0 errors, 0 skipped** | 11-state transitions, T1–T4 masking/projection, role normalization, RFC 7807 `ProblemJson` |
| `Hrm01LiveRlsAndWorkflowIntegrationTest` | **1 run, 0 failures, 0 errors, 0 skipped** | Live DEV `azulbaxszsqxymqmlwfe` (`FORCE RLS` cross-tenant `404`, `R04` create `403`, `Idempotency-Key` dedup, `R08` cross-dept deny, `R05` T1/T2 read, `employeeNo` immutability `422`, stale `rowVersion` `409`, `R18->R17` SoD approval, `CADM-04` `/directory`, `/context:batch`, cleanup) |
| `cd frontend; npx tsc --noEmit` | **EXIT 0 (0 errors)** | Covers `/college/hrm`, `/college/faculty`, `/faculty/profile`, `/api/college/hrm`, `/api/college/faculty`, `middleware.ts` |

---

## 4. 65-Story Reconciliation Summary (`docs/user-stories/HRM01_USER_STORIES.csv`)

- **Total Stories:** `65` (`US-001`–`US-065`) · **12 columns** verified.
- **`Demo-verified`:** `38` (`US-001`–`008`, `010`–`015`, `019`–`022`, `024`–`027`, `033`, `035`–`036`, `040`–`041`, `046`–`047`, `052`–`055`, `060`–`061`, `063`–`065`).
- **`API-ready`:** `23` (`US-009`, `016`–`018`, `023`, `028`–`032`, `034`, `037`–`039`, `042`–`045`, `048`–`051`, `062`).
- **`HELD`:** `4` (parked per Blueprint §12/§18 & Gate G1: `US-056` Kafka broker/topics, `US-057` automated retention/DPDP erasure, `US-058` unapproved `R04` writes, `US-059` multi-level reporting-tree traversal).
