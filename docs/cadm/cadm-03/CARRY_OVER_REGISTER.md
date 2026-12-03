# CADM-03 Carry-Over Register (Updated 2026-12-03)

## Release 1 Closure Summary

- **CADM-03 Totals:** **41 Demo-verified**, **1 Test-verified** (`CADM-03-US-028`).
- **CADM-03-US-009 (Stitch vs live):** **Demo-verified** — Owner reviewed `1440×900` side-by-side images (`docs/cadm/cadm-03/evidence/proof_pass/us009/SIDE_BY_SIDE.html`) and `docs/design/stitch/cadm-03/MATCH_REPORT.md` and signed off **ACCEPTED** for all 8 screens on 2026-12-03.
  - Accepted visual/data deltas (cannot match without changing behaviour, data, or global app shell): global `Outfit` font vs Stitch `Inter`; horizontal `cadm03-access-nav` tab strip kept for `data-testid` contract; unbuilt Stitch-only mock controls omitted (`Export Schema`, `Export CSV`, `Export report`, `Batch actions`, `Batch Review`, `Toggle Empty State`, `Directory Metadata`, pagination); real DEV UUIDs/counts instead of mock data; inline US-026 rejection-reason input; optional US-033 `Valid from`/`Valid to` inputs; real RBAC instead of persona-preview toggles.
- **CADM-03-US-028 (Unconfirmed timeout state, `Test-verified`):** Proven at service level via `Cadm03UnconfirmedTimeoutTest` (injects `SQLException` in `callAssignRole` after `APPLYING` and before confirmation; asserts `503 CADM03_UNCONFIRMED` and `UNCONFIRMED` status, never `ACTIVE`). Not exercised against a live external IAM timeout because `plat.cadm03_assign_role` shares the PostgreSQL transaction with no external HTTP IAM service.
- **CADM-03-US-041 (Close-out umbrella):** **Demo-verified** (closed following US-009 owner sign-off).

## Deliberately not claimed in Release 1 (Release 2 carry-over)

- Option 4 cross-service cache invalidation (`<=15s` Gateway `IDENTITY_CACHE` TTL accepted under Owner Option 1; `US-030` / `CADM-02-US-042` closed)
- Campus-wide scope beyond single college (TBC blueprint §4)
- Audit retention / purge policy (TBC)
- Token refresh interval (none specified — honesty copy only)
- Review campaigns, attestation, cadence
- Shared Notification Service (in-app queue on overview only)
- Validity-window scheduler / automatic DB status mutation (no scheduler; read/resolution paths enforce `[valid_from, valid_to]` and display `Expired` for past `valid_to`)
- IADM-03 D-03 delegation issuer (separate decision)
