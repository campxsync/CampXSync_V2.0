# HRM-04 Performance Management Service — Step 0 Inspection Report

## Executive Summary
- **Branch & Baseline:** `feature/java-backend-integration` (tip `f236d4b4`, following `HRM-03` `:8117` / `a27b0163`). Zero code, schema, IAM, registry, or git mutations performed.
- **Target Database:** Read-only `pg` query (`BEGIN READ ONLY` / `ROLLBACK`) against DEV Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`). Banned (`kpwdvvcschankgggitnj`) and forbidden (`ekspahbsbwdpraaqfqui`) refs rejected.
- **Service Identity & Port (`US-001`):** Zero `HRM-04` Java service, Gateway route, or frontend performance routes exist today. Port **`8118`** is unoccupied and proposed for `hrm-04-performance-service` (Java 1.8, JDK `HttpServer`, `campx-logger`, RFC 7807 `problem+json`, HikariCP + `FORCE RLS`, Gateway `/api/v1/hrm/04/*`, dual-secret HMAC, `sys.outbox_events`, `audit.events`, `doc.documents` `:8098`).
- **Next Gate:** **MANDATORY STOP at Gate G1** for owner sign-off on `HRM04-OD-01` through `HRM04-OD-16` before Prompt 2.

---

## Targeted Step 0 Findings (4 Checks)

| Check | Finding | Evidence / Query | Status |
|---|---|---|---|
| **1. Registry & Existing Code (`US-001`, `US-005`)** | `docs/MODULE_STATUS_REGISTRY.csv` lists `HRM-01` (`:8115`), `HRM-02` (`:8116`), `HRM-03` (`:8117`) with no `HRM-04` row. `services/hrm-services/pom.xml` has only `hrm-01..03`. `frontend/src/` has zero `perf*`, `appraisal*`, or `hrm04*` files/routes. | `docs/MODULE_STATUS_REGISTRY.csv`; `services/hrm-services/pom.xml`; `frontend/src/` scan | `VERIFIED (NEW)` |
| **2. DEV DB Schema & IAM (`US-002`, `US-007`, `US-010`, `US-015`)** | `Scripts_V3.0/20_tables.sql` has only `rpt.kpi_definitions`/`rpt.kpi_values` (generic reporting). DEV `azulbaxszsqxymqmlwfe` has **0** `hrm.perf_*` / `appraisal*` / `kpi*` / `kra*` tables (95 other `hrm.*` tables). All 8 `hrm04.*` keys exist in `iam.permissions` and are seeded across 127 tenants: **`R04` & `R02` have 0 grants** (`D-RBAC-M12` confirmed); **0 roles** hold `hrm04.view.own`; `R31` has 0 grants; `R05` lacks `hrm04.review`. | Read-only `pg` query (`pg_tables`, `pg_policies`, `information_schema.columns`, `iam.permissions`, `iam.role_template_permissions`, `iam.role_permissions`) | `VERIFIED (GAPS NOTED)` |
| **3. Upstream Read Contracts (`US-021`, `US-029`, `US-061`)** | `HRM-01` (`:8115`) exposes `GET /employees/{id}/context`, `POST /employees/context:batch`, `GET /employees/{id}/assignments` (`HRM01-OD-04` hierarchy parked → dept-based routing). `HRM-02` (`:8116`) exposes `POST /integrations/employees/summary:batch` & `GET /integrations/attendance/leave-outcomes`. `HRM-03` (`:8117`) exposes `GET /summaries/monthly`, `GET /integrations/analytics/projections`, `GET /integrations/payroll/facts`, `GET /integrations/leave/presence`. **No dedicated appraisal-summary endpoint exists today.** | `Hrm01Controller.java:86,177,187`; `Hrm02Controller.java:239,259`; `Hrm03Controller.java:193,202,209,219` | `VERIFIED (CONTRACT GAP)` |
| **4. Frontend Role Resolution (`US-015`, `US-045`)** | `frontend/src/lib/auth/resolve-role.ts` already maps `R17`/`R18`→`college_admin` (`iamRoleCode=HR_MANAGER/HR_OFFICER`), `R05`→`principal`, `R08`→`hod`, `R07`→`dean`, `R09`→`coordinator`, `R31`→`registrar`, `R10`→`faculty`, `R28`→`auditor`. `middleware.ts` uses empty-default `CAMPX_HRM01..03_ALLOWLIST`. Propose `/college/performance`, `/faculty/performance`, and `CAMPX_HRM04_ALLOWLIST` (excluding `R04`). | `frontend/src/lib/auth/resolve-role.ts:301-333,461-535`; `frontend/src/middleware.ts:586-750` | `VERIFIED (NEW ROUTES)` |

---

## Classification of `Inventory-verify` (10) & `Owner-open` (20) Stories (`HRM04_USER_STORIES_V1_1_FINAL.csv`)

### `Inventory-verify` Stories (10)
| Story ID | Story Name | Step 0 Verification Result | Remaining Gate |
|---|---|---|---|
| **US-002** | Read-only DEV schema, migration & grant inventory | **Verified:** 0 `hrm.perf_*` tables in DEV or `Scripts_V3.0`. | `HRM04-OD-06` sign-off on DDL proposal. |
| **US-007** | Resolve canonical RBAC v3.0 roles & `hrm04.*` keys | **Verified:** 8 `hrm04.*` keys exist; `R04`/`R02` = 0 grants; `view.own`/`R31`/`R05.review` gaps noted. | `HRM04-OD-06` additive IAM grant migration. |
| **US-012** | HR Officer (`R18`) operational admin & PIP tracking | **Verified:** `R18` holds `view`, `view.all`, `write`, `write.own` (lacks `manage`, `review`, `approve`). | Confirm `R18` action boundaries. |
| **US-015** | Employee-linked self-service (`R10,R17,R18,R05,R08,R07,R09,R31,R28`) | **Verified:** `R10/R07/R09` hold `view,write.own`; `R31` has 0 grants; **none** hold `view.own`. | Grant `hrm04.view.own` + `R31` `write.own`; `HRM04-OD-11` (`R04`). |
| **US-016** | Auditor (`R28`) scoped read-only audit/compliance | **Verified:** `R28` holds `hrm04.view` only (zero `write*`/`manage`/`review`/`approve`). | Confirm `audit.events` + P4 masking. |
| **US-021** | Map participants & resolve reviewers via `HRM-01` | **Verified:** `HRM-01` `/employees/{id}/context` & `/context:batch` exist (`HRM01-OD-04` parked). | `HRM04-OD-10` dept-based routing default. |
| **US-029** | Consume privacy-safe attendance/leave/teaching aggregates | **Verified:** `HRM-02` & `HRM-03` lack dedicated appraisal-summary endpoint today. | `HRM04-OD-12` aggregate fields (zero leave types/reasons). |
| **US-055** | Expose platform-standard health, readiness & observability | **Verified:** Matches `Hrm01..03Controller` (`GET /health` DB `200`/`503`, `GET /metrics`). | Confirm port `8118`. |
| **US-061** | Verify privacy-safe aggregate contracts (`HRM-02/03/ACD`) | **Verified:** `HRM-03` exposes `/summaries/monthly` & `/analytics/projections`; `HRM-02` exposes `/summary:batch`. | `HRM04-OD-12` strict no-leave-type/reason filter. |
| **US-067** | Inherit Gateway dual-secret HMAC key rotation | **Verified:** `GatewayHmacVerifier` dual-secret rotation verified in `HRM-03` baseline. | Inherit in `HRM-04`; DB rotation stays carry-over. |

### `Owner-open` Stories (20)
| Story ID | Story Name | Open Gate | Recommended Default for Gate G1 (`Recommended - pending owner approval`) |
|---|---|---|---|
| **US-019** | SoD (`D-RBAC-M13`), top-of-chain & 3-actor separation | `HRM04-OD-03,10,16` | Block self-rating/calibrating/approving; `HOD`/`R17`/`R18`/unassigned→`R05`; `R05` own external; Option (b) for `R05`-rated. |
| **US-020** | Create/configure appraisal cycles, scales & eligibility | `HRM04-OD-01` | 5-point numeric + descriptive bands (`1..5`); institution-wide scale (no per-dept override in V1). |
| **US-027** | Submit manager/HOD KRA ratings & composite score | `HRM04-OD-09,10` | Owner-defined per-cycle reviewer-type weights (e.g. Self 20%, Manager/HOD 60%, 360 20%) + KRA weights = 100%. |
| **US-028** | Multi-rater (360-degree) peer feedback & anonymity | `HRM04-OD-02` | HR/HOD-confirmed peer nominations; strict `P4` identity masking; min-responder threshold `N = 3`. |
| **US-032** | Rating distributions & calibration delta tracking | `HRM04-OD-03` | `R17` + calibration committee normalize; pre/post deltas audited; `P4` notes masked from subject. |
| **US-033** | Finalize calibrated appraisals + `AppraisalSnapshot` | `HRM04-OD-10,16` | `R05` final sign-off with `Idempotency-Key`; Option (b) for `R05`-rated with independent HR calibration + extra audit. |
| **US-034** | Block `FINALIZED` mutations & `R05` post-lock re-approval | `HRM04-OD-03,10` | `R17` initiates override with mandatory rationale (provisional); `R05` re-approves → new snapshot revision. |
| **US-035** | Employee acknowledgment (`FINALIZED -> ACKNOWLEDGED`) / appeal | `HRM04-OD-04,11` | 14-day optional acknowledgment window (auto-ack or appeal flag); `R04` own-record denied by default. |
| **US-037** | Mid-cycle `HRM-01` dept/manager transfer re-routing | `BP §6.2` | Re-route pending reviews to new `R08`/manager; revoke old `R08` write; preserve prior KRAs/feedback. |
| **US-038** | Finalized `P2` rating projection to `HRM-05` (zero math) | `HRM04-OD-05` | Expose `{employeeRef, cycleId, finalRatingBand, calibratedScore, finalizedAt}` only; zero salary/narrative fields. |
| **US-040** | Skill-gap tags & development recommendations to `HRM-09` | `HRM04-OD-05` | Expose `{employeeRef, cycleId, skillGapTags[], developmentRecommendations}` only; zero `P3`/`P4` text. |
| **US-057** | Top-of-chain routing, `R17` calibration & `R05` external | `HRM04-OD-10,16` | `R17` own calibrated by `R05`/committee excluding `R17`; `R05` own approved externally & recorded by `R17`. |
| **US-058** | Three-actor separation (rater != calibrator != final approver) | `HRM04-OD-10,16` | Enforced for standard appraisals; `R05`-rated follows `HRM04-OD-16` Option (b). |
| **US-059** | Composite scoring weights & missing-reviewer handling | `HRM04-OD-09` | Proportional weight redistribution for missing optional/360 reviewers; block progression if mandatory manager missing. |
| **US-060** | 360-degree minimum-responder threshold enforcement | `HRM04-OD-02` | Suppress 360 aggregate score & themes until `submittedCount >= N` (default `N = 3`). |
| **US-062** | Publish probation & PIP outcomes to `HRM-01` (read-only) | `HRM04-OD-13` | `HRM-04` emits `ProbationOutcomePublished`/`PipClosed` outbox/projection; `HRM-01` owns employment status. |
| **US-063** | Inbound `HRM-01` lifecycle events + replay/order/malformed | `HRM04-OD-07,13` | Idempotent `eventId` dedup, `eventVersion` ordering, dead-letter quarantine; exit closes active cycle, late joiner eligible per cutoff. |
| **US-064** | Time-bounded reviewer delegations & HR reassignments | `HRM04-OD-10` | `validFrom`/`validTo`, `delegate != subject`, no sub-delegation, dual provenance in `audit.events`. |
| **US-065** | Phase transitions & reminders (no new infrastructure) | `HRM04-OD-14` | Manual phase transitions by `R17` default; optional timed reminder hook using existing JVM/DB capabilities only. |
| **US-066** | Load SLOs (launch/calibration) & `HRM-01/05/08/09` contracts | `HRM04-OD-05,07,15` | Target p95 <= 2s for 1,000-employee cycle launch & bulk calibration; 4 consumer contract suites. |

---

## `hrm04.*` IAM Crosswalk (DEV `azulbaxszsqxymqmlwfe` vs Blueprint V1.1 `§3.2`, `§5.1`)

| Role | Code | Blueprint `§5.1` | Live DEV Grants (127 tenants) | Alignment / Gap |
|---|---|---|---|---|
| **HR Manager** | `R17` | `M` + own `W` | `hrm04.manage`, `review`, `view`, `view.all`, `write`, `write.own` | Aligned (no `approve`); lacks `hrm04.view.own`. |
| **HR Officer** | `R18` | `W` + own `W` | `hrm04.view`, `view.all`, `write`, `write.own` | Aligned; lacks `hrm04.view.own`. |
| **Principal** | `R05` | `A` + `R08` RV + own `W` | `hrm04.approve`, `view`, `view.all`, `write.own` | **Gap:** Lacks `hrm04.review` (for `D1`/`OD-16`) & `hrm04.view.own`. |
| **HOD** | `R08` | `RV` + own `W` | `hrm04.review`, `view`, `view.all`, `write.own` | Aligned (own dept enforced in Java/RLS); lacks `hrm04.view.own`. |
| **Faculty** | `R10` | `W` (own) | `hrm04.view`, `hrm04.write.own` | **Gap (`US-015`):** Lacks `hrm04.view.own`. |
| **Dean** | `R07` | `W` (own) | `hrm04.view`, `hrm04.write.own` | **Gap (`US-015`):** Lacks `hrm04.view.own`. |
| **Program Coordinator** | `R09` | `W` (own) | `hrm04.view`, `hrm04.write.own` | **Gap (`US-015`):** Lacks `hrm04.view.own`. |
| **Registrar** | `R31` | `W` (own) | *None (0 rows)* | **Gap (`US-015`):** Zero `hrm04.*` grants in DEV. |
| **Auditor** | `R28` | `V / AU` + own `W` | `hrm04.view` | **Gap (`US-015`):** Lacks `hrm04.view.own`, `write.own` if own-record self-service applies. |
| **College Admin** | `R04` | `—` (`D-RBAC-M12`) | *None (0 rows)* | **Aligned** (`D-RBAC-M12`); `OD-11` default denied. |
| **System Admin** | `R02` | Excluded | *None (0 rows)* | **Aligned.** |

---

## Proposed `docs/MODULE_STATUS_REGISTRY.csv` Row (Pending Build)
```csv
HRM-04,Performance Management,Not started (Step 0 complete),"Proposed port :8118 (/api/v1/hrm/04/*); 0 hrm.perf_* tables in DEV (9 new FORCE RLS tables proposed); 8 hrm04.* IAM keys seeded across 127 tenants (R04=0 grants per D-RBAC-M12; view.own, R31 & R05.review gaps noted)",docs/reports/HRM04_STEP0_REPORT.md; docs/reports/HRM04_SCHEMA_RLS_PROPOSAL.md,"Gate G1 owner decisions HRM04-OD-01..16 pending; Java service, Gateway route, and Stitch/Next.js UI not yet built",2026-12-10
```

---

## Gate G1 Owner Decision Checklist (`HRM04-OD-01`–`HRM04-OD-16`)

| ID | Topic | Recommended Default (`Recommended - pending owner approval` unless noted) |
|---|---|---|
| **HRM04-OD-01** | Rating scale model | 5-point numeric (`1.00–5.00`) + descriptive bands; institution-wide scale (no per-dept scale customization in V1). |
| **HRM04-OD-02** | 360-degree & min-responder | HR/HOD peer nomination; strict `P4` anonymity; minimum responder threshold `N = 3`; `ACD`/`LMS` student feedback optional read-only. |
| **HRM04-OD-03** | Calibration & post-lock override | `R17` + calibration committee normalize; `R17` post-`FINALIZED` override requires rationale + `R05` re-approval (`US-034`). |
| **HRM04-OD-04** | Acknowledgment & appeals | 14-day acknowledgment window (`FINALIZED -> ACKNOWLEDGED`); formal appeal creates audited review record without auto-unlocking. |
| **HRM04-OD-05** | `HRM-05` & `HRM-09` projections | `HRM-05`: `{employeeRef, cycleId, finalRatingBand, calibratedScore}`; `HRM-09`: `{employeeRef, cycleId, skillGapTags[], developmentRecommendations}`. |
| **HRM04-OD-06** | Schema, `FORCE RLS` & IAM | Create 9 `hrm.perf_*` tables with `FORCE RLS`; grant `hrm04.view.own` (`R10/R07/R09/R31/R08/R05/R17/R18/R28`), `R31` `view+write.own`, `R05` `hrm04.review`. |
| **HRM04-OD-07** | Shared & upstream contracts | Reuse `audit.events`, `sys.outbox_events`, `doc.documents` (`:8098`), `COMM-01` stub fallback, `HRM-01` `:8115` context, Gateway dual-secret HMAC. |
| **HRM04-OD-08** | Retention & archival | Keep `US-049` `HELD`; no hard-delete endpoint on historical scorecards or PIP records. |
| **HRM04-OD-09** | Composite scoring & missing rater | Per-cycle configurable reviewer-type weights + KRA weights (100%); proportional redistribution for missing optional/360 raters. |
| **HRM04-OD-10** | Top-of-chain, 3-actor & delegation | Dept-based routing (`staff->R08`, `R08/R17/R18/unassigned->R05`); `R05` own external; `R17` calibrates, `R05` final-approves; time-bounded delegations. |
| **HRM04-OD-11** | `R04` own-record appraisal | Default **denied** (`—`) per `D-RBAC-M12` until owner explicitly decides otherwise. |
| **HRM04-OD-12** | Privacy-safe `HRM-02/03/ACD` | Numeric aggregates only (`presentDays`, `absentDays`, `totalLeaveDays`, `teachingLoadHours`); zero leave types or medical/maternity reasons. |
| **HRM04-OD-13** | Probation/PIP & `HRM-01` events | `HRM-04` publishes outcomes only (`HRM-01` owns status); idempotent/ordered/quarantined `HRM-01` lifecycle consumer. |
| **HRM04-OD-14** | Phase transitions & reminders | Manual phase transitions by `R17` default; optional timed reminder using existing JVM/DB capabilities (zero new infra). |
| **HRM04-OD-15** | Load SLO targets | p95 <= 2s for 1,000-employee cycle launch & bulk calibration; 4 cross-service contract suites (`HRM-01/05/08/09`). |
| **HRM04-OD-16** | `R05`-rated 3-actor exception | **Option (b):** `R05` may both rate and sign off for `R08`/`R17`/`R18`/unassigned staff with independent HR calibration + extra Shared Audit entry. |
