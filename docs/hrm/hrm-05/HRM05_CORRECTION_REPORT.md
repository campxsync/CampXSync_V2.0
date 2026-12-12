# HRM-05 Payroll Fixation Service (`:8119`) — Correction, Stitch UI & Evidence Close-Out Report

**Date:** 2026-12-12  
**Branch:** `feature/java-backend-integration`  
**Target Database:** DEV Supabase `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`) ONLY  
**Step 0 Pre-Fix Registry Commit:** `b39a231c` (`chore(registry): mark HRM-05 UI and evidence fix in progress`)  
**Prior Correction Pass Commits:** `a641baf0` (registry), `8435b43a` (correction pass)  
**External Architecture Blueprint Path:** `D:\CampXSync\Documentation\HRMS\MicroServices\hrm_05_payroll_fixation_service_blueprint_v1_1.md`  
**Authoritative Build Defaults (single copy):** [docs/hrm/hrm-05/HRM05_BUILD_DEFAULTS.md](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/HRM05_BUILD_DEFAULTS.md) (pointer retained at [docs/reports/HRM05_BUILD_DEFAULTS.md](file:///d:/CampXSync/CampXSync_V2.0/docs/reports/HRM05_BUILD_DEFAULTS.md))  
**Refreshed IAM & Schema Snapshot SHA-256:** `14c5a219781ad53f562d80ed73329acb635eb76e36e0ecb40f3409782d9656e1` ([20261211181000_snapshot__hrm05_iam_and_schema.json](file:///d:/CampXSync/CampXSync_V2.0/database/migrations/20261211181000_snapshot__hrm05_iam_and_schema.json))

---

## 1. Part 1 — Content Integrity, Builds, Suites & Credential Audit

### 1.1 Frontend File Audit & Repair
Prior to this pass, all 5 HRM-05 pages lived outside `frontend/src/app/(dashboard)/` (missing the persistent CampXSync left navigation rail, top header, and Stitch `CampXSync Enterprise` design tokens) and were barebones utility tables (`116–225` lines). Additionally, 5 tracked non-frontend files were found at `0 bytes` from the accidental IDE "Reject all" (`20261211180000_hrm05_correction_pass_schema.{sql,rollback.sql}`, `20261211181000_hrm05_correction_pass_iam.{sql,rollback.sql}`, and `docs/hrm/hrm-05/HRM05_BUILD_DEFAULTS.md`) and were restored to match the live DEV state.

| File | Before | After (Rebuilt) | Status |
|---|---:|---:|---|
| `frontend/src/components/hrm05/hrm05-ui.tsx` | *(absent)* | Shared Stitch shell, `formatINR`, `MaskedAmount`, `StatusChip`, loading/empty/error/permission-denied states | **Created** |
| `frontend/src/app/(dashboard)/college/payroll-fixation/catalog/page.tsx` | 208 lines (outside `(dashboard)`) | Full Stitch Pay Catalog (KPI strip, create grade & component forms, filterable tables, INR `tabular-nums`) | **Rebuilt in `(dashboard)`** |
| `frontend/src/app/(dashboard)/college/payroll-fixation/fixations/page.tsx` | 225 lines (outside `(dashboard)`) | Full Stitch Draft/Submit + Gross/CTC Preview + status-filtered register + Auditor R28 masking | **Rebuilt in `(dashboard)`** |
| `frontend/src/app/(dashboard)/college/payroll-fixation/approvals/page.tsx` | 126 lines (outside `(dashboard)`) | Full Stitch Approval Queue (R31 exception approve/reject, R17 Stage-1 review/reject with reason, R05 Stage-2 approve/reject) | **Rebuilt in `(dashboard)`** |
| `frontend/src/app/(dashboard)/college/payroll-fixation/batches/page.tsx` | 161 lines (outside `(dashboard)`) | Full Stitch Batch Console (create, live readiness panel, seal, void/reopen, seal exclusions, FIN-06 ack & discrepancy badges, copyable SHA-256) | **Rebuilt in `(dashboard)`** |
| `frontend/src/app/(dashboard)/my/compensation/page.tsx` | 138 lines (outside `(dashboard)`) | Full Stitch Self-Service Portal (INR structure, itemized table, interactive Download Fixation Letter, F4 masked statutory profile, history; **no tax tab**) | **Rebuilt in `(dashboard)`** |
| `frontend/src/app/api/college/payroll-fixation/[...path]/route.ts` | 77 lines | Thin Gateway proxy, zero `@/lib/db`, RFC 7807 503 fallback | **Verified intact** |
| `frontend/src/app/api/my/compensation/[...path]/route.ts` | 63 lines | Thin Gateway proxy, zero `@/lib/db`, RFC 7807 503 fallback | **Verified intact** |
| `frontend/src/lib/auth/resolve-role.ts` | 555 lines | `FINANCE_MANAGER (R15)` / `ACCOUNTANT (R16)` / HR roles intact | **Verified intact** |
| `frontend/src/lib/nav-config.ts` | 211 lines | `getFilteredNavConfig` gating `/college/payroll-fixation/*` away from R04/R08 | **Verified intact** |
| `frontend/src/middleware.ts` | 865 lines | Empty-default `CAMPX_HRM05_ALLOWLIST` + `/my/*` guard intact | **Verified intact** |

### 1.2 Builds & Automated Test Totals
- **Frontend Production Build (`cd frontend; npm run build`):** **EXIT 0** (`54/54` static pages + all dynamic `(dashboard)` routes built cleanly).
- **Frontend TypeScript (`cd frontend; npx tsc --noEmit`):** **EXIT 0** (`0` errors).
- **HRM-05 Full Maven Suite (`mvn test -pl services/hrm-services/hrm-05-payroll-fixation-service`):** **32/32 PASS, 0 failures, 0 errors, 0 skipped**:
  - `Hrm05UnitAndSecurityTest`: **7/7 PASS** ([XML](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/TEST-com.campx.hrm.payroll.Hrm05UnitAndSecurityTest.xml))
  - `Hrm05LiveRlsAndWorkflowIntegrationTest`: **1/1 PASS** ([XML](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/TEST-com.campx.hrm.payroll.Hrm05LiveRlsAndWorkflowIntegrationTest.xml))
  - `Hrm05PartALiveEvidenceTest`: **17/17 PASS** ([XML](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/TEST-com.campx.hrm.payroll.Hrm05PartALiveEvidenceTest.xml))
  - `Hrm05EvidenceGapsIntegrationTest`: **7/7 PASS** ([XML](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/TEST-com.campx.hrm.payroll.Hrm05EvidenceGapsIntegrationTest.xml))
- **API Gateway Full Maven Suite (`mvn test -pl api-gateway`):** **201 run / 196 PASS / 3 pre-existing unrelated failures / 2 skipped** (`GatewayInstituteAdminIntegrationTest`, `GatewaySubjectIntegrationTest`, `LiveG1Tier1RlsExecutionTest` — pre-existing prior to HRM-05 per `MODULE_STATUS_REGISTRY.csv`).
  - `GatewayIdentityResolutionTest`: **33/33 PASS**, including new `test33_hrm05NewRolesAndExistingRolesRegression` proving all existing roles (`COLLEGE_ADMIN` R04, `HOD` R08, `PRINCIPAL` R05, `DEAN` R07, `REGISTRAR` R31, `AUDITOR` R28, `FACULTY` R10) resolve identically alongside new roles (`HR_MANAGER` R17, `HR_OFFICER` R18, `FINANCE_MANAGER` R15, `ACCOUNTANT` R16, `SERVICE_CLIENT` R27), with zero elevation to `COLLEGE_ADMIN`.
  - `GatewayRateLimiterTest`: **15/15 PASS** (including `hrm05` rate-limit group).

### 1.3 Credential & DEV-Only Persona Audit
- Removed the hardcoded fallback secret (`'hrm05-dev-live-hmac-secret'`) from `scripts/demo/hrm05_real_login_click_demo.mjs`; both `scripts/dev/hrm05_seed_dev_personas.mjs` and `scripts/demo/hrm05_stitch_ui_and_gateway_proof.mjs` read credentials from gitignored `.env.audit` only (zero passwords or keys committed in tracked files).
- Confirmed all seeded HRM-05 personas (`hrm05.r17@demo.campxsync.test`, `hrm05.r18@demo.campxsync.test`) are DEV-only (`azulbaxszsqxymqmlwfe` URL guard enforced in `hrm05_seed_dev_personas.mjs`).
- Replaced raw Gmail addresses in committed evidence/reports with persona aliases (`r05_principal`, `r10_faculty`, `r04_college_admin`, `r08_hod`, `r28_auditor`); confirmed the underlying DEV Gmail test accounts in `.env.audit` are owner-controlled DEV test accounts.

---

## 2. Part 2 — Stitch-Standard UI Rebuild & Headed Playwright Evidence

- **Stitch Project:** `14335906385421342602` (`CampXSync Enterprise` design system: `#F8FAFC` canvas, `#FFFFFF` cards with `1px #E2E8F0` border, `#4F46E5` primary CTA, `#059669` / `#D97706` / `#E11D48` semantic badges, `Inter` + `JetBrains Mono` `tabular-nums`, Indian Rupee grouping `₹`).
- **Playwright Run (`node scripts/demo/hrm05_stitch_ui_and_gateway_proof.mjs`, `CAMPX_ALLOW_TEST_SESSION=false`):** **`allPassed = true`** — **12/12 Desktop (`1440×900`) UI click steps PASS**, **5/5 Mobile (`390×844`) responsive screenshots**, **full `.webm` video**, and **8/8 Through-the-Gateway proofs PASS**.
- **Evidence Directory:** [docs/hrm/hrm-05/evidence/ui/](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/ui/) ([RESULTS.json](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/ui/RESULTS.json), video `hrm05_stitch_ui_demo.webm`).

| # | Persona Alias | Screen / Action (UI Clicks Only, Real Login) | Screenshot File | Result |
|---|---|---|---|---|
| 1 | `r17_hr_manager` | Pay Catalog — Create Pay Grade (`HTTP 201`) + INR CTC band | `01_desktop_r17_catalog_create_grade.png`, `11_mobile_catalog.png` | **PASS** |
| 2 | `r18_hr_officer` | Fixations — Compute Preview (`₹`) + Draft & Submit (`HTTP 201`) | `02_desktop_r18_fixations_preview_draft_submit.png`, `12_mobile_fixations.png` | **PASS** |
| 3a | `r17_hr_manager` | Batch Console — Create `REGULAR` monthly batch + Readiness blockers + Blocked Seal (`HTTP 422`) | `05a_desktop_r17_regular_batch_blocked.png` | **PASS** |
| 3b | `r17_hr_manager` | Approval Queue — Stage-1 HR Review (`HTTP 200`) | `03_desktop_r17_approvals_stage1_review.png`, `13_mobile_approvals.png` | **PASS** |
| 3c | `r17_hr_manager` | Approval Queue — Stage-1 Reject with mandatory reason (`HTTP 200`) | `03b_desktop_r17_stage1_reject_with_reason.png` | **PASS** |
| 4 | `r05_principal` | Approval Queue — Stage-2 Principal Approval (`HTTP 200`) | `04_desktop_r05_approvals_stage2_approve.png` | **PASS** |
| 5a | `r17_hr_manager` | Batch Console — Readiness clear + Seal `REGULAR` monthly batch (`HTTP 200`, `48` employees, SHA-256) | `05b_desktop_r17_regular_batch_sealed.png`, `14_mobile_batches.png` | **PASS** |
| 5b | `r27_service_client` → `r17_hr_manager` | `FIN-06` `ACCEPTED` ack (sole API step) + verified in Batch Console UI | `06_desktop_r17_batch_fin06_ack.png` | **PASS** |
| 6 | `r10_faculty` | My Compensation — INR structure, no tax tab, F4 masked profile, Download Fixation Letter click | `07_desktop_r10_my_compensation_letter.png`, `15_mobile_my_compensation.png` | **PASS** |
| 7a | `r04_college_admin` | Admin Pay Catalog denied (RBAC / middleware gate) | `08_desktop_r04_permission_denied.png` | **PASS** |
| 7b | `r04_college_admin` | My Compensation own-record self-service allowed | `09_desktop_r04_my_compensation_allowed.png` | **PASS** |
| 8 | `r28_auditor` | Fixations Register — Auditor R28 masked banner + `400` masked lock pills (zero raw amounts) | `10_desktop_r28_auditor_masked.png` | **PASS** |

---

## 3. Part 3 — Evidence Gaps Closure

### 3.1 Part B Checklist (B1–B13 + Key Rename)

| Item | Requirement | Implementation File | Named Test | Result |
|---|---|---|---|---|
| **B1** | Stage-1 reject (`hr-review/reject`) | `Hrm05DomainService.java` (`hrRejectFixation`), `approvals/page.tsx` | `Hrm05PartALiveEvidenceTest.test17_PartB_DelegationLimitsAndSealExclusionsAndBulkApprove` + UI `03b_desktop_r17_stage1_reject_with_reason.png` | **PASS** |
| **B2** | HR Manager's own fixation skips Stage-1 to R05 | `Hrm05DomainService.java` (`submitFixation`) | `Hrm05PartALiveEvidenceTest.test02_SelfModificationProhibitedForR17R18R05` | **PASS** |
| **B3** | Reversal restores prior open `effective_to = NULL` | `Hrm05DomainService.java` (`reverseFixation`) | `Hrm05PartALiveEvidenceTest.test03_Us020_WithdrawReverseBeforeAndAfterSeal` | **PASS** |
| **B4** | Delegate cannot approve Principal's own fixation | `Hrm05DomainService.java` (`approveFixation`) | `Hrm05PartALiveEvidenceTest.test17_PartB_DelegationLimitsAndSealExclusionsAndBulkApprove` | **PASS** |
| **B5** | One seal rule (unfinalized upstream blocks seal, no R17 override) | `Hrm05DomainService.java` (`sealBatch`) | `Hrm05PartALiveEvidenceTest.test09_Us041_SealBlockedOnMissingFixationPendingRevisionOrUnfinalizedUpstream` | **PASS** |
| **B6** | Batch void on reopen + outbox + excluded from FIN-06 | `Hrm05DomainService.java` (`reopenBatch`, `getFin06PaginatedBatch`) | `Hrm05PartALiveEvidenceTest.test10_Us042_Us044_DiscrepancyReopenVoidedAndSupplementary` + `Hrm05EvidenceGapsIntegrationTest.test06_Concurrency_ReopenRacingFin06Read` | **PASS** |
| **B7** | Mid-month segments + `join_date`/`exit_date` + zero slab rates in hash | `Hrm05DomainService.java` (`sealBatch`) | `Hrm05EvidenceGapsIntegrationTest.test01_PartB7_MidMonthSegmentsJoinExitDatesAndZeroStatutoryRatesInHash` | **PASS** |
| **B8** | Immutable approved amounts DB trigger | `20261211180000_hrm05_correction_pass_schema.sql` | `Hrm05PartALiveEvidenceTest.test17_PartB_DelegationLimitsAndSealExclusionsAndBulkApprove` | **PASS** |
| **B9** | Seal exclusion list + auto-roll into next `SUPPLEMENTARY` batch | `Hrm05DomainService.java` (`createSealExclusion`, `approveSealExclusion`, `sealBatch`) | `Hrm05EvidenceGapsIntegrationTest.test02_PartB9_PrincipalApprovedExclusionRollsIntoNextSupplementaryBatch` | **PASS** |
| **B10** | Granular IAM key catalogue (18 active V1.1 keys) | `20261211181000_hrm05_correction_pass_iam.sql` | Live DEV SQL verification + `Hrm05PartALiveEvidenceTest.test16_LegacyKeysAndLegacyR06ApproveGrantNoAccess` | **PASS** |
| **B11** | Fail-closed F4 encryption key + `kv1:v1:` ciphertext tag | `SecurityMasker.java` (`validateEncryptionKeyConfigured`) | `Hrm05UnitAndSecurityTest` (7/7 PASS) | **PASS** |
| **B12** | Bulk review & bulk approve with per-record SoD | `Hrm05DomainService.java` (`bulkReviewFixations`, `bulkApproveFixations`) | `Hrm05PartALiveEvidenceTest.test17_PartB_DelegationLimitsAndSealExclusionsAndBulkApprove` | **PASS** |
| **B13** | Opening-balance import (`US-023`) promoted to P0 / G4 | `HRM05_USER_STORIES_V1_1_FINAL.csv`, `Hrm05DomainService.java` (`importOpeningBalances`) | `Hrm05PartALiveEvidenceTest.test06_Us022_Us023_BulkIncrementExcludesSelfAndOpeningBalanceSod` | **PASS** |
| **Rename** | `hrm05.fin06.view` renamed to `hrm05.fin06.consume` | `20261211181000_hrm05_correction_pass_iam.sql` | Live DEV `iam.permissions` query (zero `hrm05.fin06.view` rows; `hrm05.fin06.consume` active) | **PASS** |

### 3.2 Final Active `hrm05.*` IAM Key Catalogue (18 Active V1.1 Keys)
Verified live against DEV `azulbaxszsqxymqmlwfe` (`iam.permissions` + `iam.role_permissions`):
1. `hrm05.adjustment.approve` (`HR_MANAGER`, `PRINCIPAL`)
2. `hrm05.amount.unmask` (`AUDITOR`)
3. `hrm05.analytics.read` (`HR_MANAGER`, `SERVICE_CLIENT`)
4. `hrm05.audit.read` (`AUDITOR`, `HR_MANAGER`)
5. `hrm05.batch.manage` (`HR_MANAGER`)
6. `hrm05.catalog.manage` (`HR_MANAGER`)
7. `hrm05.catalog.read` (`HR_MANAGER`, `HR_OFFICER`, `PRINCIPAL`, `SERVICE_CLIENT`)
8. `hrm05.delegation.manage` (`PRINCIPAL`)
9. `hrm05.exception.approve` (`REGISTRAR`)
10. `hrm05.f4.unmask` (`AUDITOR`, `HR_MANAGER`)
11. `hrm05.fin06.consume` (`ACCOUNTANT`, `FINANCE_MANAGER`, `SERVICE_CLIENT`)
12. `hrm05.fixation.approve` (`PRINCIPAL`)
13. `hrm05.fixation.read` (`HR_MANAGER`, `HR_OFFICER`, `PRINCIPAL`)
14. `hrm05.fixation.review` (`HR_MANAGER`)
15. `hrm05.fixation.write` (`HR_MANAGER`, `HR_OFFICER`)
16. `hrm05.salary_hold.approve` (`PRINCIPAL`)
17. `hrm05.self.read` (all 14 employee roles incl. `COLLEGE_ADMIN`, `HOD`, `AUDITOR`, `FACULTY`)
18. `hrm05.statutory.write` (`HR_MANAGER`, `HR_OFFICER`)

*(Plus `1` retired V1.1 key `hrm05.self.tax.write` with `0` role grants per OD-05, and `8` dormant legacy `hrm05.*` keys preserved untouched in DEV.)*

### 3.3 Through-the-Gateway Proof (`:8080` → `:8119`, Real DEV Logins)
Executed in `scripts/demo/hrm05_stitch_ui_and_gateway_proof.mjs` (`RESULTS.json` → `gatewayProofs` **8/8 PASS**):
- `R04` (`COLLEGE_ADMIN`): `GET /api/v1/hrm/05/my/fixations` → **200**, `GET /api/v1/hrm/05/fixations` → **403**.
- `R08` (`HOD`): `GET /api/v1/hrm/05/my/fixations` → **200**, `GET /api/v1/hrm/05/fixations` → **403**.
- `R28` (`AUDITOR`): `GET /api/v1/hrm/05/audit-trail` → **200** (`amountsMaskedByDefault: true`), `GET /api/v1/hrm/05/fixations` → **200** (`amountsMaskedByDefault: true`, all amounts `"MASKED"`).
- Forged Bearer JWT to Gateway `:8080` → **401**; forged `X-Gateway-Signature` direct to `:8119` → **401**.
- `R15` (`FINANCE_MANAGER`) & `R16` (`ACCOUNTANT`): Gateway role resolution verified in `GatewayIdentityResolutionTest.test33_hrm05NewRolesAndExistingRolesRegression` (PASS); read-only FIN-06 handoff (`GET` 200, `POST .../ack` 403) enforced in `Hrm05DomainService.requireFin06Consumer` and verified in `Hrm05LiveRlsAndWorkflowIntegrationTest` (live DEV R15/R16 Supabase Auth accounts are not yet provisioned in `.env.audit`).

### 3.4 Upstream Feeds, Load (`US-059`), Write Concurrency & Restart Proof (`US-003`)
- **Upstream Feeds (`US-035..037`, stay `Partial`):** `Hrm05DomainService.sealBatch` enforces `SELECT COUNT(*) FROM hrm.upstream_input_snapshots WHERE tenant_id = ? AND pay_period = ? AND is_period_finalized = false ...`. When an unfinalized upstream row exists for the period, seal unconditionally fails with `422 HRM05_UPSTREAM_UNFINALIZED` (zero R17 override). In fresh future pay periods where co-hosted `HRM-01..04` services have not yet pushed rows into `hrm.upstream_input_snapshots`, `COUNT(*) = 0` allows the seal to proceed. There are **zero test-only bypass flags** in HRM-05 production code paths (`CAMPX_ALLOW_TEST_SESSION` defaults to `false`; `CAMPX_HRM05_ALLOWLIST` defaults to `''` deny-all; `CAMPX_HRM05_F4_ENCRYPTION_KEY` fails closed outside DEV).
- **Load Targets (`US-059` → `API-ready`):** `Hrm05EvidenceGapsIntegrationTest.test07_Us059_Load2000EmployeesSealAnd50ConcurrentRequests` seeded **2,000** approved fixations in DEV PostgreSQL and sealed the batch in **`1,959 ms` (`1.96 s`)** (`<= 10s` SLA), followed by **50 concurrent preview requests** completing in **`22 ms`** with `0` errors.
- **Write Concurrency:** Verified in `Hrm05EvidenceGapsIntegrationTest`:
  - `test04_Concurrency_TwoSimultaneousApprovalsOfSameFixation` (**PASS**: 1 × `200`, 1 × `409`)
  - `test05_Concurrency_ApprovingWhileSealRuns` (**PASS**: zero deadlock/corruption)
  - `test06_Concurrency_ReopenRacingFin06Read` (**PASS**: post-reopen FIN-06 returns `count = 0`)
- **Restart Proof (`US-003`):** Current grade is **`API-ready`** (not `Demo-verified`) because [RESTART_PROOF.json](file:///d:/CampXSync/CampXSync_V2.0/docs/hrm/hrm-05/evidence/restart/RESTART_PROOF.json) proves durability across `:8119` stop/restart via API calls rather than a browser UI click-through.

---

## 4. Strict Re-Graded 64-Story Breakdown & Demo Evidence Map

Updated in [HRM05_USER_STORIES_V1_1_FINAL.csv](file:///d:/CampXSync/CampXSync_V2.0/docs/user-stories/HRM05_USER_STORIES_V1_1_FINAL.csv):

| Status | Count | Story IDs |
|---|---:|---|
| **Demo-verified** | **17** | `US-001`, `US-006`, `US-009`, `US-015`, `US-016`, `US-024`, `US-025`, `US-041`, `US-042`, `US-044`, `US-047`, `US-048`, `US-049`, `US-050`, `US-051`, `US-052`, `US-054` |
| **API-ready** | **34** | `US-002`..`US-005`, `US-007`, `US-008`, `US-010`..`US-012`, `US-014`, `US-017`..`US-023`, `US-026`..`US-031`, `US-038`, `US-039`, `US-043`, `US-045`, `US-046`, `US-053`, `US-055`..`US-059` |
| **Partial** | **4** | `US-035`..`US-037` (live co-hosted `HRM-01..04` producers), `US-040` (demoted from `Demo-verified` — `HRM-06` Onboarding & `HRM-07` Exit not built yet) |
| **Moved to Finance module** | **1** | `US-013` (`HRM05-OD-01`, `410 Gone`) |
| **Moved to FIN-04 (Finance)** | **3** | `US-032`, `US-033`, `US-034` (`HRM05-OD-05`, `410 Gone`) |
| **Architecture-Constraint** | **1** | `US-060` (permanent `FIN-06` exclusion) |
| **HELD** | **4** | `US-061` (Kafka), `US-062` (7–8+ yr retention/purge), `US-063` (Redis), `US-064` (UGC pay matrix / visiting faculty) |
| **Total** | **64** | 100% reconciled |

### Demo-Verified Story → Screenshot Map (`docs/hrm/hrm-05/evidence/ui/`)
- `US-001`: `01_desktop_r17_catalog_create_grade.png` .. `10_desktop_r28_auditor_masked.png`
- `US-006`: `08_desktop_r04_permission_denied.png`, `09_desktop_r04_my_compensation_allowed.png`
- `US-009`, `US-048`: `01_desktop_r17_catalog_create_grade.png`, `11_mobile_catalog.png`
- `US-015`, `US-016`, `US-049`: `02_desktop_r18_fixations_preview_draft_submit.png`, `12_mobile_fixations.png`
- `US-024`: `03_desktop_r17_approvals_stage1_review.png`, `03b_desktop_r17_stage1_reject_with_reason.png`, `13_mobile_approvals.png`
- `US-025`: `04_desktop_r05_approvals_stage2_approve.png`
- `US-041`: `05a_desktop_r17_regular_batch_blocked.png`, `14_mobile_batches.png`
- `US-042`: `05b_desktop_r17_regular_batch_sealed.png`
- `US-044`: `06_desktop_r17_batch_fin06_ack.png`
- `US-047`, `US-051`: `07_desktop_r10_my_compensation_letter.png`, `09_desktop_r04_my_compensation_allowed.png`, `15_mobile_my_compensation.png`
- `US-050`: `03_desktop_r17_approvals_stage1_review.png`, `03b_desktop_r17_stage1_reject_with_reason.png`, `04_desktop_r05_approvals_stage2_approve.png`, `05a_desktop_r17_regular_batch_blocked.png`, `05b_desktop_r17_regular_batch_sealed.png`, `06_desktop_r17_batch_fin06_ack.png`, `13_mobile_approvals.png`, `14_mobile_batches.png`
- `US-052`: `08_desktop_r04_permission_denied.png`, `09_desktop_r04_my_compensation_allowed.png`
- `US-054`: `10_desktop_r28_auditor_masked.png`

---

## 5. Carry-Over Register (Recorded — Do Not Build in This Pass)

1. **Regenerated Blueprint PNG Diagram (`HRM-05_Payroll_Fixation_Service_V1_1_1.png`):** Done outside by the design agent.
2. **Dormant retired DEV tables & keys:** `hrm.statutory_slabs`, `hrm.tax_declaration_windows`, `hrm.tax_declarations`, `hrm05.self.tax.write` (0 grants), and `8` legacy `hrm05.*` keys remain dormant in DEV.
3. **Downstream & Peer Module Builds:** Finance `FIN-04` (tax declarations), `FIN-06` (statutory rates & payroll execution), `HRM-08` (analytics consumer), and `HRM-06`/`HRM-07` (onboarding/exit intake for `US-040`).
4. **Board-approval threshold** for out-of-band exceptions (owner policy decision).
5. **Enterprise RBAC Matrix amendment** for Registrar `R31` (`hrm05.exception.approve`).
6. **Second-person Board document content verification** (automated `STM-06` document-existence check is live).
7. **Production KMS / key rotation** for F4 `UAN`/`ESIC` encryption (fail-closed startup guard + `kv1:v1:` tag live).
8. **17 empty legacy `pay.*` tables** (untouched in DEV; disposition open).
9. **Live co-hosted `HRM-01..04` integration & DEV `R15`/`R16` Auth accounts:** `US-035..037` remain `Partial` until co-hosted upstream runs execute; `R15`/`R16` DEV logins can be added to `.env.audit` when Finance wave begins.
10. **`HELD` stories:** `US-061` (Kafka), `US-062` (7–8+ yr retention/purge, `HRM05-OD-07`), `US-063` (Redis), `US-064` (UGC pay matrix / visiting faculty).

---

## 6. Commit Hashes

- **Step 0 Pre-Fix Registry Commit:** `b39a231c`
- **Final Close-Out Commit:** Recorded in git history immediately following this report and `MODULE_STATUS_REGISTRY.csv` update (local commit only; not pushed).
