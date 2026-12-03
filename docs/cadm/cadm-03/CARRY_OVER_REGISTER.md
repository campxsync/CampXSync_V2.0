# CADM-03 Carry-Over Register (Updated 2026-12-03)

## Items in Release 1 awaiting sign-off / test-only boundary

- **CADM-03-US-009 (Stitch vs live, `awaiting owner sign-off`):** Reworked shared shell (`access-shell.tsx`) and all 8 live screens (`s01`..`s08`) at `1440×900` against `docs/design/stitch/cadm-03/s01..s08/code.html`; measured in `docs/design/stitch/cadm-03/MATCH_REPORT.md` and captured in `docs/cadm/cadm-03/evidence/proof_pass/us009/SIDE_BY_SIDE.html`. Status remains `awaiting owner sign-off`.
  - **Remaining Stitch differences (cannot match without changing behaviour, data, or global app shell):**
    1. Global app font (`Outfit` / `Plus Jakarta Sans` from root layout) vs Stitch `Inter`.
    2. Horizontal `cadm03-access-nav` tab strip kept for `data-testid` navigation contract alongside left sidebar.
    3. Unbuilt Stitch-only mock controls omitted (`Export Schema`, `Export CSV`, `Export report`, `Batch actions`, `Batch Review`, `Toggle Empty State`, `Directory Metadata`, pagination).
    4. Real DEV data (UUIDs, 9 governed allowlist roles, live queue counts) instead of Stitch mock names/counts (`14/6/342`, `248` roles, `1,428` grants).
    5. Required Release 1 behaviour differences: inline US-026 rejection-reason input per row in Approvals; optional US-033 `Valid from`/`Valid to` date inputs in New Request; real RBAC instead of Stitch persona-preview toggles in Delegations.
- **CADM-03-US-028 (Unconfirmed timeout state, `Test-verified`):** Proven at service level via `Cadm03UnconfirmedTimeoutTest` (injects `SQLException` in `callAssignRole` after `APPLYING` and before confirmation; asserts `503 CADM03_UNCONFIRMED` and `UNCONFIRMED` status, never `ACTIVE`). Not exercised against a live external IAM timeout because `plat.cadm03_assign_role` shares the PostgreSQL transaction with no external HTTP IAM service.
- **CADM-03-US-041 (Close-out umbrella, `Partial`):** Remains `Partial` solely pending owner sign-off on `CADM-03-US-009`.

## Deliberately not claimed in Release 1 (Release 2 carry-over)

- Option 4 cross-service cache invalidation (`<=15s` Gateway `IDENTITY_CACHE` TTL accepted under Owner Option 1; `US-030` / `CADM-02-US-042` closed)
- Campus-wide scope beyond single college (TBC blueprint §4)
- Audit retention / purge policy (TBC)
- Token refresh interval (none specified — honesty copy only)
- Review campaigns, attestation, cadence
- Shared Notification Service (in-app queue on overview only)
- Validity-window scheduler / automatic DB status mutation (no scheduler; read/resolution paths enforce `[valid_from, valid_to]` and display `Expired` for past `valid_to`)
- IADM-03 D-03 delegation issuer (separate decision)
