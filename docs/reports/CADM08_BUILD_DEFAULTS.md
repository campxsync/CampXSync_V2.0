# CADM-08 Integration & Data Sync — Build Defaults

**Date:** 2026-12-07 (updated after owner decisions 1, 2, 4)  
**Blueprint:** V1.1 (`D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-08_Integration_Data_Sync_Blueprint_V1.1.md`)  
**Step 0 authority:** `docs/reports/CADM08_STEP0_REPORT.md`  
**Owner decisions:** `docs/reports/CADM08_OWNER_DECISIONS_2026-12-07.md`

## Chosen defaults (and why)

| Setting | Value | Why |
|---|---|---|
| Service name | `cadm-08-integration-service` | Matches CADM-05/06/07 folder convention |
| Service port | **8114** | Step 0 next free candidate; re-checked unclaimed before use |
| Gateway route | **`/api/v1/cadm/08`** | Step 0 next free prefix; registered in `GatewayConfig` |
| Permission key prefix | `cadm08.*` | Additive; Step 0 found no existing `cadm08.*` |
| Schema | `cadm08` with `operation_history` only | Metadata (CO-17); FORCE RLS; no payloads/secrets |
| UI route | `/college/integrations` | CADM-05/06 college desk pattern |
| BFF | `/api/college/integrations` | Gateway-only; rejects client `collegeId` |
| Role allowlist env | `CAMPX_CADM08_ALLOWLIST` | **Service/production default: empty (denies all).** Non-prod `start_stack.ps1` sets **`R04,R05`** when unset (owner decision 4). Registrar (**R31**) not allowlisted until a real import contract exists. |
| Eligible allowlisted roles (non-prod) | College Admin (**R04**), Principal (**R05**) | Owner decision 4; R31 waits for destination contract |
| Offline key matrix | R04 manage/import; R05 view-only | Existing `cadm08.*` keys already separate view from manage — no new keys |
| Test fixture flag | `CAMPX_CADM08_TEST_FIXTURE` / `-Dcampx.cadm08.testFixture` | Code default **off**. Non-prod `start_stack.ps1` sets **true** when unset so fixture import can exercise history. |
| History save flag | `CAMPX_CADM08_HISTORY_SAVE` / `-Dcampx.cadm08.historySave` | Code/production default **off**. Non-prod DEV `start_stack.ps1` sets **true** (owner decision 1). No staging config in repo. |
| Real flows flag | `CAMPX_CADM08_REAL_FLOWS` / `-Dcampx.cadm08.realFlows` | **Default off**. Real import/export/connection-test stay disabled. |
| Gateway rate group | `cadm08` | Registered in `GatewayRateLimiter` (US-048) |
| Synchronous intake bound | 256 KiB decoded | Fail-closed stub bound — not a destination contract limit |
| Allowed intake MIME | `text/csv`, `application/json`, `text/plain` | Narrow V1; archives refused until owner limits exist |
| Fixtures | `CADM08_TEST_SYNTHETIC_IMPORT_REQUEST`, `CADM08_TEST_SYNTHETIC_DESTINATION_RESPONSE`, `CADM08_TEST_SYNTHETIC_EXPORT_CONTRACT` | Isolated; never in real catalogue |
| Empty catalogue text | `No integrations are currently available for this college.` | Approved empty-state wording for V1 |
| History empty text | `No saved integration history is available for this college.` | Shown when no rows |
| Kafka / queue / worker | **Not used** | Step 0 + blueprint: deferred |
| Export owner | **CADM-06** (decision 2, recorded) | CADM-08 does not own exports; screen stays disabled |
| Legacy ADM-02 imports | Inventory only; not reused | In-memory simulation on :8082 |

## Environment matrix

| Setting | Service code default | Non-prod `start_stack.ps1` when unset | Production |
|---|---|---|---|
| `CAMPX_CADM08_ALLOWLIST` | empty | `R04,R05` | empty (no prod config enables it) |
| `CAMPX_CADM08_HISTORY_SAVE` | false | true | false |
| `CAMPX_CADM08_TEST_FIXTURE` | false | true | false |
| `CAMPX_CADM08_REAL_FLOWS` | false | false | false |

## Still switched off

1. Real flows (`CAMPX_CADM08_REAL_FLOWS=false`).  
2. Export UI/API informational denial only (CADM-06 is owner; IADM-05 policy path not built).  
3. Production history saving (retention carry-over).  
4. Registrar (**R31**) allowlist entry (awaits destination contract).
