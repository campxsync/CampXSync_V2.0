# CADM-08 Integration & Data Sync — Build Defaults

**Date:** 2026-12-07  
**Blueprint:** V1.1 (`D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-08_Integration_Data_Sync_Blueprint_V1.1.md`)  
**Step 0 authority:** `docs/reports/CADM08_STEP0_REPORT.md`

## Chosen defaults (and why)

| Setting | Value | Why |
|---|---|---|
| Service name | `cadm-08-integration-service` | Matches CADM-05/06/07 folder convention |
| Service port | **8114** | Step 0 next free candidate; re-checked unclaimed before use |
| Gateway route | **`/api/v1/cadm/08`** | Step 0 next free prefix; registered in `GatewayConfig` |
| Permission key prefix | `cadm08.*` | Additive; Step 0 found no existing `cadm08.*` |
| Schema | `cadm08` with `operation_history` only | SWITCH-OFF metadata (CO-17); FORCE RLS; no payloads/secrets |
| UI route | `/college/integrations` | CADM-05/06 college desk pattern |
| BFF | `/api/college/integrations` | Gateway-only; rejects client `collegeId` |
| Role allowlist env | `CAMPX_CADM08_ALLOWLIST` | Empty by default in service (denies all). Local `start_stack.ps1` sets `R04,R05,R31` when unset for headed demos (same pattern as CADM-07). |
| Eligible roles | College Admin (**R04**), Principal (**R05**), Registrar (**R31**) | Matrix §9; HOD (**R08**) excluded (college-only; Gateway does not forward department id) |
| Test fixture flag | `CAMPX_CADM08_TEST_FIXTURE` / `-Dcampx.cadm08.testFixture` | **Default off**. Enables three synthetic fixtures only. |
| History save flag | `CAMPX_CADM08_HISTORY_SAVE` / `-Dcampx.cadm08.historySave` | **Default off** (SWITCH-OFF CO-17) until owner approval |
| Real flows flag | `CAMPX_CADM08_REAL_FLOWS` / `-Dcampx.cadm08.realFlows` | **Default off**. Real import/export/connection-test stay disabled. |
| Gateway rate group | `cadm08` | Registered in `GatewayRateLimiter` (US-048) |
| Synchronous intake bound | 256 KiB decoded | Fail-closed stub bound recorded here — not a destination contract limit |
| Allowed intake MIME | `text/csv`, `application/json`, `text/plain` | Narrow V1; archives refused until owner limits exist |
| Fixtures | `CADM08_TEST_SYNTHETIC_IMPORT_REQUEST`, `CADM08_TEST_SYNTHETIC_DESTINATION_RESPONSE`, `CADM08_TEST_SYNTHETIC_EXPORT_CONTRACT` | Isolated; never in real catalogue |
| Empty catalogue text | `No integrations are currently available for this college.` | Approved empty-state wording for V1 |
| History empty text | `No saved integration history is available for this college.` | Shown when history save is off or no rows |
| Kafka / queue / worker | **Not used** | Step 0 + blueprint: deferred |
| Export | Disabled with IADM-05 policy-path reason | Export HELD |
| Legacy ADM-02 imports | Inventory only; not reused | In-memory simulation on :8082 |

## Switched off by default

1. Operation-history writing (`CAMPX_CADM08_HISTORY_SAVE=false`) — tables exist with FORCE RLS but writers are gated.  
2. Real flows (`CAMPX_CADM08_REAL_FLOWS=false`).  
3. Synthetic fixture profile (`CAMPX_CADM08_TEST_FIXTURE=false`) except when explicitly enabled for tests/demos.  
4. Export UI/API remains informational denial only.
