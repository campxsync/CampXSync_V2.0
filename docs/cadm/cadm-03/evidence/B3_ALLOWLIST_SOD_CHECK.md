# B3 allowlist — SoD and R04 ceiling check (Checkpoint 1 reply)

**Date:** 2026-12-02  
**Source:** RBAC Matrix V3.0 catalogue + §21.1 + §21.4  
**Owner condition:** Confirm R09/R10/R11 are not Finance or HR roles; confirm R33 is inside R04 College Admin ceiling; drop any that fail.

## Finance / HR role codes (for comparison)

| Domain | Role codes (catalogue) | Module owners |
|---|---|---|
| Finance | R15 Finance Manager (and FIN operators under FIN-01…10) | §11.4 FIN-* |
| HR | R17 HR Manager (and HRM operators under HRM-01…09) | §11.5 HRM-* |

Segregation-of-duties (§21.4) governs **duty pairs** (creator ≠ approver), not a ban on assigning academic operator roles.

## Candidate checks

| Code | Role name | Finance role? | HR role? | Inside R04 §21.1 / `R04_PROHIBITED`? | Verdict |
|---|---|---|---|---|---|
| R08 | HOD | No | No | Yes (operator; not in prohibit set) | **KEEP** |
| R09 | Program Coordinator | **No** — academic program/course | **No** | Yes | **KEEP** |
| R10 | Faculty | **No** — assigned subjects/courses | **No** | Yes | **KEEP** |
| R11 | Class / Section Coordinator | **No** — assigned section | **No** | Yes | **KEEP** |
| R33 | Admissions Officer | No | No | **Yes** — STM-02 college operator; **not** in `R04_PROHIBITED` (R01–R07, R27, R28, R37, R38) | **KEEP** |
| R34 | Department Staff | No | No | Yes | **KEEP** |
| R35 | Academic Records Officer | No | No | Yes | **KEEP** |
| R36 | Document Verifier | No | No | Yes | **KEEP** |
| R39 | Faculty Advisor | No | No | Yes | **KEEP** |

**Dropped:** none.

## DEV allowlist value

```text
CAMPX_CADM03_ALLOWLIST=R08,R09,R10,R11,R33,R34,R35,R36,R39
```

Recorded in `docs/cadm/cadm-03/BUILD_DEFAULTS.md`. Applied to local stack via start script / process env (DEV only).
