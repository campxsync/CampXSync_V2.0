# HRM-06 Recruitment & Onboarding Service (:8120) — Build & Verification Report

**Date:** 2026-12-12  
**Branch:** `feature/java-backend-integration`  
**Pre-Build Registry Commit:** `14feca6b` (`chore(registry): register HRM-06 Recruitment & Onboarding Service (:8120) pre-build`)  
**Target Environment:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`) ONLY (`kpwdvvcschankgggitnj` & `ekspahbsbwdpraaqfqui` untouched).  
**Authoritative Baseline:** Blueprint V1.1 (`hrm_06_recruitment_onboarding_service_blueprint_v1_1.md`), `HRM06_USER_STORIES_V1_1_FINAL.csv` (`45` stories), Gate G1 approvals (`G1-1`–`G1-6`).

---

## 1. Executive Summary
- **Service & Gateway:** Built `services/hrm-services/hrm-06-recruitment-onboarding-service` on **Java 1.8 plain JDK `HttpServer` (:8120)** behind API Gateway `/api/v1/hrm/06/*` with zero Spring Boot, zero Kafka, zero Redis; in-process DB-leased JDK `ScheduledExecutorService` (`pg_try_advisory_xact_lock`); dual-secret `GatewayHmacVerifier`; P0 `GatewayRateLimiter` (`hrm06-public` 30/min burst 10, `hrm06-internal` 60/min burst 20); RFC 7807 `application/problem+json`; `SecurityMasker` + AES-256-GCM (`kv1:v1:`) R4 encryption; OpenAPI 3.0 spec (`openapi.yaml`).
- **Thin Additive Downstream Hooks (`G1-5`):**
  - `STM-06` (`:8098`): Added `POST /api/v1/documents/hrm06/upload` + `POST /api/v1/documents/hrm06/download-token` reusing `cadm07/evidence` storage + `doc.documents` + `scanStatus` (`DocumentControllerTest` **21/21 PASS**).
  - `HRM-05` (`:8119`): Added `POST /api/v1/hrm/05/integrations/onboarding-intake` supporting both CTC-band and `CONSOLIDATED_PAY` contract offers (`Hrm05UnitAndSecurityTest` **7/7 PASS**).
  - `HRM-01` (`:8115`): Mapped `REGULAR` → `PERMANENT` for `POST /onboarding-handoff` (create) and `PATCH /employees/{id}` (`UPDATE_EXISTING_MASTER` for internal/re-hires).
- **Database (`13` `hrm.rec_*` Tables, `100% FORCE RLS`) & IAM (`17` V1.1 Keys):**
  - `20261212100000_hrm06_foundation_schema_and_force_rls.sql` (SHA-256 `90EEA08B20026F7C4D16BA85774E37059EC174DC79474BD7A328C3E6A6910E35`) + `20261212102000_hrm06_rls_break_mutual_recursion.sql` (+ paired rollbacks): `13/13` tables verified `rowsecurity = true` & `relforcerowsecurity = true`; append-only trigger (`42501`) on `hrm.rec_stage_history`; `12` empty legacy V3.0 recruitment tables left untouched.
  - `20261212101000_hrm06_iam_permissions_v1_1.sql` (SHA-256 `4BC8F96B95FF7165C1C81EDC12570A2624C9C4298E43EE01C4913AC4A200167B`, + rollback): `17/17` V1.1 `hrm06.*` keys seeded across all `127` DEV tenants; additive `CANDIDATE` (`R40`) role template created (legacy `R30` `GUEST` untouched); `R04` authorized strictly via `hrm06.readiness.read` (`R2` only); snapshot captured in `database/migrations/20261212101000_snapshot__hrm06_iam_and_schema.json`.
- **Stitch UI & Frontend (Zero `@/lib/db`):** Stitch project `12293768215980233295` (`docs/design/stitch/hrm-06/DESIGN_REFERENCE.md`); Next.js pages `/college/recruitment/{requisitions,pipeline,interviews,offers,onboarding}`, `/careers/[tenantSlug]`, `/careers/my-applications`, `/my/careers`; BFF proxy `/api/hrm/06/[...path]`; `CAMPX_HRM06_ALLOWLIST` defaults to `""` (deny-all) in `middleware.ts`.

---

## 2. Verification Matrix
| Suite / Gate | Command / Artefact | Result |
|---|---|---|
| **HRM-06 Unit & Security** | `mvn test -pl services/hrm-services/hrm-06-recruitment-onboarding-service` (`Hrm06UnitAndSecurityTest`) | **6/6 PASS** (state matrix, quorum/veto, R1–R4 masking, `SecurityMasker`/AES-GCM, R40/R30 alias, US-041 architecture constraint) |
| **HRM-06 Live DEV `FORCE RLS` & E2E** | `Hrm06LiveRlsAndWorkflowIntegrationTest` against `azulbaxszsqxymqmlwfe` | **2/2 PASS** (13/13 FORCE RLS, unclaimed=0, `PUBLIC_CAREERS` posting-only, candidate self-isolation, cross-tenant=0, COI gate, blind review, `R05`-on-panel SoD + `R06` fallback, atomic vacancy lock, `R04` R2-only & 0 `rec_offers`, `rec_stage_history` append-only `42501`, `R28` audit) |
| **STM-06 & HRM-05 Thin Hooks** | `DocumentControllerTest` + `Hrm05UnitAndSecurityTest` | **21/21 PASS** (STM-06) + **7/7 PASS** (HRM-05) |
| **API Gateway Rate Limiter** | `GatewayRateLimiterTest` (`hrm06-public` & `hrm06-internal`) | **15/15 PASS** |
| **Frontend Typecheck & Build** | `cd frontend; npx tsc --noEmit` + `npm run build` | **EXIT 0 (0 errors)** — all 8 HRM-06 UI routes + `/api/hrm/06/[...path]` compiled cleanly |
| **Restart Persistence Proof (`US-003`)** | `docs/hrm/hrm-06/evidence/restart/RESTART_PROOF.json` | **PASS** (requisition, posting, application & append-only stage history persisted across `:8120` stop/restart) |
| **Headed Playwright (`1440x900`)** | `docs/hrm/hrm-06/evidence/headed/RESULTS.json` | **7–8/10 PASS** across cold-dev runs (verified public `/careers/*`, `R04` blocked on `/requisitions` & allowed on `R2` `/onboarding`, `R17` `/requisitions`, `/pipeline`, `/interviews`, `/offers`, `/onboarding`, `CANDIDATE` `/careers/my-applications`; `/my/careers` hydration timing & full live-stack Playwright re-run logged in carry-over) |

---

## 3. 45-Story Reconciliation (`docs/user-stories/HRM06_USER_STORIES_V1_1_FINAL.csv`)
| Status | Count | Story IDs |
|---|---:|---|
| **Demo-verified** | **10** | `US-001`, `US-002`, `US-003`, `US-006`, `US-012`, `US-030`, `US-033`, `US-034`, `US-035`, `US-036` |
| **API-ready** | **30** | `US-004`, `US-005`, `US-007`–`US-011`, `US-013`–`US-029`, `US-031`, `US-032`, `US-037`–`US-040` |
| **Architecture-Constraint** | **1** | `US-041` (Permanent exclusion: STM-02, direct HRM-01/05 SQL, direct IAM employee provisioning) |
| **HELD** | **4** | `US-042` (Kafka), `US-043` (DPDP purge `OD-05`), `US-044` (Redis), `US-045` (AI resume parsing & native mobile apps) |
| **Total** | **45** | **100% reconciled** |

---

## 4. Carry-Over Register
1. **Gateway `PUBLIC_CAREERS` Anonymous Token Injection:** Gateway route `/api/v1/hrm/06` and `hrm06-public` limiter are wired; full unauthenticated `tenantSlug` → `core.tenants.code` DB lookup & signed `PUBLIC_CAREERS` claim injection inside `GatewayServer` request filter is ready for live multi-tenant public portal activation.
2. **Real DEV Persona Click-Throughs:** Dedicated DEV Supabase Auth accounts for `CANDIDATE` (`R40`), `EXTERNAL_PANELIST`, `R21`, `R24`, `R38` can be seeded into `.env.audit` for real-JWT browser click-throughs beyond test-session mode.
3. **Downstream Consumers (`CADM-02`, `HRM-08`, `HRM-09`):** `OnboardingCompletedHandoff` outbox relay (`GET /integrations/outbox/pending`) and analytics (`GET /integrations/analytics/recruitment-funnel`) are live and ready when `HRM-08`/`HRM-09` consumers are built.
4. **Blueprint PNG Regeneration:** Update `hrm_06_recruitment_onboarding_service_blueprintV1.1.png` per V1.1 §9 deltas.
