# HRM-05 Payroll Fixation Service (`:8119`) — Correction Pass Report

**Date:** 2026-12-11  
**Branch:** `feature/java-backend-integration`  
**Target Database:** DEV Supabase `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`) ONLY  
**Step 0 Pre-Correction Registry Commit:** `a641baf0` (`chore(registry): mark HRM-05 correction pass in progress`)  
**Refreshed IAM & Schema Snapshot SHA-256:** `14c5a219781ad53f562d80ed73329acb635eb76e36e0ecb40f3409782d9656e1` ([20261211181000_snapshot__hrm05_iam_and_schema.json](file:///d:/CampXSync/CampXSync_V2.0/database/migrations/20261211181000_snapshot__hrm05_iam_and_schema.json))

---

## 1. Automated Test & Evidence Table

### 1.1 Live DEV Part A Named Integration Suite (`Hrm05PartALiveEvidenceTest` — 17/17 PASS)
Evidence: [TEST-com.campx.hrm.payroll.Hrm05PartALiveEvidenceTest.xml](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/TEST-com.campx.hrm.payroll.Hrm05PartALiveEvidenceTest.xml)

| # | Test Method | Scope / Story | Result |
|---|---|---|---|
| 1 | `test01_Us026_RefusedSodApprovalAndSecurityAudit` | Drafter/editor/submitter/reviewer blocked with `403 HRM05_SOD_VIOLATION` + security audit event (`US-026`, `US-017`) | **PASS** |
| 2 | `test02_SelfModificationProhibitedForR17R18R05` | Self-modification blocked (`SELF_MODIFICATION_PROHIBITED`) for `R17`, `R18`, `R05`; `R17` own fixation skips Stage-1 (`Part B #2`) | **PASS** |
| 3 | `test03_Us020_WithdrawReverseBeforeAndAfterSeal` | Withdraw, pre-seal reversal restoring prior open `effective_to = NULL`, post-seal `409` (`US-020`, `Part B #3`) | **PASS** |
| 4 | `test04_Us019_EffectiveDateOverlapAndFutureRevisionClosingPrior` | Effective-date overlap rejected (`409`); future-dated approval closes prior end date (`US-019`) | **PASS** |
| 5 | `test05_Us018_OutOfBandCtcAndRegistrarExceptionApproval` | Out-of-band CTC `422` without flag; `PENDING_EXCEPTION_APPROVAL` -> Registrar (`R31`, `hrm05.exception.approve`) + SoD (`US-018`, `OD-03`) | **PASS** |
| 6 | `test06_Us022_Us023_BulkIncrementExcludesSelfAndOpeningBalanceSod` | Bulk increment excludes actor's own record; `OPENING_BALANCE` import requires separate approver (`US-022`, `US-023` P0/G4) | **PASS** |
| 7 | `test07_Us038_AdjustmentsAndSalaryHoldRequireSod` | One-time adjustments (`hrm05.adjustment.approve`) & `SALARY_HOLD` (`hrm05.salary_hold.approve`) require SoD (`US-038`) | **PASS** |
| 8 | `test08_Us030_StatutoryProfileVersioningAndRetired410Gone` | Versioned statutory profile (flags + `kv1:v1:` encrypted `UAN`/`ESIC` only); slabs & tax windows/declarations return `410 Gone` (`US-030`, `OD-01`, `OD-05`) | **PASS** |
| 9 | `test09_Us041_SealBlockedOnMissingFixationPendingRevisionOrUnfinalizedUpstream` | Seal `422` on missing fixation, pending revision, or unfinalized upstream (no R17 reason override) (`US-041`, `Part B #5`) | **PASS** |
| 10 | `test10_Us042_Us044_DiscrepancyReopenVoidedAndSupplementary` | `FIN-06` `DISCREPANCY_REJECTED` -> reopen sets `is_voided=true` + outbox + excluded from `FIN-06` read -> `SUPPLEMENTARY` batch (`US-042`, `US-044`, `Part B #6`) | **PASS** |
| 11 | `test11_Us035_Us037_UpstreamSyncSnapshots` | Read-only upstream sync contract checks for `HRM-01..04` (`US-035`..`US-037`; live co-running upstream producers logged as `Partial`) | **PASS** |
| 12 | `test12_Us004_Us005_GatewayHmacAndRfc7807ProblemShape` | Forged gateway headers/signatures rejected; RFC 7807 `application/problem+json` error shape (`US-004`, `US-005`) | **PASS** |
| 13 | `test13_Us057_LogLeakPrevention` | Zero bearer tokens, raw salary amounts, `UAN`, or `ESIC` strings in logs (`US-057`) | **PASS** |
| 14 | `test14_Us046_Us058_NotificationsAndOutboxRedaction` | `COMM-01` & `sys.outbox_events` payloads contain zero raw amounts or F4 identifiers (`US-046`, `US-058`) | **PASS** |
| 15 | `test15_Us059_LiveBatchSealTimingAnd50ConcurrentRequests` | Live DEV 500-employee seal (`<= 10s` SLA met) + 50 concurrent preview requests with 0 corruption (`US-059`) | **PASS** |
| 16 | `test16_LegacyKeysAndLegacyR06ApproveGrantNoAccess` | Legacy `hrm05.*` keys and legacy `R06` (`VICE_PRINCIPAL`) approve grant zero access without active `R05` delegation (`US-056`) | **PASS** |
| 17 | `test17_PartB_DelegationLimitsAndSealExclusionsAndBulkApprove` | Stage-1 reject (`hr-review/reject`), delegate barred from delegating `R05`'s own fixation, `R05`-approved seal exclusions, bulk review/approve, immutable approved amounts DB trigger (`Part B #1, #4, #8, #9, #12`) | **PASS** |

### 1.2 Unit, Security & Baseline Live RLS Suites (8/8 PASS)
- `Hrm05UnitAndSecurityTest` (**7/7 PASS**): BigDecimal rounding, formula cycle detection, SoD, `SecurityMasker` `kv1:v1:` encryption & zero-leak, non-DEV F4 key startup guard, `US-060` architecture constraint. Evidence: [TEST-com.campx.hrm.payroll.Hrm05UnitAndSecurityTest.xml](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/TEST-com.campx.hrm.payroll.Hrm05UnitAndSecurityTest.xml)
- `Hrm05LiveRlsAndWorkflowIntegrationTest` (**1/1 PASS**): 100% `FORCE ROW LEVEL SECURITY` + cross-tenant isolation across all `hrm.*` tables, `R04`/`R08` admin deny + self-service allow, `R28` masked default + audited unmask, Board external approval, k-anonymity analytics. Evidence: [TEST-com.campx.hrm.payroll.Hrm05LiveRlsAndWorkflowIntegrationTest.xml](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/TEST-com.campx.hrm.payroll.Hrm05LiveRlsAndWorkflowIntegrationTest.xml)

### 1.3 Real-Login Headed Playwright E2E Click-Through (`CAMPX_ALLOW_TEST_SESSION=false` — 7/7 PASS)
Evidence: [RESULTS.json](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/headed-live/RESULTS.json) + screenshots `01_r17_create_grade.png` .. `07_r10_my_compensation_letter.png` (`1440x900`).

| Step | Real DEV Account | Action Verified | Result |
|---|---|---|---|
| 1 | `hrm05.r17@demo.campxsync.test` (`R17`) | Created Pay Grade `LG-LIVE28543` (`HTTP 201`) on `/college/payroll-fixation/catalog` | **PASS** |
| 2 | `hrm05.r18@demo.campxsync.test` (`R18`) | Drafted & submitted fixation `af730efd` (`PENDING_HR_REVIEW`) on `/college/payroll-fixation/fixations` | **PASS** |
| 3 | `hrm05.r17@demo.campxsync.test` (`R17`) | Executed Stage-1 HR Review (`PENDING_APPROVAL`) on `/college/payroll-fixation/approvals` | **PASS** |
| 4 | `principal.campx@gmail.com` (`R05`) | Executed Stage-2 Principal Approval (`APPROVED` + `STM-06` letter) on `/college/payroll-fixation/approvals` | **PASS** |
| 5 | `hrm05.r17@demo.campxsync.test` (`R17`) | Created & sealed `SUPPLEMENTARY` batch `f93bb9fd` (`2029-08`) on `/college/payroll-fixation/batches` | **PASS** |
| 6 | `SERVICE_CLIENT` (`R27`, HMAC-signed) | Posted `ACCEPTED` acknowledgement (`FIN06-LIVE28543`) via `/integrations/fin06/batches/{id}/ack` | **PASS** |
| 7 | `faculty.campx@gmail.com` (`R10`) | Viewed own approved salary structure + `STM-06 Fixation Letter Ref:` on `/my/compensation` | **PASS** |

*Real-login E2E fixes surfaced and resolved during verification:*
- Added `HR_MANAGER`, `HR_OFFICER`, `FINANCE_MANAGER`, `ACCOUNTANT`, `SERVICE_CLIENT` (`R15–R18`, `R27`) recognition to `api-gateway` (`JdbcIdentityResolver` & `InMemoryIdentityResolver`, never elevated to College Admin).
- Fixed `Hrm05DomainService.getMyFixations` to resolve `core.current_employee_id()` inside the RLS transaction so real Supabase JWT logins match PostgreSQL RLS `employee_id = core.current_employee_id()`.

### 1.4 Build, Typecheck & Restart Proof
- `mvn test -pl services/hrm-services/hrm-05-payroll-fixation-service`: **25/25 PASS, 0 failures, 0 errors**.
- `mvn compile -pl api-gateway`: **BUILD SUCCESS**.
- `cd frontend; npx tsc --noEmit`: **exit 0 (0 errors)**.
- Restart persistence proof (`US-003`): [RESTART_PROOF.json](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/restart/RESTART_PROOF.json).

---

## 2. Re-Graded 64-Story Breakdown (Strict Part D Rules)

Updated in [HRM05_USER_STORIES_V1_1_FINAL.csv](file:///d:/CampXSync/CampXSync_V2.0/docs/user-stories/HRM05_USER_STORIES_V1_1_FINAL.csv) (with `US-023` promoted to `P0` / `G4`):

| Status | Count | Story IDs |
|---|---:|---|
| **Demo-verified** | **14** | `US-001`, `US-009`, `US-015`, `US-024`, `US-025`, `US-040`, `US-041`, `US-042`, `US-044`, `US-047`, `US-048`, `US-049`, `US-050`, `US-051` |
| **API-ready** | **37** | `US-002`..`US-005`, `US-007`, `US-008`, `US-010`..`US-012`, `US-014`, `US-016`..`US-023`, `US-026`..`US-031`, `US-038`, `US-039`, `US-043`, `US-045`, `US-046`, `US-052`..`US-059` |
| **Partial** | **4** | `US-006` (empty-allowlist/R04/R08 UI gate previously run with test-session bypass, not re-run with real R04/R08 DEV logins), `US-035`..`US-037` (upstream `HRM-01..04` sync tested for graceful degradation; live upstream services not co-running) |
| **Moved to Finance module** | **1** | `US-013` (`HRM05-OD-01`, `410 Gone`) |
| **Moved to FIN-04 (Finance)** | **3** | `US-032`, `US-033`, `US-034` (`HRM05-OD-05`, `410 Gone`) |
| **Architecture-Constraint** | **1** | `US-060` (permanent `FIN-06` exclusion) |
| **HELD** | **4** | `US-061` (Kafka), `US-062` (7–8+ yr retention/purge), `US-063` (Redis), `US-064` (UGC pay matrix / visiting faculty) |
| **Total** | **64** | 100% reconciled |

---

## 3. Defaults & Locked Owner Decisions Applied

Recorded in [docs/hrm/hrm-05/HRM05_BUILD_DEFAULTS.md](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/HRM05_BUILD_DEFAULTS.md), [docs/reports/HRM05_BUILD_DEFAULTS.md](file:///d:/CampXSync/CampXSync_V2.0/docs/reports/HRM05_BUILD_DEFAULTS.md), and Blueprint V1.1 ([hrm_05_payroll_fixation_service_blueprint_v1_1.md](file:///D:/CampXSync/Documentation/HRMS/MicroServices/hrm_05_payroll_fixation_service_blueprint_v1_1.md)):
- **Part B2 Locked Decisions:** `OD-01` (statutory rates/slabs retired `410 Gone` -> Finance), `OD-03` (out-of-band exceptions -> `PENDING_EXCEPTION_APPROVAL` for Registrar `R31` via `hrm05.exception.approve`), `OD-05` (tax declarations retired `410 Gone` -> `FIN-04`; tax tab removed from `/my/compensation`; `hrm05.self.tax.write` grants revoked), `OD-02` & `OD-04` retained as built.
- **Part B Design Fixes (#1–#13):** Stage-1 reject (`POST /fixations/{id}/hr-review/reject`), `R17` own fixation skips Stage-1 to `R05`, reversal restores prior open end date atomically, delegate barred from approving delegating Principal's own fixation, unfinalized upstream blocks seal (no R17 reason override), batch `is_voided` + outbox event + FIN-06 exclusion on reopen, mid-month `structure_segments_json` + `join_date`/`exit_date` + nullable `statutory_rate_version_ref` (zero slab rates in snapshot/hash), DB triggers blocking approved amount/item mutation, `R05`-approved `hrm.batch_seal_exclusions`, granular IAM keys (`hrm05.amount.unmask`, `hrm05.adjustment.approve`, `hrm05.delegation.manage`, `hrm05.salary_hold.approve`, `hrm05.fin06.consume`), non-DEV startup refusal on missing `CAMPX_HRM05_F4_ENCRYPTION_KEY` + `kv1:v1:` tag, bulk review & bulk approve endpoints with per-record SoD/audit, and `US-023` promoted to `P0`/`G4`.

---

## 4. Carry-Over Register (Recorded — Do Not Build in This Pass)

1. **Dormant DEV tables & keys:** `hrm.statutory_slabs`, `hrm.tax_declaration_windows`, `hrm.tax_declarations`, and legacy `hrm05.*` keys remain dormant in DEV (additive-only rule; drop later once Finance owns them).
2. **Finance-side builds (not built):** `FIN-06` statutory rate service, `FIN-04` tax declaration module, `FIN-06` & `HRM-08` consumer builds.
3. **`STATUTORY_DEDUCTION` pay components:** Owner cleanup decision for any existing pay components in the `STATUTORY_DEDUCTION` category.
4. **Board-approval threshold for out-of-band exceptions:** No monetary/percentage threshold invented now; owner to define policy threshold.
5. **Enterprise RBAC Matrix amendment:** Record additive `R31` (`REGISTRAR`) `hrm05.exception.approve` grant in the authoritative Enterprise RBAC Matrix document.
6. **Second-person verification of Board-approval documents:** Automated document-existence check (`STM-06`) is enforced; optional second-person content verification deferred.
7. **Production KMS for F4 encryption (`UAN`/`ESIC`):** Non-DEV startup guard and `kv1:v1:` ciphertext versioning are in place; production key management/rotation service stays an owner decision.
8. **17 empty legacy `pay.*` tables:** Disposition/retirement plan remains open (untouched in DEV).
9. **Visual Architecture Diagram PNG (`HRM-05_Payroll_Fixation_Service_V1_1_1.png`):** Text blueprint V1.1 was updated with all Part B2/Part C changes, but regenerating the static raster PNG diagram was deferred to carry-over.
10. **Partial stories (`US-006`, `US-035`..`US-037`):** Re-running `US-006` allowlist/R04/R08 denial with real DEV R04/R08 logins and running live co-hosted `HRM-01..04` integration tests against `:8115..:8118` remain carry-over verification items; 2,000-employee live seal timing (`US-059` secondary scale target beyond verified 500-employee <=10s live seal) also logged for dedicated load-test run.
11. **`HELD` stories:** `US-061` (Kafka), `US-062` (7–8+ yr retention & purge, `HRM05-OD-07`), `US-063` (Redis), `US-064` (UGC pay matrix / visiting faculty).

---

## 5. Commit Hashes

- **Step 0 Pre-Correction Registry Commit:** `a641baf0`
- **Final Correction Pass Commit:** Created immediately after this report and `MODULE_STATUS_REGISTRY.csv` update (local commit only; not pushed).
