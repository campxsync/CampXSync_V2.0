# ACD Wave E — Implementation Closure Report

**Date:** 2026-12-06  
**Branch:** `feature/java-backend-integration`  
**HEAD at report:** `89c0d36` (+ uncommitted Wave E changes; **no commit / no push**)  
**Decision:** **PARTIAL**  
**Production contact:** **None** — DEV only `azulbaxszsqxymqmlwfe` (`ap-south-1`)  
**Commit/push:** **Not performed**

Waves A–D remain **COMPLETE / PASS** (owner-approved Wave D 2026-12-06). Settled gates not reopened.

---

## A. Executive summary

### Actual implementation scope (mandatory slice)

- ACD-04 Batch: PostgreSQL batch-master list/create path (`acd.batches`) + `acd07.*` auth; college desk JWT gateway cutover + headed demo.
- ACD-05 Timetable: remove SSR `@/lib/db`; `/desk` bootstrap via Gateway; `acd09.*` / `acd05.*` auth; reject `adm09.*`; headed demo.
- ACD-06 Attendance: `acd08.*` auth on PG list/create/mark; college desk JWT gateway cutover + headed demo.
- G-R04-01: write inventory produced; **replacement desks E2E now PASS** (R05/R07/R08/R09/R10 + R08 batch create) — see `ACD_G_R04_01_IMPLEMENTATION_EVIDENCE_REPORT.md`; **no R04 write retirement** yet (Decision 6 / owner cutover approval pending).
- G-R04-02: CADM-09 bypass prevention on timetable write path (**PASS** code + unit evidence).

### Final result

**WAVE E PARTIAL (cutover held)** — ACD-04/05/06 desk demonstrations and authorization hardening **PASS**; G-R04-02 **PASS**; G-R04-01 **replacement E2E PASS**, cutover **held**.

### Remaining blockers / owner decisions

1. Owner cutover approval to retire R04 temporary write deviation (replacement E2E evidence is ready).
2. Optional FE department/program scope UX polish (RLS/Java already enforce).
3. Optional catalogue cleanup of COLLEGE_ADMIN `adm09.*` grants (not performed without approval).

---

## B. Story-level disposition (mandatory slice only)

| Story / item | Original status | Changes | Tests / demos | Evidence | Final |
|---|---|---|---|---|---|
| Batch desk headed | Screen-ready / 0 Demo-verified | Gateway JWT + testids | ACD-WAVE-E-BATCHES | `docs/demos/ACD-WAVE-E-BATCHES/` | Demo-verified |
| Batch master PG list | Maps / assignment-only PG | `PostgresBatchRepository.listByTenant` | GAuth01Batch + Live test gated | Java sources | Implemented |
| Timetable SSR `@/lib/db` | Architecture deviation | `/desk` + page `fetchFromGateway` | ACD-WAVE-E-TIMETABLE | demos + page.tsx | Demo-verified |
| Timetable `acd09`/`acd05` | Role-name matrix | PG requireSchedule*/Allocation* | GAuth01Timetable | unit PASS | Implemented |
| Attendance desk headed | Screen-ready | Gateway JWT + testids | ACD-WAVE-E-ATTENDANCE | demos | Demo-verified |
| Attendance `acd08` | Missing Java key checks | requireAttendanceView/Write | suite compile | repository | Implemented |
| G-R04-01 cutover | Open | Inventory only; no disable | ACD-WAVE-E-R04-VIEW | inventory MD | Held |
| G-R04-02 adm09 | Open | rejectAdm09Bypass | GAuth01Timetable | bypass MD | PASS |

Remaining CSV backlog rows outside this slice: **unchanged / out-of-slice** (not marked complete).

---

## C. Service closure

### ACD-04 Batch Management

| Area | Result |
|---|---|
| Permission family | `acd07.*` |
| Persistence | List/create master on `acd.batches`; assignments remain `PostgresBatchAssignmentRepository` |
| UI | `/college/batches` via `fetchFromGateway` |
| Demo | **PASS** |
| Notes | In-memory advanced split/merge/capacity maps retained for unit paths (G-MEM-01 role/temp deviation for writes) |

### ACD-05 Timetable Management

| Area | Result |
|---|---|
| Permission family | Schedule `acd09.*`; allocation `acd05.*` |
| Persistence | Existing PG entries/versions; new `/desk` bootstrap |
| UI | `/college/timetable` no longer imports `@/lib/db` |
| Demo | **PASS** |
| G-AUTH-02 | Schedule writes require `acd09` resource family; assessment/calendar not used for schedule |

### ACD-06 Attendance Management

| Area | Result |
|---|---|
| Permission family | `acd08.*` |
| Persistence | Existing PG sessions/records + Java auth gates |
| UI | `/college/attendance` via `fetchFromGateway` |
| Demo | **PASS** |

---

## D. Gate register

| Gate | Wave E status |
|---|---|
| G-AUTH-01 | **PASS** (acd07/acd08/acd09/acd05 family checks on PG paths) |
| G-AUTH-02 | **PASS** for timetable schedule (`acd09`) vs allocation (`acd05`) |
| G-ID-01 | **PASS** (UUID identity; fail-closed missing X-User-Id on TT/ATT) |
| G-MEM-01 | **PASS** where in-memory remains (batch unit paths; auth/temp deviation documented) |
| G-TEST-01 | **PASS** scoped unit + headed demos |
| G-R04-01 | **OPEN / HELD** — inventory complete; cutover not authorized |
| G-R04-02 | **PASS** |
| G-RAM-01 | Not expanded further; stack start observed free RAM dip after launch (supervisor already expanded in Wave D) |

Wave A–D closed gates unchanged.

---

## E. R04 inventory and cutover

See `docs/reports/ACD_WAVE_E_R04_WRITE_INVENTORY.md`.

- Inventoried R04 write/view paths for Batch, Timetable, Attendance.
- Replacement write desks: Faculty attendance/timetable exist (partial); Principal/Dean/HOD/Registrar academic write desks **OWNER-OPEN**.
- **Retired write paths:** none.
- **Owner cutover approval:** pending.

---

## F. Evidence

### Headed Playwright

| Demo | Path | Result |
|---|---|---|
| Batches | `docs/demos/ACD-WAVE-E-BATCHES/` | PASS (5/5) |
| Timetable | `docs/demos/ACD-WAVE-E-TIMETABLE/` | PASS (3/3) |
| Attendance | `docs/demos/ACD-WAVE-E-ATTENDANCE/` | PASS (3/3) |
| R04 view | `docs/demos/ACD-WAVE-E-R04-VIEW/` | PASS (4/4) |

### Tests

```text
mvn test -pl services/academic-services/batch-management-service -Dtest=GAuth01BatchPermissionFamilyTest,BatchServiceTest
→ EXIT 0

mvn test -pl services/academic-services/timetable-management-service -Dtest=GAuth01TimetablePermissionFamilyTest
→ EXIT 0

cd frontend; npx tsc --noEmit
→ 0 errors
```

### Database

- Verified MCP project `CampXSync-Architecture-Dev` / `azulbaxszsqxymqmlwfe`.
- Seed batch `BATCH-2026-A` present; timetable/version seed present.
- **No DDL / migrations applied.**
- Production `ekspahbsbwdpraaqfqui` not contacted.

### Authorization / bypass

- `docs/reports/ACD_WAVE_E_G_R04_02_CADM09_BYPASS.md`

### Stitch

- Existing academic_operations packs reused; no new Stitch project required for Wave E desk proofs.

---

## G. Repository state

| Item | Value |
|---|---|
| Branch | `feature/java-backend-integration` |
| Baseline HEAD | `89c0d36` |
| Changed (Wave E primary) | Batch/Timetable/Attendance Java auth+repos; college pages/BFFs; demos; reports |
| Unrelated dirty/untracked | **Preserved** |
| DEV migrations | None |
| Production access | None |

---

## H. Final closure classification

**PARTIAL**

Independently achievable ACD-04/05/06 desk implementation, authorization hardening, G-R04-02 bypass prevention, and headed demonstrations are complete. G-R04-01 replacement-desk E2E and R04 write-path retirement remain open under Decision 6 pending owner cutover approval.

### Residual hardening (same day, post-demo explorers)

- AttendanceController / TimetableController: empty `X-User-Role` → **401** (no ACADEMIC_ADMIN elevation).
- Attendance cumulative report: Java `generateStudentReport` + Gateway `/report`; BFF `/api/college/attendance/report` uses `fetchFromGateway` (**no `@/lib/db`**). Subject filter via `acd.timetable_entries.subject_id`.
- R04 inventory enriched with report + assign-batch rows.

**Do not claim COMPLETE / PASS** until G-R04-01 cutover criteria are met and owner-authorized.
