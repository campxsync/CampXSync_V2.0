# HRM-06 Recruitment & Onboarding Service (:8120) — Independent Implementation Audit Report

**Audit Date:** 2026-12-12  
**Module:** HRM-06 Recruitment & Onboarding Service (`:8120`)  
**Branch:** `feature/java-backend-integration`  
**Target Environment:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`) ONLY  
**Authoritative Baseline:** Blueprint V1.1 (`hrm_06_recruitment_onboarding_service_blueprint_v1_1.md`) & `HRM06_USER_STORIES_V1_1_FINAL.csv` (`45` stories)

---

## 1. Executive Assessment

An independent source-code, database, Gateway, frontend, and executable-test audit of **HRM-06** was conducted against the approved V1.1 architecture and all 45 user stories.

**Key Outcome:** The foundational architecture (Java 1.8 plain JDK `HttpServer` on `:8120`, zero Spring Boot/Kafka/Redis, 13 `hrm.rec_*` tables with `100% FORCE ROW LEVEL SECURITY`, zero frontend `@/lib/db` SQL) is sound and compliant. However, the prior build report (`docs/reports/HRM06_BUILD_REPORT.md`) **overstated implementation completeness** in four critical areas:
1. **Shared Audit (`audit.events`) and Transactional Outbox (`sys.outbox_events`) writes were silently failing** due to column mismatches (0 rows persisted prior to this audit).
2. **Gateway `PUBLIC_CAREERS` unauthenticated `tenantSlug` resolution and signed claim injection** were unimplemented in `ReverseProxyHandler`.
3. **Candidate offer acceptance (`POST /candidate/offers/{id}/respond`) failed under live `CANDIDATE` RLS (`SQLSTATE 42501`)**, and **8 secondary lifecycle endpoints** claimed as `API-ready` were missing.
4. **Six frontend desks/portals** (`/pipeline`, `/interviews`, `/offers`, `/careers/[tenantSlug]`, `/careers/my-applications`, `/my/careers`) are **read-only listing shells**, not interactive workflow UIs.

During this audit, **all P0/P1 backend, Gateway, and RLS defects (`GAP-002` through `GAP-006`) were closed and verified with executable tests against DEV `azulbaxszsqxymqmlwfe`**, while **`GAP-001` (`R30` vs `R40` canonical RBAC discrepancy)** remains formally **BLOCKED** pending owner decision (zero silent RBAC mutation performed), and **`GAP-007`–`GAP-010`** remain transparently tracked as open carry-overs.

---

## 2. Architecture Compliance

| Constraint | Status | Verification |
|---|---|---|
| Java 1.8 plain JDK `HttpServer` on `:8120` | **COMPLIANT** | Verified in `pom.xml` and `Hrm06ServiceApplication.java` |
| Zero Spring Boot, Kafka, Redis | **COMPLIANT** | Verified by `Hrm06UnitAndSecurityTest.testArchitectureConstraintUs041` |
| API Gateway `/api/v1/hrm/06/*` + HMAC + Rate Limiter | **COMPLIANT** | Verified by `GatewayHrm06PublicCareersTest`, `GatewayRateLimiterTest`, `GatewayIdentityResolutionTest` (**51/51 PASS**) |
| 13 `hrm.rec_*` tables with `FORCE ROW LEVEL SECURITY` | **COMPLIANT** | All 13 tables verified `rowsecurity=true` & `relforcerowsecurity=true` on DEV `azulbaxszsqxymqmlwfe`; 12 legacy V3.0 tables untouched |
| Zero direct frontend `@/lib/db` SQL | **COMPLIANT** | All 8 Next.js pages proxy strictly through `/api/hrm/06/[...path]` |
| Zero direct SQL writes to HRM-01 / HRM-05 or IAM user provisioning (`US-041`) | **COMPLIANT** | Enforced by `Hrm06DownstreamClient` HTTP calls + `Hrm06UnitAndSecurityTest` |
| Environment protection (`azulbaxszsqxymqmlwfe` ONLY) | **COMPLIANT** | Confirmed via Supabase MCP `get_project_url`; production and banned staging untouched |

---

## 3. Critical Discrepancy & Findings Summary

### 3.1 P0.1 — Candidate Identity (`R30` vs `R40`) — BLOCKED FOR OWNER DECISION
- **Discrepancy:** Blueprint V1.1 and `HRM06_USER_STORIES_V1_1_FINAL.csv` designate **`R30 = CANDIDATE`**. Live DEV `iam.role_templates` already contains `R30 = GUEST` (`kind='staff'`, `127` tenant role rows, **`0` active user assignments**) and `R32 = APPLICANT` (`kind='student'`, `0` assignments). Migration `20261212101000` added `R40 = CANDIDATE` (`kind='candidate'`, `14` active tenant role rows, `0` assignments).
- **Current Safe Handling:** Gateway, HRM-06, and RLS accept `CANDIDATE`, `R40`, and `R30` aliases without mutating legacy `R30 GUEST`.
- **Owner Options:**
  - **Option A (Recommended):** Formally ratify `R40 = CANDIDATE` in canonical RBAC (`RBAC_Combined.docx`) and Blueprint V1.1, keeping `R30 GUEST` undisturbed. Zero DB migration risk.
  - **Option B:** Retire unused `R30 GUEST` (0 active user assignments) and migrate `CANDIDATE` to `R30` via a dedicated owner-approved IAM migration.

### 3.2 P0.2 — Gateway `PUBLIC_CAREERS` Integration — CLOSED
- Implemented `resolveTenantIdBySlug()` across `IdentityResolver`, `JdbcIdentityResolver` (querying `core.tenants` by `LOWER(code)` or `LOWER(profile->>'careers_slug')` where `status='ACTIVE'`), and `InMemoryIdentityResolver`.
- Updated `ReverseProxyHandler` to handle unauthenticated `GET /api/v1/hrm/06/public/postings` by resolving `tenantSlug`, synthesizing a Gateway-signed `PUBLIC_CAREERS` claim, stripping forged `X-Tenant-Id`/`X-User-Role` headers, enforcing `hrm06-public` rate limits, and failing closed (`400`/`404`/`401`). Verified **51/51 PASS**.

### 3.3 Shared Audit (`audit.events`) & Transactional Outbox (`sys.outbox_events`) — CLOSED
- Fixed column mismatches in `Hrm06DomainService` and `Hrm06Scheduler` to write to actual live DEV `audit.events` and `sys.outbox_events` columns (`service = 'hrm-06-recruitment-onboarding-service'`, `aggregate_id` UUID, `resource_type`, `detail`).
- Added `POST /integrations/outbox/{eventId}/ack`. Verified real persisted rows in both tables on DEV `azulbaxszsqxymqmlwfe`.

### 3.4 Functional, Concurrency & Partial-Failure Recovery Closures — CLOSED
- **Candidate Offer Acceptance RLS (`GAP-004`):** Applied `20261212110000_hrm06_rls_candidate_offer_accept.sql` (+ rollback) permitting self-isolated candidate `INSERT` of initial `PENDING` onboarding case/tasks while preserving read/write denial on `CAMPUS_READINESS` tasks and adding `SECURITY DEFINER` vacancy release on candidate decline.
- **8 Missing Endpoints (`GAP-005`):** Implemented and verified `/candidates/merge`, `/candidates/unmerge`, `/candidate/applications/{id}/withdraw`, `/applications/bulk-stage`, `/applications/walk-in-import`, `PATCH /interviews/{id}`, `PUT /offers/{id}`, `POST /offers/{id}/extend`, `POST /onboarding/{caseId}/bgv`, and `POST /integrations/outbox/{eventId}/ack`.
- **Concurrency & Recovery (`GAP-006`):** Verified 2-thread concurrent offer release against the last vacancy (`1` success, `1` `422 VACANCY_CAP_EXCEEDED`) and the exact 10-step Day-1 partial-failure recovery scenario (HRM-01 succeeds → HRM-05 fails → `HANDOFF_PARTIAL_FAILED` → pool/service restart → idempotent retry → `HIRED_HANDED_OFF` with **0 duplicate employee** and **0 duplicate payroll fixation**).

### 3.5 Downstream Integration Realities (Honest Assessment)
- **STM-06 (`:8098`):** `/api/v1/documents/hrm06/upload` & `/download-token` enforce PDF/DOCX MIME, `<= 5MB` size, and `doc.documents` persistence (`21/21 PASS`). **Malware scanning is a pluggable stub (`ControlledMalwareScanAdapter`, `contentEvaluated=false`)**, not a live AV scanner (`GAP-008`).
- **HRM-01 (`:8115`) & HRM-05 (`:8119`):** Contract hooks (`HRM-05` `/integrations/onboarding-intake` **7/7 PASS**) and retry semantics are verified; live multi-JVM end-to-end calls across running `:8120` → `:8115` → `:8119` remain for Integration Testing (`GAP-010`).

### 3.6 Frontend & Browser Verification (`1440×900`)
- `npx tsc --noEmit` exits **0**; `npm run build` compiles cleanly.
- Empty `CAMPX_HRM06_ALLOWLIST` fails closed (**2/2 PASS**); dev persona matrix (`test_session_dev`) renders all 8 routes and enforces `R04` denial on `/requisitions` & `/offers` (**11/11 PASS**).
- **Honest UI Gap (`GAP-007`):** Only `/college/recruitment/requisitions` (create form + list) and `/college/recruitment/onboarding` (`R2` readiness projection) have full interactive/readout parity; `/pipeline`, `/interviews`, `/offers`, `/careers/[tenantSlug]`, `/careers/my-applications`, and `/my/careers` are read-only shells lacking interactive workflow forms.

---

## 4. Final 45-Story Reconciliation Summary

Full per-story traceability is in `docs/hrm/hrm-06/audit/HRM06_45_STORY_RECONCILIATION.csv`:
- **IMPLEMENTED & DEMO-VERIFIED:** `6` (`US-001`, `US-002`, `US-003`, `US-006`, `US-030`, `US-033`)
- **IMPLEMENTED & TEST-VERIFIED:** `30` (`US-004`, `US-005`, `US-007`–`US-012`, `US-014`–`US-029`, `US-031`, `US-032`, `US-037`–`US-040`)
- **PARTIALLY IMPLEMENTED:** `4` (`US-013`, `US-034`, `US-035`, `US-036`)
- **ARCHITECTURE-CONSTRAINT:** `1` (`US-041`)
- **HELD:** `4` (`US-042`, `US-043`, `US-044`, `US-045`)
- **Total:** `45`
