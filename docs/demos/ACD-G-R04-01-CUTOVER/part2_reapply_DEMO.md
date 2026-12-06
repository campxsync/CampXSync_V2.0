# ACD-G-R04-01 Part 2 re-apply — ROLLED BACK

**Date:** 2026-12-06  
**Branch:** `feature/java-backend-integration` @ `56a3ae8a51c4c2285c53d1cf39622c260cd846b9`  
**Approval:** issued (re-apply phrase present)  
**Outcome:** Check A failed → full rollback. DEV left pre-cutover with G1/E3/F1 kept.

## Failure evidence (check A)

| Step | HTTP | Note |
|---|---|---|
| R10 create/mark/submit | 201/201/200 | PASS — key `acd08.write.own` (attendance write.own) |
| R10 correction | **404** | Seed record `81dd67d3-…0011` **NOT FOUND** |
| R05 correction | **500** | `ACD_ATTENDANCE_INTERNAL_ERROR` — FAIL |
| R09 correction | 201 | PASS — key `acd08.write` |

See `part2_a_results.json`.
