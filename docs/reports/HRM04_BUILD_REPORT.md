# HRM-04 Performance Management Service — Build Report

## 1. Summary
- **Service:** `services/hrm-services/hrm-04-performance-service` on port **`8118`** (Java 1.8 JDK `HttpServer`, `campx-logger`, RFC 7807 `problem+json`, HikariCP + `FORCE RLS`, zero Spring Boot).
- **Gateway & Stack:** `/api/v1/hrm/04` wired in `GatewayConfig.java` with `GatewayHmacVerifier` (dual-secret rotation inherited, `US-067`); `start_stack.ps1` updated for `:8118` and `CAMPX_HRM04_ALLOWLIST` (excluding `R04`).
- **Database (`azulbaxszsqxymqmlwfe`):**
  - `database/migrations/20261210100000_hrm04_foundation_schema_and_force_rls.sql` (+ rollback): 10 `hrm.perf_*` tables, all `FORCE ROW LEVEL SECURITY`, explicit `R04` denial (`D-RBAC-M12`), append-only trigger on `hrm.perf_snapshots`.
  - `database/migrations/20261210101000_hrm04_iam_grants.sql` (+ rollback + SHA-256 snapshot `20261210101000_snapshot__hrm04_iam_and_schema.json`): `hrm04.view.own` granted to 9 eligible roles, `R31` `view+write.own`, `R05` `review`, `R04` = `0` grants.
- **UI & Stitch:** Stitch project `882646247858708107` (`docs/design/stitch/hrm-04/README.md`); Next.js `/college/performance`, `/faculty/performance`, `/api/college/performance`, `/api/faculty/performance` (zero `@/lib/db`); empty-default `CAMPX_HRM04_ALLOWLIST` in `frontend/src/middleware.ts`.

## 2. Verification Evidence
- **Maven (`hrm-04-performance-service` + `campx-logger`):** **8/8 PASS** (`Hrm04UnitAndSecurityTest` 7/7 + `Hrm04LiveRlsAndWorkflowIntegrationTest` 1/1 against live DEV `azulbaxszsqxymqmlwfe`) + `campx-logger` **58/58 PASS**; `api-gateway` `test-compile` PASS.
- **Frontend Typecheck:** `cd frontend; npx tsc --noEmit` → **0 errors**.
- **Restart Proof (`US-003`):** `docs/hrm/hrm-04/evidence/restart/RESTART_PROOF.json` (`createdCycleId` persisted across `:8118` kill/restart, `201 -> 200`).
- **Headed Playwright Proof (`1440x900`):** `docs/hrm/hrm-04/evidence/headed/RESULTS.json` → **8/8 PASS** (`01_empty_allowlist_denied`, `02_r04_college_admin_denied`, `03_r17_hr_manager_performance_desk`, `04_r18_hr_officer_performance_desk`, `05_r05_principal_performance_desk`, `06_r08_hod_performance_desk`, `07_r10_faculty_self_performance`, `08_r28_auditor_readonly_audit_trail`).

## 3. Story Reconciliation (`68` Stories: `US-001`–`US-068`)
- **Demo-verified:** `12` (`US-001`, `US-003`, `US-009`–`US-016`, `US-045`, `US-055`)
- **API-ready:** `52`
- **HELD:** `4` (`US-048` Kafka, `US-049` retention/erasure, `US-050` salary execution, `US-068` OKRs)
- **Total:** `68` (`docs/user-stories/HRM04_USER_STORIES_V1_1_FINAL.csv` & `docs/user-stories/HRM04_USER_STORIES.csv`).
