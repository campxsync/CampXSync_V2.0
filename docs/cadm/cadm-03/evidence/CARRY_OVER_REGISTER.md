# CADM-03 US-042 — Carry-over register (updated after Proof Pass)

Recorded for owner; **no product code fixing in this pass**.

| Item | Notes |
|---|---|
| IADM-08 audit desk `persistence=none` | IADM-08 task — shared `CADM03_*` rows exist; platform desk does not list them |
| `start_stack.ps1` missing services | Admissions (`STM-02` :8094), Enrollment (`STM-03` :8095), Guardian (`STM-05` :8097), Course Management (`ACD-01` :8083) are absent from `start_stack.ps1` (carry-over; `cadm-03` :8109 is present) |
| US-013 assignment history UI | Detail API returns `history` (5 transitions), but UI renders `"History timeline is not available in Release 1 read screens."` and omits assigner/scope (`proof_pass/us037_us013/DEMO.md`) |
| US-023 not-yet-active account copy & gate | Request allowed without creating/activating Auth account, but UI shows `"Request applied (ACTIVE). Assigned — takes effect at next sign-in/refresh."` instead of `"waits for account activation"` (`proof_pass/us023/DEMO.md`) |
| US-028 UNCONFIRMED interrupted assignment | `plat.cadm03_assign_role` runs in the same PostgreSQL transaction without a savepoint and no external HTTP IAM dependency or fault switch exists; cannot be induced without a code hook (`PROOF_PASS_REPORT.md`) |
| US-029 concurrent error mapping | Near-simultaneous conflict triggers `CADM03_STATUS_CONFLICT` and rolls back cleanly with no half-applied state, but controller returns HTTP `503 CADM03_SERVICE_UNAVAILABLE` rather than a `409` stale-version envelope (`proof_pass/us029/DEMO.md`) |
| US-030 role/identity cache TTL on sign-in | `ROLE_RESOLUTION_CACHE` (`resolve-role.ts`) and `IDENTITY_CACHE` (`JdbcIdentityResolver.java`) use 5-minute TTLs not invalidated on logout/login/assign, so immediate post-sign-in access stays denied within 5 min (`proof_pass/us030/DEMO.md`) |
| US-009 Stitch owner sign-off | 8 side-by-side Stitch vs live images + `SIDE_BY_SIDE.html` captured (`proof_pass/us009/DEMO.md`); awaiting owner review |
| Validity-window enforcement (US-033) | Filter/TBC only |
| Option 4 cross-service `IDENTITY_CACHE` invalidation | Release 2 carry-over — `IDENTITY_CACHE` uses `15s` TTL (Option 1); signed cross-service invalidation hook from `cadm-03`/IAM to `api-gateway` deferred to Release 2 |
| Campus scope TBC | Unchanged |
| Retention TBC | Unchanged |

## Held CADM-02 stories closed / tracked from CADM-03 evidence

| CADM-02 | Claim | Proven by CADM-03? | Evidence |
|---|---|---|---|
| US-040 Request a role | College can request role assignment | **Yes** | `docs/cadm/cadm-03/evidence/s2/DEMO.md`, `docs/cadm/cadm-03/evidence/live/DEMO.md`, `docs/cadm/cadm-03/evidence/live/LIVE_DB_READBACK.md` |
| US-041 Role outside ceiling rejected | Above-ceiling refused | **Yes** | `docs/cadm/cadm-03/evidence/negatives/DEMO.md`, `docs/cadm/cadm-03/evidence/negatives/02_above_ceiling.png` |
| US-042 Access only after role confirmed | No access from request alone; after Active + refresh | **Yes (Option 1)** | `docs/cadm/cadm-03/evidence/fix_pass/us030/DEMO.md`, `docs/cadm/cadm-03/evidence/fix_pass/us030_lag/lag_measurement_15s.json` (`0s` Next.js UI + `<=15s` bounded Gateway TTL). |
