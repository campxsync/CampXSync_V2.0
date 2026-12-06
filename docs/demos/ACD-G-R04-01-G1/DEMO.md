# ACD-G-R04-01 G1 — Batch pooler (PgBouncer) fix proof

**Date:** 2026-12-06  
**Branch:** `feature/java-backend-integration` @ `56a3ae8a51c4c2285c53d1cf39622c260cd846b9`  
**Environment:** DEV Supabase `azulbaxszsqxymqmlwfe` only  
**Cutover:** NOT applied (PART 2 approval line empty)

## Change

| Item | Detail |
|---|---|
| Service | ACD-04 Batch Management (:8086) |
| File | `services/academic-services/batch-management-service/.../config/DatabaseConnectionManager.java` L87–90 |
| Setting | `prepareThreshold=0`, `cachePrepStmts=false` (same as timetable L90–91, attendance L88–89) |
| Scope | Only batch Hikari data source; no other services changed |

## Proof (PRE-CUTOVER)

| Metric | Value |
|---|---|
| Role | R08 HOD (Head of Department) via gateway `:8080` |
| Script | `scripts/dev/acd_g_r04_01_cutover/g1_batch_pooler_proof.mjs` |
| Total calls | **64** (list / create / assign / remove mix) |
| Concurrent wave | **22** jobs (12 create + 10 list) then second wave |
| Status counts | HTTP **200** × 36, **201** × 28 |
| HTTP 500 | **0** |
| `prepared statement … does not exist` | **0** |
| Result | **G1_PASS** |

Evidence: `g1_results.json`, `created_ids.json` (17 batches soft-deleted in `acd.batches`).
