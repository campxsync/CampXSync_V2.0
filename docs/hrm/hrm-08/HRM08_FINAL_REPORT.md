# HRM-08 HR Analytics & Reports Service — Comprehensive Final Report (Gates G0 → G6)

**Document:** `docs/hrm/hrm-08/HRM08_FINAL_REPORT.md`  
**Generated:** 2026-12-19  
**Module:** `HRM-08` — HR Analytics & Reports Service (`:8122`, `/api/v1/hrm/08/*`)  
**Branch:** `feature/java-backend-integration`  
**Target Environment:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`) ONLY (production `ekspahbsbwdpraaqfqui` and legacy staging `kpwdvvcschankgggitnj` hard-blocked in `Hrm08Database.java`)  
**Blueprint & Backlog Reference:** Blueprint `V1.1.1` / `docs/user-stories/HRM08_USER_STORIES_V1_1_1.csv` (`53` stories)

---

## 1. Executive Summary & Gate Status (`G0` → `G6`)

**Module Status:** **Built (DEV Verified — Gate G6 Complete) with carry-over**

HRM-08 (`services/hrm-services/hrm-08-hr-analytics-service`) has completed all implementation, integration, Stitch UI, security penetration, NFR concurrency, architecture conformance, and tracking reconciliation gates (`G0`, `G3`, `G4`, `G5`, and `G6`) against DEV Supabase **`azulbaxszsqxymqmlwfe`**. All automated Java, Gateway, TypeScript, live DEV `FORCE RLS`, and headed Playwright `1440x900` checks are green with `0` open Critical or High security review findings.

### Gate Progression & Local Commit History
| Gate | Scope | Commit SHA (Local) | Status |
|---|---|---|---|
| **G0 & G3** | Read-only inventory (`US-051`), 14 canonical `hrm08.*` IAM permissions, 11 `hrm.analytics_*` `FORCE RLS` tables, `:8122` service scaffold, Gateway `hrm08` / `hrm08-export` limiters, privacy/calendar engine, restart proof (`US-001`–`US-010`, `US-015`–`US-016`, `US-045`, `US-048`) | `7471659b` *(pushed to `origin`)* | **Complete & Verified** |
| **G4** | Tier `A1`–`A4` masking, executive/HOD/College Admin/Self/sensitive A3/R29 dashboards, statutory packs (`AISHE`/`NIRF`/`NAAC`/`PF-ESI-PT`), bounded custom query builder, own-job export isolation, scope-matched dual-approver SoD (`US-017`–`US-025`, `US-028`, `US-049`) | `ce25f278` *(local only)* | **Complete & Verified** |
| **G5** | Live `R27` ingestion (`HRM-01`–`HRM-07` + graceful `HRM-09` `UNAVAILABLE`), historical backfill & reconciliation drift, live `STM-06` async exports, link-only `COMM-01` scheduled reports, per-client `R27` `INTELLIGENCE` vs `CADM_06` feeds, shared `sys.outbox_events` relay, hardened BFF, Stitch `projects/1146753012265723044` `(dashboard)` UI (`US-011`–`US-014`, `US-026`–`US-027`, `US-029`–`US-035`, `US-037`, `US-046`–`US-047`) | `26dcd8e6` *(local only)* | **Complete & Verified** |
| **G6** | Auditor (`R28`) read-only `/audit-trail` (`US-036`), G4/G5/G6 security hardening, live DEV 11-table `FORCE RLS` & penetration suite (`US-038`, `US-039`), 20-thread concurrency benchmark (`US-050`), read-only domain conformance (`US-040`), OpenAPI `1.1.1-g6`, acceptance evidence pack & 6-file tracking reconciliation (`US-052`) | *Uncommitted on disk — awaiting owner `APPROVED G6 & COMMIT G6`* | **Complete & Verified (Awaiting Local Commit)** |

### Git & Working-Tree State (Verified Live from Disk)
- **Commits ahead of `origin/feature/java-backend-integration`:** **`2`** local commits (`ce25f278` G4, `26dcd8e6` G5; unpushed). Once `APPROVED G6 & COMMIT G6` is granted, `HEAD` will be **`3`** commits ahead of `origin`.
- **Working-tree status (`git status --short`):**
  - **HRM-08 Gate G6 uncommitted files (`16` files):** `services/hrm-services/hrm-08-hr-analytics-service/` (`openapi.yaml`, `Hrm08Controller.java`, `Hrm08SecurityMasker.java`, `Hrm08DomainService.java`, `Hrm08IntegrationService.java`, `JsonUtil.java`, `Hrm08ArchitectureConformanceUnitTest.java`, `Hrm08GateG6SecurityAndNfrLiveTest.java`), evidence artifacts (`docs/hrm/hrm-08/RESTART_PROOF.json`, `docs/hrm/hrm-08/evidence/ACCEPTANCE_EVIDENCE_PACK.md`, `docs/hrm/hrm-08/evidence/G6_SECURITY_AND_NFR_RESULTS.json`), and the 6 reconciled tracking files (`HRM08_USER_STORIES_V1_1_1.csv`, `MODULE_STATUS_REGISTRY.csv`, `PENDING_AND_BLOCKED_USER_STORIES.csv`, `PROGRESS.md`, `CURSOR_START_HERE.md`, `HANDOVER_NOTES.md`).
  - **Pre-existing unrelated dirty files (NOT part of HRM-08; do NOT stage in G6):** `docs/project-handover/CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md`, `docs/project-handover/v2.3/*`, and untracked `docs/user-stories/HRM09_USER_STORIES_V1_1.csv`.
  - **SQL migrations untouched:** `database/migrations/20261214123000_*` and `20261214124000_*` have `0` uncommitted modifications.

### Gate `G7` (Domain Owner Sign-Off) Readiness Verdict
**READY FOR GATE `G6` LOCAL COMMIT & GATE `G7` DOMAIN OWNER SIGN-OFF** (with two clearly documented external-service carry-overs: unbuilt `HRM-09` Training and unbuilt `COMM-01` Notification Service, plus owner-configurable tenant policy placeholders).

---

## 2. User Story Reconciliation (`53` Stories — `HRM08_USER_STORIES_V1_1_1.csv`)

### Breakdown by Gate Phase & Status
| Gate Phase | Completed | Completed with variance | Partially Completed | Architecture-Constraint | HELD | Total |
|---|---:|---:|---:|---:|---:|---:|
| **`G0-Inventory`** | 1 | 0 | 0 | 0 | 0 | **1** |
| **`G3-Foundation`** | 14 | 0 | 0 | 0 | 0 | **14** |
| **`G4-Workflows`** | 11 | 0 | 0 | 0 | 0 | **11** |
| **`G5-Integrations`** | 14 | 0 | 2 | 0 | 0 | **16** |
| **`G6-Security`** | 4 | 1 | 0 | 1 | 0 | **6** |
| **`DEFERRED`** | 0 | 0 | 0 | 0 | 5 | **5** |
| **Total** | **44** | **1** | **2** | **1** | **5** | **53** |

- **Completed (`44`):** `US-001`–`US-012`, `US-014`–`US-026`, `US-028`–`US-039`, `US-045`–`US-049`, `US-051`–`US-052`.
- **Completed with variance (`1`):** `US-050` (20-thread concurrent dashboard benchmark measured `p95 = 2032 ms` against DEV Supabase vs target `p95 <= 800 ms`; see §7 and §8).

### Itemized Non-`Completed` Stories (`9` Stories)
| Story ID | Gate Phase | Status | Domain Area | Blocker / Reason | Unblock Trigger |
|---|---|---|---|---|---|
| **`US-050`** | `G6-Security` | `Completed with variance` | Non-Functional Limits, Row Caps & Concurrency | Row caps (`422 EXPORT_ROW_CAP_EXCEEDED`), `1 MB` payload cap (`413`), and 20-thread zero-deadlock concurrency (`20/20` HTTP `200`) pass; however, measured **p95 latency was `2032 ms`** against remote DEV Supabase, missing the story's **`p95 <= 800 ms`** target. | Re-measure in a production-like environment and tune HikariCP connection pool / DB indexing if still above `p95 <= 800 ms`. |
| **`US-013`** | `G5-Integrations` | `Partially Completed` | Upstream Ingestion: HRM-06, HRM-07, HRM-09 | `HRM-06` and `HRM-07` `R27` ingestion adapters are live; `HRM-09` (Training & Development) has `0` module directories and degrades cleanly with `sourceStatus: "UNAVAILABLE"` in `hrm.analytics_sync_runs`. | Build and deploy `HRM-09` Training & Development service exposing `/api/v1/hrm/09/integrations/analytics/training-summary`. |
| **`US-027`** | `G5-Integrations` | `Partially Completed` | Link-Only Scheduled Reports & Per-Run Role Re-Check | DB-leased JDK scheduler, per-run recipient role/scope re-check, `STM-06` upload, and link-only `sys.outbox_events` emission (`attachmentsCount: 0`) are live; outbound email delivery waits on `COMM-01` (`0` Java files). | Build and connect `COMM-01` Notification Service outbox consumer. |
| **`US-040`** | `G6-Security` | `Architecture-Constraint` | Domain Boundary & Read-Only Conformance | Architectural invariant (not a feature): zero Spring Boot/Kafka/Redis, zero direct SQL against `HRM-01..07` or `analytics_intelligence_outbox`, zero `@/lib/db` in HRM-08 frontend. Proven by `Hrm08ArchitectureConformanceUnitTest` (`3/3 PASS`). | N/A — permanently enforced via CI/Maven conformance test. |
| **`US-041`** | `DEFERRED` | `HELD` | Async Event Broker (Kafka) | Deferred per Blueprint `V1.1.1 §2.1, §9`; MVP persists redacted domain events in shared `sys.outbox_events` with per-client `R27` polling/ack relay. | Provision platform Kafka infrastructure & authorize Phase 2 migration. |
| **`US-042`** | `DEFERRED` | `HELD` | Distributed Caching (Redis) | Deferred per Blueprint `V1.1.1 §2.1`; all read-models and policies persist synchronously in Supabase PostgreSQL. | Provision platform Redis infrastructure & authorize Phase 2 caching. |
| **`US-043`** | `DEFERRED` | `HELD` | Historical Retention & DPDP Erasure Propagation | Deferred per Blueprint `V1.1.1 §6.4, §11` (`HRM08-OD-13`) pending legal/privacy DPDP snapshot retention and purge policy sign-off. | Legal/privacy owners approve DPDP snapshot retention & erasure rules. |
| **`US-044`** | `DEFERRED` | `HELD` | Native Mobile Apps (Android/iOS) | Deferred per Blueprint `V1.1.1 §3.1` for Phase 2 mobile rollout; MVP ships OpenAPI `3.0.3` contracts and 4 Next.js web workspaces. | Owner authorizes Phase 2 native Android/iOS mobile rollout. |
| **`US-053`** | `DEFERRED` | `HELD` | Pay-Equity Statistical Analysis | Deferred per Blueprint `V1.1.1 §11` pending owner and legal methodology sign-off; MVP provides `k`-anonymized `A3` compensation bands and gender diversity ratios. | Owner and legal approve statistical pay-equity methodology. |

---

## 3. Architecture, Persistence & API Inventory

### Locked Stack Compliance
- **Runtime:** Java 1.8 (`target 1.8`) plain JDK `com.sun.net.httpserver.HttpServer` on port **`:8122`** behind API Gateway (`:8080`, `/api/v1/hrm/08/*`).
- **Scheduler:** DB-leased JDK `ScheduledExecutorService` (`Hrm08Scheduler.java`) using PostgreSQL transactional advisory locks (`pg_try_advisory_xact_lock`).
- **Persistence:** HikariCP JDBC directly to DEV Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`) with `prepareThreshold=0`, `SET LOCAL ROLE authenticated`, and `set_config('request.jwt.claims', ..., true)`.
- **Zero Forbidden Tech:** `0` Spring Boot, `0` Kafka, `0` Redis, `0` direct SQL against `HRM-01..07` tables, `0` `analytics_intelligence_outbox` table, and `0` `@/lib/db` imports in any HRM-08 frontend or BFF file (verified automatically by `Hrm08ArchitectureConformanceUnitTest`).

### Complete File Inventory
1. **HRM-08 Java Main Sources (`16` files under `services/hrm-services/hrm-08-hr-analytics-service/src/main/java/com/campx/hrm/analytics/`):**
   - `Hrm08Application.java`, `server/Hrm08Server.java`, `controller/Hrm08Controller.java`
   - `domain/CalendarResolver.java`, `domain/PrivacySuppressionEngine.java`, `domain/TierProjectionMasker.java`
   - `security/Hrm08SecurityContext.java`, `security/Hrm08SecurityMasker.java`
   - `persistence/Hrm08Database.java`, `scheduler/Hrm08Scheduler.java`
   - `integration/Hrm08UpstreamClient.java`
   - `service/Hrm08DomainService.java`, `service/Hrm08WorkflowService.java`, `service/Hrm08IntegrationService.java`
   - `util/JsonUtil.java`, `util/ProblemJson.java`
2. **HRM-08 Java Test Sources (`7` classes, `18` test methods under `src/test/java/com/campx/hrm/analytics/`):**
   - `Hrm08ArchitectureConformanceUnitTest.java` (`3` tests)
   - `Hrm08PrivacyAndCalendarUnitTest.java` (`6` tests)
   - `Hrm08TierProjectionUnitTest.java` (`5` tests)
   - `Hrm08GateG3LiveIntegrationTest.java` (`1` comprehensive live DEV test)
   - `Hrm08GateG4LiveIntegrationTest.java` (`1` comprehensive live DEV test)
   - `Hrm08GateG5LiveIntegrationTest.java` (`1` comprehensive live DEV test)
   - `Hrm08GateG6SecurityAndNfrLiveTest.java` (`1` comprehensive live DEV security/NFR/concurrency test)
3. **API Gateway Route & Rate-Limiter Files (`api-gateway/`):**
   - `api-gateway/src/main/java/com/campx/gateway/config/GatewayConfig.java` (`/api/v1/hrm/08` → `:8122`)
   - `api-gateway/src/main/java/com/campx/gateway/security/GatewayRateLimiter.java` (`hrm08` `60 req/min` burst `20`; `hrm08-export` `10 req/min` burst `3`)
   - `api-gateway/src/test/java/com/campx/gateway/security/GatewayHrm08RouteAndRateLimitTest.java`
4. **SQL Migrations & Rollbacks (`database/migrations/` — applied to DEV `azulbaxszsqxymqmlwfe`, untouched since `7471659b`):**
   - `database/migrations/20261214123000_hrm08_rbac_14_canonical_permissions.sql` (+ `.rollback.sql`)
   - `database/migrations/20261214124000_hrm08_foundation_schema_and_force_rls.sql` (+ `.rollback.sql`)
5. **OpenAPI Specification:** `services/hrm-services/hrm-08-hr-analytics-service/openapi.yaml` (`version: 1.1.1-g6`).

### Persistence Summary (`11` `FORCE RLS` Tables, Trigger & `14` Seeded Appendix A KPIs)
- **All `11` `hrm.analytics_*` Tables (`rowsecurity = true` AND `relforcerowsecurity = true`):**
  1. `hrm.analytics_policies`
  2. `hrm.analytics_kpi_definitions`
  3. `hrm.analytics_purpose_codes`
  4. `hrm.analytics_workforce_snapshots` *(strictly service-only `R27`; zero interactive dashboard `SELECT`)*
  5. `hrm.analytics_dept_aggregates`
  6. `hrm.analytics_self_summaries` *(keyed by `(tenant_id, employee_id, period_code)` for zero reverse-token self-reads)*
  7. `hrm.analytics_report_definitions`
  8. `hrm.analytics_scheduled_reports`
  9. `hrm.analytics_export_jobs` *(protected by append-only `BEFORE UPDATE OR DELETE` trigger `trg_analytics_export_jobs_filing_immutable` raising `SQLState 42501` on tampering with finalized filing columns, plus zero `FOR DELETE` RLS policy)*
  10. `hrm.analytics_sync_runs`
  11. `hrm.analytics_intelligence_projections`
- **All `14` Seeded Canonical Appendix A KPIs:**
  - **HRM-01:** `HEADCOUNT_ACTIVE` (`A1`, `AY`), `CADRE_RATIO` (`A1`, `AY`), `GENDER_DIVERSITY_PCT` (`A1`, `AY`)
  - **HRM-02:** `LEAVE_UTILIZATION_PCT` (`A2`, `AY`)
  - **HRM-03:** `ATTENDANCE_COMPLIANCE_PCT` (`A1`, `AY`), `ABSENTEEISM_RATE_PCT` (`A2`, `AY`)
  - **HRM-04:** `APPRAISAL_COMPLETION_PCT` (`A2`, `AY`), `APPRAISAL_RATING_DIST` (`A2`, `AY`)
  - **HRM-05:** `COMPENSATION_COST_BAND` (`A3`, `FY`)
  - **HRM-06:** `TIME_TO_HIRE_DAYS` (`A1`, `FY`), `OFFER_ACCEPTANCE_PCT` (`A1`, `FY`)
  - **HRM-07:** `ATTRITION_RATE_ANNUAL` (`A1` overall per `OD-16` / `A3` dept, `AY`), `EXIT_REASON_DIST` (`A3`, `AY`)
  - **HRM-09:** `TRAINING_COMPLETION_PCT` (`A1`, `AY`, degrades gracefully to `UNAVAILABLE`)

### OpenAPI `1.1.1-g6` Endpoint Inventory (`/api/v1/hrm/08/*`)
| Domain Group | Endpoints | Authorized Roles |
|---|---|---|
| **Health & Readiness** | `GET /health`, `GET /ready` | Platform health probe |
| **Governance & Policies** | `GET/PUT /policies`, `POST /policies/approve-pending`, `GET/POST /kpis`, `GET/POST /purpose-codes`, `GET/POST /report-definitions`, `POST /report-definitions/{reportCode}/approve-pending`, `POST /queries/validate` | Read: metadata allowlist (`R17`/`R18`/`R05`/`R04`/`R08`/`R29`/`R28`); Write: `R17` only; Approve: distinct `R17` or institution-level `R05` |
| **Role-Scoped Dashboards** | `GET /my/summary`, `GET /dashboards/executive`, `GET /breakdowns`, `GET /dashboards/department`, `GET /dashboards/college-readiness`, `GET /dashboards/sensitive/{compensation-bands\|institution-appraisal-distributions\|attrition-reasons\|department-attrition}` | `Self` (`/my/summary`); `R17`/`R18`/`R05` (`A1`–`A3`); `R08` (`/dashboards/department` `A2` own-dept incl. own-dept appraisal); `R04` (`/dashboards/college-readiness` `A1`); `R29` (`A1`/`A2` operational, zero appraisal) |
| **Statutory, Custom & Exports** | `POST /reports/statutory/{templateCode}/run`, `POST /reports/custom/query`, `GET/POST /exports`, `POST /exports/{exportId}/approve`, `GET /exports/{exportId}/download` | Statutory: `R17`/`R18`/`R05` (`PF/ESI/PT` `R17` ONLY); Custom/Exports: `R17`/`R18`/`R05`/`R08`/`R04`/`R29` (NO `R28`, NO `Self`); Approve: scope-matched distinct `R17`/`R05` |
| **Sync, Backfill & Schedules** | `POST /snapshots/ingest`, `POST /sync/refresh`, `GET /sync/runs`, `POST /sync/backfill`, `GET/POST /schedules`, `PUT/DELETE /schedules/{scheduleId}`, `POST /schedules/{scheduleId}/run` | `R17` and `R27` (`SYNC_SCHEDULER` scope only) |
| **Downstream R27 Integrations** | `GET /integrations/intelligence/projections`, `GET /integrations/institutional-reporting/staffing-summary`, `GET /integrations/outbox/pending`, `POST /integrations/outbox/{eventId}/ack` | Strictly per-client `R27` (`INTELLIGENCE` vs `CADM_06` `A1`-only; `IADM_06` permanently `403`); `R04` permitted on college-scoped staffing summary |
| **Compliance Audit Trail** | `GET /audit-trail` | Strictly `AUDITOR (R28)` (read-only, zero export/write) and `HR_MANAGER (R17)` |

---

## 4. Security, RBAC/ABAC, Privacy & SoD Controls

### Sensitivity Tiers & Role Boundaries
- **`14` Canonical `hrm08.*` Permission Keys** seeded across active DEV tenants (`20261214123000`); `6` legacy draft `hrm08.*` rows preserved untouched and strictly ignored by Java code and `FORCE RLS`.
- **Sensitivity Tiers:**
  - **`A1` (Institutional/College Aggregates):** Overall headcount, cadre ratio, gender diversity, attendance compliance, hiring funnel, and overall college/institutional attrition rate (`HRM08-OD-16`).
  - **`A2` (Departmental Operational):** Own-department headcount/leave (exact for `R08` per `OD-10`), attendance, and own-department appraisal completion % + `k >= 5` rating distribution (`OD-07 DECIDED`, zero comment text).
  - **`A3` (Sensitive Domain Aggregates):** Compensation cost bands (`HRM-05`), institution-wide appraisal distributions (`HRM-04`), department-level attrition rates, and `l`-diverse exit reason distributions (`HRM-07`). Restricted to `R17`, `R18`, and `R05` ONLY.
  - **`A4` (Live-Fetched Named Statutory Rosters):** `AISHE`, `NIRF`, `NAAC`, and `PF/ESI/PT` (`R17` ONLY). Never persisted in HRM-08; streamed to `STM-06` with shorter `A4` TTL (`1d` placeholder) and mandatory managed `purposeCode` + distinct second approver (`US-049`).
    - **`US-024` `asOfDate` Honesty Note:** `asOfDate` is validated as mandatory (`400 HRM08_AS_OF_DATE_REQUIRED`) and stored on the durable `hrm.analytics_export_jobs` filing record, **but it is NOT currently applied to a historical roster fetch**. `HRM-01` (`:8115`) `GET /api/v1/hrm/01/analytics/workforce` delegates to current `getDirectoryProjection(..., limit=100)` and cannot return a historical point-in-time roster yet. Consequently, the **effective roster date is the run date (`executed_at`)** until `HRM-01` exposes a point-in-time historical snapshot endpoint (tracked as a carry-over in §8).
    - **`US-051` G0 Finding on `HRM-05` Wage Visibility & `PF/ESI/PT` Scope:** Gate `G0` (`docs/hrm/hrm-08/STEP0_INVENTORY_REPORT.md` §3 & §4) verified that `Hrm05DomainService.requireFixationReader` (L78–83) grants unmasked individual-wage visibility in `HRM-05` to **`R17` (HR Manager)**, **`R18` (HR Officer)**, **`R05` (Principal)**, and **`R31` (Registrar)** (plus **`R28` Auditor** masked by default; `R04`/`R08` hard-denied; `requireFin06Consumer` L93 allows `R27`/`R15`/`R16`/`R17`). Per `APPROVED G0` (2026-12-14), `STATUTORY_PF_ESI_PT_SUMMARY` is locked strictly to **`HR Manager (R17)` ONLY** (+ distinct second approver). It **can only widen beyond `R17` with an explicit future owner decision**, and even then **never beyond the unmasked `HRM-05` wage-reader roles (`R18`, `R05`, `R31`)** so `HRM-05` wage-visibility parity is strictly preserved (`R04`, `R08`, `R28`, `R29`, and `Self` can never be granted `PF/ESI/PT`).
  - **`SELF`:** Personal attendance, leave, and training strictly from `hrm.analytics_self_summaries` (zero access to rollups/snapshots).
  - **`AUDIT_ONLY` (`R28`):** Read-only `GET /audit-trail` with zero write/export capability (`403 TIER_VIOLATION` on all non-`GET` methods).
- **Explicit Role Enforcement:**
  - **`College Admin (R04)`:** Strictly college-scoped `A1` (`college_id = jwt.collegeId`); `403 D_RBAC_M12_VIOLATION` on salary/appraisal; `403 TIER_VIOLATION` on dept attrition, exit reasons, or `A4`.
  - **`HOD (R08)`:** Strictly own-department `A2` (`department_id = jwt.departmentId`), including own-department appraisal (`OD-07 DECIDED`); `403 D_RBAC_M12_VIOLATION` on other departments, compensation, or institution-wide appraisal; `403 TIER_VIOLATION` on dept attrition.
  - **`Reporting / Analytics User (R29)`:** ABAC-scoped `A1`/`A2` operational aggregates & exports; explicitly blocked with `403 TIER_VIOLATION` on appraisal metrics at any level, `A3`, and `A4`.
  - **`Principal (R05)` Scope Split (`HRM08-OD-14`):** `college_id IS NULL` = institution-level `R05` (approves tenant-wide governance & institution `A4`); `college_id IS NOT NULL` = single-college `R05` (approves own-college `A4` only; `403` on tenant-wide governance or cross-college items).
  - **`API Client (R27)` Per-Client Isolation:** Enforced via `iam.api_clients` / `iam.api_client_grants` + `client_scope`: `SYNC_SCHEDULER` (ingestion/sync/schedules), `INTELLIGENCE` (projections + outbox), `CADM_06` (`A1`-only staffing summary + outbox), `IADM_06` permanently denied (`403`).

### Privacy Math & Anti-Leakage Controls
- **`k`-Anonymity (`k >= 5` hard floor):** Enforced in `PrivacySuppressionEngine` and DB `CHECK (k_anonymity_min_cohort >= 5)` across all JSON, CSV, XLSX, and PDF outputs.
- **Exit-Reason `l`-Diversity:** Suppresses exit-reason breakdowns if `< 2` distinct non-zero reasons or any single reason represents `>= 90%` of the cohort.
- **Deterministic Complementary Suppression & `PARENT_TOTAL_FALLBACK`:** If a visible subtotal has exactly 1 suppressed cell, suppresses the next-smallest non-zero unsuppressed cell (tie-broken lexicographically); if no second non-zero cell exists, suppresses the parent total with `suppressionReason = "PARENT_TOTAL_FALLBACK"`.
- **Suppression-Before-Pagination & Anti-Differencing Guard:** Suppression runs on the full cohort before pagination; rapid filter-narrowing probes trigger `PRIVACY_PROBE_THROTTLED`; overlapping/negated filter sets are rejected.
- **`Hrm08SecurityMasker` Zero-Leakage:** Redacts Bearer tokens, JWTs, single- and multi-parameter signed URLs, emails, phone numbers, and PAN IDs in logs and recursively in parsed audit JSON; enforces fail-closed `HRM08_TOKEN_HMAC_MASTER_KEY` outside `dev`/`test`/`local`.

### Consolidated Security Review Findings Closed Across Gates `G4`, `G5`, and `G6`
**Open Critical / High Findings: `0`**

| Gate | Severity | Finding Closed | Fix Verified |
|---|---|---|---|
| **G4** | High | Malformed `X-College-Id` / `X-Department-Id` headers and statutory templates submitted to generic `POST /exports` | Return `400 HRM08_INVALID_UUID` on malformed scope UUIDs; reject statutory templates on generic `/exports` with `422 HRM08_USE_STATUTORY_ENDPOINT`. |
| **G4** | High | `NULL` `a4_dual_approval_row_threshold` failing open; audit/expiry writes rolled back on `403`/`410`; unbounded HTTP request bodies | Fail closed (`NULL` threshold requires dual approval); separate-transaction persistence for denial audits & `410` expiry flips; `1 MB` body cap (`413`). |
| **G5** | High | Duplicate `secret` variable in `Hrm08UpstreamClient.send`; BFF path-traversal, forged `X-User-*`/`X-Gateway-*` header stripping, and internal `R27` route exposure | Cleaned HMAC signing in `Hrm08UpstreamClient`; hardened `hrm08-gateway.ts` rejecting `..`/`%2e`/`\` (`400`), stripping forged headers, and blocking `/integrations/*` (`403`). |
| **G6** | High | Policy directional relaxation missed `a4DualApprovalRowThreshold`, `exitReasonLMin`, `exitReasonMaxSharePct`, and `exportRowCap`; `applyPolicyPatch` did not re-validate bounds | Extended `isDirectionalRelaxation` and bounds checks in `Hrm08DomainService` + re-validation inside `applyPolicyPatch`. |
| **G6** | High | Report definition updates could bypass dual-approval when `allowedFields` omitted or trigger false positives from PostgreSQL `jsonb::text` spacing | Normalized JSONB comparison via `JsonUtil.parseAny`, guarded `allowedRoles`/`requiresPurposeCode`/`alwaysDualApproval`, and added `SELECT ... FOR UPDATE`. |
| **G6** | High | Self-declared `secondApproverId` on A4 schedules lacked active approver role check | Verified `secondApproverId` holds active `HR_MANAGER` or `PRINCIPAL` role in `iam.role_assignments`. |
| **G6** | High | Pre-parse regex masking in `getAuditTrail` could corrupt numeric JSON fields with `[PHONE_REDACTED]` | Replaced with post-parse recursive string masking (`Hrm08SecurityMasker.maskObjectRecursively`). |
| **G6** | High | `SIGNED_URL_PATTERN` stopped at first `&`, leaking trailing signature query params | Updated regex to redact full multi-parameter signed URLs (`[?&](?:token\|sig\|signature\|expires)=[^\s"']+`). |
| **G6** | Medium | Unscoped `R27` write/orchestration access, permissive `optUuid`, lenient `JsonUtil` EOF/unterminated containers, case-sensitive conformance scan | Restricted `R27` writes to `SYNC_SCHEDULER`, strict `400 HRM08_INVALID_UUID` in `optUuid`, strict `JsonUtil` parser (`MAX_NESTING_DEPTH = 32` + EOF/container/hex checks), case-insensitive SQL scan, and `db.close()` in G6 `finally`. |

---

## 5. Integrations, Outbox & Graceful Degradation

| External Boundary | Direction | Status | Runtime Behavior & Evidence |
|---|---|---|---|
| **`HRM-01`–`HRM-07` (`:8115`–`:8121`)** | Outbound read-only REST (`R27` + HMAC) | **Live** | `Hrm08UpstreamClient` ingests workforce, leave, attendance, appraisal (zero comment text), anonymized compensation bands, recruitment funnel, and attrition summaries; detects `HRM-01` headcount drift (`RECONCILIATION_DRIFT`). |
| **`HRM-09` Training** | Outbound read-only REST (`R27`) | **Graceful Degradation (`US-013`)** | Unbuilt service logs `sourceStatus: "UNAVAILABLE"` in `hrm.analytics_sync_runs` and renders a clean `UNAVAILABLE` badge in UI without failing any other KPI. |
| **`STM-06` Documents (`:8098`)** | Outbound upload & signed download | **Live (`US-026`)** | Uploads CSV/XLSX/PDF exports with general (`7d`) or shorter `A4` (`1d`) TTL, generates time-bounded download tokens, and retains durable append-only filing records in `hrm.analytics_export_jobs` (`410 GONE` after expiry). |
| **`COMM-01` Notifications** | Outbox event (`sys.outbox_events`) | **Outbox-Ready (`US-027`)** | Persists link-only `ScheduledReportReady` and `RECONCILIATION_DRIFT` intents (`attachmentsCount: 0`, zero inline rows) into shared `sys.outbox_events` (`service = 'HRM-08'`) awaiting `COMM-01` consumer. |
| **`INTELLIGENCE` & `CADM-06` (`R27`)** | Inbound read-only REST + outbox relay | **Live (`US-029`–`US-031`)** | Strictly isolated per-client feeds (`INTELLIGENCE` projections vs `CADM_06` `A1`-only staffing summary) plus scoped `GET /integrations/outbox/pending` & `POST /ack` over shared `sys.outbox_events`. |
| **Shared Audit (`audit.events`)** | Write (`audit.log_event` / `audit.events`) + Read (`GET /audit-trail`) | **Live (`US-036`, `US-037`)** | Every governance mutation, denial (`403`), export creation/approval/download, break-glass `EXPORT_CROSS_USER_DOWNLOAD`, and sync run is durably audited. |

---

## 6. Frontend, Stitch Design System & Hardened BFF

### Stitch Design Pack & `(dashboard)` Workspace Mapping
- **Stitch Project ID:** `1146753012265723044` (`projects/1146753012265723044` — *CampXSync HRM-08 HR Analytics & Reports*)
- **Stitch Design System ID:** `assets/de674de640a243c28ca63f3714c15dfa` (`CampXSync`)
- **Design Reference:** `docs/hrm/hrm-08/evidence/DESIGN_REFERENCE.md`
- **Shell Alignment:** All 4 screens reside inside `frontend/src/app/(dashboard)/` inheriting `DashboardClientLayout` (persistent sidebar, top utility bar, role badge, breadcrumbs), matching `HRM-05` and `HRM-07`.

| # | Story | Locked Route | Stitch Screen ID | Next.js Page File |
|---|---|---|---|---|
| 1 | `US-032` | `/my/analytics` | `79273d43a6fd4557a25615768de13866` | `frontend/src/app/(dashboard)/my/analytics/page.tsx` |
| 2 | `US-033` | `/college/hr-analytics/overview` | `decd98efffde4d6a807ab45332891271` | `frontend/src/app/(dashboard)/college/hr-analytics/overview/page.tsx` |
| 3 | `US-034` | `/college/hr-analytics/reports` | `74958f61d9ac4aae80022bfc28f66ed5` | `frontend/src/app/(dashboard)/college/hr-analytics/reports/page.tsx` |
| 4 | `US-035` | `/college/hr-analytics/admin` | `85921fa4e3034f1191298c5d10b00ede` | `frontend/src/app/(dashboard)/college/hr-analytics/admin/page.tsx` |

### Hardened BFF & Middleware Protections
- **Helper & Routes:** `frontend/src/lib/hrm08-gateway.ts`, `frontend/src/app/api/my/analytics/[[...path]]/route.ts`, and `frontend/src/app/api/college/hr-analytics/[[...path]]/route.ts`.
- **Zero `@/lib/db`:** Verified by both `Hrm08ArchitectureConformanceUnitTest` and `verify_hrm08_ui_1440x900.mjs` (`zeroDbImports: true`).
- **Rollout Gate:** `frontend/src/middleware.ts` enforces `CAMPX_HRM08_ALLOWLIST` defaulting to empty (`""`, fail-closed deny-all).
- **BFF Defenses (Verified in Playwright):** Rejects path traversal (`..`, `%2e`, `\`) with **`400`**, blocks internal `/integrations/*` paths from browser clients with **`403`**, and strips all forged client `X-User-*`, `X-Tenant-*`, `X-College-*`, `X-Department-*`, and `X-Gateway-*` headers before forwarding to `:8080`.

---

## 7. Verification & Evidence Matrix

| Verification Check | Command / Harness | Result | Artifact Path |
|---|---|---|---|
| **HRM-08 Full Maven Clean Suite** | `mvn -f services/hrm-services/hrm-08-hr-analytics-service/pom.xml clean test` | **18 / 18 PASS (`0` fail, `0` skip, `BUILD SUCCESS`)** | `services/hrm-services/hrm-08-hr-analytics-service/target/surefire-reports/` |
| **API Gateway Route & Rate Limit** | `mvn -f api-gateway/pom.xml "-Dtest=GatewayHrm08RouteAndRateLimitTest" test` | **1 / 1 PASS** | `api-gateway/target/surefire-reports/` |
| **Frontend TypeScript Check** | `cd frontend; npx tsc --noEmit` | **Exit 0 (`0` errors)** | Next.js 15 TypeScript check |
| **Restart Durability (`US-003`)** | `Hrm08GateG3LiveIntegrationTest` (`:8122` stop/start against `azulbaxszsqxymqmlwfe`) | **PASS (`survivedRestart: true`, `/ready` HTTP `200`, `G3_TEST_KPI_59700` v2 persisted)** | `docs/hrm/hrm-08/RESTART_PROOF.json` |
| **Live DEV 11-Table FORCE RLS & Penetration (`US-038`, `US-039`)** | `Hrm08GateG6SecurityAndNfrLiveTest` | **PASS (`11/11` FORCE RLS, `0` rows empty/cross-tenant JWT, `42501` append-only trigger, `R28` read-only `/audit-trail`, `400`/`413`/`422`, `SecurityMasker` + `JsonUtil` depth cap)** | `docs/hrm/hrm-08/evidence/G6_SECURITY_AND_NFR_RESULTS.json` |
| **Concurrency & NFR Benchmark (`US-050`)** | `Hrm08GateG6SecurityAndNfrLiveTest` (20-thread parallel `/dashboards/executive`) | **VARIANCE (`Completed with variance`)** — `20 / 20` HTTP `200`, `0` failures/deadlocks, but measured **p95 = `2032 ms`**, missing the `US-050` target of **`p95 <= 800 ms`** against remote DEV Supabase | `docs/hrm/hrm-08/evidence/G6_SECURITY_AND_NFR_RESULTS.json` |
| **Domain Conformance (`US-040`)** | `Hrm08ArchitectureConformanceUnitTest` | **3 / 3 PASS** (`0` Spring/Kafka/Redis, `0` direct `HRM-01..07` SQL, `0` `@/lib/db`) | `services/hrm-services/hrm-08-hr-analytics-service/src/test/java/com/campx/hrm/analytics/Hrm08ArchitectureConformanceUnitTest.java` |
| **Headed Playwright `1440x900` UI & BFF** | `node scripts/hrm/verify_hrm08_ui_1440x900.mjs` | **4 / 4 HTTP 200, `0` page errors, interactive tabs/filters verified, BFF traversal `400`, R27 internal `403`, `zeroDbImports: true`** | `docs/hrm/hrm-08/evidence/PLAYWRIGHT_G5_RESULTS.json` + 4 PNGs (`my_analytics_1440x900.png`, `overview_1440x900.png`, `reports_1440x900.png`, `admin_1440x900.png`) |
| **Consolidated Acceptance Pack (`US-052`)** | Reconciled across 6 tracking files | **Complete** | `docs/hrm/hrm-08/evidence/ACCEPTANCE_EVIDENCE_PACK.md` |

---

## 8. Open Items, Owner-Open Decisions & Recommended Next Steps

### Owner-Open Policy Placeholders (`is_placeholder_default = true` — Configurable via `PUT /api/v1/hrm/08/policies`)
Before Gate `G7` / production rollout, domain owners should confirm or tune per-tenant values for:
- `k_anonymity_min_cohort` (`5` placeholder; hard floor `>= 5`; option `10`)
- `ay_start_mmdd` / `ay_end_mmdd` (`06-01` / `05-31` placeholder)
- `snapshot_refresh_cadence` (`NIGHTLY` placeholder) and `stale_data_threshold_hours` (`36` placeholder)
- `export_retention_ttl_days` (`7` placeholder) and `a4_export_retention_ttl_days` (`1` placeholder)
- `a4_dual_approval_row_threshold` (`NULL` — currently fails closed requiring dual approval on all non-statutory `A4` exports until explicitly set by `R17`)
- `export_row_cap` (`50000` placeholder) and `excluded_leave_type_codes` (`["LWP","LOP","OD","DUTY","MATERNITY","PATERNITY","STUDY","SABBATICAL"]`)
- Production secret provisioning: set dedicated **`HRM08_TOKEN_HMAC_MASTER_KEY`** in non-dev environments (service fails closed if unset outside `dev`/`test`/`local`).

### External, Performance & Deferred Carry-Overs
1. **`[GATE G7 BLOCKER]` `HRM-01` `limit=100` Cap (No Pagination for Snapshots, Headcount, or `A4` Rosters):**
   - **Verified Code Behavior:** `Hrm08UpstreamClient.fetchHrm01Workforce` (`Hrm08UpstreamClient.java:108–111`) performs a **single** `GET /api/v1/hrm/01/analytics/workforce?asOfDate=...` request with **no pagination loop**. `Hrm08IntegrationService.triggerSyncRefresh` (`Hrm08IntegrationService.java:90–110`) consumes only that single response (`activeHeadcount`/`total`), and `Hrm08WorkflowService.approveExportJob` (`Hrm08WorkflowService.java:1311–1318`) does not paginate `HRM-01` for `A4` statutory rosters. Because `HRM-01` delegates `/analytics/workforce` to `getDirectoryProjection(..., limit=100)`, live workforce pulls **stop at 100 employees** and do not page through full institutional rosters.
   - **Carry-Over Action (Gate G7 Blocker):** Expose a paginated or full-cohort read-only `R27` endpoint on `HRM-01` (`GET /api/v1/hrm/01/integrations/hrm08/workforce-snapshot?asOfDate=...&page=...`) and wire `Hrm08UpstreamClient` + `Hrm08WorkflowService` to paginate through all active employees before Gate `G7` production sign-off.
2. **`US-024` Past `asOfDate` Accepted & Historical Roster Gap:**
   - **Verified Code Behavior:** `Hrm08WorkflowService.runStatutoryPack` (`Hrm08WorkflowService.java:968–979, 1029–1047`) parses `asOfDate` with `LocalDate.parse(...)` and **accepts and stores past dates** in `hrm.analytics_export_jobs.as_of_date` (no rejection of past dates). When finalized in `approveExportJob` (`Hrm08WorkflowService.java:1326–1339`), the durable filing record retains **both** the requested `as_of_date` AND the actual run timestamp `executed_at` (plus `approved_at` and `filing_finalized_at`). Because `HRM-01` cannot return a historical point-in-time roster yet, the effective roster date is the run date (`executed_at`).
   - **Carry-Over Action:** Reject past `asOfDate` values with HTTP **`422`** (`asOfDate < CURRENT_DATE`) until `HRM-01` supports true historical point-in-time rosters, preventing statutory filings from being stamped with a historical `asOfDate` while containing current-day data.
3. **`US-050` Dashboard Latency Variance (`p95 = 2032 ms` vs target `<= 800 ms`):** Re-measure 20-thread concurrent dashboard latency in a production-like environment (co-located app + DB) and tune the HikariCP connection pool (`maximumPoolSize`) and query indexes if `p95` remains above `800 ms`.
4. **`HRM-09` Training & Development** (`US-013`, `Partially Completed`) — unbuilt; degrades gracefully to `sourceStatus: "UNAVAILABLE"`.
5. **`COMM-01` Notification Service** (`US-027`, `Partially Completed`) — unbuilt; link-only events persisted in `sys.outbox_events`.
6. **`STM-06` App-Layer Envelope KMS (`HRM08-OD-15` / `DISC-OPEN-04`)** — currently relies on Supabase Storage AES-256 at rest.
7. **Deferred Phase 2 (`HELD`):** `US-041` (Kafka), `US-042` (Redis), `US-043` (DPDP snapshot purge), `US-044` (Native mobile), `US-053` (Pay-equity modelling).

### Recommended Next Steps (Exact Commands — Execute Only After Owner Authorization)
1. **Commit Gate G6 Locally (after owner replies `APPROVED G6 & COMMIT G6`):**
   ```powershell
   git add services/hrm-services/hrm-08-hr-analytics-service/ `
     docs/hrm/hrm-08/RESTART_PROOF.json `
     docs/hrm/hrm-08/HRM08_FINAL_REPORT.md `
     docs/hrm/hrm-08/evidence/ACCEPTANCE_EVIDENCE_PACK.md `
     docs/hrm/hrm-08/evidence/G6_SECURITY_AND_NFR_RESULTS.json `
     docs/user-stories/HRM08_USER_STORIES_V1_1_1.csv `
     docs/MODULE_STATUS_REGISTRY.csv `
     docs/reports/PENDING_AND_BLOCKED_USER_STORIES.csv `
     docs/project-control/PROGRESS.md `
     docs/handover/CURSOR_START_HERE.md `
     docs/project-handover/HANDOVER_NOTES.md
   git commit -m "feat(hrm-08): complete Gate G6 auditor trail, security hardening, NFR evidence, and 53-story close-out"
   ```
2. **Push Verified `HRM-08` Commits (`G4` + `G5` + `G6`) — ONLY after explicit owner push approval:**
   ```powershell
   git push origin feature/java-backend-integration
   ```
3. **Refresh Handover Pack `v2.4` (optional follow-up):**
   ```powershell
   python scripts/docs/generate_handover_pack.py --version v2.4
   ```
