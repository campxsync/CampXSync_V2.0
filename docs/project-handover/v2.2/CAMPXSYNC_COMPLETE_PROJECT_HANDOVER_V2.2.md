# CampXSync Complete Project Handover V2.2

**Authoritative Platform-Wide ERP Source of Truth — Updated for HRMS Wave (`HRM-01` through `HRM-04`)**

- **Version & Date:** `V2.2` · `2026-12-10`
- **Working Branch & Tip:** `feature/java-backend-integration` @ `17840b87` (following `HRM-01` `:8115`, `HRM-02` `:8116`, `HRM-03` `:8117`, `HRM-04` `:8118`)
- **Target Database:** DEV Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`) · **Banned:** `kpwdvvcschankgggitnj` · **Forbidden:** `ekspahbsbwdpraaqfqui`
- **Preserved Prior Packages:** `docs/project-handover/v2/`, `docs/project-handover/v2.1/`
- **Index:** [PROJECT_DOCUMENTATION_INDEX.md](./PROJECT_DOCUMENTATION_INDEX.md)

---

## 1. Executive Summary & Platform Status

CampXSync is a multi-tenant College ERP & Student Lifecycle Management platform following the target transactional architecture:
`Next.js 15 UI / BFF (zero @/lib/db for new work) → API Gateway (:8080, HMAC) → Java 1.8 Microservices (JDK HttpServer) → Supabase PostgreSQL (azulbaxszsqxymqmlwfe, FORCE Row-Level Security (RLS)) → Intelligence Layer`

### Domain Matrix (As of 2026-12-10)
| Domain | Built on Tip? | Runtime / DEV Status | Notes |
|---|---|---|---|
| **IADM 01–08** | YES | DEV Verified | Preserved from V2.1 baseline (`:8099`–`:8106`) |
| **CADM 01–06, 08** | YES | Constrained DEV Verified | Preserved from V2.1 baseline (`:8107`–`:8114`) |
| **CADM-07** | **CONFLICTING** (per V2.1) | See V2.1 reconciliation | Preserved untouched from V2.1 audit |
| **STM 02–06 / ACD 01–10** | YES | DEV Verified / Partial | Preserved from V2.1 baseline (`:8083`–`:8098`) |
| **HRM-01 Employee Information** | **YES** (`:8115`) | **Built in DEV** | `65` stories (`14 Demo-verified / 47 API-ready / 4 HELD`) |
| **HRM-02 Leave Management** | **YES** (`:8116`) | **Built (DEV Verified)** | `78` stories (`15 Demo-verified / 58 API-ready / 5 HELD`) |
| **HRM-03 Attendance Management** | **YES** (`:8117`) | **Built (DEV Verified) w/ carry-over** | `81` stories (`13 Demo-verified / 54 API-ready / 9 Partial / 5 HELD`) |
| **HRM-04 Performance Management** | **YES** (`:8118`) | **Built (DEV Verified)** | `68` stories (`12 Demo-verified / 52 API-ready / 4 HELD`) |
| **HRM-05 – HRM-09 / FIN / EXM** | NO | Queued / Not Started | Next queued: `HRM-05` Payroll Fixation (`:8119`) |

---

## 2. HRMS Wave Summary (`HRM-01` through `HRM-04`)

| Module | Port & Gateway Prefix | Database & `FORCE RLS` | Tests & Evidence |
|---|---|---|---|
| **HRM-01** Employee Information | `:8115` (`/api/v1/hrm/01/*`) | `14` tables (`7 hrm.*` + `7 core.*`), all `FORCE Row-Level Security (RLS)` | `9/9` Maven (`8` unit/sec + `1` live DEV RLS/SoD), `tsc=0`, `RESTART_PROOF.json`, `8/8` headed Playwright (`RESULTS.json`), Stitch `2415155082611659132` |
| **HRM-02** Leave Management | `:8116` (`/api/v1/hrm/02/*`) | `15` `hrm.*` leave/balance/holiday tables, all `FORCE Row-Level Security (RLS)` + append-only triggers (`leave_ledger`, `leave_history`) + double-credit unique guards | `15/15` Maven (`8+1+2+4`) + `15/15` `GatewayRateLimiterTest`, `tsc=0`, `RESTART_PROOF.json`, `8/8` + `6/6` click-through headed Playwright, Stitch `10088125188926156681` |
| **HRM-03** Attendance Management | `:8117` (`/api/v1/hrm/03/*`) | `16` `hrm.*` attendance tables, all `FORCE Row-Level Security (RLS)` + append-only triggers (`attendance_punches`, `adjustments`, `history`) + monthly partitions `p202610`–`p202712` | `14/14` Maven (`10+1+1+2`) + `15/15` `GatewayRateLimiterTest`, `tsc=0`, `RESTART_PROOF.json`, `8/8` headed Playwright + `click_01_faculty_regularization`, Stitch `334720232683809107` |
| **HRM-04** Performance Management | `:8118` (`/api/v1/hrm/04/*`) | `10` `hrm.perf_*` tables, all `FORCE Row-Level Security (RLS)` + explicit `College Admin (R04)` RLS denial (`D-RBAC-M12`) + append-only trigger (`perf_snapshots`) | `8/8` Maven (`7+1` live DEV RLS/SoD/workflow) + `58/58` `campx-logger`, `tsc=0`, `RESTART_PROOF.json`, `8/8` headed Playwright (`RESULTS.json`), Stitch `882646247858708107` |

**Combined HRMS Totals:** `292` reconciled user stories across `HRM-01`–`HRM-04`: **`54 Demo-verified`**, **`211 API-ready`**, **`9 Partial`**, and **`18 HELD`**.

---

## 3. Shared Platform Enhancements Delivered During `HRM-01`–`HRM-04`

1. **Dual-Secret HMAC Key Rotation (`GatewayHmacVerifier` in `logger/`):** Supports simultaneous `CAMPX_INTERNAL_SECRET` (current) and `CAMPX_INTERNAL_SECRET_PREVIOUS` (previous) verification without dropping in-flight requests (`HRM-03 US-081`, `HRM-04 US-067`).
2. **Non-Kafka Transactional Outbox Dispatchers (`Hrm03OutboxDispatcher`, `Hrm04OutboxDispatcher`):** Polls `sys.outbox_events` via `PostgresOutboxRepository` + `OutboxRetryPolicy` with bounded exponential backoff and `sys.dead_letter_events` quarantine while Kafka remains `HELD`.
3. **Zero-Trust `SecurityMasker` & RFC 7807 `ProblemJson`:** All four HRMS services enforce `SET LOCAL ROLE authenticated` + `request.jwt.claims` + `prepareThreshold=0` on HikariCP, redact tokens/PII/narratives via `SecurityMasker`, and emit `application/problem+json` envelopes.
4. **Empty-Default Middleware Allowlists (`frontend/src/middleware.ts`):** `CAMPX_HRM01_ALLOWLIST`, `CAMPX_HRM02_ALLOWLIST`, `CAMPX_HRM03_ALLOWLIST`, and `CAMPX_HRM04_ALLOWLIST` default to `""` (deny all) in code, with non-production overrides injected by `scripts/dev/start_stack.ps1`.
5. **Segregation of Duties (`D-RBAC-M13`) & `College Admin (R04)` Exclusion (`D-RBAC-M12`):** Enforced across Java services and PostgreSQL RLS (`requester != approver`, `Head of Department (R08)` escalations to `Principal (R05)`, `Principal (R05)` external-approval provenance recorded by `HR Manager (R17)`, and `College Admin (R04)` zero-access exclusion from `HRM-04`).

---

## 4. Next Queued Services

- **HRM-05 Payroll Fixation (`:8119`):** Consumes finalized leave LWP impact (`HRM-02`), attendance facts (`HRM-03`), and `P2` finalized appraisal ratings (`HRM-04`).
- **HRM-06 Recruitment & Onboarding**, **HRM-07 Exit & Separation**, **HRM-08 HR Analytics & Reports**, **HRM-09 Training & Development**.
