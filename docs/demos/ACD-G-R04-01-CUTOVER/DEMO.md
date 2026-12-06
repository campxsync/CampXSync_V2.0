# ACD-G-R04-01 — Cutover apply attempt (ROLLED BACK)

**Date:** 2026-12-06  
**Branch:** `feature/java-backend-integration` @ `56a3ae8a51c4c2285c53d1cf39622c260cd846b9`  
**Owner phrase:** `APPROVED ACD-G-R04-01 CUTOVER` was issued.  
**End result:** **ROLLED BACK** — required check E (`f1_closing_gateway_checks.mjs cutover`) failed due to batch-service PgBouncer prepared-statement errors (`prepared statement S_N does not exist`) on :8086.

## What passed before rollback

| Check | Result |
|---|---|
| A R10 create/mark/submit | **PASS** (gateway) |
| A R10/R05/R09 corrections (`acd08.write*`) | **PASS** HTTP 201 |
| A headed `ACD-G-R04-01-R10-ATTENDANCE` | **PASS** |
| B R04 attendance refusals (clean 403) | **PASS** (F1) |
| B R04 assign/removal refusals | **PASS** clean 403 |
| C D7 views + Wave A | **PASS** 20/20 |
| E D7 / E4 harnesses | **PASS** 20/20 and 19/19 |
| F G-R04-02 + BatchAssignmentRelationalTest | **PASS** 3/3 and 18/18 |

## What failed (trigger for rollback)

| Check | Result | Evidence |
|---|---|---|
| B R04 well-formed batch create | **FAIL / UNVERIFIED** | HTTP 500 `prepared statement "S_37" does not exist` (not clean 403) |
| D R05/R09 gateway batch create | **FAIL** | HTTP 500 same pooler error |
| D R08 assign → removal chain | **FAIL** | assign 500 → removal 404 |
| E `f1_closing_gateway_checks.mjs cutover` | **FAIL** | 17/24 |

## Evidence files

- `a_attendance_results.json` — check A  
- Harness logs under prior F1/cutover runs; this apply used same scripts  

**Cutover left unapplied after rollback.**
