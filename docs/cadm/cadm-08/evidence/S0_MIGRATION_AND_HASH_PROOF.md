# CADM-08 Slice S0/S2 — Migration & Hash Proof

**Target DB:** Development Supabase `azulbaxszsqxymqmlwfe` (never production)  
**Migration file:** `database/migrations/20261207180000_cadm08_foundation_keys_and_schema.sql`  
**Applied via:** Supabase MCP `apply_migration` name `cadm08_foundation_keys_and_schema` on 2026-12-07

## Non-CADM-08 Permission Hash Proof (Before vs After)

| Check | Before Count | Before MD5 | After Count | After MD5 | Match |
|---|---|---|---|---|---|
| `iam.permissions` (non-`cadm08.%`) | 723 | `da3135531ba3363f784fa73fc057acfe` | 723 | `da3135531ba3363f784fa73fc057acfe` | **YES** |

Additive only: non-`cadm08.%` permission vocabulary unchanged.

## Additive `cadm08.*` Keys (7)

- `cadm08.view`
- `cadm08.import`
- `cadm08.export`
- `cadm08.manage`
- `cadm08.history.view.all`
- `cadm08.history.view.own`
- `cadm08.connector.manage`

Role templates: College Admin (**COLLEGE_ADMIN** / R04) all 7; Principal (**PRINCIPAL** / R05) view + history.own; Registrar (**REGISTRAR** / R31) view + import + history.own. No HOD (**R08**) grants.

## Schema & Forced Row-Level Security

- Schema `cadm08` created.
- Table `cadm08.operation_history` (metadata only: ids, roles, kind, contract code, outcome, correlation, error code, timestamps — **no payloads / secrets**).
- `relrowsecurity = true`, `relforcerowsecurity = true`.
- Policy scopes by `tenant_id` + `college_id` from `request.jwt.claims`.
- Writing remains gated by `CAMPX_CADM08_HISTORY_SAVE` (default off / SWITCH-OFF).
