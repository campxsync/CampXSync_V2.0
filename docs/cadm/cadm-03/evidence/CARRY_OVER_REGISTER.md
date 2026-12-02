# CADM-03 US-042 — Carry-over register (CHANGES S4)

Recorded for owner; **no fixing in this pass**.

| Item | Notes |
|---|---|
| IADM-08 audit desk `persistence=none` | IADM-08 task — shared `CADM03_*` rows exist; platform desk does not list them |
| `start_stack.ps1` CADM-03 launch | **Confirmed present** — launches `:8109` with `CAMPX_CADM03_ALLOWLIST` (lines ~285–305) |
| Thin history display (US-013) | Assignment detail history UI thin |
| Inactive-account demo (US-023) | Headed path not filmed |
| Validity-window enforcement (US-033) | Filter/TBC only |
| Campus scope TBC | Unchanged |
| Retention TBC | Unchanged |

## Held CADM-02 stories closed from CADM-03 evidence

| CADM-02 | Claim | Proven by CADM-03? | Evidence |
|---|---|---|---|
| US-040 Request a role | College can request role assignment | **Yes** | `evidence/live/DEMO.md`, `evidence/s2/DEMO.md` (CADM-03-US-017/018) |
| US-041 Role outside ceiling rejected | Above-ceiling refused | **Yes** | `evidence/negatives/DEMO.md` (CADM-03-US-019, `CADM03_CEILING`) |
| US-042 Access only after role confirmed | No access from request alone; after Active + refresh | **Partial** | Workflow ACTIVE only after `plat.cadm03_*` confirm (`live/LIVE_DB_READBACK.md`). **Blocker for full Demo-verified:** browser token e2e proving app access before vs after next sign-in/refresh not executed (CADM-03-US-030 remains Partial). |
