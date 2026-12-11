# HRM-04 Performance Management Service — Build & Correction Pass Report

## 1. Summary
- **Service:** `services/hrm-services/hrm-04-performance-service` on port **`8118`** (Java `1.8` plain JDK `com.sun.net.httpserver.HttpServer`, `campx-logger`, RFC 7807 `application/problem+json`, HikariCP + `FORCE Row-Level Security (RLS)`, zero Spring Boot, zero Kafka/Redis).
- **Gateway & Stack:** `/api/v1/hrm/04` wired in `GatewayConfig.java` with dual-secret `GatewayHmacVerifier` (`US-067`); `scripts/dev/start_stack.ps1` updated for `:8118` and non-prod `CAMPX_HRM04_ALLOWLIST` (excluding `College Admin (R04)`).
- **Database (`azulbaxszsqxymqmlwfe`):**
  - `database/migrations/20261210100000_hrm04_foundation_schema_and_force_rls.sql` (+ rollback): `10` `hrm.perf_*` tables (`perf_appraisals`, `perf_calibration`, `perf_cycles`, `perf_delegations`, `perf_goals`, `perf_idempotency_keys`, `perf_participants`, `perf_pip`, `perf_reviews`, `perf_snapshots`), all `FORCE ROW LEVEL SECURITY`, explicit `R04` denial (`D-RBAC-M12`), append-only trigger `trg_perf_snapshots_append_only` on `hrm.perf_snapshots`.
  - `database/migrations/20261210101000_hrm04_iam_grants.sql` (+ rollback + SHA-256 snapshot `20261210101000_snapshot__hrm04_iam_and_schema.json`): `hrm04.view.own` granted to `9` eligible employee-linked roles, `Registrar (R31)` `view+write.own`, `Principal (R05)` `review`, `College Admin (R04)` = `0` grants.
- **UI & Stitch:** Stitch project `882646247858708107` (`docs/design/stitch/hrm-04/README.md`); Next.js `/college/performance`, `/faculty/performance`, `/api/college/performance`, `/api/faculty/performance` (zero `@/lib/db`); empty-default `CAMPX_HRM04_ALLOWLIST` in `frontend/src/middleware.ts`.

---

## 2. Verification Evidence (Correction Pass)

| Check / Suite | Result | Details |
|---|---|---|
| **Maven (`hrm-04-performance-service`)** | **25/25 PASS** | `Hrm04UnitAndSecurityTest` (`7/7`) + `Hrm04LiveRlsAndWorkflowIntegrationTest` (`1/1` on `azulbaxszsqxymqmlwfe`) + `Hrm04ComprehensivePriority2Test` (`17/17` on `azulbaxszsqxymqmlwfe`) |
| **API Gateway (`GatewayRateLimiterTest`)** | **15/15 PASS** | `GatewayRateLimiterTest` (`15/15`); dual-secret HMAC rotation (`CAMPX_INTERNAL_SECRET` + `CAMPX_INTERNAL_SECRET_PREVIOUS`) verified on `/api/v1/hrm/04` in `Hrm04ComprehensivePriority2Test.testDualSecretHmacCurrentAndPreviousOnHrm04` (no `hrm04` rate-limit group added to Gateway) |
| **Logger (`campx-logger`)** | **58/58 PASS** | Recorded in initial build (`2026-12-10`) |
| **Frontend Typecheck** | **EXIT 0** | `cd frontend; npx tsc --noEmit` (`0` errors) |
| **Restart Proof (`US-003`)** | **PASS** | `docs/hrm/hrm-04/evidence/restart/RESTART_PROOF.json` (`createdCycleId` persisted across `:8118` kill/restart, `201 -> 200`) |
| **Headed Playwright Baseline (`1440x900`)** | **8/8 PASS** | `docs/hrm/hrm-04/evidence/headed/RESULTS.json` (`01_empty_allowlist_denied`, `02_r04_college_admin_denied`, `03`–`08` desk loads) |
| **Headed Playwright Click-Throughs (`1440x900`)** | **4 PASS / 2 FAIL** | `docs/hrm/hrm-04/evidence/headed/CLICK_RESULTS.json`: PASS (`click_02_r10_faculty_proposes_goals`, `click_03_r08_hod_desk`, `click_04_r05_principal_desk`, `click_06_r28_auditor_readonly_audit_tab`); FAIL (`click_01_r17_creates_cycle_and_tabs`: synthetic `HR_MANAGER` lacks real DEV Supabase JWT -> `HRM04_GATEWAY_AUTH`; `click_05_r04_college_admin_denied`: screenshot captured mid-load, denial proven by `RESULTS.json` `02_r04_college_admin_denied`) |

---

## 3. Story Reconciliation (`68` Stories: `US-001`–`US-068`)

- **Demo-verified:** **`7`** (`US-001`, `US-003`, `US-009`, `US-010`, `US-015`, `US-016`, `US-022`)
- **API-ready:** **`43`**
- **Partial:** **`14`** (`US-011`, `US-021`, `US-026`, `US-029`, `US-038`, `US-039`, `US-040`, `US-045`, `US-061`, `US-062`, `US-063`, `US-065`, `US-066`, `US-067`)
- **HELD:** **`4`** (`US-048` Kafka, `US-049` retention/erasure, `US-050` salary execution, `US-068` OKRs)
- **Total:** **`68`** (`docs/user-stories/HRM04_USER_STORIES_V1_1_FINAL.csv` & `docs/user-stories/HRM04_USER_STORIES.csv`)

---

## 4. DEV Permissions & Role Inventory (Priority 3)

Live read-only query against `azulbaxszsqxymqmlwfe` (`iam.role_permissions` & `iam.role_template_permissions`):
- **College Admin (`R04` / `COLLEGE_ADMIN`):** **`0`** `hrm04.*` grants (`D-RBAC-M12` / `HRM04-OD-11`).
- **9 Employee-Linked Roles (Self-Service Proven via `Hrm04ComprehensivePriority2Test.testAll9EmployeeLinkedRolesSelfServiceAndAuditorReadOnly`):**
  - `FACULTY (R10)`: `hrm04.view`, `hrm04.view.own`, `hrm04.write.own`
  - `HR_MANAGER (R17)`: `hrm04.manage` (calibration), `hrm04.review`, `hrm04.view`, `hrm04.view.all`, `hrm04.view.own`, `hrm04.write`, `hrm04.write.own`
  - `HR_OFFICER (R18)`: `hrm04.view`, `hrm04.view.all`, `hrm04.view.own`, `hrm04.write`, `hrm04.write.own`
  - `PRINCIPAL (R05)`: `hrm04.approve`, `hrm04.review`, `hrm04.view`, `hrm04.view.all`, `hrm04.view.own`, `hrm04.write.own`
  - `HOD (R08)`: `hrm04.review` (departmental review), `hrm04.view`, `hrm04.view.all`, `hrm04.view.own`, `hrm04.write.own`
  - `DEAN (R07)`: `hrm04.view`, `hrm04.view.own`, `hrm04.write.own`
  - `PROGRAM_COORDINATOR (R09)`: `hrm04.view`, `hrm04.view.own`, `hrm04.write.own`
  - `REGISTRAR (R31)`: `hrm04.view`, `hrm04.view.own`, `hrm04.write.own`
  - `AUDITOR (R28)`: `hrm04.view`, `hrm04.view.own` (read-only in IAM; `Hrm04DomainService` blocks `AUDITOR` from rating, calibrating, or approving)

---

## 5. Held Stories (`4` `HELD`)
- `US-048`: Kafka broker, topics, and consumers deferred per Blueprint V1.1 & Gate G1.
- `US-049`: Automated appraisal retention, archival, and erasure parked per `HRM04-OD-08`.
- `US-050`: Automated increment/merit salary execution parked pending `HRM-05` & `FIN-06`.
- `US-068`: OKR cascading framework excluded out of V1 scope (`422 HRM04_OKR_HELD`).

---

## 6. Carry-Over Items

1. **Unbuilt Consumer Services & Contract Suites (`US-038`, `US-039`, `US-040`, `US-066`):** `HRM-05` Payroll Fixation, `HRM-08` HR Analytics, and `HRM-09` Training & Development do not exist yet; producer projections are tested on `HRM-04` only.
2. **Live `HRM-01` Event Bus (`US-062`, `US-063`):** `HRM-01` does not yet emit live lifecycle events or consume `HRM-04` probation/PIP outcome events (tested with simulated payloads only).
3. **`HRM-01` Reporting-Hierarchy Routing (`US-021`):** `HRM01-OD-04` multi-level reporting-tree traversal is parked; `HRM-04` uses department-based routing (`staff -> HOD`, `HOD/R17/R18/unassigned -> Principal`).
4. **Live `HRM-02`, `HRM-03` & `ACD`/`LMS` Aggregate Contracts (`US-029`, `US-061`):** `Hrm02Client` and `Hrm03Client` exist, but live cross-service aggregate contracts from `HRM-02`, `HRM-03`, and `ACD`/`LMS` were not verified end-to-end.
5. **Load Targets & Load Benchmark Suite (`US-066`, `HRM04-OD-15`):** 500-participant cycle launch and bulk calibration load targets await owner approval and dedicated load benchmarking.
6. **Timed Phase Transitions & Deadline Reminders (`US-065`, `HRM04-OD-14`):** Manual `HR Manager (R17)` trigger only; automated scheduler awaits owner decision.
7. **Late Self-Appraisal Deadline Enforcement (`US-026`):** Draft & submit pass, but `Hrm04DomainService.submitSelfAppraisal` does not yet enforce `self_review_deadline` or audited HR extension.
8. **Zero-Downtime Database Credential Rotation (`US-067`):** Dual-secret HMAC rotation is verified; zero-downtime HikariCP database credential reload remains a platform carry-over.
9. **Gateway Rate-Limit Group (`US-067`):** `GatewayRateLimiterTest` (`15/15`) passes, but no dedicated `hrm04` rate-limit group was added to `api-gateway`.
10. **Browser Click-Throughs & UI Forms Not Completed (`US-011`, `US-045`):**
    - Real DEV `HR Manager (R17)` Supabase login in `.env.audit` (currently synthetic only -> `click_01_r17_creates_cycle_and_tabs` hit `HRM04_GATEWAY_AUTH`).
    - Interactive UI forms on `/college/performance` and `/faculty/performance` for Faculty self-appraisal submission, HOD rating, HR Manager calibration submission, Principal final approval, and reviewer delegation.
    - Headed click-throughs demonstrating validation (`422`), conflict (`409`), and unavailable (`503`) screen states (`US-045`).
11. **Stories Downgraded in Priority 1:**
    - `US-011` (`Demo-verified -> Partial`): `click_01` blocked by missing real DEV `R17` JWT and unbuilt calibration submit UI.
    - `US-012`, `US-013`, `US-014`, `US-055` (`Demo-verified -> API-ready`): previous proof was page-load / `/health` polling only, without an interactive UI action.
    - `US-045` (`Demo-verified -> Partial`): validation, `409` conflict, and `503` unavailable states not shown in a click-through.
    - `US-021`, `US-026`, `US-029`, `US-038`, `US-039`, `US-040`, `US-061`, `US-062`, `US-063`, `US-065`, `US-066`, `US-067` (`API-ready -> Partial`): downgraded per Priority 1b/2 rules for missing consumers, simulated payloads, missing live contracts, missing scheduler, missing deadline guard, missing load benchmarks, or missing DB credential rotation.
