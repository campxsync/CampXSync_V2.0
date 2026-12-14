# CampXSync Security & RBAC Audit (V2.3)

- **Inspection date:** `2026-12-14`
- **Authoritative RBAC Matrix:** `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md`
- **Database Isolation Posture:** **RLS enabled and FORCED (`FORCE ROW LEVEL SECURITY`) on `185` tables discovered across `15` schemas in applied migrations; cross-tenant penetration suite not yet run.**

---

## 1. Active Wave Security & RBAC Highlights
- **Active Wave:** HRMS Wave (`HRM-01` through `HRM-08`) on `feature/java-backend-integration` against DEV Supabase `azulbaxszsqxymqmlwfe`.
- **Completed & DEV-Verified (`HRM-01` .. `HRM-07`, `:8115`–`:8121`):**
  - **HRM-01** Employee Information (`:8115`): `65` stories (`14` Demo-verified / `47` API-ready / `4` HELD), `14` `FORCE RLS` tables, additive HRM-07 Option A hooks live.
  - **HRM-02** Leave Management (`:8116`): `78` stories (`15` Demo-verified / `58` API-ready / `5` HELD), `15` `FORCE RLS` tables + append-only ledger/history triggers.
  - **HRM-03** Attendance Management (`:8117`): `81` stories (`13` Demo-verified / `54` API-ready / `9` Partial / `5` HELD), `16` `FORCE RLS` tables + monthly partitions `p202610`–`p202712`.
  - **HRM-04** Performance Management (`:8118`): `68` stories (`7` Demo-verified / `43` API-ready / `14` Partial / `4` HELD), `10` `FORCE RLS` tables (`R04` explicitly denied per `D-RBAC-M12`).
  - **HRM-05** Payroll Fixation (`:8119`): `64` stories (`17` Demo-verified / `34` API-ready / `4` Partial / `4` Moved to `FIN-04` / `1` Arch / `4` HELD), Stitch UI closed (`12/12` desktop + `5/5` mobile Playwright), `32/32` Maven PASS, additive HRM-06/07 hooks live.
  - **HRM-06** Recruitment & Onboarding (`:8120`): `45` stories (`10` Demo-verified / `30` API-ready / `1` Arch / `4` HELD), `13` `FORCE RLS` tables, `R40 CANDIDATE` ratified (`4ea3a276`, `R30 GUEST` preserved).
  - **HRM-07** Exit Management (`:8121`): Gate `G6` complete (`2eb2707b` -> `f9f7d574` -> `f3abdff8` -> `53fe551c`, reconciled in `6a31a17a`); `47` stories (`37` Completed / `1` Arch / `5` Partial / `4` HELD); `13` `hrm.exit_*` `FORCE RLS` tables + `3` append-only SQLState `42501` triggers; `IT_MANAGER = R41` (`CXS-RBAC-AMD-HRM07-01`), `19` canonical `hrm07.*` keys, `R31` escalated `E3`, `hrm07-verify` (15/min burst 5), `16/16` Maven, `62/62` Gateway, `144/144` STM-06, `7/7` headed Playwright `1440x900`, `tsc --noEmit` 0 errors, `RESTART_PROOF.json` PASS.
- **Paused Mid-Wave (`HRM-08`, `:8122` Reserved):** Gate `G0` (`US-051`) complete (`docs/hrm/hrm-08/STEP0_INVENTORY_REPORT.md`); Gate `G3` SQL migrations drafted on disk (**NOT APPLIED TO DEV**).

---

---

## 2. Dynamically Parsed `FORCE ROW LEVEL SECURITY` Inventory (185 Tables)

| Schema | `FORCE RLS` Count | Tables Discovered in Applied `database/migrations/*.sql` |
|---|---:|---|
| `acd` | 7 | `acd.timetable_conflicts`, `acd.timetable_entries`, `acd.timetable_idempotency_keys`, `acd.timetable_period_slots`, `acd.timetable_period_templates`, `acd.timetable_versions`, `acd.timetables` |
| `anl` | 2 | `anl.export_requests`, `anl.metric_catalogue` |
| `cadm03` | 5 | `cadm03.assignment_decisions`, `cadm03.assignment_requests`, `cadm03.delegations`, `cadm03.release_allowlist`, `cadm03.status_history` |
| `cadm04` | 4 | `cadm04.account_link_requests`, `cadm04.correction_referrals`, `cadm04.directory_findings`, `cadm04.finding_history` |
| `cadm06` | 2 | `cadm06.college_report_settings`, `cadm06.report_run_history` |
| `cadm08` | 1 | `cadm08.operation_history` |
| `cfg` | 6 | `cfg.college_delegations`, `cfg.config_drafts`, `cfg.config_versions`, `cfg.delegable_catalogue`, `cfg.policies`, `cfg.setting_definitions` |
| `core` | 6 | `core.addresses`, `core.person_contacts`, `core.person_emergency_contacts`, `core.person_experience`, `core.person_identifiers`, `core.person_qualifications` |
| `doc` | 2 | `doc.document_expiry_notifications`, `doc.stage_document_requirements` |
| `gov` | 8 | `gov.classification_defs`, `gov.domain_outcomes`, `gov.governance_requests`, `gov.outage_flags`, `gov.policies`, `gov.policy_decisions`, `gov.policy_revisions`, `gov.retention_rules` |
| `hrm` | 91 | `hrm.approval_delegations`, `hrm.attendance_adjustments`, `hrm.attendance_calculations`, `hrm.attendance_daily_summaries`, `hrm.attendance_days`, `hrm.attendance_delegations`, `hrm.attendance_history`, `hrm.attendance_idempotency_keys`, `hrm.attendance_monthly_summaries`, `hrm.attendance_policies`, `hrm.attendance_policy_versions`, `hrm.attendance_punches`, `hrm.attendance_regularization_approvals`, `hrm.attendance_regularizations`, `hrm.attendance_schedules`, `hrm.batch_acknowledgements`, `hrm.batch_seal_exclusions`, `hrm.designations`, `hrm.employee_assignments`, `hrm.employee_change_requests`, `hrm.employee_document_refs`, `hrm.employee_idempotency_keys`, `hrm.employee_leave_balances`, `hrm.employees`, `hrm.employment_events`, `hrm.exit_approval_delegations`, `hrm.exit_approvals`, `hrm.exit_cases`, `hrm.exit_clearance_units`, `hrm.exit_clearances`, `hrm.exit_closure_snapshots`, `hrm.exit_handovers`, `hrm.exit_interviews`, `hrm.exit_policies`, `hrm.exit_post_closure_addenda`, `hrm.exit_settlement_inputs`, `hrm.exit_stage_history`, `hrm.exit_templates`, `hrm.fixation_snapshots`, `hrm.holiday_calendars`, `hrm.increment_policies`, `hrm.leave_application_days`, `hrm.leave_applications`, `hrm.leave_approvals`, `hrm.leave_cancellations_modifications`, `hrm.leave_delegations`, `hrm.leave_entitlement_rules`, `hrm.leave_entitlements`, `hrm.leave_history`, `hrm.leave_idempotency_keys`, `hrm.leave_ledger`, `hrm.leave_policies`, `hrm.leave_policy_versions`, `hrm.leave_types`, `hrm.pay_adjustments`, `hrm.pay_components`, `hrm.pay_grade_templates`, `hrm.pay_grades`, `hrm.payroll_fixation_batches`, `hrm.perf_appraisals`, `hrm.perf_calibration`, `hrm.perf_cycles`, `hrm.perf_delegations`, `hrm.perf_goals`, `hrm.perf_idempotency_keys`, `hrm.perf_participants`, `hrm.perf_pip`, `hrm.perf_reviews`, `hrm.perf_snapshots`, `hrm.rec_applications`, `hrm.rec_candidates`, `hrm.rec_conflict_declarations`, `hrm.rec_interview_scorecards`, `hrm.rec_interviews`, `hrm.rec_joining_forms`, `hrm.rec_offers`, `hrm.rec_onboarding_cases`, `hrm.rec_onboarding_tasks`, `hrm.rec_postings`, `hrm.rec_requisitions`, `hrm.rec_stage_history`, `hrm.rec_templates`, `hrm.salary_fixation_items`, `hrm.salary_fixations`, `hrm.shift_assignments`, `hrm.shifts`, `hrm.statutory_profiles`, `hrm.statutory_slabs`, `hrm.tax_declaration_windows`, `hrm.tax_declarations`, `hrm.upstream_input_snapshots` |
| `iam` | 1 | `iam.user_profiles` |
| `plat` | 23 | `plat.billing_job_checkpoints`, `plat.billing_notices`, `plat.college_cadm_handovers`, `plat.gateway_transactions`, `plat.iadm01_feature_flags`, `plat.iadm01_onboarding_steps`, `plat.institute_lifecycle_events`, `plat.institute_lifecycle_requests`, `plat.invoice_lines`, `plat.invoices`, `plat.offline_payment_evidence`, `plat.offline_payment_reconciliations`, `plat.online_payment_intents`, `plat.online_payment_reconciliations`, `plat.payment_callback_events`, `plat.plan_change_requests`, `plat.plan_entitlements`, `plat.renewal_actions`, `plat.subscription_history`, `plat.subscription_plans`, `plat.subscriptions`, `plat.usage_measurements`, `plat.usage_metrics` |
| `sec` | 1 | `sec.college_control_applicability` |
| `stu` | 26 | `stu.academic_terms`, `stu.account_provisioning_requests`, `stu.admission_decisions`, `stu.admission_eligibility_rules`, `stu.admission_handovers`, `stu.admission_intakes`, `stu.admission_offers`, `stu.application_documents`, `stu.application_reviews`, `stu.application_status_history`, `stu.applications`, `stu.enrolment_courses`, `stu.enrolment_sections`, `stu.enrolment_selections`, `stu.enrolment_status_history`, `stu.enrolments`, `stu.graduation_records`, `stu.lifecycle_history`, `stu.lifecycle_requests`, `stu.lifecycle_status`, `stu.lifecycle_transition_rules`, `stu.registration_windows`, `stu.section_waitlist`, `stu.student_cleared_courses`, `stu.student_iam_links`, `stu.student_portal_preferences` |

---

## 3. API Gateway Rate-Limiter Groups (`GatewayRateLimiter.java` — 14 Groups)

| Rate-Limiter Group | Java Constant | Default Limit / Burst |
|---|---|---|
| `acd01-bulk` | `GROUP_ACD01_BULK` | 6/window, burst 2 |
| `cadm08-import` | `GROUP_CADM08_IMPORT` | 10/window, burst 3 |
| `cadm08-export` | `GROUP_CADM08_EXPORT` | 10/window, burst 3 |
| `cadm08-connection-test` | `GROUP_CADM08_CONNECTION_TEST` | 20/window, burst 5 |
| `timetable-bulk` | `GROUP_TIMETABLE_BULK` | 10/window, burst 3 |
| `hrm02-bulk` | `GROUP_HRM02_BULK` | 10/window, burst 3 |
| `hrm03-bulk` | `GROUP_HRM03_BULK` | configured via env/default |
| `hrm05` | `GROUP_HRM05` | 60/window, burst 20 |
| `hrm06-public` | `GROUP_HRM06_PUBLIC` | 30/window, burst 10 |
| `hrm06-internal` | `GROUP_HRM06_INTERNAL` | 60/window, burst 20 |
| `hrm07` | `GROUP_HRM07` | 60/window, burst 20 |
| `hrm07-verify` | `GROUP_HRM07_VERIFY` | 15/window, burst 5 |
| `hrm08` | `GROUP_HRM08` | 60/window, burst 20 |
| `hrm08-export` | `GROUP_HRM08_EXPORT` | 10/window, burst 3 |

---

## 4. Fail-Closed Middleware Allowlists (`frontend/src/middleware.ts` — 14 Guards)
- `CAMPX_CADM04_ALLOWLIST`
- `CAMPX_CADM05_ALLOWLIST`
- `CAMPX_CADM06_ALLOWLIST`
- `CAMPX_CADM07_ALLOWLIST`
- `CAMPX_CADM08_ALLOWLIST`
- `CAMPX_CADM09_ALLOWLIST`
- `CAMPX_HRM01_ALLOWLIST`
- `CAMPX_HRM02_ALLOWLIST`
- `CAMPX_HRM03_ALLOWLIST`
- `CAMPX_HRM04_ALLOWLIST`
- `CAMPX_HRM05_ALLOWLIST`
- `CAMPX_HRM06_ALLOWLIST`
- `CAMPX_HRM07_ALLOWLIST`
- `CAMPX_HRM08_ALLOWLIST`

---

## 5. Pre-Registry Security Notes & Open Discrepancies
| ID | Scope | Description | Status & Next Action |
|---|---|---|---|
| **DISC-OPEN-01** | `HRM-04` (`:8118`) | `Hrm04DomainService.enforceDepartmentScopeIfHod` (L1216–1224) enforces `403 HRM04_HOD_DEPT_DENIED` on cross-department reads, but L1217 returns early if `ctx.getDepartmentId() == null`. Discovered read-only during `HRM-08` Gate G0 (`HRM08-OD-07`). | **OPEN (1-line carry-over)** — Fix in a dedicated `HRM-04` hardening pass to fail closed when HOD lacks `departmentId`. |
| **DISC-OPEN-02** | `HRM-08` (`:8122`) | Live DEV `iam.permissions` currently has `6` legacy draft `hrm08.*` keys (`2026-10-20`: `export`, `manage`, `review`, `view`, `view.all`, `write`) with over-grants on `R04`/`R08`, and `0 / 14` canonical Blueprint V1.1.1 keys (`R29`, `R28`, `R27` have `0` bindings). | **OPEN (Targeted by Gate G3 SQL)** — Preserve 6 legacy rows untouched (ignored by `HRM-08` code/RLS); seed 14 canonical keys via patched `20261214123000_hrm08_rbac_14_canonical_permissions.sql`. |
| **DISC-OPEN-03** | External `Documentation\` Sync | External `D:\CampXSync\Documentation\` files outside `CampXSync_V2.0` need sync for `HRM-07` `IT_MANAGER (R41)` amendment (`CXS-RBAC-AMD-HRM07-01`) and `HRM-01` Option A status-handoff contract. | **OPEN (External Doc Sync)** — Repo copy `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` updated locally; sync external folder on next doc sweep. |
| **DISC-OPEN-04** | `STM-06` App-Layer KMS (`HRM08-OD-15`) | `STM-06` (`:8098`) relies on Supabase Storage platform AES-256 encryption at rest without a separate application-layer envelope KMS wrapper. | **OPEN (External Carry-Over)** — Tracked if regulatory policy requires app-layer envelope KMS beyond Supabase Storage AES-256. |
| **DISC-OPEN-05** | `CADM-07` & Legacy `@/lib/db` | Preserved from earlier audits: `CADM-07` Blueprint V1.1/Change-log files not found; legacy Next.js pages outside newer waves still reference `@/lib/db` (documented in `AGENTS.md`). | **OPEN (Tracked Platform Carry-Over)** — All new domain UIs enforce zero `@/lib/db` imports. |

---
