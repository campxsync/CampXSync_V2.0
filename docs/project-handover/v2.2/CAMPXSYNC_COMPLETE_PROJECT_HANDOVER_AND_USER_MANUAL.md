# CampXSync Project Handover & User / Operator Manual (V2.2)

- **Version & Date:** `V2.2` · `2026-12-10`
- **Branch:** `feature/java-backend-integration` @ `17840b87`
- **Target Environment:** DEV Supabase `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`)

---

## 1. Local Stack Startup & Port Map

Start the full DEV stack via supervisor:
```powershell
powershell -ExecutionPolicy Bypass -File scripts/dev/start_stack.ps1
```
Stop the stack safely (kills supervisor before ports):
```powershell
powershell -ExecutionPolicy Bypass -File scripts/dev/stop_stack.ps1
```
Restart a single service:
```powershell
powershell -ExecutionPolicy Bypass -File scripts/dev/restart_service.ps1 hrm-04-performance-service
```

### HRMS & Core Port Map
| Service | Port | Gateway Prefix | Health Endpoint |
|---|---:|---|---|
| **Next.js Frontend** | `3000` | `/` | `http://localhost:3000/login` |
| **API Gateway** | `8080` | `/api/v1/*` | `http://localhost:8080/actuator/health` |
| **HRM-01 Employee Information** | `8115` | `/api/v1/hrm/01/*` | `http://localhost:8115/health` |
| **HRM-02 Leave Management** | `8116` | `/api/v1/hrm/02/*` | `http://localhost:8116/health` |
| **HRM-03 Attendance Management** | `8117` | `/api/v1/hrm/03/*` | `http://localhost:8117/health` |
| **HRM-04 Performance Management** | `8118` | `/api/v1/hrm/04/*` | `http://localhost:8118/health` |

---

## 2. Middleware Allowlists (`frontend/src/middleware.ts`)

All HRMS route allowlists default to `""` (fail-closed deny-all) in `middleware.ts`. Non-production DEV overrides are set in `scripts/dev/start_stack.ps1`:
- **`CAMPX_HRM01_ALLOWLIST`:** `R17,R18,R05,R08,R04,R28,...` (`/college/hrm`)
- **`CAMPX_HRM02_ALLOWLIST`:** `R17,R18,R05,R08,R04,R10,R28,...` (`/college/leave`, `/faculty/leave`)
- **`CAMPX_HRM03_ALLOWLIST`:** `R17,R18,R05,R08,R04,R10,R07,R09,R31,R28,...` (`/college/attendance-hr`, `/faculty/attendance-hr`; `Auditor (R28)` denied on `/college/attendance-hr`)
- **`CAMPX_HRM04_ALLOWLIST`:** `R17,R18,R05,R08,R10,R07,R09,R31,R28,...` (`/college/performance`, `/faculty/performance`; **`College Admin (R04)` strictly excluded per `D-RBAC-M12`**)

---

## 3. DEV Personas & Credentials

- Real Supabase DEV personas are configured in `.env.audit` (referenced by variable name only: `COLLEGE_ADMIN_EMAIL`, `PRINCIPAL_EMAIL`, `HOD_EMAIL`, `FACULTY_EMAIL`, `AUDITOR_EMAIL`, `DEAN_EMAIL`, `COORDINATOR_EMAIL`, `REGISTRAR_PILOT_EMAIL`).
- Synthetic HRMS DEV personas in `hrm.employees`: `SYNTH-HRM01-R17` (`HR Manager (R17)`), `SYNTH-HRM01-R18` (`HR Officer (R18)`), `SYNTH-HOD-R08` (`Head of Department (R08)`), `FAC-H1-001` (`Faculty (R10)`).

---

## 4. Role-by-Role Operational Workflows (`HRM-01`–`HRM-04`)

| Role | `HRM-01` Employee Info | `HRM-02` Leave | `HRM-03` Attendance | `HRM-04` Performance |
|---|---|---|---|---|
| **HR Manager (`R17`)** | Full employee master, assignments, status transitions, `R18->R17` SoD approvals (`/college/hrm`) | Configure leave types/policies, allocate entitlements, record `Principal (R05)` external approval (`/college/leave`) | Configure shifts/schedules/policies, finalize period locks, admin adjustments (`/college/attendance-hr`) | Create cycles, calibrate bell-curve (`P4`), initiate post-lock overrides, record `R05` external approval (`/college/performance`) |
| **HR Officer (`R18`)** | Operational employee intake & profile updates (`/college/hrm`) | Operational leave intake, on-behalf entry, calendar setup (`/college/leave`) | Operational attendance processing & shift assignment (`/college/attendance-hr`) | Enroll participants, track PIP milestones (`/college/performance`) |
| **Principal (`R05`)** | Scoped T1/T2 read-only directory (`/college/hrm`) | Approve `HOD`/`R17`/`R18`/unassigned leaves, recall (`/college/leave`) | Approve `HOD`/`R17`/`R18`/unassigned regularizations (`/college/attendance-hr`) | Rate `HOD`/`R17`/`R18`/unassigned, final institutional sign-off (`FINALIZED`), re-approve post-lock overrides (`/college/performance`) |
| **Head of Department (`R08`)** | Own-department read-only roster (`/college/hrm`) | Approve/reject/return own-department leaves, create delegations (`/college/leave`) | Approve/reject/return own-department regularizations (`/college/attendance-hr`) | Approve own-department KRAs (100%), rate own-department staff/faculty (`/college/performance`) |
| **Faculty (`R10`) & Employee-Linked Roles** | Own self-service profile (`/faculty/profile`) | Apply, cancel, curtail, withdraw own leave (`/faculty/leave`) | Check-in/out punch & submit regularizations (`/faculty/attendance-hr`) | Propose KRAs (100%, no OKRs), submit self-appraisal, acknowledge/appeal scorecard (`/faculty/performance`) |
| **College Admin (`R04`)** | Scoped T1/T2 directory read-only (`/college/hrm`, `/college/faculty`) | Read-only leave register, medical reasons stripped (`/college/leave`) | Read-only summaries (`/college/attendance-hr`) + own-record `/faculty/attendance-hr` | **Explicitly Denied (`—`)** across UI, BFF, API, and RLS (`D-RBAC-M12`, `HRM04-OD-11`) |
| **Auditor (`R28`)** | Audit read-only (`/college/hrm`) | Read-only leave ledger (`/college/leave`) | Shared Audit (`audit.events`) only; raw punch endpoints/UI denied; own `/faculty/attendance-hr` | Read-only Shared Audit Trail tab (`/college/performance`); zero `P4` raw narratives or 360 identities |
