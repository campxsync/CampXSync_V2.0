# CADM-06 Slice S0 — Foundation, Migration & Hash Proof

**Target DB:** Development Supabase `azulbaxszsqxymqmlwfe` (never staging or production)  
**Migration:** `database/migrations/20261204200000_cadm06_foundation_keys_and_schema.sql`  
**Rollback:** `database/migrations/20261204200000_rollback__cadm06_foundation_keys_and_schema.sql`

## Non-CADM-06 Permission Hash Proof (Before vs After)

| Check | Before Count | Before MD5 | After Count | After MD5 | Match |
|---|---|---|---|---|---|
| `iam.permissions` (non-`cadm06.%`) | 701 | `164ccf96cf1224b663bcd7f0b5b44c2d` | 701 | `164ccf96cf1224b663bcd7f0b5b44c2d` | **YES** |
| `iam.role_template_permissions` (non-`cadm06.%`) | 2298 | `58010fd6982dd471cef3b2c0bad3d3ec` | 2298 | `58010fd6982dd471cef3b2c0bad3d3ec` | **YES** |
| `iam.role_permissions` (non-`cadm06.%`) | 291720 | `e42f80c80b141817f6585556e87d86c0` | 291720 | `e42f80c80b141817f6585556e87d86c0` | **YES** |

## Additive `cadm06.*` Counts
- `cadm06.*` permissions: **6** (`cadm06.view`, `cadm06.run`, `cadm06.export`, `cadm06.manage-college-settings`, `cadm06.view-history-all`, `cadm06.view-history-own`).
- `cadm06.*` role template grants: **18** (`R04` College Admin 6, `R05` Principal 4, `R08` Head of Department 4, `R31` Registrar 4).
- Denied roles (`R01`, `R02`, `R03`, `R07`, `R10`, `R24`, `R28`, `R34`, `R35`, `R38`, `R39`): **0** grants.

## Metadata-Only `cadm06` Schema & Forced Row-Level Security (`D-01`)
- `cadm06.college_report_settings`: `relrowsecurity = true`, `relforcerowsecurity = true`.
- `cadm06.report_run_history`: `relrowsecurity = true`, `relforcerowsecurity = true`.
- Zero result-row, source-payload, or export-payload columns. Zero `cadm06` audit tables.
