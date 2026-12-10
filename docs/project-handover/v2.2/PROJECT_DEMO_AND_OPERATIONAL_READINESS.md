# Project Demo and Operational Readiness (V2.2)

**Inspection date:** 2026-12-10 (V2.2 HRMS Wave Update)  
**Tip:** `feature/java-backend-integration` @ `17840b87`  
**No secrets printed. No branch switch/commit/push.**  


## Verdicts

| Target | Verdict |
| --- | --- |
| Constrained DEV demo on JAVA tip | PARTIAL READY (REPORTED demos + stack) |
| Full college ERP demo | NOT READY |
| Public landing | READY on LPR tip separately |
| Production | NOT READY |

## Demo spine (evidence-backed — skip CADM-07)

Platform IADM → Institution → CADM-01…03 → Directory (limited faculty) → Resources campuses → Reports empty → Integrations R05 import → ACD desks → STM slices → Faculty attendance.

## Blockers

Wrong branch; CADM-07 nav; missing stack services; expecting rooms/HRM/finance/exams; prod credentials.

---

## V2.2 Update — HRMS Wave (`HRM-01`–`HRM-04`) Operational & Demo Proof

| Module | Restart Proof (`US-003`) | Headed Playwright (`1440x900`) | Click-Through / Additional Proof |
|---|---|---|---|
| **HRM-01** | `docs/hrm/hrm-01/evidence/restart/RESTART_PROOF.json` | `docs/hrm/hrm-01/evidence/headed/RESULTS.json` (`8/8` PASS) | Empty allowlist deny + `/college/faculty` cutover verified |
| **HRM-02** | `docs/hrm/hrm-02/evidence/restart/RESTART_PROOF.json` | `docs/hrm/hrm-02/evidence/headed/RESULTS.json` (`8/8` PASS) | `CLICK_RESULTS.json` (`6/6` PASS) |
| **HRM-03** | `docs/hrm/hrm-03/evidence/restart/RESTART_PROOF.json` | `docs/hrm/hrm-03/evidence/headed/RESULTS.json` (`8/8` PASS) | `click_01_faculty_regularization` PASS (`click_02..05` carried over) |
| **HRM-04** | `docs/hrm/hrm-04/evidence/restart/RESTART_PROOF.json` | `docs/hrm/hrm-04/evidence/headed/RESULTS.json` (`8/8` PASS) | Empty allowlist + `College Admin (R04)` `D-RBAC-M12` denial + `R17/R18/R05/R08/R10/R28` verified |
