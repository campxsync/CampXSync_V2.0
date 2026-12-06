# ACD-G-R04-01 F1 — Closing verification pass (DEV)

**Date:** 2026-12-06  
**Branch:** `feature/java-backend-integration` @ `56a3ae8a51c4c2285c53d1cf39622c260cd846b9`  
**Cutover phrase:** NOT issued. Rehearsal applied then rolled back.

## Harnesses

| Script | Role |
|---|---|
| `scripts/dev/acd_g_r04_01_cutover/f1_closing_gateway_checks.mjs` | Well-formed R04 baseline/cutover + R05/R07/R09 positives + removal + F1.3 |
| `scripts/dev/acd_g_r04_01_cutover/d7_rehearsal_checks.mjs` | BFF/desk D7 under cutover — **20/20 PASS** |
| `scripts/dev/acd_g_r04_01_cutover/e4_e5_gateway_checks.mjs` | Token extract fixed (chunked cookies); cutover **19/19** (synthetic IDs; F1 is authoritative for clean 403) |

## Evidence files

- `f1_baseline_results.json` — R04 shapes; Java Decision-6 open then RLS (no `acd07.write`/`acd08.write` catalogue)
- `f1_cutover_results.json` — clean Java **403** for well-formed R04 writes after cutover + F1 defect fixes
- `created_ids.json` — tracked IDs (soft-deleted at end)

## Key outcomes

| Check | Result |
|---|---|
| F1.1 R04 well-formed refusals under cutover | **PASS** clean 403 (batch create, assign, attendance create/mark/submit/correction) |
| F1.2 R05/R07/R09 gateway tokens | **PASS** (chunk-join cookie extract) |
| F1.2 replacement writes | **PASS** R05 batch 201; R07 session 201; R09 batch 201 |
| F1.2 removal | **PASS** R08 200, R05 200, R04 403 (after `DROPPED` + audit `?::jsonb` fixes) |
| F1.3 foreign `X-Tenant-Id` | **CONFIRMED** JWT tenant binding (header ignored; row stays tenant A) |
| F1.3 tenant-B-owned session | **UNVERIFIED** — zero non-demo attendance sessions in DEV |
| F1.4 `BatchAssignmentRelationalTest` | Under cutover: COLLEGE_ADMIN assign paths fail as expected; one bind conflict on port 8097 |
| D7 | **20/20 PASS** under cutover |
| G-R04-02 `GAuth01TimetablePermissionFamilyTest` | **PASS** (3/3) |

**Cutover is NOT approved.** DEV restored to pre-cutover after this pass.
