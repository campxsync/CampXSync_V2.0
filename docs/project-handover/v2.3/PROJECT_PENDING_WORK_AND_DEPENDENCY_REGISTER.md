# CampXSync Pending Work & Dependency Register (V2.3)

- **Inspection date:** `2026-12-14`
- **Authoritative Source:** `docs/reports/PENDING_AND_BLOCKED_USER_STORIES.csv` (**192 total rows** across 4 domains / 22 modules)

---

## 1. Next-Session Resume Checkpoint
**Resume Point: `HRM-08` HR Analytics & Reports (`:8122`) — Gate G3 SQL Patch & Foundation**

1. **Zero DEV DB mutations have been executed for `HRM-08`.** The following drafted SQL files sit untracked on disk:
   - `database/migrations/20261214123000_hrm08_rbac_14_canonical_permissions.sql` (+ `.rollback.sql`)
   - `database/migrations/20261214124000_hrm08_foundation_schema_and_force_rls.sql` (+ `.rollback.sql`)
2. **Apply 2 pre-approved SQL patches BEFORE executing on DEV `azulbaxszsqxymqmlwfe`:**
   - **Patch 1 (`R27 CADM_06` RLS Tightening):** Restrict `R27 CADM_06` (`hrm08.institutional_reporting.consume`) RLS on `hrm.analytics_dept_aggregates` strictly to `sensitivity_tier = 'A1'`.
   - **Patch 2 (Full 14 Appendix A KPIs + DB Invariant Checks):** Seed all **14** canonical Appendix A KPIs (currently 11) and verify all DB checks before execution:
     - `k >= 5` (`k_anonymity_min_cohort >= 5`)
     - `a4_ttl <= general_ttl`
     - `second_approver_id <> requester_id` (dual-control SoD)
     - Finalized filing status transitions ONLY to `EXPIRED`
     - `REVOKE ALL FROM PUBLIC` on all `SECURITY DEFINER` helpers
     - `R29` (`REPORT_USER`) college/dept claim scoping + `NOT ILIKE 'APPRAISAL%'` exclusion
3. **Execute patched migrations on DEV ONLY** after owner confirmation, then complete Gate `G3` (`:8122` service scaffold, Gateway `hrm08` 60/min & `hrm08-export` 10/min limiters, G3 unit/live RLS tests) and proceed through `G4 -> G5 -> G6` (`48` MVP stories; `5` HELD: `US-041`–`US-044`, `US-053`).
4. **Git Policy:** Local commits only; never push without explicit owner authorization.

---

---

## 2. External Service Dependencies & Carry-Overs
| External Service / Capability | Impacted Modules | Current State |
|---|---|---|
| **`COMM-01` Notification Service** | `HRM-07` (`US-010`, `019`, `026`, `029`), `HRM-08` (`US-027`), `HRM-02..06` | Unbuilt (`0` Java files). Services persist link-only notification events into `sys.outbox_events`. |
| **`CADM-02` Outbox Listener / Restore Consumer** | `HRM-06` (onboarding), `HRM-07` (`US-026`, `US-047`) | Unwired consumer for HR exit deactivation/restore outbox events. |
| **`HRM-09` Training & Development** | `HRM-04`, `HRM-06`, `HRM-08` (`US-013`, `US-047`) | Not deployed (`0` directories). `HRM-08` degrades gracefully with `sourceStatus: "UNAVAILABLE"`. |
| **`FIN-04` / `FIN-06` Finance & Payroll Execution** | `HRM-02`, `HRM-04`, `HRM-05` (`4` stories moved to `FIN-04`) | Unbuilt; `HRM-05` exposes sealed batch contracts ready for consumption. |
| **Kafka Event Bus & `IADM-05` DPDP Retention Contracts** | Platform-wide `HELD` stories across modules | Deferred/HELD pending Kafka infrastructure and domain retention execution contracts. |

---

## 3. Pending / Partial / Held Summary Across All Domains

### By Domain
| Domain | Rows | Modules Affected |
|---|---:|---:|
| `CADM` | 81 | 6 |
| `HRM` | 83 | 7 |
| `IADM` | 25 | 6 |
| `STM` | 3 | 3 |

### By Module
| Module | Rows |
|---|---:|
| `CADM-01` | 7 |
| `CADM-02` | 14 |
| `CADM-03` | 1 |
| `CADM-04` | 24 |
| `CADM-05` | 8 |
| `CADM-06` | 27 |
| `HRM-01` | 4 |
| `HRM-02` | 16 |
| `HRM-03` | 20 |
| `HRM-04` | 18 |
| `HRM-05` | 12 |
| `HRM-06` | 4 |
| `HRM-07` | 9 |
| `IADM-02` | 6 |
| `IADM-02 (Addendum)` | 13 |
| `IADM-03` | 2 |
| `IADM-05` | 2 |
| `IADM-06` | 1 |
| `IADM-07` | 1 |
| `STM-03` | 1 |
| `STM-06` | 1 |
| `STM-CROSS` | 1 |

### By Category
| Category | Count |
|---|---:|
| API-ready | 43 |
| Parked / Deferred | 31 |
| Partial | 23 |
| HELD | 11 |
| Partial (No Consumer) | 9 |
| Blocked (Missing HOD Contract & Persona) | 7 |
| Partial (Consumer Not Wired) | 6 |
| API/Backend Only (No Headed UI) | 5 |
| API/Screen-ready | 5 |
| Screen-ready | 5 |
| Blocked on Consumer Service | 5 |
| Partial (Cross-Service Contract) | 5 |
| Partial (External Service Dependency) | 5 |
| Moved to Finance (FIN-04) | 4 |
| Blocked on Domain Contracts | 3 |
| Blocked on Consumer & Scheduler | 3 |
| Inspection / Design | 2 |
| Deferred | 2 |
| Partial (DB Rotation Not Implemented) | 2 |
| Partial (View Outcome) | 1 |
| Blocked on Live Enforcers | 1 |
| Not Applicable (Provider Limit) | 1 |
| Test-verified Only (Shared DB Tx) | 1 |
| Deferred Dependency | 1 |
| Partial (No Headed Click-Through) | 1 |
| Partial (Incomplete Browser Coverage) | 1 |
| Partial (No SLO Targets / Consumers) | 1 |
| Partial (UI / Login Gap) | 1 |
| Partial (HRM-01 Dependency) | 1 |
| Partial (Deadline Guard Missing) | 1 |
| Partial (UI States Not All Clicked) | 1 |
| Partial (Contract Not Available) | 1 |
| Partial (No Producer) | 1 |
| Partial (No Scheduler) | 1 |
| Partial (Load & Consumers Missing) | 1 |

---

## 4. Complete Per-Domain Pending / Partial / Held Breakdown (192 Rows)

### Domain `CADM` (81 Rows)

| Module | Story ID | Status | Category | Reason | What Unblocks It |
|---|---|---|---|---|---|
| `CADM-01` | `CADM-01-US-002` | API-ready | API/Screen-ready | Implemented at API-ready level; no separate headed browser demo step was required or recorded. | Run headed demo verification if required. |
| `CADM-01` | `CADM-01-US-003` | API-ready | API/Screen-ready | The tenant-parameter sweep (docs/iadm/TENANT_PARAMETER_SWEEP.md) found client-supplied college IDs in the existing college-admin-service. Do not copy that pattern. | Run headed demo verification if required. |
| `CADM-01` | `CADM-01-US-004` | API-ready | API/Screen-ready | Implemented at API-ready level; no separate headed browser demo step was required or recorded. | Run headed demo verification if required. |
| `CADM-01` | `CADM-01-US-005` | API-ready | API/Screen-ready | Implemented at API-ready level; no separate headed browser demo step was required or recorded. | Run headed demo verification if required. |
| `CADM-01` | `CADM-01-US-007` | Partial | Partial | Gate: Step 0 finding on the effective-configuration contract. | Run headed demo verification if required. |
| `CADM-01` | `CADM-01-US-019` | Screen-ready | API/Screen-ready | Implemented at Screen-ready level; no separate headed browser demo step was required or recorded. | Run headed demo verification if required. |
| `CADM-01` | `CADM-01-US-020` | DEFERRED | Deferred | DEFERRED for the first release: the first catalogue holds no delegable setting (RBAC Matrix v3.0: R04 College Admin is view only on fee and attendance, and has no manage on examination). Build S04 so it shows 'No delegated settings available' (see US-028) and can edit a setting once one is catalogued. Do not invent a setting. Gate: Step 0 finding on the delegation contract. | Owner approves delegable settings in IADM-02 and CADM-01. |
| `CADM-02` | `CADM-02-US-007` | API-ready | API-ready | Backend API and unit tests pass (docs/cadm/cadm-02/evidence/US007_SERVICE.md; legacy college-admin/users retained), but full headed UI walkthrough is not applicable or not completed. | Complete UI walkthrough if required. |
| `CADM-02` | `CADM-02-US-008` | API-ready | API-ready | Backend API and unit tests pass (docs/cadm/cadm-02/evidence/US008_SCOPE.md; CollegeScopeGuardTest PASS), but full headed UI walkthrough is not applicable or not completed. | Complete UI walkthrough if required. |
| `CADM-02` | `CADM-02-US-009` | Partial / Blocked | Blocked (Missing HOD Contract & Persona) | Head of Department (R08) scope is blocked because Academic Modules (Course Management :8083) has not delivered the department-scope contract (D-02) and R08 demo seeding (D-04) was not executed. | Academic Modules delivers HOD department-scope contract and R08 DEV account is seeded. |
| `CADM-02` | `CADM-02-US-011` | API-ready | API-ready | Backend API and unit tests pass (HandoverGate on plat.college_cadm_handovers; completed/missing SQL proof; docs/cadm/cadm-02/evidence/US011_HANDOVER_GATE.md), but full headed UI walkthrough is not applicable or not completed. | Complete UI walkthrough if required. |
| `CADM-02` | `CADM-02-US-012` | API-ready | API-ready | Backend API and unit tests pass (InviteAuditSequence + shared audit.log_event; live intent/outcome ids; Auth gate now AdapterBackedAuthGate (US-014); docs/cadm/cadm-02/evidence/US012_DURABLE_AUDIT.md), but full headed UI walkthrough is not applicable or not completed. | Complete UI walkthrough if required. |
| `CADM-02` | `CADM-02-US-013` | API-ready | API-ready | Backend API and unit tests pass (IdempotencyStore + PATCH version conflict + tests PASS; visual demo NOT COMPLETE (invite/edit UI shell only); docs/cadm/cadm-02/evidence/US013_IDEMPOTENCY_VERSION.md), but full headed UI walkthrough is not applicable or not completed. | Complete UI walkthrough if required. |
| `CADM-02` | `CADM-02-US-014` | API-ready | API-ready | Backend API and unit tests pass (Wave A ban/unban SUPPORTED; resend + session revoke NOT_SUPPORTED; capture-by-default; live via CAMPX_CADM02_AUTH_LIVE; Wave B AUTH_SESSION_REVOCATION_FINDINGS.md), but full headed UI walkthrough is not applicable or not completed. | Complete UI walkthrough if required. |
| `CADM-02` | `CADM-02-US-015` | Partial / Blocked | Blocked (Missing HOD Contract & Persona) | Head of Department (R08) scope is blocked because Academic Modules (Course Management :8083) has not delivered the department-scope contract (D-02) and R08 demo seeding (D-04) was not executed. | Academic Modules delivers HOD department-scope contract and R08 DEV account is seeded. |
| `CADM-02` | `CADM-02-US-018` | Partial / Blocked | Blocked (Missing HOD Contract & Persona) | Head of Department (R08) scope is blocked because Academic Modules (Course Management :8083) has not delivered the department-scope contract (D-02) and R08 demo seeding (D-04) was not executed. | Academic Modules delivers HOD department-scope contract and R08 DEV account is seeded. |
| `CADM-02` | `CADM-02-US-019` | Partial / Blocked | Blocked (Missing HOD Contract & Persona) | Head of Department (R08) scope is blocked because Academic Modules (Course Management :8083) has not delivered the department-scope contract (D-02) and R08 demo seeding (D-04) was not executed. | Academic Modules delivers HOD department-scope contract and R08 DEV account is seeded. |
| `CADM-02` | `CADM-02-US-025` | Not applicable | Not Applicable (Provider Limit) | Supabase Auth does not support invitation resend (NOT_SUPPORTED); no UI control built. | No action unless auth provider adds resend support. |
| `CADM-02` | `CADM-02-US-031` | Partial / Blocked | Blocked (Missing HOD Contract & Persona) | Head of Department (R08) scope is blocked because Academic Modules (Course Management :8083) has not delivered the department-scope contract (D-02) and R08 demo seeding (D-04) was not executed. | Academic Modules delivers HOD department-scope contract and R08 DEV account is seeded. |
| `CADM-02` | `CADM-02-US-035` | Partial / Blocked | Blocked (Missing HOD Contract & Persona) | Head of Department (R08) scope is blocked because Academic Modules (Course Management :8083) has not delivered the department-scope contract (D-02) and R08 demo seeding (D-04) was not executed. | Academic Modules delivers HOD department-scope contract and R08 DEV account is seeded. |
| `CADM-02` | `CADM-02-US-037` | Partial / Blocked | Blocked (Missing HOD Contract & Persona) | Head of Department (R08) scope is blocked because Academic Modules (Course Management :8083) has not delivered the department-scope contract (D-02) and R08 demo seeding (D-04) was not executed. | Academic Modules delivers HOD department-scope contract and R08 DEV account is seeded. |
| `CADM-03` | `CADM-03-US-028` | Test-verified | Test-verified Only (Shared DB Tx) | Proven by automated service test (Cadm03UnconfirmedTimeoutTest injecting SQLException), but cannot be induced in live DEV without a code hook because role apply shares a database transaction with no external IAM call. | Accepted as Test-verified by owner; live fault injection not needed. |
| `CADM-04` | `CADM-04-US-001` | API-ready | API-ready | Only story that runs before the owner checkpoint. | Run headed UI verification if required. |
| `CADM-04` | `CADM-04-US-008` | API-ready | API-ready | Completed at API-ready level; no separate headed demo step recorded. | Run headed UI verification if required. |
| `CADM-04` | `CADM-04-US-009` | Partial | Partial | Partially verified: Gateway rate limiter is absent (service-level only), Academic assigned-classes contract for Faculty (R10) is absent, or R08/R28/R38 DEV runtime/personas are missing. | Add Gateway rate limiter, Academic assigned-classes contract, or missing DEV personas. |
| `CADM-04` | `CADM-04-US-011` | HELD | HELD | HELD because Human Resource Management (HRM-01 / faculty-service) is not built or running (0 Java files), so faculty directory records fail closed. | Build and start HRM-01 Employee Information service. |
| `CADM-04` | `CADM-04-US-013` | Partial | Partial | Endpoint runtime availability must be verified in Step 0. | Add Gateway rate limiter, Academic assigned-classes contract, or missing DEV personas. |
| `CADM-04` | `CADM-04-US-015` | Partial | Partial | 'Assigned classes' needs an Academic Modules contract that may not exist; if so, API-ready/HELD with the gap named, not guessed. | Add Gateway rate limiter, Academic assigned-classes contract, or missing DEV personas. |
| `CADM-04` | `CADM-04-US-018` | HELD | HELD | HELD because Human Resource Management (HRM-01 / faculty-service) is not built or running (0 Java files), so faculty directory records fail closed. | Build and start HRM-01 Employee Information service. |
| `CADM-04` | `CADM-04-US-024` | Screen-ready | Screen-ready | Completed at Screen-ready level; no separate headed demo step recorded. | Run headed UI verification if required. |
| `CADM-04` | `CADM-04-US-027` | API-ready | API-ready | Completed at API-ready level; no separate headed demo step recorded. | Run headed UI verification if required. |
| `CADM-04` | `CADM-04-US-028` | Partial | Partial | Owner may later widen the allowlist; that is a setting change, not a rebuild. | Add Gateway rate limiter, Academic assigned-classes contract, or missing DEV personas. |
| `CADM-04` | `CADM-04-US-031` | API-ready | API-ready | Completed at API-ready level; no separate headed demo step recorded. | Run headed UI verification if required. |
| `CADM-04` | `CADM-04-US-032` | HELD | HELD | No attribute is CADM-04-owned in the V1.1 tables, so this story stays HELD until the owner approves at least one (CO-01 field classification). | Owner approves CADM-04-owned attributes. |
| `CADM-04` | `CADM-04-US-034` | Screen-ready | Screen-ready | Completed at Screen-ready level; no separate headed demo step recorded. | Run headed UI verification if required. |
| `CADM-04` | `CADM-04-US-035` | Screen-ready | Screen-ready | Completed at Screen-ready level; no separate headed demo step recorded. | Run headed UI verification if required. |
| `CADM-04` | `CADM-04-US-036` | HELD | HELD | HELD because Human Resource Management (HRM-01 / faculty-service) is not built or running (0 Java files), so faculty directory records fail closed. | Build and start HRM-01 Employee Information service. |
| `CADM-04` | `CADM-04-US-037` | Screen-ready | Screen-ready | Completed at Screen-ready level; no separate headed demo step recorded. | Run headed UI verification if required. |
| `CADM-04` | `CADM-04-US-039` | Screen-ready | Screen-ready | Completed at Screen-ready level; no separate headed demo step recorded. | Run headed UI verification if required. |
| `CADM-04` | `CADM-04-US-040` | Partial | Partial | Partially verified: Gateway rate limiter is absent (service-level only), Academic assigned-classes contract for Faculty (R10) is absent, or R08/R28/R38 DEV runtime/personas are missing. | Add Gateway rate limiter, Academic assigned-classes contract, or missing DEV personas. |
| `CADM-04` | `CADM-04-US-043` | HELD | HELD | HELD because source-side student/faculty correction intake contract is not established (CO-03). | Student Management and HRM-01 expose admin correction intake contracts. |
| `CADM-04` | `CADM-04-US-047` | Partial | Partial | Depends on what the CADM-02 / shared identity interface actually offers (Step 0). If missing, API-ready or HELD with the gap named. | Add Gateway rate limiter, Academic assigned-classes contract, or missing DEV personas. |
| `CADM-04` | `CADM-04-US-049` | Partial | Partial | Partially verified: Gateway rate limiter is absent (service-level only), Academic assigned-classes contract for Faculty (R10) is absent, or R08/R28/R38 DEV runtime/personas are missing. | Add Gateway rate limiter, Academic assigned-classes contract, or missing DEV personas. |
| `CADM-04` | `CADM-04-US-050` | API-ready | API-ready | Completed at API-ready level; no separate headed demo step recorded. | Run headed UI verification if required. |
| `CADM-04` | `CADM-04-US-052` | API-ready | API-ready | Completed at API-ready level; no separate headed demo step recorded. | Run headed UI verification if required. |
| `CADM-04` | `CADM-04-US-053` | API-ready | API-ready | Completed at API-ready level; no separate headed demo step recorded. | Run headed UI verification if required. |
| `CADM-05` | `CADM-05-US-011` | HELD | HELD | HELD because core.rooms has 0 writers in the codebase and no room-owning service contract exists (Step 0 D-3). | Owner designates room-owning service (Facilities or interim owner) and read-only contract. |
| `CADM-05` | `CADM-05-US-013` | HELD | HELD | HELD because core.rooms has 0 writers in the codebase and no room-owning service contract exists (Step 0 D-3). | Owner designates room-owning service (Facilities or interim owner) and read-only contract. |
| `CADM-05` | `CADM-05-US-014` | Partial | Partial | Partial: campus views are Demo-verified, but room views remain HELD pending a room-owning service contract. | Designate room-owning service contract. |
| `CADM-05` | `CADM-05-US-016` | Partial | Partial | Partial: campus views are Demo-verified, but room views remain HELD pending a room-owning service contract. | Designate room-owning service contract. |
| `CADM-05` | `CADM-05-US-018` | Partial | Partial | Partial: displays "unknown" honestly because source tables lack OPEN/CLOSED/OUT_OF_SERVICE operational availability fields. | Owning service exposes explicit operational availability field. |
| `CADM-05` | `CADM-05-US-020` | HELD | HELD | HELD because core.campuses and core.rooms tables have no DECOMMISSIONED status value. | Source schema adds explicit DECOMMISSIONED status and owner approves view. |
| `CADM-05` | `CADM-05-US-025` | Partial | Partial | Partial: all 9 denied roles proven via API test, but 7 roles (R07, R24, R28, R34, R35, R38, R39) lack DEV accounts in .env.audit. | Seed DEV test personas for the 7 missing roles if browser proof is desired. |
| `CADM-05` | `CADM-05-US-029` | Partial | Partial | Partial: service-level rate limit (429) works, but API Gateway has no rate limiter today (carry-over). | Implement API Gateway rate limiter. |
| `CADM-06` | `CADM-06-US-001` | API-ready | API-ready | Completed and verified at API-ready level (Downgraded (no headed step): `docs/cadm/cadm-06/STEP0_REPORT.md`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-002` | API-ready | API-ready | Completed and verified at API-ready level (Downgraded (no headed step): `docs/cadm/cadm-06/STEP0_REPORT.md` §5–6), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-003` | API-ready | API-ready | Completed and verified at API-ready level (`cadm-06-reporting-service` (`:8112`), `GatewayConfig.java`, `start_stack.ps1`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-004` | API-ready | API-ready | Completed and verified at API-ready level (`S0_MIGRATION_AND_HASH_PROOF.md`, `middleware.ts`, `Cadm06FoundationTest`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-005` | API-ready | API-ready | Completed and verified at API-ready level (`Cadm06FoundationTest.trustedScopeRejectsClientWideningAndMissingClaims`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-006` | API-ready | API-ready | Completed and verified at API-ready level (`20261204200000_cadm06_foundation_keys_and_schema.sql`, `FORCE RLS` proof), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-007` | API-ready | API-ready | Completed and verified at API-ready level (`Cadm06FoundationTest.auditFailsClosedWhenUnavailable`, live `audit.events` read-back), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-008` | API-ready | API-ready | Completed and verified at API-ready level (`Cadm06S1RegistryAndScopeTest.realRegistryShipsEmptyAndRefusesIncompleteDefinitions`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-011` | API-ready | API-ready | Completed and verified at API-ready level (Downgraded (no headed step): `Cadm06S1RegistryAndScopeTest.emptyAllowlistDeniesAllFourEligibleRolesAndEmptyCatalogueMessageReturned`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-012` | Partial | Partial | Partial: all 11 ineligible roles proven denied via API test and 6 roles proven in headed browser, but 8 roles (R02, R07, R24, R28, R34, R35, R38, R39) lack DEV accounts in .env.audit. | Seed DEV test accounts for the 8 missing roles if browser proof is desired. |
| `CADM-06` | `CADM-06-US-013` | API-ready | API-ready | Completed and verified at API-ready level (`Cadm06FoundationTest.trustedScopeRejectsClientWideningAndMissingClaims`, live `FORCE RLS` proof (`collegeB=0` rows)), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-016` | API-ready | API-ready | Completed and verified at API-ready level (`Cadm06S1RegistryAndScopeTest.parameterValidatorRejectsUnknownMalformedOutOfRangeAndInjection`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-018` | API-ready | API-ready | Completed and verified at API-ready level (`Cadm06S2RunHistoryAndPerfTest.synchronousRunPagingStatesAndHistoryVisibility` (`TIMED_OUT`, `100` cap)), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-022` | API-ready | API-ready | Completed and verified at API-ready level (`Cadm06S2RunHistoryAndPerfTest.synchronousRunPagingStatesAndHistoryVisibility` (`PARTIAL_SOURCE_DATA`)), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-024` | API-ready | API-ready | Completed and verified at API-ready level (`cadm06.report_run_history` schema (`D-01`), `PostgresCadm06Repository.java`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-027` | API-ready | API-ready | Completed and verified at API-ready level (`PostgresCadm06Repository.java` (`cadm06.*` only)), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-028` | Partial | Partial | Partial: service-level rate limit (429) and live 25-row p95 (895ms warm / 1096ms cold) are proven, but API Gateway has no rate limiter (carry-over). | Implement API Gateway rate limiter. |
| `CADM-06` | `CADM-06-US-030` | API-ready | API-ready | Completed and verified at API-ready level (Downgraded (no headed step): `Cadm06S3ControlsAndProhibitionsTest.enableDisableDefaultsDisabledAndRefusesOwnerDisabled`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-034` | API-ready | API-ready | Completed and verified at API-ready level (`Cadm06S3ControlsAndProhibitionsTest.tenCollegeAdminProhibitionsReturnNotFoundOrDenied`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-035` | API-ready | API-ready | Completed and verified at API-ready level (Downgraded (no headed step): `GET /api/v1/cadm/06/reports/{code}` & `/synthetic/definition`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-036` | HELD | HELD | HELD because Step 0 found no published bounded/aggregate source contract (CADM-02 /users unpaginated, CADM-04 /overview has no counts, HRM-01 not started) and no owner-approved report definition. | Owner approves report definition and source owners publish bounded/aggregate read contracts. |
| `CADM-06` | `CADM-06-US-037` | HELD | HELD | HELD because Step 0 found no published bounded/aggregate source contract (CADM-02 /users unpaginated, CADM-04 /overview has no counts, HRM-01 not started) and no owner-approved report definition. | Owner approves report definition and source owners publish bounded/aggregate read contracts. |
| `CADM-06` | `CADM-06-US-038` | HELD | HELD | HELD because Step 0 found no published bounded/aggregate source contract (CADM-02 /users unpaginated, CADM-04 /overview has no counts, HRM-01 not started) and no owner-approved report definition. | Owner approves report definition and source owners publish bounded/aggregate read contracts. |
| `CADM-06` | `CADM-06-US-039` | API-ready | API-ready | API-ready (denied by default in V1): IADM-05 has no EXPORT policy propose/publish path and no file format, delivery model, or size limit is approved. | Owner approves IADM-05 export policy, format, delivery model, and size limits. |
| `CADM-06` | `CADM-06-US-041` | API-ready | API-ready | Completed and verified at API-ready level (Downgraded (no headed step): `DurableAuditWriter.java` + live `audit.events` read-back), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-043` | API-ready | API-ready | Completed and verified at API-ready level (`Cadm06S4ExportScheduleAndLogTest.noSyntheticRowMarkersAppearInLogsOrErrors` + `0` markers in `cadm-06.log`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
| `CADM-06` | `CADM-06-US-045` | API-ready | API-ready | Completed and verified at API-ready level (Downgraded (no headed step): `BUILD_DEFAULTS.md` & `BUILD_REPORT.md`), with no separate headed browser step required or executed. | Run headed UI step if browser proof is desired. |
### Domain `HRM` (83 Rows)

| Module | Story ID | Status | Category | Reason | What Unblocks It |
|---|---|---|---|---|---|
| `HRM-01` | `HRM-01-US-056` | HELD | Parked / Deferred | Parked per Blueprint & Gate G1 (HRM01-OD-10) because platform Kafka event infrastructure is not ready; HRM-01 uses PostgreSQL persistence and employment_events instead. | Owner approves platform Kafka event infrastructure readiness. |
| `HRM-01` | `HRM-01-US-057` | HELD | Parked / Deferred | Parked per Blueprint & Gate G1 (HRM01-OD-11) pending owner and legal sign-off on retention periods, archival, legal hold, and DPDP erasure rules. | Owner and legal sign-off on retention, archival, legal hold, and erasure rules. |
| `HRM-01` | `HRM-01-US-058` | HELD | Parked / Deferred | Parked per Blueprint & Gate G1 (HRM01-OD-01); College Admin (R04) stays read-only on T1/T2 directory until HR domain owner reconciles R04 write posture. | Owner decision HRM01-OD-01 reconciling College Admin (R04) posture with HR domain owner. |
| `HRM-01` | `HRM-01-US-059` | HELD | Parked / Deferred | Parked per Blueprint & Gate G1 (HRM01-OD-04) pending owner and inventory confirmation of authoritative org and reporting-hierarchy masters. | Owner/inventory confirmation of authoritative org and reporting masters. |
| `HRM-02` | `HRM-02-US-068` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1 (HRM02-OPEN-06) because platform Kafka event infrastructure is not ready; HRM-02 persists all 12 domain events to sys.outbox_events. | Owner approves platform Kafka event infrastructure readiness. |
| `HRM-02` | `HRM-02-US-069` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1 (HRM02-OPEN-09) pending owner and legal sign-off on retention periods and legal-hold rules. | Owner and legal sign-off on leave retention periods and legal-hold rules. |
| `HRM-02` | `HRM-02-US-070` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1 (HRM02-OPEN-07); HRM-05 Payroll Fixation is now built, but FIN-06 payroll execution service does not exist yet. | Build FIN-06 payroll execution service and wire encashment settlement contract. |
| `HRM-02` | `HRM-02-US-071` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1 (HRM02-OPEN-05) pending owner approval of multi-stage escalation and delegation SLA rules. | Owner approves multi-stage escalation and delegation SLA rules. |
| `HRM-02` | `HRM-02-US-072` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1 (HRM02-OPEN-14) pending joint HRM-02/HRM-03 overtime and holiday-work comp-off accrual contract sign-off. | Owner sign-off on joint HRM-02/HRM-03 comp-off accrual contract. |
| `HRM-02` | `HRM-02-US-051` | Partial | Partial (Consumer Not Wired) | Date-driven approved-to-completed lifecycle is tested, but the attendance-conflict flag needs presence facts from HRM-03. HRM-03 is now built and exposes /integrations/leave/presence; HRM-02 does not call it yet. | Wire HRM-02 to call HRM-03 /integrations/leave/presence and test the conflict flag. |
| `HRM-02` | `HRM-02-US-041` | Partial | Partial (Consumer Not Wired) | On-behalf entry by HR Officer (R18) and employee notification are tested. The back-dated attendance check needs the HRM-03 presence lookup (not wired). Deferred medical-proof attachment before approval is not yet explicitly tested. | Wire HRM-02 to HRM-03 presence lookup; add a test for deferred medical-proof attachment. |
| `HRM-02` | `HRM-02-US-053` | API-ready (producer-side only) | Partial (No Consumer) | Verified on the producing side only. HRM-03 now exists and consumes leave events, but the end-to-end delivery from HRM-02 to HRM-03 has not been tested. | Run an end-to-end HRM-02 to HRM-03 leave outcome test (approved, cancelled, modified). |
| `HRM-02` | `HRM-02-US-054` | API-ready (producer-side only) | Partial (Consumer Not Wired) | Verified on the producing side; HRM-05 Payroll Fixation (:8119) is now built in DEV, but live end-to-end consumer contract test between HRM-02 and HRM-05 has not been executed yet. | Run live end-to-end HRM-02 to HRM-05 unpaid-leave consumer contract test. |
| `HRM-02` | `HRM-02-US-058` | API-ready (producer-side only) | Partial (Consumer Not Wired) | Verified on the producing side; HRM-07 Exit Management (:8121) is now built in DEV with Hrm07DownstreamClient.fetchHrm02LeaveBalance, but live co-running HRM-02 to HRM-07 contract test has not been executed yet. | Run live co-running HRM-02 to HRM-07 leave-balance contract test. |
| `HRM-02` | `HRM-02-US-055` | API-ready (simulated payloads) | Partial (No Consumer) | Tested with simulated HRM-01 payloads. HRM-01 does not emit the live event yet. | Wire live HRM-01 event emission, then re-test with real events. |
| `HRM-02` | `HRM-02-US-056` | API-ready (simulated payloads) | Partial (No Consumer) | Tested with simulated HRM-01 payloads. HRM-01 does not emit the live event yet. | Wire live HRM-01 event emission, then re-test with real events. |
| `HRM-02` | `HRM-02-US-057` | API-ready (simulated payloads) | Partial (No Consumer) | Tested with simulated HRM-01 payloads. HRM-01 does not emit the live event yet. | Wire live HRM-01 event emission, then re-test with real events. |
| `HRM-02` | `HRM-02-US-061` | Partial | Partial | Core lifecycle outbox persistence is verified. A parameterized test over all 12 event names is not done. | Add a test that loops over all 12 event names. |
| `HRM-02` | `HRM-02-US-076` | Partial | Partial | Conflict rollbacks are verified. A test that injects a failure in the middle of a transaction is not done. | Add an injected mid-transaction failure test. |
| `HRM-02` | `HRM-02-US-015` | Partial | Partial | Frontend routing is verified. The database view-own grant for non-faculty employee roles is not done, and HR Manager (R17) has no real DEV login for a browser delegation click. | Add the database grant if needed; create a DEV login for R17 if a browser click is wanted. |
| `HRM-03` | `HRM-03-US-013` | Partial | Partial (No Headed Click-Through) | HOD (R08) desk page load (RESULTS.json) and API approval/scope tests (Hrm03ComprehensivePriority2Test) pass, but headed browser approve/reject/return click-through was not completed. | Complete headed Playwright approve/reject/return click-through for HOD (R08). |
| `HRM-03` | `HRM-03-US-014` | Partial | Partial (Incomplete Browser Coverage) | Faculty (R10) self-service desk and draft click pass in browser, and all 10 employee-linked roles pass via API (with hrm03.write.own granted to R04/R28), but non-Faculty browser sessions (including Auditor R28 /faculty/attendance-hr click) were not completed. | Complete headed browser verification for non-Faculty roles including Auditor (R28) on /faculty/attendance-hr and owner sign-off on R28 self-service default. |
| `HRM-03` | `HRM-03-US-050` | Partial | Blocked on Consumer Service | HRM-03 producer endpoint (/integrations/payroll/facts) and Hrm03LiveRlsAndWorkflowIntegrationTest pass, but HRM-05 Payroll Fixation consumer service does not exist yet. | Build HRM-05 Payroll Fixation service and run end-to-end consumer contract tests. |
| `HRM-03` | `HRM-03-US-051` | Partial | Blocked on Consumer Service | HRM-03 producer endpoint (/integrations/analytics/projections) is implemented, but HRM-08 HR Analytics consumer service does not exist yet. | Build HRM-08 HR Analytics & Reports service and run end-to-end consumer contract tests. |
| `HRM-03` | `HRM-03-US-058` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1 (HRM03-OPEN-09); HRM-03 uses sys.outbox_events and Hrm03OutboxDispatcher (non-Kafka) with zero Kafka dependencies. | Owner approves platform Kafka event infrastructure readiness. |
| `HRM-03` | `HRM-03-US-059` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1 (HRM03-OPEN-10); PostgreSQL remains the sole operational store with zero Redis dependencies. | Owner approves shared platform Redis cache pattern. |
| `HRM-03` | `HRM-03-US-060` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1 (HRM03-OPEN-05) pending an external Device / Integration Service contract. | Introduce and approve external Device / Integration Service contract. |
| `HRM-03` | `HRM-03-US-061` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1 (HRM03-OPEN-12) pending owner and legal sign-off on retention periods and archival rules. | Owner and legal sign-off on attendance retention periods and archival rules. |
| `HRM-03` | `HRM-03-US-062` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1 (HRM03-OPEN-04) pending joint HRM-02/HRM-03 overtime and holiday-work comp-off accrual contract sign-off. | Owner sign-off on joint HRM-02/HRM-03 comp-off accrual contract. |
| `HRM-03` | `HRM-03-US-070` | Partial | Blocked on Consumer & Scheduler | CALCULATED -> FINALIZED -> PROCESSED transitions pass in Hrm03LiveRlsAndWorkflowIntegrationTest via HTTP endpoints, but no automated cutoff scheduler or live HRM-05 caller exists yet. | Approve automated daily/period cutoff schedule (HRM03-OPEN-18) and build HRM-05 acknowledgement caller. |
| `HRM-03` | `HRM-03-US-071` | Partial | Blocked on Consumer Service | Post-finalization restatement (AttendanceCorrected) passes in Hrm03LiveRlsAndWorkflowIntegrationTest, but HRM-05 and HRM-08 consumer services do not exist yet. | Build HRM-05 and HRM-08 services to consume AttendanceCorrected restatements. |
| `HRM-03` | `HRM-03-US-072` | Partial | Partial (Consumer Not Wired) | GET /integrations/leave/presence passes in Hrm03ComprehensivePriority2Test, but HRM-02 Leave Management is not yet wired to call it (HRM-02 US-051/US-041 carry-over). | Wire HRM-02 Leave Management to call HRM-03 /integrations/leave/presence. |
| `HRM-03` | `HRM-03-US-080` | Partial | Partial (No SLO Targets / Consumers) | Only a 1,000-calculation in-memory unit test ran (Hrm03UnitAndSecurityTest); owner load SLO targets (HRM03-OPEN-21) were not decided and HRM-05/HRM-08 do not exist for contract suites. | Owner defines load SLO targets (HRM03-OPEN-21) and HRM-05/HRM-08 services are built for contract suites. |
| `HRM-03` | `HRM-03-US-081` | Partial | Partial (DB Rotation Not Implemented) | Dual-secret HMAC key rotation in GatewayHmacVerifier passes in Hrm03UnitAndSecurityTest, but zero-downtime database credential rotation in Hrm03Database is not implemented. | Implement and test zero-downtime HikariCP database credential reload. |
| `HRM-03` | `HRM-03-US-048` | API-ready (simulated payloads) | Partial (No Consumer) | Tested with simulated HRM-01 payloads. HRM-01 does not emit live events yet. | Wire live HRM-01 event emission, then re-test with real events. |
| `HRM-03` | `HRM-03-US-078` | API-ready (simulated payloads) | Partial (No Consumer) | Replay, out-of-order and transfer cases are tested with simulated payloads only. | Same as HRM-03-US-048: live HRM-01 and HRM-02 events. |
| `HRM-03` | `HRM-03-US-069` | API-ready (endpoint only) | Blocked on Consumer & Scheduler | Generation and idempotency are tested through the HTTP endpoint. Nothing runs it automatically. | Owner decides how it runs (in-service timer, platform scheduler, or manual by HR), then implement. |
| `HRM-03` | `HRM-03-US-042` | API-ready (endpoint only) | Blocked on Consumer & Scheduler | Reconciliation is tested through the HTTP endpoint. No automated schedule exists. | Same scheduler decision as HRM-03-US-069 and HRM-03-US-070. |
| `HRM-03` | `HRM-03-US-077` | To be confirmed | Blocked on Domain Contracts | Owner decision HRM03-OPEN-16 (where official duty records come from) is not recorded as resolved, and the build summary does not say how it was handled. | Confirm what was implemented; owner decides the authoritative source. |
| `HRM-03` | `n/a (operational, no story ID)` | Not started | Partial | Partitions were created only through p202712 (December 2027). No job creates later ones. | Add a partition maintenance routine before December 2027. |
| `HRM-04` | `HRM-04-US-048` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1; HRM-04 uses sys.outbox_events and Hrm04OutboxDispatcher (non-Kafka). | Owner approves platform Kafka event infrastructure readiness. |
| `HRM-04` | `HRM-04-US-049` | HELD | Parked / Deferred | Parked per Blueprint V1.1 & Gate G1 (HRM04-OD-08) pending HR and privacy owner sign-off on retention duration. | HR and privacy owners approve HRM04-OD-08 retention policy. |
| `HRM-04` | `HRM-04-US-050` | HELD | Parked / Deferred | Parked per Blueprint V1.1 (§§1 4.2 5.4); HRM-05 Payroll Fixation is now built, while FIN-06 Payroll Execution is not built yet; HRM-04 exposes P2 rating projections only and performs zero salary math. | Build FIN-06 Payroll Execution service and authorize increment/merit execution. |
| `HRM-04` | `HRM-04-US-068` | HELD | Parked / Deferred | Parked per Blueprint V1.1 (CHG-01); V1 goal management supports KRAs/KPIs only and rejects OKRs (HTTP 422 HRM04_OKR_HELD). | Owner explicitly confirms OKRs are in scope. |
| `HRM-04` | `HRM-04-US-011` | Partial | Partial (UI / Login Gap) | Backend API passes in Maven tests, but click_01_r17_creates_cycle_and_tabs failed (no real DEV R17 Supabase login in .env.audit) and calibration submit UI is not built yet. | Provision real DEV R17 Supabase account in .env.audit and add calibration submit UI. |
| `HRM-04` | `HRM-04-US-021` | Partial | Partial (HRM-01 Dependency) | Department-based routing is implemented and tested, while HRM-01 reporting-hierarchy traversal is parked (HRM01-OD-04). | Implement HRM-01 reporting-hierarchy traversal and wire HRM-04 resolver. |
| `HRM-04` | `HRM-04-US-026` | Partial | Partial (Deadline Guard Missing) | Draft and submit pass in Hrm04ComprehensivePriority2Test, but late-submission deadline rejection and audited HR extension are not yet enforced in Hrm04DomainService.submitSelfAppraisal. | Enforce cycle self_review_deadline and audited HR extension in Hrm04DomainService. |
| `HRM-04` | `HRM-04-US-029` | Partial | Partial (Cross-Service Contract) | Hrm02Client and Hrm03Client HTTP adapters exist, but live cross-service aggregate contracts from HRM-02, HRM-03, and ACD/LMS were not verified end-to-end. | Verify live aggregate contracts against running HRM-02, HRM-03, and ACD/LMS. |
| `HRM-04` | `HRM-04-US-038` | Partial | Partial (Consumer Not Wired) | Producer-side /integrations/payroll/ratings is built and tested; HRM-05 Payroll Fixation (:8119) is now built in DEV, but live end-to-end HRM-04 to HRM-05 consumer contract test remains. | Run live end-to-end HRM-04 to HRM-05 rating projection contract test. |
| `HRM-04` | `HRM-04-US-039` | Partial | Blocked on Consumer Service | Producer-side only: /integrations/analytics/summary is built and tested, but HRM-08 HR Analytics consumer does not exist yet. | Build HRM-08 HR Analytics and run end-to-end consumer contract tests. |
| `HRM-04` | `HRM-04-US-040` | Partial | Blocked on Consumer Service | Producer-side only: /integrations/training/skill-gaps is built, but HRM-09 Training & Development consumer does not exist yet. | Build HRM-09 Training & Development and run end-to-end consumer contract tests. |
| `HRM-04` | `HRM-04-US-045` | Partial | Partial (UI States Not All Clicked) | Loading, denied, and desk states are proven in RESULTS.json, but validation, 409 conflict, and 503 unavailable states were not demonstrated in a headed click-through. | Record headed click-throughs covering validation, 409 conflict, and 503 unavailable states. |
| `HRM-04` | `HRM-04-US-061` | Partial | Partial (Contract Not Available) | Live contracts from HRM-02, HRM-03, and ACD/LMS were not available/verified end-to-end in this pass. | Publish and test live aggregate contracts from HRM-02, HRM-03, and ACD/LMS. |
| `HRM-04` | `HRM-04-US-062` | Partial | Partial (No Consumer) | Producer-side only / simulated payloads: HRM-04 emits PipOutcomePublished/PipInitiated outbox events, but HRM-01 does not consume live events yet. | Wire HRM-01 to consume HRM-04 probation and PIP outcome events. |
| `HRM-04` | `HRM-04-US-063` | Partial | Partial (No Producer) | Simulated payloads only: /integrations/hrm01/events passes in Hrm04ComprehensivePriority2Test, but HRM-01 does not emit live lifecycle events yet. | Wire live HRM-01 event emission and re-test end-to-end. |
| `HRM-04` | `HRM-04-US-065` | Partial | Partial (No Scheduler) | Manual HR trigger only (transitionCyclePhase + NotificationAdapter); no automated scheduler. | Owner decides scheduler mechanism (in-service timer vs platform scheduler). |
| `HRM-04` | `HRM-04-US-066` | Partial | Partial (Load & Consumers Missing) | Load targets (HRM04-OD-15) are undecided; HRM-05 is now built, while HRM-08 and HRM-09 consumer services do not exist yet. | Confirm HRM04-OD-15 load targets, build HRM-08/09 consumers, and run load/contract suites. |
| `HRM-04` | `HRM-04-US-067` | Partial | Partial (DB Rotation Not Implemented) | Dual-secret HMAC rotation passes in Hrm04ComprehensivePriority2Test & Hrm04UnitAndSecurityTest; GatewayRateLimiterTest 15/15 PASS; DB credential rotation not implemented. | Implement and test zero-downtime HikariCP database credential reload. |
| `HRM-05` | `HRM-05-US-035` | Partial | Partial (Cross-Service Contract) | Upstream sync endpoint /integrations/upstream/sync is built and tested in isolation; live co-running HRM-01 to HRM-05 contract run remains. | Run live co-running HRM-01 to HRM-05 upstream sync test. |
| `HRM-05` | `HRM-05-US-036` | Partial | Partial (Cross-Service Contract) | Upstream sync adapter for HRM-02 leave and HRM-03 attendance is built; live co-running cross-service verification remains. | Run live co-running HRM-02/HRM-03 to HRM-05 sync test. |
| `HRM-05` | `HRM-05-US-037` | Partial | Partial (Cross-Service Contract) | Upstream rating intake adapter is built; live co-running HRM-04 to HRM-05 verification remains. | Run live co-running HRM-04 to HRM-05 rating intake test. |
| `HRM-05` | `HRM-05-US-040` | Partial | Partial (Cross-Service Contract) | Thin additive intake endpoints /integrations/onboarding-intake (HRM-06) and /integrations/hrm07/{provisional-exit,final-fnf-intake,post-closure-addendum} (HRM-07) are now live in HRM-05 and verified via unit/mock tests; full co-running multi-service E2E run remains. | Run live co-running HRM-06/HRM-07 to HRM-05 intake test on stacked local services. |
| `HRM-05` | `HRM-05-US-013` | Moved to Finance module | Moved to Finance (FIN-04) | Reassigned by owner decision to FIN-04 Finance module; HRM-05 consumes statutory rate versions read-only. | Build FIN-04 statutory slab service in Finance wave. |
| `HRM-05` | `HRM-05-US-032` | Moved to FIN-04 (Finance) | Moved to Finance (FIN-04) | Reassigned by owner decision to FIN-04 Finance module (tax tab removed from HRM-05 UI). | Build FIN-04 tax declaration service in Finance wave. |
| `HRM-05` | `HRM-05-US-033` | Moved to FIN-04 (Finance) | Moved to Finance (FIN-04) | Reassigned by owner decision to FIN-04 Finance module. | Build FIN-04 tax declaration self-service in Finance wave. |
| `HRM-05` | `HRM-05-US-034` | Moved to FIN-04 (Finance) | Moved to Finance (FIN-04) | Reassigned by owner decision to FIN-04 Finance module. | Build FIN-04 tax verification workflow in Finance wave. |
| `HRM-05` | `HRM-05-US-061` | HELD | Parked / Deferred | HELD per Blueprint V1.1 until platform Kafka broker infrastructure is provisioned; HRM-05 persists domain events in sys.outbox_events. | Provision platform Kafka broker and authorize Phase 2 migration. |
| `HRM-05` | `HRM-05-US-062` | HELD | Parked / Deferred | HELD pending legal/finance statutory payroll retention and archival sign-off; all fixation snapshots are preserved append-only. | Legal and Finance owners approve statutory payroll retention rules. |
| `HRM-05` | `HRM-05-US-063` | HELD | Parked / Deferred | HELD until platform Redis infrastructure is provisioned; all HRM-05 state persists synchronously in Supabase/PostgreSQL. | Provision platform Redis infrastructure and authorize Phase 2 caching. |
| `HRM-05` | `HRM-05-US-064` | HELD | Parked / Deferred | HELD for Phase 2 academic pay-matrix and visiting-faculty honorarium expansion. | Owner authorizes Phase 2 UGC pay matrix & visiting faculty scope. |
| `HRM-06` | `HRM-06-US-042` | HELD | Parked / Deferred | HELD per Blueprint V1.1 until platform Kafka broker infrastructure is provisioned; HRM-06 persists events in sys.outbox_events. | Provision platform Kafka broker and authorize Phase 2 migration. |
| `HRM-06` | `HRM-06-US-043` | HELD | Parked / Deferred | HELD pending legal/privacy DPDP candidate data retention and erasure policy sign-off. | Legal and privacy owners approve DPDP candidate retention and erasure rules. |
| `HRM-06` | `HRM-06-US-044` | HELD | Parked / Deferred | HELD until platform Redis infrastructure is provisioned; all HRM-06 state persists synchronously in Supabase/PostgreSQL. | Provision platform Redis infrastructure and authorize Phase 2 caching. |
| `HRM-06` | `HRM-06-US-045` | HELD | Parked / Deferred | HELD for Phase 2 AI resume parsing and native mobile rollout; MVP delivers OpenAPI 3.0 contracts and Next.js web workspaces. | Authorize Phase 2 AI resume parsing and native mobile rollout. |
| `HRM-07` | `HRM-07-US-010` | Partially Completed | Partial (External Service Dependency) | HRM-07 resignation intake, IST notice engine, and hashed OTP verification are live; outbound OTP email delivery waits on COMM-01 (queued in sys.outbox_events). | Build and connect COMM-01 email consumer. |
| `HRM-07` | `HRM-07-US-019` | Partially Completed | Partial (External Service Dependency) | Clearance generation and DB-leased T-14/T-7/T-3 scheduler are live; outbound reminder delivery waits on COMM-01. | Build and connect COMM-01 reminder dispatcher. |
| `HRM-07` | `HRM-07-US-026` | Partially Completed | Partial (External Service Dependency) | Scheduler, EmployeeAccessRevocationDue emission, and R27 /integrations/iam/revocations/{caseId}/ack are verified live; no CADM-02 outbox listener in DEV yet (closure uses audited override) and 2-hr alert emails wait on COMM-01. | Build CADM-02 outbox listener/ack and COMM-01 mailer. |
| `HRM-07` | `HRM-07-US-029` | Partially Completed | Partial (External Service Dependency) | 30-day/max-5-download STM-06 token, HR re-issue, and public verify-letter (hrm07-verify, tier E1) are live; emailing download links to personal/nominee email waits on COMM-01. | Build and connect COMM-01 mailer. |
| `HRM-07` | `HRM-07-US-047` | Partially Completed | Partial (External Service Dependency) | REVERSED transition, EmployeeAccessRestoreRequested emission, and R27 /integrations/iam/restores/{caseId}/ack are verified live; no CADM-02 restore consumer in DEV yet. | Build CADM-02 restore consumer and ack callback. |
| `HRM-07` | `HRM-07-US-043` | HELD | Parked / Deferred | HELD per Blueprint V1.1.1 §2 until platform Kafka broker infrastructure is provisioned; HRM-07 persists events in sys.outbox_events with R27 polling/ack relay. | Provision platform Kafka broker and authorize Phase 2 migration. |
| `HRM-07` | `HRM-07-US-044` | HELD | Parked / Deferred | HELD per Blueprint V1.1.1 §2 until platform Redis infrastructure is provisioned; all HRM-07 state persists synchronously in Supabase/PostgreSQL. | Provision platform Redis infrastructure and authorize Phase 2 caching. |
| `HRM-07` | `HRM-07-US-045` | HELD | Parked / Deferred | HELD per Blueprint V1.1.1 §6 pending legal/HR statutory retention and archival purge policy sign-off; all separation records are preserved non-destructively in MVP. | Legal and HR owners approve statutory retention and purge rules. |
| `HRM-07` | `HRM-07-US-046` | HELD | Parked / Deferred | HELD per Blueprint V1.1.1 §2 for Phase 2 mobile rollout; MVP delivers OpenAPI 3.0 contracts and 4 Next.js web workspaces. | Authorize Phase 2 native Android/iOS mobile rollout. |
### Domain `IADM` (25 Rows)

| Module | Story ID | Status | Category | Reason | What Unblocks It |
|---|---|---|---|---|---|
| `IADM-02` | `IADM-02-US-002` | API-ready | API/Backend Only (No Headed UI) | Backend API and unit tests are complete (None), but no separate headed browser demo step was run. | Run headed browser verification if UI proof is required. |
| `IADM-02` | `IADM-02-US-004` | API-ready | API/Backend Only (No Headed UI) | Backend API and unit tests are complete (D9 - atomicity between publication and audit), but no separate headed browser demo step was run. | Run headed browser verification if UI proof is required. |
| `IADM-02` | `IADM-02-US-005` | API-ready | API/Backend Only (No Headed UI) | Backend API and unit tests are complete (D6 - table names, RLS, version storage), but no separate headed browser demo step was run. | Run headed browser verification if UI proof is required. |
| `IADM-02` | `IADM-02-US-006` | API-ready | API/Backend Only (No Headed UI) | Backend API and unit tests are complete (None), but no separate headed browser demo step was run. | Run headed browser verification if UI proof is required. |
| `IADM-02` | `IADM-02-US-021` | API-ready | API/Backend Only (No Headed UI) | Backend API and unit tests are complete (D7 - service identity contract), but no separate headed browser demo step was run. | Run headed browser verification if UI proof is required. |
| `IADM-02` | `IADM-02-US-031` | PARKED | Parked / Deferred | Parked by owner decision (D2) — no active requirement or consumer in V1. | Owner re-opens D2 if this capability is needed later. |
| `IADM-02 (Addendum)` | `IADM-02-US-033` | Report delivered | Inspection / Design | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-034` | API-ready | API-ready | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-035` | API-ready | API-ready | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. The catalogue contents are an owner decision. Do not invent items. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-036` | API-ready | API-ready | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-037` | API-ready | API-ready | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-038` | DEFERRED | Deferred | DEFERRED for the first release: the first catalogue has no delegable setting. Build only when the owner approves a college-owned setting. Profile-field writes follow the DEFAULT (CADM-01 writes the college record after a valid lookup). Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-042` | partially completed | Partial | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-043` | API-ready | API-ready | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-044` | API-ready | API-ready | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-045` | API-ready | API-ready | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-046` | API-ready | API-ready | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-047` | partially completed | Partial | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-02 (Addendum)` | `IADM-02-US-048` | Report delivered | Inspection / Design | Blueprint V2.2 (30 Nov 2026) now specifies this extension; IADM-02 is already built and this adds to it. Build only after DELEGABLE_CATALOGUE_DECISION.md is marked OWNER-APPROVED. Existing parked story US-031 (institute overrides) is a different capability and stays parked. Numbering continues after the existing 32 IADM-02 rows; if the repo CSV ends at a different ID, renumber. | Owner approves delegable college settings in the catalogue and authorizes build. |
| `IADM-03` | `IADM-03-US-009` | Partial (by design) | Partial (No Consumer) | Delegation creation and storage work in IADM-03, but no downstream consuming service reads IADM-03 delegations yet. | Wire consuming services to read active delegations from iadm03.delegations. |
| `IADM-03` | `IADM-03-US-010` | Partial (by design) | Partial (No Consumer) | Delegation revocation and expiry work in IADM-03, but no downstream consuming service enforces them yet. | Wire consuming services to check delegation revocation/expiry. |
| `IADM-05` | `IADM-05-US-017` | API-ready (Partial) | Blocked on Domain Contracts | Domain execution uses a DEMO ONLY simulator because real domain microservices have not published governance execution contracts yet (gap G-08). | Domain owners publish real retention/export/erasure execution contracts. |
| `IADM-05` | `IADM-05-US-028` | API-ready (Partial) | Blocked on Domain Contracts | Contract endpoints exist in IADM-05, but real domain service owners and execution contracts are still to be confirmed (gap G-08). | Domain owners confirm and wire real governance execution endpoints. |
| `IADM-06` | `IADM-06-US-021` | API-ready (Partial) | Partial (View Outcome) | Policy resolution works before dataset release, but view-only outcomes cannot call IADM-05 reportOutcome without a governance request ID (finding F-01); recorded via shared audit instead. | Owner approves whether view-only policy checks require a separate outcome endpoint. |
| `IADM-07` | `IADM-07-US-009` | Partial | Blocked on Live Enforcers | UI and register work with simulated data, but no live enforcing-service contract is wired yet. | Wire real security-enforcing services to publish enforcement status. |
### Domain `STM` (3 Rows)

| Module | Story ID | Status | Category | Reason | What Unblocks It |
|---|---|---|---|---|---|
| `STM-03` | `STM-03-EN-007` | Partial (STM-03..06 scope) | Partial | Completed for STM-03 to STM-06 scope; STM-07 to STM-10 and full policy Definition of Done were deferred in the traceability ledger. | Complete STM-07..10 operational readiness sign-off. |
| `STM-06` | `STM-06-EN-003` | Partial (Live AV deferred) | Deferred Dependency | ControlledMalwareScanAdapter runs with liveEndpoint=false; live antivirus scanning service integration was deferred. | Wire live antivirus scanning endpoint when infrastructure is ready. |
| `STM-CROSS` | `STM-CROSS-EN-014` | Partial (STM-03..06 scope) | Partial | Operational readiness regression passed for STM-03 to STM-06 scope; full cross-module STM-07..10 scope deferred. | Extend operational readiness suite across STM-07..10. |
