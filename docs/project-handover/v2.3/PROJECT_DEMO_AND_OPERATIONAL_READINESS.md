# CampXSync Demo & Operational Readiness (V2.3)

- **Inspection date:** `2026-12-14`
- **Baseline HEAD:** `6a31a17a` (`feature/java-backend-integration`)
- **DEV Target:** `azulbaxszsqxymqmlwfe`

---

## 1. Active Wave Verification Highlights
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

## 2. Dynamically Discovered Evidence Artifacts (All Domains)

### Restart Proofs (`RESTART_PROOF.json` — 8 files)
- `docs/hrm/hrm-01/evidence/restart/RESTART_PROOF.json`
- `docs/hrm/hrm-02/evidence/restart/RESTART_PROOF.json`
- `docs/hrm/hrm-03/evidence/restart/RESTART_PROOF.json`
- `docs/hrm/hrm-04/evidence/restart/RESTART_PROOF.json`
- `docs/hrm/hrm-05/evidence/restart/RESTART_PROOF.json`
- `docs/hrm/hrm-06/evidence/restart/RESTART_PROOF.json`
- `docs/hrm/hrm-07/evidence/restart/RESTART_PROOF.json`
- `docs/hrm/hrm-08/RESTART_PROOF.json`

### Headed / UI Verification Results (`RESULTS.json` — 29 files)
- `docs/cadm/cadm-04/evidence/headed/RESULTS.json`
- `docs/cadm/cadm-05/evidence/headed/RESULTS.json`
- `docs/cadm/cadm-06/evidence/headed/RESULTS.json`
- `docs/cadm/cadm-07/evidence/headed-live/RESULTS.json`
- `docs/cadm/cadm-07/evidence/headed/RESULTS.json`
- `docs/cadm/cadm-08/evidence/course-import/headed/RESULTS.json`
- `docs/cadm/cadm-08/evidence/headed/RESULTS.json`
- `docs/cadm/cadm-08/evidence/owner-decisions-2026-12-07/headed/RESULTS.json`
- `docs/cadm/cadm-09/evidence/headed/RESULTS.json`
- `docs/cadm/evidence/hod_department_scope/RESULTS.json`
- `docs/demos/F2-HOD-TIMETABLE-AUTH/RESULTS.json`
- `docs/demos/HOD-ACD07-ACD05-SCOPE/RESULTS.json`
- `docs/demos/HOD-DEPT-ONLY-VERIFY/RESULTS.json`
- `docs/hrm/hrm-01/evidence/headed/RESULTS.json`
- `docs/hrm/hrm-02/evidence/headed/RESULTS.json`
- `docs/hrm/hrm-03/evidence/headed/RESULTS.json`
- `docs/hrm/hrm-04/evidence/headed/RESULTS.json`
- `docs/hrm/hrm-05/evidence/headed-live/RESULTS.json`
- `docs/hrm/hrm-05/evidence/headed/RESULTS.json`
- `docs/hrm/hrm-05/evidence/ui/RESULTS.json`
- `docs/hrm/hrm-06/evidence/headed/RESULTS.json`
- `docs/hrm/hrm-07/evidence/headed/RESULTS.json`
- `docs/iadm/iadm-03/evidence/v2/RESULTS.json`
- `docs/iadm/iadm-05/evidence/us032/RESULTS.json`
- `docs/iadm/iadm-06/evidence/policy-lifecycle/RESULTS.json`
- `docs/iadm/iadm-06/evidence/us028/RESULTS.json`
- `docs/iadm/iadm-07/evidence/us032/RESULTS.json`
- `docs/iadm/iadm-08/evidence/us023/RESULTS.json`
- `docs/reports/evidence/demo_personas_denial/RESULTS.json`

### Step-0 Read-Only Inventory Reports (`STEP0_INVENTORY_REPORT.md` — 2 files)
- `docs/hrm/hrm-07/STEP0_INVENTORY_REPORT.md`
- `docs/hrm/hrm-08/STEP0_INVENTORY_REPORT.md`

### Stitch / Design Reference Packs (`DESIGN_REFERENCE.md` — 2 files)
- `docs/design/stitch/hrm-06/DESIGN_REFERENCE.md`
- `docs/design/stitch/hrm-07/DESIGN_REFERENCE.md`

---

## 3. Operational Stack Guardrails
- Require >= 3 GB free host RAM before running `scripts/dev/start_stack.ps1`.
- Stop stack via `scripts/dev/stop_stack.ps1` (kills supervisor before ports).
- Use `scripts/dev/restart_service.ps1 <service-name>` for surgical single-service restarts.
