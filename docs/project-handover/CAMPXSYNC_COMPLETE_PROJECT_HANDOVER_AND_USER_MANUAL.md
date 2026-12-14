# CampXSync Project Handover & User / Operator Manual (V2.3)

- **Version & Snapshot:** `V2.3`
- **Inspection date:** `2026-12-14`
- **Working Branch & HEAD:** `feature/java-backend-integration` @ `6a31a17a`
- **Target Environment:** DEV Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`)
- **Forbidden Environments:** Production `ekspahbsbwdpraaqfqui` · Legacy Staging `kpwdvvcschankgggitnj` (BANNED)
- **Authoritative Full Handover:** [CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_V2.3.md](./v2.3/CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_V2.3.md) · **Index:** [PROJECT_DOCUMENTATION_INDEX.md](./v2.3/PROJECT_DOCUMENTATION_INDEX.md)
- **Archived Packs:** `docs/project-handover/v2/`, `docs/project-handover/v2.1/`, `docs/project-handover/v2.2/`

---

## 1. Executive Summary (As of 2026-12-14)

CampXSync is a multi-tenant College ERP & Student Lifecycle Management platform following the transactional architecture:
`Next.js 15 UI / BFF (zero @/lib/db for new work) -> API Gateway (:8080, JWT + HMAC) -> Java 1.8 Microservices (JDK HttpServer) -> Supabase PostgreSQL (azulbaxszsqxymqmlwfe, FORCE RLS) -> Intelligence Layer / sys.outbox_events`

### Active Wave Highlights
- **Active Wave:** HRMS Wave (`HRM-01` through `HRM-08`) on `feature/java-backend-integration` against DEV Supabase `azulbaxszsqxymqmlwfe`.
- **Completed & DEV-Verified (`HRM-01` .. `HRM-07`, `:8115`–`:8121`):**
  - **HRM-01** Employee Information (`:8115`): `65` stories (`14` Demo-verified / `47` API-ready / `4` HELD), `14` `FORCE RLS` tables, additive HRM-07 Option A hooks live.
  - **HRM-02** Leave Management (`:8116`): `78` stories (`15` Demo-verified / `58` API-ready / `5` HELD), `15` `FORCE RLS` tables + append-only ledger/history triggers.
  - **HRM-03** Attendance Management (`:8117`): `81` stories (`13` Demo-verified / `54` API-ready / `9` Partial / `5` HELD), `16` `FORCE RLS` tables + monthly partitions `p202610`–`p202712`.
  - **HRM-04** Performance Management (`:8118`): `68` stories (`7` Demo-verified / `43` API-ready / `14` Partial / `4` HELD), `10` `FORCE RLS` tables (`R04` explicitly denied per `D-RBAC-M12`).
  - **HRM-05** Payroll Fixation (`:8119`): `64` stories (`17` Demo-verified / `34` API-ready / `4` Partial / `4` Moved to `FIN-04` / `1` Arch / `4` HELD), Stitch UI closed (`12/12` desktop + `5/5` mobile Playwright), `32/32` Maven PASS, additive HRM-06/07 hooks live.
  - **HRM-06** Recruitment & Onboarding (`:8120`): `45` stories (`10` Demo-verified / `30` API-ready / `1` Arch / `4` HELD), `13` `FORCE RLS` tables, `R40 CANDIDATE` ratified (`4ea3a276`, `R30 GUEST` preserved).
  - **HRM-07** Exit Management (`:8121`): Gate `G6` complete (`2eb2707b` -> `f9f7d574` -> `f3abdff8` -> `53fe551c`, reconciled in `6a31a17a`); `47` stories (`37` Completed / `1` Arch / `5` Partial / `4` HELD); `13` `hrm.exit_*` `FORCE RLS` tables + `3` append-only SQLState `42501` triggers; `IT_MANAGER = R41` (`CXS-RBAC-AMD-HRM07-01`), `19` canonical `hrm07.*` keys, `R31` escalated `E3`, `hrm07-verify` (15/min burst 5), `16/16` Maven, `62/62` Gateway, `144/144` STM-06, `7/7` headed Playwright `1440x900`, `tsc --noEmit` 0 errors, `RESTART_PROOF.json` PASS.
- **Paused Mid-Wave (`HRM-08`, `:8122` Reserved):** Gate `G0` (`US-051`) complete (`docs/hrm/hrm-08/STEP0_INVENTORY_REPORT.md`); Gate `G3` SQL migrations drafted on disk (**NOT APPLIED TO DEV**).

---

### Registered Domain Summary (`docs/MODULE_STATUS_REGISTRY.csv`: 52 Modules)
| Domain | Modules | Discovered Ports | Status Breakdown |
|---|---:|---|---|
| **`ACD`** | 10 | `:8083`, `:8084`, `:8085`, `:8086`, `:8087`, `:8088`, `:8089`, `:8090`, `:8091`, `:8092` | Built in DEV: 8, Built in DEV (bulk-import contract published; CADM-08 consumer live non-prod): 1, Built in DEV (alias for CADM-09): 1 |
| **`ADM`** | 2 | `:8081`, `:8082` | Built in DEV: 2 |
| **`AI`** | 1 | — | Not started: 1 |
| **`API`** | 1 | `:8080` | Built in DEV (data-movement rate limiter verified): 1 |
| **`CADM`** | 9 | `:8087`, `:8099`, `:8107`, `:8108`, `:8109`, `:8110`, `:8111`, `:8112`, `:8113`, `:8114` | Built in DEV: 4, Demo-verified: 3, Built in DEV (constrained V1): 1, Built in DEV (first real integration live in non-prod): 1 |
| **`COMM`** | 1 | — | Not started: 1 |
| **`EXAM`** | 1 | — | Not started: 1 |
| **`FAC`** | 1 | — | Not started: 1 |
| **`HRM`** | 7 | `:8115`, `:8116`, `:8117`, `:8118`, `:8119`, `:8120`, `:8121` | Built (DEV Verified) with carry-over: 3, Built in DEV: 1, Built (DEV Verified): 1, Built (DEV Verified - Stitch UI & Evidence Closed) with carry-over: 1, Built (DEV Verified - Gate G6 Complete) with carry-over: 1 |
| **`IADM`** | 8 | `:8099`, `:8100`, `:8101`, `:8102`, `:8103`, `:8104`, `:8105`, `:8106` | Demo-verified: 8 |
| **`IDN`** | 1 | — | Not started: 1 |
| **`STM`** | 10 | `:8093`, `:8094`, `:8095`, `:8096`, `:8097`, `:8098` | Demo-verified: 6, Built in DEV: 4 |

### Pre-Registry / In-Flight Modules
| Code | Name | Status | Port & Prefix | Planned UI Routes | Notes |
|---|---|---|---|---|---|
| `HRM-08` | HR Analytics & Reports | **Gate G0 Complete / G3 SQL Drafted (PAUSED)** | `:8122` (`/api/v1/hrm/08/*`, `hrm08` 60/min, `hrm08-export` 10/min) | `/my/analytics`, `/college/hr-analytics/overview`, `/college/hr-analytics/reports`, `/college/hr-analytics/admin` | `53` stories (`48` MVP / `5` HELD; `US-051` G0 done); `STEP0_INVENTORY_REPORT.md` complete; 2 G3 SQL migrations drafted on disk (NOT APPLIED TO DEV); `0/14` canonical `hrm08.*` keys live yet (`iam.api_clients` per-client `R27` isolation & `R05` institution vs. single-college scope confirmed in G0). |

---

---

## 2. Local Stack Operations & Discovered Port Map

```powershell
# Start full DEV stack via supervisor (requires >= 3 GB free RAM)
powershell -ExecutionPolicy Bypass -File scripts/dev/start_stack.ps1

# Check stack health
powershell -ExecutionPolicy Bypass -File scripts/dev/check_stack.ps1

# Stop stack safely (always kills supervisor before ports)
powershell -ExecutionPolicy Bypass -File scripts/dev/stop_stack.ps1

# Restart a single service
powershell -ExecutionPolicy Bypass -File scripts/dev/restart_service.ps1 <service-name>
```

### Discovered Stack Services & Ports (`scripts/dev/start_stack.ps1`)
| Service | Port |
|---|---:|
| `frontend` | `:3000` |
| `api-gateway` | `:8080` |
| `administration-service` | `:8081` |
| `student-service` | `:8081` |
| `academic-service` | `:8083` |
| `academic-service` | `:8084` |
| `academic-service` | `:8085` |
| `academic-service` | `:8086` |
| `academic-service` | `:8087` |
| `attendance-service` | `:8088` |
| `academic-service` | `:8089` |
| `lms-service` | `:8090` |
| `academic-service` | `:8091` |
| `analytics-service` | `:8092` |
| `student-service` | `:8093` |
| `student-service` | `:8096` |
| `student-service` | `:8098` |
| `administration-service` | `:8099` |
| `administration-service` | `:8100` |
| `administration-service` | `:8101` |
| `administration-service` | `:8102` |
| `administration-service` | `:8103` |
| `administration-service` | `:8104` |
| `administration-service` | `:8105` |
| `administration-service` | `:8106` |
| `administration-service` | `:8107` |
| `administration-service` | `:8108` |
| `administration-service` | `:8109` |
| `administration-service` | `:8110` |
| `administration-service` | `:8111` |
| `administration-service` | `:8112` |
| `administration-service` | `:8113` |
| `administration-service` | `:8114` |
| `hrm-service` | `:8115` |
| `hrm-service` | `:8116` |
| `hrm-service` | `:8117` |
| `hrm-service` | `:8118` |
| `hrm-service` | `:8119` |
| `hrm-service` | `:8120` |

### Fail-Closed Middleware Allowlists (`frontend/src/middleware.ts` — 14 Guards)
- `CAMPX_CADM04_ALLOWLIST`
- `CAMPX_CADM05_ALLOWLIST`
- `CAMPX_CADM06_ALLOWLIST`
- `CAMPX_CADM07_ALLOWLIST`
- `CAMPX_CADM08_ALLOWLIST`
- `CAMPX_CADM09_ALLOWLIST`
- `CAMPX_HRM01_ALLOWLIST`
- `CAMPX_HRM02_ALLOWLIST`
- `CAMPX_HRM03_ALLOWLIST`
- `CAMPX_HRM04_ALLOWLIST`
- `CAMPX_HRM05_ALLOWLIST`
- `CAMPX_HRM06_ALLOWLIST`
- `CAMPX_HRM07_ALLOWLIST`
- `CAMPX_HRM08_ALLOWLIST`

---

## 3. Next-Session Resume Steps

**Resume Point: `HRM-08` HR Analytics & Reports (`:8122`) — Gate G3 SQL Patch & Foundation**

1. **Zero DEV DB mutations have been executed for `HRM-08`.** The following drafted SQL files sit untracked on disk:
   - `database/migrations/20261214123000_hrm08_rbac_14_canonical_permissions.sql` (+ `.rollback.sql`)
   - `database/migrations/20261214124000_hrm08_foundation_schema_and_force_rls.sql` (+ `.rollback.sql`)
2. **Apply 2 pre-approved SQL patches BEFORE executing on DEV `azulbaxszsqxymqmlwfe`:**
   - **Patch 1 (`R27 CADM_06` RLS Tightening):** Restrict `R27 CADM_06` (`hrm08.institutional_reporting.consume`) RLS on `hrm.analytics_dept_aggregates` strictly to `sensitivity_tier = 'A1'`.
   - **Patch 2 (Full 14 Appendix A KPIs + DB Invariant Checks):** Seed all **14** canonical Appendix A KPIs (currently 11) and verify all DB checks before execution:
     - `k >= 5` (`k_anonymity_min_cohort >= 5`)
     - `a4_ttl <= general_ttl`
     - `second_approver_id <> requester_id` (dual-control SoD)
     - Finalized filing status transitions ONLY to `EXPIRED`
     - `REVOKE ALL FROM PUBLIC` on all `SECURITY DEFINER` helpers
     - `R29` (`REPORT_USER`) college/dept claim scoping + `NOT ILIKE 'APPRAISAL%'` exclusion
3. **Execute patched migrations on DEV ONLY** after owner confirmation, then complete Gate `G3` (`:8122` service scaffold, Gateway `hrm08` 60/min & `hrm08-export` 10/min limiters, G3 unit/live RLS tests) and proceed through `G4 -> G5 -> G6` (`48` MVP stories; `5` HELD: `US-041`–`US-044`, `US-053`).
4. **Git Policy:** Local commits only; never push without explicit owner authorization.

---
