# Academic Modules (ACD-01–ACD-10) — Post–STEP 0 Implementation Trail

**Prepared:** 2026-12-06  
**Branch:** `feature/java-backend-integration`  
**Baseline (read-only):** Cursor Prompt 1 of 2 — ACD-01 to ACD-10 completion plan (STEP 0) → `docs/reports/ACD_BUILD_PLAN.md` (2026-12-05)  
**Published code:** `7d65aed0` (+ docs stamp `56a3ae8a`) on `origin/feature/java-backend-integration`  
**DEV only:** Supabase `azulbaxszsqxymqmlwfe`

This report answers: **what was actually built and verified after the STEP 0 READ-ONLY plan**, in chronological order.

---

## 1. Starting point (STEP 0)

STEP 0 produced an evidence-based **build plan** only — no product implementation. It established:

| Item | Outcome at STEP 0 |
|---|---|
| Module inventory ACD-01…10 | Persistence + screen gaps estimated |
| Wave order A→E | Owner-confirmable sequencing |
| Owner Decisions V1.1 | Design crosswalk (repo ≠ matrix numbering) |
| Implementation gates | G-AUTH-01/02, G-ID-01, G-XW-01, G-CRS-*, G-R04-01, G-RAM-01, etc. |
| Explicit non-goal | Do not confuse CADM-05/06 with ACD-08/10 |

---

## 2. Executive scorecard (after all waves)

| Module | Wave | Persistence (DEV PG) | College screen | Headed demo | Owner status |
|---|---|---|---|---|---|
| ACD-01 Course | A | Satellites + offerings PG | `/college/courses` | PASS | Wave A COMPLETE |
| ACD-03 Subject | A | Versions/prereqs/equiv PG | `/college/subjects` | PASS | Wave A COMPLETE |
| ACD-02 Curriculum | B | `acd.curricula*` PG | `/college/curricula` | PASS | Wave B COMPLETE |
| ACD-09 Assessment | B | `assessment_*` PG | `/college/assessments` | PASS | Wave B COMPLETE |
| ACD-07 Academic Calendar | C | `core.calendars*` + `acd.calendar_terms` | `/college/academic-calendar` | PASS | Wave C COMPLETE |
| ACD-08 Learning Resources | C | `lms.resources` + `lms07.*` | `/college/learning-resources` | PASS | Wave C COMPLETE |
| ACD-10 Analytics | D | Dashboard PG reads; export fail-closed | `/college/academic-analytics` | PASS | Wave D APPROVED |
| ACD-04 Batch | E + G-R04-01 | Master list/create PG + assignments | `/college/batches` (+ create UI) | PASS | Replacement APPROVED; R04 cutover **held** |
| ACD-05 Timetable | E + G-R04-01 | Desk via Gateway `/desk` (no SSR `@/lib/db`) | `/college/timetable` | PASS | Same |
| ACD-06 Attendance | E + G-R04-01 | Sessions/records via Gateway | `/college/attendance` + faculty desk | PASS | Same |

**Still held (Decision 6):** retire temporary R04 academic **write** paths — needs explicit `APPROVED ACD-G-R04-01 CUTOVER`.

---

## 3. Chronological delivery

### Phase 0+ — Design alignment & personas (around STEP 0)

- Owner Decisions V1.1 documented in crosswalk / gates (`ACD_RBAC_CROSSWALK_VERIFICATION.md`, `ACD_RBAC_IMPLEMENTATION_GATES.md`).
- DEV demo personas seeded/linked; later extended with Dean (R07) and Program Coordinator (R09).

### Wave A — Course + Subject (COMPLETE / PASS)

**Evidence:** `docs/reports/ACD_WAVE_A_IMPLEMENTATION_CLOSURE_REPORT.md`

- Course satellites (versions, prereqs, catalog projection, metadata policies/docs, `course_offerings`).
- Subject versions / prerequisites / equivalencies on PostgreSQL.
- College desks `/college/courses`, `/college/subjects` with headed demos.
- Auth gates G-AUTH-01/02 (course family), G-ID-01, G-XW-01, G-CRS-01/02.

### Wave B — Curriculum + Assessment (COMPLETE / PASS)

**Evidence:** `docs/reports/ACD_WAVE_B_IMPLEMENTATION_CLOSURE_REPORT.md`

- Curriculum: `PostgresCurriculumRepository` on `acd.curricula*`; desk `/college/curricula`.
- Assessment: `PostgresAssessmentRepository` on `assessment_*`; desk `/college/assessments`.
- G-AUTH-02 for curriculum/assessment families.
- Maven suites + live PG + headed demos PASS.
- Deferred: rubrics/CO-PO tables; some assessment status CHECKs.

### Wave C — Academic Calendar + Learning Resources (COMPLETE / PASS)

**Evidence:** `docs/reports/ACD_WAVE_C_IMPLEMENTATION_CLOSURE_REPORT.md`

- Calendar: wire `core.calendars*` + `acd.calendar_terms`; G-CAL-01 `acd01`/`acd09` split; `/college/academic-calendar`.
- Learning Resources: `lms.resources` + `lms07.*` (not CADM-05); `/college/learning-resources`.
- DEV COLLEGE_ADMIN grants for create paths; JWT Bearer fix for ACD BFFs (401 root cause).
- Headed demos PASS with live DB read-back.

### Wave D — Analytics + stack capacity (COMPLETE / PASS; owner-approved)

**Evidence:** `docs/reports/ACD_WAVE_D_IMPLEMENTATION_CLOSURE_REPORT.md`, `ACD_WAVE_D_G_RAM_01_CAPACITY.md`

- ACD-10 college desk `/college/academic-analytics`; `acd10.view` on PG dashboards.
- G-EXP-01 export fail-closed.
- G-RAM-01: supervisor expansion for Curriculum/Calendar/LR/Assessment ports (`8084/8089/8090/8091`); capacity verified.
- Owner: `APPROVED ACD-WAVE-D`.

### Wave E — Batch / Timetable / Attendance desks + auth (PARTIAL → cutover held)

**Evidence:** `docs/reports/ACD_WAVE_E_IMPLEMENTATION_CLOSURE_REPORT.md`

- Batch master PostgreSQL list/create path (`acd.batches`) + `acd07.*`.
- Timetable SSR off `@/lib/db` → Gateway `/desk`; `acd09.*` / `acd05.*`; reject `adm09.*` (**G-R04-02 PASS**).
- Attendance `acd08.*` on PG paths; college + faculty desks via Gateway.
- Headed demos: `ACD-WAVE-E-BATCHES` / `TIMETABLE` / `ATTENDANCE` / `R04-VIEW` PASS.
- **G-R04-01 cutover not done** (Decision 6).

### G-R04-01 — Replacement desks continuation (OWNER-APPROVED)

**Evidence:** `docs/reports/ACD_G_R04_01_IMPLEMENTATION_EVIDENCE_REPORT.md`

| Role | What was delivered | Demo |
|---|---|---|
| R05 Principal | College ACD desks (batch/students/timetable/attendance) | `ACD-G-R04-01-R05-TIMETABLE` PASS |
| R07 Dean | Distinct academic-admin nav/middleware (not faculty-fold) | `ACD-G-R04-01-R07-DEAN` PASS |
| R08 HOD | Department ACD desks; attendance RV; **batch create UI→PG** | `R08-BATCHES` + `R08-BATCH-CREATE` PASS |
| R09 Program Coordinator | Persona seed + FE + gateway identity recognition | `ACD-G-R04-01-R09-COORDINATOR` PASS |
| R10 Faculty | Faculty attendance (write.own) | `ACD-G-R04-01-R10-ATTENDANCE` PASS |
| R04 | View paths retained; writes **not** retired | `ACD-WAVE-E-R04-VIEW` PASS |

**502 / reliability fixes in this pass:**

1. Gateway did not recognize `PROGRAM_COORDINATOR` → identity fail-closed for R09.  
2. Local upstream read timeout raised/configurable (default 30s) to stop spurious gateway timeouts under load.  
3. HOD batch create 422: fixture program department aligned to HOD `acd02`/`acd07` department scope.  
4. Create UI surfaces nested RFC7807 `error.detail`.

**Owner:** `APPROVED ACD-G-R04-01` (2026-12-06). Commit/push performed on request. **Cutover still held.**

---

## 4. Architecture path enforced for new ACD work

```
Browser → Next.js desk/BFF → API Gateway (:8080, JWT + HMAC) → Java ACD service → DEV PostgreSQL (RLS) → optional intelligence outbox
```

- No new direct `@/lib/db` on ACD transactional desks (Wave E timetable cut over).  
- Permission families per V1.1 crosswalk (`acd03`/`acd04`/`acd07`/`acd08`/`acd09`/`acd05`/`acd01`/`lms07`/`acd10`).  
- Temporary Decision-6: R04 may still write until cutover authorization.

---

## 5. Evidence index (primary)

| Artifact | Path |
|---|---|
| STEP 0 plan | `docs/reports/ACD_BUILD_PLAN.md` |
| Wave A closure | `docs/reports/ACD_WAVE_A_IMPLEMENTATION_CLOSURE_REPORT.md` |
| Wave B closure | `docs/reports/ACD_WAVE_B_IMPLEMENTATION_CLOSURE_REPORT.md` |
| Wave C closure | `docs/reports/ACD_WAVE_C_IMPLEMENTATION_CLOSURE_REPORT.md` |
| Wave D closure | `docs/reports/ACD_WAVE_D_IMPLEMENTATION_CLOSURE_REPORT.md` |
| Wave E closure | `docs/reports/ACD_WAVE_E_IMPLEMENTATION_CLOSURE_REPORT.md` |
| G-R04-01 evidence | `docs/reports/ACD_G_R04_01_IMPLEMENTATION_EVIDENCE_REPORT.md` |
| R04 write inventory | `docs/reports/ACD_WAVE_E_R04_WRITE_INVENTORY.md` |
| G-R04-02 adm09 | `docs/reports/ACD_WAVE_E_G_R04_02_CADM09_BYPASS.md` |
| Headed demos | `docs/demos/ACD-WAVE-*`, `docs/demos/ACD-G-R04-01-*` |
| Progress ledger | `docs/project-control/PROGRESS.md` |
| Next task | `docs/prompts/NEXT_TASK.md` |

---

## 6. What remains after this trail

1. **Explicit R04 write cutover** (`APPROVED ACD-G-R04-01 CUTOVER`) — disable temporary R04 academic writes; prove R04 view-only.  
2. Optional polish: FE department/program scope filters (RLS already enforces); college-admin `:8082` in stack for live program catalogue.  
3. Deferred advanced stories (Kafka, rubrics/CO-PO tables, full analytics fact persistence, etc.) — out of mandatory wave slice.  
4. Unrelated local dirty trees (CADM evidence/design) were **not** part of the ACD publish commit.

---

## 7. One-line verdict

**After STEP 0’s read-only plan, Waves A–D completed and were approved; Wave E delivered live Batch/Timetable/Attendance desks with auth hardening; G-R04-01 replacement desks for R05/R07/R08/R09/R10 passed E2E and were owner-approved and pushed — with R04 write cutover still the sole Decision-6 hold.**
