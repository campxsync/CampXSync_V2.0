# CADM-04 Current Activity Log (Paused at Slice S1 Start)

**Date:** 2026-12-03  
**Branch:** `feature/java-backend-integration` (local only, not pushed)  
**Agreement checked:** `docs/AGREEMENT_V2.1.md` (V2.1 – FINAL Agreement)  
**Target DB:** Development Supabase `azulbaxszsqxymqmlwfe` only

## Completed Work
1. **PHASE 1 (Step 0 — READ-ONLY):**
   - Written [STEP0_REPORT.md](file:///d:/CampXSync/CampXSync_V2.0/docs/cadm/cadm-04/STEP0_REPORT.md) covering all 12 Step 0 items and Decisions `D-1` to `D-8`.
   - Owner replied `APPROVED CADM-04-STEP0`.
2. **PHASE 2 — Slice S0 (Foundation, `CADM-04-US-001` to `CADM-04-US-006`):**
   - Built `cadm-04-directory-service` on port `8110` (`/api/v1/cadm/04` + `/health`) with `CollegeScopeGuard`, `FirstReleaseAllowlist` (`CAMPX_CADM04_ALLOWLIST`, empty by default in Java), `FieldTierFilter` (T1/T2 only; T3/T4/guardian/unknown stripped), `Cadm04PermissionMatrix`, `Cadm04SafeErrors`, and fail-closed `StudentSourceAdapter`, `HrmSourceAdapter`, and `HodScopeAdapter`.
   - Registered `/api/v1/cadm/04` in `api-gateway` (`GatewayConfig.java`) and added CADM-04 launch/stop to `scripts/dev/start_stack.ps1` and `scripts/dev/stop_stack.ps1`.
   - Applied `database/migrations/20261203180000_cadm04_foundation_keys_and_schema.sql` (plus rollback sibling `20261203180000_rollback__cadm04_foundation_keys_and_schema.sql`) to DEV `azulbaxszsqxymqmlwfe`:
     - Non-`cadm04.*` permission hashes matched identically before vs after (`694` / `2277` / `289053`).
     - Added 5 `cadm04.*` permissions and 13 role template grants.
     - Created `cadm04` schema (`directory_findings`, `correction_referrals`, `account_link_requests`, `finding_history`) with `ENABLE` + `FORCE ROW LEVEL SECURITY` (`rls=true, force=true` on all 4 tables).
   - Ran S0 unit tests: `mvn test -pl services/administration-services/cadm-04-directory-service` → **9 tests run, 0 failures, 0 errors, 0 skipped** (`CollegeScopeGuardTest`: 4, `FieldTierFilterTest`: 2, `SourceAdapterFailClosedTest`: 3).
   - Committed locally: **`6bb4772`** (`feat(cadm-04): S0 foundation service, schema, keys, and fail-closed adapters`).
   - Evidence: [S0_MIGRATION_AND_HASH_PROOF.md](file:///d:/CampXSync/CampXSync_V2.0/docs/cadm/cadm-04/evidence/S0_MIGRATION_AND_HASH_PROOF.md).

## In-Progress / Paused Work (Slice S1)
- Created Stitch project `3024790166199577805` ("CADM-04 Administrative Directory") using shared CADM design system `assets/2250471036774923558`.
- Initiated Stitch screen generation for S1 (`s01_directory_overview`, `s02_student_directory`, `s03_student_detail`, `s04_faculty_directory`); 3 calls returned outputs and the 4th was cancelled when paused. No `docs/design/stitch/cadm-04/` files or S1 Java/UI files have been written yet.

## Remaining Work
- **Slice S1 (`CADM-04-US-010` to `US-022`):** Complete/download CADM-04 Stitch pack to `docs/design/stitch/cadm-04/`, implement S1 backend search/detail endpoints & Next.js `/college/directory` screens, run tests + headed demo, commit S1.
- **Slice S2 (`CADM-04-US-007` to `US-009`, `US-023` to `US-032`):** Shared `audit.log_event` writer/reader, log scrubbing tests, gateway rate-limit check/handling, privacy/no-export/isolation/denied-role/speed tests, commit S2.
- **Slice S3 (`CADM-04-US-033` to `US-048`):** Findings queue, lifecycle transitions, correction referrals, account-link requests with SoD, person history, commit S3.
- **Slice S4 (`CADM-04-US-049` to `US-053`):** Synthetic demo data, bulk-absent check, 1440x900 Stitch alignment + `MATCH_REPORT.md`, regression suite, CSV status & `MODULE_STATUS_REGISTRY.csv` update, commit S4.
