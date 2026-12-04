# CADM-05 Close-Out Report (Campus Resources & Operations)

**Date:** 2026-12-04  
**Branch:** `feature/java-backend-integration` (local commits only, never pushed)  
**Agreement checked:** `docs/AGREEMENT_V2.1.md` (`Version: V2.1 – FINAL Agreement`)  
**Target Database:** Hosted Supabase DEV project `azulbaxszsqxymqmlwfe` only (production never accessed)

## 1. Reconciled Story Counts (36 Total)

- **Demo-verified:** **28** (`US-001`..`US-010`, `US-012`, `US-015`, `US-017`, `US-019`, `US-021`..`US-024`, `US-026`..`US-028`, `US-030`..`US-036`)
- **Partial:** **5** (`US-014`, `US-016`, `US-018`, `US-025`, `US-029`)
- **HELD:** **3** (`US-011`, `US-013`, `US-020`)
- **Per-story evidence:** `docs/cadm/cadm-05/evidence/CADM-05-US-001.md` .. `CADM-05-US-036.md`
- **CSV & Registry:** `docs/user-stories/CADM-05_Campus_Resources_User_Stories.csv` and `docs/MODULE_STATUS_REGISTRY.csv` (row 14)

## 2. Measured Results

- **Live 25-row campus search latency (`US-030`):** **`p95 = 469ms`** (`min = 393ms`, `max = 593ms` across 20 live `BFF → API Gateway → CADM-05 → IADM-01 → Supabase DEV` requests; unit test `p95 = 5ms`).
- **Service-level rate-limit burst (`US-029`):** HTTP `429 CADM05_RATE_LIMITED` triggered on burst beyond window limit in `Cadm05SecurityAndAuditTest`.
- **Headed `1440x900` Playwright verification (`scripts/demo/cadm05_headed_proof.mjs`):** **14/14 PASS** (`docs/cadm/cadm-05/evidence/headed/RESULTS.json`).
- **Live shared audit (`US-007`):** `audit.log_event` under `SET LOCAL ROLE authenticated` wrote row `aaf85d1b-37fc-445f-8717-df350efd7225` (`CADM05_ACTION_DENIED`) and read back from `audit.events`.
- **Non-`cadm05.*` permission hash proof:** `iam.permissions` (699, `1e384f386dd3776c250b7eb589f6651b`), `iam.role_template_permissions` (2290, `b7e361bb335efc3e1c1e8b84393d6795`), `iam.role_permissions` (290704, `da1d5000201a7ac965d466c5596cc1be`) — **identical before and after** (`docs/cadm/cadm-05/evidence/S0_MIGRATION_AND_HASH_PROOF.md`).

### Test Suites Run After Final Edit
- `cadm-05-campus-resources-service`: **10/10** passed (`CollegeScopeGuardTest`: 5, `SourceAdapterFailClosedTest`: 3, `Cadm05SecurityAndAuditTest`: 1, `Cadm05AllNineDeniedRolesAndPerfTest`: 1)
- `iadm-01-tenant-lifecycle-service`: **8/8** passed (`TenantLifecycleRbacTest`)
- `cadm-02-user-management-service`: **75/75** passed
- `cadm-03-roles-access-service`: **39/39** passed
- `cadm-04-directory-service`: **21/21** passed
- `timetable-management-service`: **50/50** passed
- `api-gateway`: **181/183** passed (2 pre-existing unrelated failures: `GatewaySubjectIntegrationTest.testRouteSubjectVersionDiffViaGateway` documented in CADM-04 close-out, and `GatewayInstituteAdminIntegrationTest.testNonPlatformRoleRejectedForOnboarding` on `:8095`)
- Frontend TypeScript check (`npx tsc --noEmit`): **0 errors**; `npm run build`: **succeeded**.

## 3. HELD & Partial Items (Honest Status & Unblock Conditions)

| Story | Status | Reason | What Unblocks It |
|---|---|---|---|
| `CADM-05-US-011` (Search active rooms) | `HELD` | `core.rooms` has 0 writers and no room-owning service contract (Step 0 D-3). | Owner designates room-owning service (Facilities or interim owner) and read-only contract. |
| `CADM-05-US-013` (Open a room detail) | `HELD` | Same as `US-011` (Step 0 D-3). | Same as `US-011`. |
| `CADM-05-US-020` (Separate read-only view of decommissioned resources) | `HELD` | `core.campuses` (`ACTIVE, SUSPENDED, INACTIVE, ARCHIVED`) and `core.rooms` (`ACTIVE, INACTIVE, MAINTENANCE`) have no `DECOMMISSIONED` status. | Source schema adds explicit `DECOMMISSIONED` status and owner approves separate read-only view (`CO-09`). |
| `CADM-05-US-014` (Principal views campuses and rooms) | `Partial` | Campus overview/detail `Demo-verified` (`05_r05_principal.png`); rooms view `HELD` on D-3. | Room-owning contract (`US-011`). |
| `CADM-05-US-016` (Registrar views campuses and rooms) | `Partial` | Campus overview/detail `Demo-verified` (`07_r31_registrar.png`); rooms view `HELD` on D-3. | Room-owning contract (`US-011`). |
| `CADM-05-US-018` (Operational availability, not timetable occupancy) | `Partial` | Displays `unknown` honestly; source tables lack `OPEN`/`CLOSED`/`OUT_OF_SERVICE` fields. | Owning service exposes explicit operational availability field (`D-7`). |
| `CADM-05-US-025` (Nine roles are denied in V1) | `Partial` | All 9 denied roles proven at API-level (`Cadm05AllNineDeniedRolesAndPerfTest`) + `R03`/`R10` in headed browser; 7 personas (`R07, R24, R28, R34, R35, R38, R39`) absent from `.env.audit`. | Add DEV test personas for the 7 missing roles if browser proof is desired. |
| `CADM-05-US-029` (Request-rate limits) | `Partial` | Service-level `Cadm05RateLimiter` proven (`429`); API Gateway has no rate limiter today. | Implement API Gateway rate limiter (carry-over). |

## 4. Changes Outside CADM-05
- `services/administration-services/iadm-01-tenant-lifecycle-service/`: added additive read-only `GET /api/v1/iadm/01/campuses` and `GET /api/v1/iadm/01/campuses/{id}` (Step 0 D-2).
- `database/migrations/20261204180000_cadm05_foundation_keys_and_iadm01_campus_read.sql` (+ rollback): additive `cadm05.*` keys and `plat.iadm01_list_campuses` / `plat.iadm01_get_campus`.
- `api-gateway/src/main/java/com/campx/gateway/config/GatewayConfig.java`: registered `/api/v1/cadm/05` → `http://localhost:8111/api/v1/cadm/05`.
- `frontend/src/middleware.ts`: added `CAMPX_CADM05_ALLOWLIST`-driven route guard for `/college/resources` and `/college/resources/*`.
- `scripts/dev/start_stack.ps1` & `scripts/dev/stop_stack.ps1`: added CADM-05 (`:8111`) launch and port cleanup.
- `docs/MODULE_STATUS_REGISTRY.csv`: updated `CADM-05` row (row 14).

## 5. Carry-Over Register (Listed Once)
1. **API Gateway rate limiter** (`US-029` enforced at CADM-05 service ingress today; Gateway-level limiter remains carry-over).
2. **Room-owning service & contract** (Step 0 D-3 / Facilities ownership decision; `US-011`, `US-013`, `US-014`, `US-016`).
3. **Decommissioned status & operational availability fields** (`US-020` HELD, `US-018` Partial).
4. **Missing DEV test personas** (`R07` Dean, `R24` Facility Manager, `R28` Auditor, `R34` Department Staff, `R35` Academic Records Officer, `R38` Provisioning/IAM Operator, `R39` Faculty Advisor) in `.env.audit`.
5. **Pre-existing `api-gateway` integration failures** (`GatewaySubjectIntegrationTest.testRouteSubjectVersionDiffViaGateway` and `GatewayInstituteAdminIntegrationTest.testNonPlatformRoleRejectedForOnboarding`).
