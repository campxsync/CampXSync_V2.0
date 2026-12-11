# HRM-05 Payroll Fixation Service — Build & Verification Report

**Date:** 2026-12-11  
**Branch:** `feature/java-backend-integration`  
**Target Environment:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`) ONLY  
**Pre-Build Registry Commit:** `1683bee0` (`chore(registry): register HRM-05 Payroll Fixation Service (:8119) pre-build`)

---

## 1. Architecture & Implementation Summary
- **Service Runtime:** `services/hrm-services/hrm-05-payroll-fixation-service` on **port `8119`** (Java `1.8` plain JDK `HttpServer`, `campx-logger`, RFC 7807 `application/problem+json`, HikariCP with `SET LOCAL ROLE authenticated` + `request.jwt.claims` + `prepareThreshold=0`, dual-secret `GatewayHmacVerifier`, `SecurityMasker`, zero Spring Boot, zero Kafka, zero Redis).
- **API Gateway & Startup:**
  - `GatewayConfig.java`: `/api/v1/hrm/05` → `http://localhost:8119/api/v1/hrm/05`
  - `GatewayRateLimiter.java`: dedicated `hrm05` data-movement rate-limit group (`60 req/min`, burst `20`)
  - `scripts/dev/start_stack.ps1`: added port `8119`, non-prod `CAMPX_HRM05_ALLOWLIST`, and HRM-05 launch block
  - OpenAPI 3.0 contract published at `services/hrm-services/hrm-05-payroll-fixation-service/openapi.yaml`
- **Database (`azulbaxszsqxymqmlwfe`):**
  - `database/migrations/20261211100000_hrm05_foundation_schema_and_force_rls.sql` (+ rollback): `16` additive `hrm.*` tables (`pay_components`, `pay_grades`, `pay_grade_templates`, `statutory_slabs`, `increment_policies`, `salary_fixations`, `salary_fixation_items`, `statutory_profiles`, `tax_declaration_windows`, `tax_declarations`, `pay_adjustments`, `approval_delegations`, `upstream_input_snapshots`, `payroll_fixation_batches`, `fixation_snapshots`, `batch_acknowledgements`), **`100% ENABLE + FORCE ROW LEVEL SECURITY`**, append-only triggers `trg_fixation_snapshots_append_only` & `trg_batch_acknowledgements_append_only`, plus `hrm.hrm05_jwt_role()` null-safe claim helper. All `17` legacy empty `pay.*` tables preserved untouched.
  - `database/migrations/20261211101000_hrm05_iam_grants.sql` (+ rollback + SHA-256 snapshot `20261211101000_snapshot__hrm05_iam_and_schema.json`, SHA-256 `b47339b808874aff00ba516a61f545957903aa03d85d3fe1873ffec421807afd`): `14` additive V1.1 `hrm05.*` keys seeded, additive `R27` `SERVICE_CLIENT` role template added, `R04` (`COLLEGE_ADMIN`) & `R08` (`HOD`) strictly limited to `0` admin grants + `hrm05.self.read` & `hrm05.self.tax.write` ONLY (`HRM05-OD-09`), all `8` legacy `hrm05.*` keys preserved untouched.
- **Stitch & Next.js Frontend (Zero `@/lib/db` SQL):**
  - Stitch Project **`14335906385421342602`** (`docs/design/stitch/hrm-05/README.md`)
  - `resolve-role.ts`: added `FINANCE_MANAGER (R15)` & `ACCOUNTANT (R16)` mappings
  - `nav-config.ts`: added `getFilteredNavConfig` gating `/college/payroll-fixation/*` away from `R04`/`R08` while retaining `/my/compensation`
  - `middleware.ts`: added `/my/*` guard and empty-default `CAMPX_HRM05_ALLOWLIST` (`''` = deny-all) for both `/college/payroll-fixation/*` and `/my/compensation`
  - BFF routes (`/api/college/payroll-fixation/[...path]`, `/api/my/compensation/[...path]`) and pages (`/college/payroll-fixation/catalog`, `/fixations`, `/approvals`, `/batches`, `/my/compensation`) with zero `@/lib/db` imports.

---

## 2. Verification Evidence

| Check / Suite | Result | Details |
|---|---|---|
| **Maven (`hrm-05-payroll-fixation-service`)** | **8/8 PASS (0 Skipped)** | `Hrm05UnitAndSecurityTest` (`7/7`: BigDecimal rounding, DAG cycle detection, canonical RFC 8785 JCS SHA-256, `SecurityMasker` + AES-256-GCM F4 round-trip, role posture, `US-060` architecture constraint, 500-emp NFR <= 10s) + `Hrm05LiveRlsAndWorkflowIntegrationTest` (`1/1` live against `azulbaxszsqxymqmlwfe`: 16-table `FORCE RLS`, unclaimed=0, 2-stage SoD, `R04`/`R08` 403 + own-only allow, `R28` masked audit, `R05`-only delegation, PAN 422, F4 unmask, batch seal, RLS+trigger append-only lock `42501`, `R27` `FIN-06` paginated handoff + ack, post-ack reopen 409, cross-tenant isolation) |
| **API Gateway (`GatewayRateLimiterTest`)** | **15/15 PASS** | Dedicated `hrm05` rate-limit group wired in `GatewayRateLimiter.java` and `/api/v1/hrm/05` wired in `GatewayConfig.java` |
| **Frontend TypeScript (`npx tsc --noEmit`)** | **EXIT 0** | `0` errors across all HRM-05 pages, BFF routes, `resolve-role.ts`, `nav-config.ts`, and `middleware.ts` |
| **Restart Proof (`US-003`)** | **PASS** | `docs/hrm/hrm-05/evidence/restart/RESTART_PROOF.json` (`createdFixationId=bd77a6c2-304a-4d82-9818-92f0eb918adf` persisted across `:8119` stop/restart, `201 -> 200`) |
| **Headed Playwright (`1440x900`)** | **10/10 PASS** | `docs/hrm/hrm-05/evidence/headed/RESULTS.json`: `01_empty_allowlist_denied`, `02_r04_admin_denied`, `03_r04_self_compensation_allowed`, `04_r08_hod_admin_denied`, `05_r08_hod_self_compensation_allowed`, `06_r17_catalog_desk`, `07_r18_fixations_desk`, `08_r05_approvals_desk`, `09_r17_batches_desk`, `10_r10_faculty_my_compensation` |

---

## 3. 64-Story Reconciliation (`docs/user-stories/HRM05_USER_STORIES_V1_1_FINAL.csv`)
- **Demo-verified:** **`10`** (`US-001`, `US-003`, `US-006`, `US-047`, `US-048`, `US-049`, `US-050`, `US-051`, `US-052`, `US-053`)
- **API-ready:** **`49`** (`US-002`, `US-004`, `US-005`, `US-007`–`US-046`, `US-054`–`US-059`)
- **Architecture-Constraint (Permanent Exclusion):** **`1`** (`US-060` — FIN-06 payroll run/payslip/bank/GL permanently excluded)
- **HELD:** **`4`** (`US-061` Kafka, `US-062` 7–8+ yr retention/purge `HRM05-OD-07`, `US-063` Redis, `US-064` UGC pay matrix / visiting faculty Phase 2)
- **Total:** **`64`**

---

## 4. Open Carry-Overs (Non-Blocking for DEV Verification)
1. **Downstream `FIN-06` & `HRM-08` Consumer Services:** Producer contracts (`GET /integrations/fin06/batches/{payPeriod}`, `POST .../ack`, `GET /integrations/analytics/compensation-summary`) are live and tested on `HRM-05`; end-to-end consumer verification awaits `FIN-06` and `HRM-08` builds.
2. **Upstream `HRM-02` Period Filter:** `HRM-02` `GET /integrations/payroll/lwp-impact?year=YYYY` currently filters by year only; `HRM-05` filters to `pay_period` in-service without modifying `HRM-02`.
3. **Interactive Real-JWT UI Click-Throughs:** Headed `10/10` proof used `CAMPX_ALLOW_TEST_SESSION` for middleware/page/RBAC verification; live end-to-end UI button click-throughs through Gateway `:8080` require provisioning real DEV `R17`/`R18` Supabase accounts in `.env.audit`.
4. **HELD Scope (`US-061`–`US-064`):** Kafka broker, 7–8+ yr retention purge (`HRM05-OD-07`), Redis caching, and Phase-2 UGC pay matrix / visiting faculty remain intentionally unbuilt.
