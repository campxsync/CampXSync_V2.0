# HRM-04 Performance Management — Open Decisions & Build Defaults (`HRM04-OD-01` to `HRM04-OD-16`)

- **Target Environment:** DEV Supabase `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`), Port `:8118`, Gateway `/api/v1/hrm/04/*`.
- **Status Vocabulary:** `Verified` | `Implemented default` | `Not implemented`.

## 1. Decision & Default Matrix (`HRM04-OD-01`–`HRM04-OD-16`)

| Decision ID | Topic | Actual Default / Behaviour in Build | Status |
|---|---|---|---|
| **HRM04-OD-01** | Rating Scale & Bands | 5-point scale (`1.0–5.0`), 5 bands: `OS` (`4.5–5.0`), `EE` (`3.5–4.49`), `ME` (`2.5–3.49`), `NI` (`1.5–2.49`), `UN` (`1.0–1.49`); KRA weightage sum = `100%` | **Verified** (`20261210100000_hrm04_foundation_schema_and_force_rls.sql`, `Hrm04ComprehensivePriority2Test`) |
| **HRM04-OD-02** | 360-Degree Peer Privacy & Threshold | Peer identities masked (`P4`); minimum responder threshold **`N = 3`** before showing 360 aggregate (`US-028`, `US-060`) | **Verified** (`Hrm04ComprehensivePriority2Test.test360MinimumResponderThresholdN3`) |
| **HRM04-OD-03** | Calibration & Post-Lock Override | Calibration by `HR Manager (R17)` / committee; post-`FINALIZED` overrides require `R17` initiation (`PROVISIONAL`) + `Principal (R05)` re-approval (`REAPPROVED`) (`US-034`) | **Verified** (`Hrm04ComprehensivePriority2Test.testPostLockOverrideProvisionalUntilPrincipalReapproves`) |
| **HRM04-OD-04** | Acknowledgment Window & Appeals | `14`-day acknowledgment window (`FINALIZED -> ACKNOWLEDGED`) + formal appeal workflow (`APPEALED`) (`US-035`) | **Verified** (`Hrm04ComprehensivePriority2Test.testAcknowledgmentAppealAndIllegalLifecycleJumps`) |
| **HRM04-OD-05** | HRM-05 Payroll Fixation Feed | Purpose-limited `P2` rating projection at `/integrations/payroll/ratings` (zero salary math); producer-side only (`US-038`) | **Implemented default** (consumer `HRM-05` unbuilt) |
| **HRM04-OD-06** | Schema, `FORCE RLS` & Additive IAM Grants | `10` `hrm.perf_*` tables with `FORCE RLS`, append-only `hrm.perf_snapshots`, additive `hrm04.*` grants (`R04 = 0` grants) | **Verified** (live DEV `azulbaxszsqxymqmlwfe` read-only check + `Hrm04LiveRlsAndWorkflowIntegrationTest`) |
| **HRM04-OD-07** | HRM-09 Training Skill-Gaps Feed | Purpose-limited `P2` skill-gap projection at `/integrations/training/skill-gaps`; producer-side only (`US-040`) | **Implemented default** (consumer `HRM-09` unbuilt) |
| **HRM04-OD-08** | Retention, Archival & Erasure | Automated retention/archival/erasure execution parked (`US-049` `HELD`) pending HR & privacy owner sign-off | **Not implemented** (`HELD`) |
| **HRM04-OD-09** | Composite Scoring Weights & Missing-Reviewer Rule | Per-cycle weights `self=0.20`, `manager=0.60`, `peer360=0.20`; missing reviewer policy `REDISTRIBUTE` (proportional redistribution over present weights, e.g. missing peer -> `0.25`/`0.75`) (`US-027`, `US-059`) | **Verified** (`Hrm04UnitAndSecurityTest.testCompositeScoringWithMissingPeerRedistribution`, `Hrm04ComprehensivePriority2Test`) |
| **HRM04-OD-10** | Final Approver Chain | Department-based routing: `staff -> HOD (R08)`; `HOD (R08)`, `HR Manager (R17)`, `HR Officer (R18)`, and unassigned staff `-> Principal (R05)`; `Principal (R05)` own appraisal requires external approval recorded by `R17` (`US-019`, `US-057`) | **Verified** (`Hrm04UnitAndSecurityTest.testTopOfChainRoutingDefaults`, `Hrm04ComprehensivePriority2Test.testSodTopOfChainRoutingAndPrincipalRatedOptionB`) |
| **HRM04-OD-11** | College Admin (`R04`) Own-Record Access | `College Admin (R04)` is **explicitly denied (`—`)** across UI, BFF, Java API, IAM (`0` grants), and `FORCE RLS`, including own-record access, per `D-RBAC-M12` (`US-010`) | **Verified** (`RESULTS.json` `02_r04_college_admin_denied`, DEV `R04 = 0` grants) |
| **HRM04-OD-12** | Allowed Cross-Service Aggregates | Privacy-safe `HRM-02` leave & `HRM-03` attendance aggregates (zero leave types/reasons) via `Hrm02Client`/`Hrm03Client`; `HRM-08` analytics summary at `/integrations/analytics/summary` | **Implemented default** (`HRM-02`/`HRM-03`/`ACD`/`LMS` live contracts not verified end-to-end) |
| **HRM04-OD-13** | Probation & PIP Handoff to HRM-01 | `HRM-04` publishes `PipInitiated` / `PipOutcomePublished` outbox events without mutating `HRM-01` employment status; idempotent inbound `/integrations/hrm01/events` (`US-031`, `US-062`, `US-063`) | **Implemented default** (simulated payloads only; `HRM-01` live event bus unbuilt) |
| **HRM04-OD-14** | Phase Transitions & Reminders Scheduling | Manual `HR Manager (R17)` phase transition trigger (`transitionCyclePhase`) + best-effort `NotificationAdapter` log/hook; no automated scheduler (`US-065`) | **Implemented default** (scheduler not implemented) |
| **HRM04-OD-15** | Non-Functional Load Targets | Target defaults `p95 <= 500ms` (enrollment) / `<= 2s` (calibration) for 500-participant cycles; no load benchmark suite executed (`US-066`) | **Not implemented** (targets undecided / unbenchmarked) |
| **HRM04-OD-16** | Principal-Rated Appraisal Exception (**Option b**) | When `Principal (R05)` rates `HOD`/`R17`/`R18`/unassigned staff, `Option (b)` allows `Principal (R05)` finalization after independent HR calibration and writes an extra Shared Audit entry (`US-058`) | **Verified** (`Hrm04ComprehensivePriority2Test.testSodTopOfChainRoutingAndPrincipalRatedOptionB`) |

---

## 2. Defaults Awaiting Owner Approval

The following defaults were implemented under Gate G1 / blueprint defaults and are **not** yet formally closed as permanent owner decisions (unlike `D-RBAC-M12` and `D-RBAC-M13`, which are closed owner decisions):

1. **`HRM04-OD-01` & `HRM04-OD-09`:** Confirm 5-point scale (`1.0–5.0`), 5 rating bands (`OS`/`EE`/`ME`/`NI`/`UN`), reviewer weights (`0.20`/`0.60`/`0.20`), and proportional missing-reviewer redistribution.
2. **`HRM04-OD-02`:** Confirm 360-degree minimum responder threshold `N = 3`.
3. **`HRM04-OD-04`:** Confirm `14`-day employee acknowledgment window.
4. **`HRM04-OD-08`:** Set retention, archival, and DPDP erasure duration for appraisal records (`US-049` `HELD`).
5. **`HRM04-OD-11`:** Confirm whether `College Admin (R04)` remains excluded from own-record appraisal access (currently denied per `D-RBAC-M12`) or gets a narrow own-record exception.
6. **`HRM04-OD-14`:** Decide automated scheduler mechanism for phase transitions and deadline reminders (`US-065`).
7. **`HRM04-OD-15`:** Approve 500-participant load SLO targets (`p95 <= 500ms` / `<= 2s`) (`US-066`).
8. **`HRM04-OD-16`:** Confirm `Option (b)` (independent HR calibration + extra Shared Audit entry) as the permanent governance rule for `Principal (R05)`-rated appraisals (`US-058`).
