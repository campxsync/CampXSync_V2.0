# HRM-06 Recruitment & Onboarding Service (:8120) — Test Evidence Index

**Audit Date:** 2026-12-12  
**Branch:** `feature/java-backend-integration` | **Target Environment:** DEV Supabase `azulbaxszsqxymqmlwfe`

---

## 1. Backend Maven Unit, Security & Live DEV Integration Suites

| Suite | Module | Command | Result | Evidence / Source Path |
|---|---|---|---|---|
| **HRM-06 Unit & Security** | `services/hrm-services/hrm-06-recruitment-onboarding-service` | `mvn test -pl services/hrm-services/hrm-06-recruitment-onboarding-service` | **6/6 PASS** | `services/hrm-services/hrm-06-recruitment-onboarding-service/src/test/java/com/campx/hrm/recruitment/Hrm06UnitAndSecurityTest.java` |
| **HRM-06 Live DEV FORCE RLS & E2E** | `services/hrm-services/hrm-06-recruitment-onboarding-service` | `mvn test -pl services/hrm-services/hrm-06-recruitment-onboarding-service` | **2/2 PASS** | `services/hrm-services/hrm-06-recruitment-onboarding-service/src/test/java/com/campx/hrm/recruitment/Hrm06LiveRlsAndWorkflowIntegrationTest.java` |
| **HRM-06 Independent Audit Verification Suite** (Concurrency Vacancy Race, 10-Step Day-1 Partial Failure + Restart + Retry, Real `audit.events` & `sys.outbox_events` Persistence, Gap-Closure Endpoints, `GUEST`/`R30` Denial Negative Test) | `services/hrm-services/hrm-06-recruitment-onboarding-service` | `mvn test -pl services/hrm-services/hrm-06-recruitment-onboarding-service` | **4/4 PASS** (**12/12 total**) | `services/hrm-services/hrm-06-recruitment-onboarding-service/src/test/java/com/campx/hrm/recruitment/Hrm06AuditVerificationSuiteTest.java` |

---

## 2. API Gateway Security, Public Careers & Rate-Limiting Suites

| Suite | Module | Command | Result | Evidence / Source Path |
|---|---|---|---|---|
| **Gateway PUBLIC_CAREERS Integration** (Valid/invalid tenantSlug, forged `X-Tenant-Id`/`X-User-Role` stripped, `POST /public/postings` denied, protected route 401 fail-closed) | `api-gateway` | `mvn test -pl api-gateway "-Dtest=GatewayHrm06PublicCareersTest,GatewayRateLimiterTest,GatewayIdentityResolutionTest"` | **3/3 PASS** | `api-gateway/src/test/java/com/campx/gateway/security/GatewayHrm06PublicCareersTest.java` |
| **Gateway Rate Limiter** (`hrm06-public` 30/min burst 10, `hrm06-internal` 60/min burst 20) | `api-gateway` | Same as above | **15/15 PASS** | `api-gateway/src/test/java/com/campx/gateway/security/GatewayRateLimiterTest.java` |
| **Gateway Identity Resolution** | `api-gateway` | Same as above | **33/33 PASS** (**51/51 total**) | `api-gateway/src/test/java/com/campx/gateway/security/GatewayIdentityResolutionTest.java` |

---

## 3. Downstream Service Additive Hook Regressions

| Downstream Service | Endpoint Added (`G1-5`) | Test Suite | Result | Evidence / Source Path |
|---|---|---|---|---|
| **STM-06 Document Service (`:8098`)** | `POST /api/v1/documents/hrm06/upload`, `POST /api/v1/documents/hrm06/download-token` | `DocumentControllerTest` | **21/21 PASS** | `services/student-services/document-service/src/test/java/com/campx/document/DocumentControllerTest.java` |
| **HRM-05 Payroll Fixation (`:8119`)** | `POST /api/v1/hrm/05/integrations/onboarding-intake` (CTC-band & `CONSOLIDATED_PAY`) | `Hrm05UnitAndSecurityTest` | **7/7 PASS** | `services/hrm-services/hrm-05-payroll-fixation-service/src/test/java/com/campx/hrm/payroll/Hrm05UnitAndSecurityTest.java` |

---

## 4. Database Migrations, FORCE RLS & IAM Snapshots (`azulbaxszsqxymqmlwfe` ONLY)

| Artefact | Description | Path |
|---|---|---|
| **Foundation Schema & 13-Table FORCE RLS** | 13 `hrm.rec_*` tables, `ENABLE` + `FORCE RLS`, append-only trigger (`42501`) on `hrm.rec_stage_history`, paired rollback | `database/migrations/20261212100000_hrm06_foundation_schema_and_force_rls.sql` |
| **IAM 17-Key V1.1 Seed & `CANDIDATE (R40)`** | Additive 17 `hrm06.*` permissions across 127 DEV tenants + `CANDIDATE (R40)` (legacy `R30 GUEST` untouched), paired rollback | `database/migrations/20261212101000_hrm06_iam_permissions_v1_1.sql` |
| **RLS Mutual Recursion Break** | Eliminates circular policy evaluation between `rec_candidates` and `rec_applications` | `database/migrations/20261212102000_hrm06_rls_break_mutual_recursion.sql` |
| **Candidate Offer-Accept / Decline RLS Fix (Audit Closure `GAP-004`)** | Narrow `FOR INSERT` policies on `rec_onboarding_cases`/`rec_onboarding_tasks` + `SECURITY DEFINER` `hrm.hrm06_release_vacancy_on_offer_decline` | `database/migrations/20261212110000_hrm06_rls_candidate_offer_accept.sql` |
| **Ratify `R40 = CANDIDATE` & Deny `R30`/`GUEST` (`GAP-001` Option A)** | Removes `R30` candidate alias from `rec_postings`, `rec_candidates`, `rec_stage_history` policies; explicitly denies `R30`/`GUEST` (+ paired rollback) | `database/migrations/20261212113000_hrm06_ratify_r40_remove_r30_candidate_alias.sql` |
| **DEV Schema & IAM SHA-256 Snapshot** | Live DEV verification snapshot for `azulbaxszsqxymqmlwfe` | `database/migrations/20261212101000_snapshot__hrm06_iam_and_schema.json` |

---

## 5. Persistence & Service Restart Verification

| Test | Scope | Result | Evidence Path |
|---|---|---|---|
| **Process Restart Proof (`US-003`)** | Stop/restart `:8120` JVM process; verifies requisition, posting, application & stage history survive restart | **PASS** | `docs/hrm/hrm-06/evidence/restart/RESTART_PROOF.json` |
| **Full-Entity Pool/Service Restart & Day-1 Partial Failure Recovery** | Re-initializes `Hrm06Database` HikariCP pool + `Hrm06DomainService` mid-handoff; verifies interviews, offers, onboarding cases, joining forms, tasks, `audit.events`, and `sys.outbox_events` persist and idempotent retry completes with 0 duplicates | **PASS** | `services/hrm-services/hrm-06-recruitment-onboarding-service/src/test/java/com/campx/hrm/recruitment/Hrm06AuditVerificationSuiteTest.java` |

---

## 6. Frontend Build & Headed Playwright Verification (`1440×900`)

| Check | Mode / Auth Basis | Result | Evidence Path |
|---|---|---|---|
| **TypeScript Check** | `cd frontend; npx tsc --noEmit` | **EXIT 0 (0 errors)** | Executed 2026-12-12 |
| **Next.js Production Build** | `cd frontend; npm run build` | **Compiled cleanly** | Executed 2026-12-12 |
| **Empty Allowlist Fail-Closed** | `next dev` (`CAMPX_HRM06_ALLOWLIST=""`, `test_session_dev`) | **2/2 PASS** | `docs/hrm/hrm-06/evidence/headed/EMPTY_ALLOWLIST_RESULTS.json` |
| **Persona Route & RBAC Desk Matrix** | `next dev` (`1440×900`, headed Chrome, `test_session_dev` — NOT real GoTrue JWT) | **11/11 PASS** | `docs/hrm/hrm-06/evidence/headed/RESULTS.json` (+ 7 PNG screenshots in `docs/hrm/hrm-06/evidence/headed/`) |
| **Production Server Security Gate (`next start`)** | `next start` (`1440×900`, headed Chrome: public `/careers/demo-campus`, unauth fail-closed `/login`, rejects `campx_test_session`) | **3/3 PASS** | `docs/hrm/hrm-06/evidence/headed/PROD_RESULTS.json` |
