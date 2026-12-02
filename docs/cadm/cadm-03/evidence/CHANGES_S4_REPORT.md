# CHANGES CADM-03-S4 — final report

**Date:** 2026-12-02  
**Base:** after `ccedd67` + B1 + security lockdown  
**Local commits:** see git log (not pushed)

## 1. B1 Option A (US-034…038)

Released. R04 issues Registrar delegation: subset of ceiling∩allowlist, own college, fixed 90 days, immediate revoke, no re-delegation.

| Proof | Path |
|---|---|
| Headed R04/R31 UI | `evidence/b1/DEMO.md` |
| R31 ACTIVE under del → refuse after revoke | `evidence/b1/LIVE_R31_DELEGATION.md` |

## 2. Security — `plat.cadm03_*` EXECUTE

| Principal | EXECUTE assign/revoke |
|---|---|
| `authenticated` | **false** |
| `anon` | false |
| `service_role` | **true** |

CADM-03 Java uses `SET LOCAL ROLE service_role` only for `plat.cadm03_*` and membership reads that must bypass peer RLS. Table grants on `cadm03.*` for `authenticated`: SELECT/INSERT/UPDATE only; **FORCE RLS** on all five tables; DELETE revoked.

Evidence: `evidence/SECURITY_PLAT_EXECUTE.md`.

## 3. Negatives (DEV)

`evidence/negatives/DEMO.md` — all PASS including `CADM03_DELEGATION_REQUIRED` after revoke.

## 4. Strict status counts (CSV Status column)

| Status | Count |
|---|---:|
| Demo-verified | 30 |
| Partial | 9 |
| Screen-ready | 1 |
| API-ready | 2 |
| HOLD | 0 |

## 5. Partial one-liners

| Code | Reason |
|---|---|
| US-008 | College audit shows `CADM03_*`; IADM-08 desk `persistence=none` |
| US-009 | Stitch pack present; owner side-by-side sign-off not recorded |
| US-013 | Detail exists; history UI thin |
| US-023 | Inactive-account headed path not filmed |
| US-028 | UNCONFIRMED path coded; stopped-IAM fault demo not run |
| US-029 | Status conflict coded; live race demo not run |
| US-030 | ACTIVE after IAM confirm; token refresh e2e not browser-proven |
| US-033 | Validity window filter/TBC only |
| US-041 | Close-out largely done; remaining thin desks + IADM-08 carry-over |

## 6. Held CADM-02

See `CARRY_OVER_REGISTER.md` — US-040/041 proven; US-042 Partial (same blocker as CADM-03-US-030).

## 7. Carry-over (US-042)

IADM-08 persistence; start_stack CADM-03 **confirmed**; thin history; inactive demo; validity enforcement; campus scope TBC; retention TBC.
