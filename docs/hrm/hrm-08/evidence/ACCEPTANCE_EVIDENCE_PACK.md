# HRM-08 HR Analytics & Reports Service (`:8122`) — Gate G6/G7 Acceptance Evidence Pack (`US-052`)

**Date:** 2026-12-19  
**Branch:** `feature/java-backend-integration`  
**Target Environment:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** ONLY (production `ekspahbsbwdpraaqfqui` & legacy staging `kpwdvvcschankgggitnj` hard-blocked in `Hrm08Database.java`).  
**Local Gate Commits:** `7471659b` (G0/G3 baseline) → `ce25f278` (G4) → `26dcd8e6` (G5 + Stitch UI) → Gate G6 (pending owner `APPROVED G6 & COMMIT G6`, zero push).

---

## 1. Story Reconciliation Summary (`53` Stories — `docs/user-stories/HRM08_USER_STORIES_V1_1_1.csv`)
| Status | Count | Story IDs |
|---|---|---|
| **Completed** | **44** | `US-001`–`US-012`, `US-014`–`US-026`, `US-028`–`US-039`, `US-045`–`US-049`, `US-051`–`US-052` |
| **Completed with variance** | **1** | `US-050` (20-thread concurrency `0` failures, but measured `p95 = 2032 ms` vs target `p95 <= 800 ms`) |
| **Partially Completed** | **2** | `US-013` (`HRM-09` Training unbuilt — graceful `UNAVAILABLE`), `US-027` (`COMM-01` unbuilt — link-only outbox intent persisted in `sys.outbox_events`) |
| **Architecture-Constraint** | **1** | `US-040` (verified by `Hrm08ArchitectureConformanceUnitTest`) |
| **HELD** | **5** | `US-041` (Kafka), `US-042` (Redis), `US-043` (Snapshot purge / DPDP), `US-044` (Native mobile), `US-053` (Pay-equity modelling) |

---

## 2. Automated Verification Matrix
| Check | Scope | Result | Evidence Artifact |
|---|---|---|---|
| **HRM-08 Full Maven Clean Suite** | `18` tests (G3, G4, G5, G6 Live DEV, Conformance, Privacy/Calendar, Tier Projection) | **18/18 PASS (`BUILD SUCCESS`)** | Surefire reports (`mvn clean test`) |
| **API Gateway Regression** | `GatewayHrm08RouteAndRateLimitTest` (`hrm08` 60/min & `hrm08-export` 10/min) | **1/1 PASS** | `api-gateway` Surefire |
| **Restart Durability Proof (`US-003`)** | Stop/start `:8122` against DEV `azulbaxszsqxymqmlwfe` | **PASS (`survivedRestart: true`)** | `docs/hrm/hrm-08/RESTART_PROOF.json` |
| **11-Table FORCE RLS & Penetration (`US-038`)** | `11/11` `FORCE RLS`, empty JWT `0` rows, cross-tenant `0` rows, append-only `42501`, `R28` read-only `/audit-trail`, malformed `X-College-Id` `400`, `>1MB` `413`, `EXPORT_ROW_CAP_EXCEEDED` `422` | **PASS (0 failures)** | `docs/hrm/hrm-08/evidence/G6_SECURITY_AND_NFR_RESULTS.json` |
| **20-Thread Concurrency & NFR (`US-039`, `US-050`)** | 20 parallel dashboard queries against `:8122` + DEV Supabase | **VARIANCE: 20/20 HTTP 200, 0 deadlocks, p95 `2032 ms` (misses `p95 <= 800 ms` target)** | `docs/hrm/hrm-08/evidence/G6_SECURITY_AND_NFR_RESULTS.json` |
| **Read-Only Conformance (`US-040`)** | Zero Spring Boot/Kafka/Redis, zero direct SQL to `HRM-01..07`, zero `@/lib/db` | **3/3 PASS** | `Hrm08ArchitectureConformanceUnitTest` |
| **Frontend Typecheck** | `cd frontend; npx tsc --noEmit` | **Exit 0 (0 errors)** | Next.js 15 TypeScript compiler |
| **Stitch UI & Headed Playwright `1440x900`** | Stitch `projects/1146753012265723044` (`4` screens); `/my/analytics`, `/college/hr-analytics/{overview,reports,admin}`, interactive tab/filter switches, BFF `400`/`403` | **4/4 HTTP 200, 0 page errors, `PLAYWRIGHT_G5_PASS`** | `docs/hrm/hrm-08/evidence/PLAYWRIGHT_G5_RESULTS.json`, `DESIGN_REFERENCE.md`, 4 PNGs |

---

## 3. Open Carry-Overs (External, Performance & Owner-Open)
1. **`[GATE G7 BLOCKER]` `HRM-01` `limit=100` Cap (No Pagination):** `Hrm08UpstreamClient.fetchHrm01Workforce` makes a single unpaginated call to `HRM-01` (`/analytics/workforce`, capped at `limit=100`) and `approveExportJob` does not paginate `HRM-01` for `A4` rosters. Must add paginated `HRM-01` snapshot endpoint and pagination loop in HRM-08 before Gate `G7` sign-off.
2. **`US-024` Past `asOfDate` Accepted & Historical Roster Gap:** `runStatutoryPack` currently accepts and stores past `asOfDate` values; the filing record retains both `as_of_date` and `executed_at` (effective roster date is `executed_at`). Reject past `asOfDate` values with HTTP `422` until `HRM-01` supports historical point-in-time rosters.
3. **`US-050` Dashboard Latency Variance (`p95 = 2032 ms` vs `<= 800 ms` target):** Re-measure in a production-like environment and tune the HikariCP connection pool if `p95` remains above `800 ms`.
3. **`HRM-09` Training & Development** not yet deployed (`US-013` degrades gracefully to `sourceStatus: "UNAVAILABLE"`).
4. **`COMM-01` Notification Service** not yet built (`US-027` persists link-only `ScheduledReportReady` & `RECONCILIATION_DRIFT` events in `sys.outbox_events` with `attachmentsCount: 0`).
5. **Owner-Open Policy Placeholders (`is_placeholder_default = true`):** `k=5`, `ay_start_mmdd='06-01'`, `export_retention_ttl_days=7`, `a4_export_retention_ttl_days=1`, `a4_dual_approval_row_threshold=NULL` (fails closed), `export_row_cap=50000`, `stale_data_threshold_hours=36` — all tenant-configurable by `R17` via `PUT /api/v1/hrm/08/policies`.
6. **Deferred / Held (`US-041`–`US-044`, `US-053`):** Kafka, Redis, automated snapshot purge/DPDP erasure, native mobile apps, and pay-equity modelling remain strictly `HELD`.
