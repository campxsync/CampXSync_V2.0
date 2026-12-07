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
| Offline key matrix | R04 manage/import; R05 view + `cadm08.import` (narrow start for course catalogue only; not manage/connector) | Existing `cadm08.import` key; Principal (R05) granted in DEV IAM; course start gated to R05 in code |
| Test fixture flag | `CAMPX_CADM08_TEST_FIXTURE` / `-Dcampx.cadm08.testFixture` | Code default **off**. Non-prod `start_stack.ps1` sets **true** when unset so fixture import can exercise history. |
| History save flag | `CAMPX_CADM08_HISTORY_SAVE` / `-Dcampx.cadm08.historySave` | Code/production default **off**. Non-prod DEV `start_stack.ps1` sets **true** (owner decision 1). No staging config in repo. |
| Real flows flag | `CAMPX_CADM08_REAL_FLOWS` / `-Dcampx.cadm08.realFlows` | **Service/production default off.** Non-prod `start_stack.ps1` sets **true** when unset after Gateway limiter verified (`docs/reports/GATEWAY_RATE_LIMITER_REPORT.md`). Enabling in any other environment must follow that report. |
| Gateway rate groups | `cadm08-import`, `cadm08-export`, `cadm08-connection-test`, `acd01-bulk` | Built/verified Prompt 6; agent defaults pending owner confirmation (`acd01-bulk` 6/min burst 2; `cadm08-import` 10/min burst 3; per Gateway instance) |
| Course import start role | Principal (**R05**) only | Owner Option A; College Admin (**R04**) sees entry + plain denial (needs course-write / `acd03.write`) |
| Course import intake | CSV text in request body | **Agent default pending owner confirmation.** Browser pastes or chooses a `.csv`/text file and sends text only; CADM-08 never stores the file. Binary / spreadsheet / archive stay disabled without an approved malware scanner. |
| Course import limits | Read `CAMPX_ACD01_BULK_MAX_ROWS` / `CAMPX_ACD01_BULK_MAX_BODY_BYTES` (defaults 25 / 65536) | From ACD-01 published contract — not hard-coded forever |
| Gateway rate group (legacy desk) | `cadm08` | Still registered for desk paths (US-048) |
| Synchronous intake bound | 256 KiB decoded (fixture path) | Fixture bound; course import uses ACD-01 contract limits |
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
| `CAMPX_CADM08_REAL_FLOWS` | false | true (only after limiter report; see above) | false |

## Still switched off / pending owner

1. Production real flows (stay false). Enabling outside non-prod must follow `GATEWAY_RATE_LIMITER_REPORT.md`.  
2. Export UI/API informational denial only (CADM-06 is owner; IADM-05 policy path not built).  
3. Production history saving (retention carry-over).  
4. Registrar (**R31**) allowlist entry for CADM-08 (not allowlisted in non-prod; course import start is Principal-only anyway).  
5. Owner confirmation of rate/burst defaults and CSV-text-only intake (vs future scanned file types).  
6. Secret-management facility for connectors.
