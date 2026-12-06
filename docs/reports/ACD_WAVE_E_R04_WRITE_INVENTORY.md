# ACD Wave E / G-R04-01 — R04 Write Inventory (complete)

**Date:** 2026-12-06 (G-R04-01 completion + cutover readiness pass)  
**DEV project:** `azulbaxszsqxymqmlwfe`  
**Branch / start commit:** `feature/java-backend-integration` @ `56a3ae8a51c4c2285c53d1cf39622c260cd846b9`  
**Owner Decisions V1.1:** responsibility boundaries — R05 (Principal) / R07 (Dean) academic administration; R08 (HOD, Head of Department) department ops; R09 (Program Coordinator) assigned-program ops; R10 (Faculty) assigned academic ops. **Not** automatic grants; every catalogue-gated mutation still requires `iam.has_permission`.  
**Decision 6:** **RESOLVED in DEV** (2026-12-06 third-attempt Phase 2). R04 write retirement for acd07/acd08/acd09 **APPLIED**; Decision-6 temporary COLLEGE_ADMIN write deviation **retired** in live Java + BFF; R04 keeps VIEW. Waves A–C write access for R04 unchanged (known exception).

## Matrix letter key (ACD §11.1)

| Letter | Meaning |
|---|---|
| V | View |
| W | Write |
| M | Manage |
| A | Approve / administer planning |
| RV | Review / view (no capture write) |

## Operation inventory (post G-R04-01)

| Existing operation | UI path | BFF / API | Java permission check | Matrix replacement | Required keys | Replacement desk / proof | R04 still writes? | Cutover |
|---|---|---|---|---|---|---|---|---|
| Batch list/view | `/college/batches` | SSR → gateway `GET …/batches` | `requireBatchView` → `acd07.view*` | R04 V; R08 M; R09 M; R05/R07 | `acd07.view*` | **Ready** — demos `ACD-G-R04-01-R08-BATCHES`, `ACD-G-R04-01-R07-DEAN`, `ACD-G-R04-01-R09-COORDINATOR` | No (view) | N/A |
| Batch create/update | `/college/batches` create card | `POST /api/college/batches` → gateway | `requireBatchWrite` → `acd07.write\|manage\|write.own` (Decision-6 **retired**) | R08 M / R09 M / R05/R07 | `acd07.write\|manage\|write.own` | Headed `ACD-G-R04-01-R08-BATCH-CREATE` PASS; BFF without `college_admin` | **No** (403) | **Applied** |
| Student assign-batch | `/college/students` | `POST /api/college/students/assign-batch` | `requireBatchWrite` + allowlist (R04 dropped) | R08 M / R09 M / R05/R07 | `acd07.write\|manage\|write.own` | BFF `canWriteBatchAssignments`; F1/D7 R04 403 | **No** (403) | **Applied** |
| Student remove-from-batch | No college UI/BFF | Gateway `DELETE …/batches/{id}/students/{studentId}` | Allowlist + `requireBatchWrite` on prepared path; R04 dropped | Matrix: R08/R09 (+ R05/R07) | `acd07.write*` on prepared assign/remove | F1 R04 removal clean 403 | **No** (403) | **Applied** |
| Timetable desk view | `/college/timetable` | SSR desk bootstrap | `requireScheduleView` → `acd09.view*` | R04 V; R05 A; R08 M; R07/R09 | `acd09.view*` | **Ready** — R05/R07/R08/R09 demos | View | N/A |
| Timetable slot create | `/college/timetable` | `POST /api/college/timetable/entries` | `requireScheduleWrite` → `acd09.write\|manage\|write.own` (Decision-6 **retired**; R04 acd09.write/manage grants removed) | R05 A / R08 M / R07 / R09 | `acd09.write\|manage\|write.own` | R05/R08 headed demos PASS (free day/time); D7 R04 403 | **No** (403) | **Applied** |
| Timetable root publish | No UI caller | `POST /api/college/timetable` | Relational `requireScheduleWrite`; legacy draft gated in prepared | R05 A / R08 M / R07 | `acd09.write\|manage` | BFF platform-only; D7 R04 403 | **No** (403) | **Applied** |
| Attendance session view | `/college/attendance` | sessions GET | `acd08.view*` | R04 V; R08 RV; R09/R10 W | `acd08.view*` | Ready — R07/R08/R09 demos | View | N/A |
| Attendance create/mark/submit | `/faculty/attendance` + college BFFs | sessions/records POST | `requireAttendanceWrite` → `acd08.write\|manage\|write.own` (Decision-6 **retired**) | R10 W; R09 W; R05/R07 | `acd08.write*` | R10 demo PASS; F1/D7 R04 clean 403 | **No** (403) | **Applied** |
| Attendance correction | `/college/attendance` | `POST /api/college/attendance/corrections` | `requireAttendanceWrite` | R09/R10/R05/R07; **not R08** (RV) | `acd08.write*` | R10/R05/R09 in-run corrections PASS; R04 403 | **No** (403) | **Applied** |
| Attendance report | `/college/attendance` tab | `GET …/report` | view family | V / RV | `acd08.view*` | Ready | No write | N/A |

## DEV catalogue grants (role_permissions, distinct) — confirmed 2026-12-06 post-rollback

| Role | acd07 (batches) | acd08 (attendance) | acd09 (timetable) | acd05 (faculty alloc / related) |
|---|---|---|---|---|
| COLLEGE_ADMIN (R04 College Admin) | view/review only (127 tenants) | view only (127) | view / view.all only (127) — **write+manage removed** | view/review (127) |
| PRINCIPAL (R05) | write+manage+view | write+manage+view | write+manage+view (+approve) | (unchanged; not re-listed here) |
| DEAN (R07) | write+manage+view | write+manage+view | write+manage+view (+approve) | — |
| HOD (R08) | write+manage+view | **view/review only** (no write) | write+manage+view | — |
| FACULTY (R10) | view + write.own | view + write.own | view + write.own | — |
| PROGRAM_COORDINATOR (R09) | write+manage+view | write+view | write+view | — |

## Gaps remaining (honest)

| Gap | Why blocked / open |
|---|---|
| R08 HOD timetable **slot create** E2E | Headed demo FAIL: schedule control visible but form disabled (missing version/subjects/faculty options) — `docs/demos/ACD-G-R04-01-R08-TIMETABLE-SLOT/DEMO.md` |
| Student remove-from-batch catalogue gate | Java uses role allowlist; does not call `requireBatchWrite` / `iam.has_permission` |
| Timetable root UI workflow | No college UI; roots appear via seed/desk bootstrap; BFF POST still R04/platform-only |
| Legacy `createDraft` timetable path | In-memory draft create has no `acd09` catalogue check (controller branch without `collegeId`+`termId`) |
| Department/program scope in UI | FE does not filter by HOD department; rely on Java/RLS |
| R04 write retirement | G1 PASS; 2nd apply rolled back (fixture); 3rd attempt H1=(a) + H2 fixed + H3 A PASS; **STOPPED** — H3 D R05/R08 timetable slot headed **PRODUCT DEFECT** (gateway create fail). Phase 2 not applied |

## Notes

- Temporary COLLEGE_ADMIN (R04) write deviation remains **active in DEV** after this pass (restored from `scripts/dev/acd_g_r04_01_cutover/pre/`).
- G-R04-02 unchanged: `adm09.*` must never authorize timetable writes (`UserSecurityContext.rejectAdm09Bypass`, unit test `GAuth01TimetablePermissionFamilyTest`).
- Wave A–C desks (courses, subjects, curricula, assessments, academic calendar, learning resources, analytics) are **out of scope** for R04 write retirement.

---

## Cutover readiness (ACD-G-R04-01 prepare + rehearse — DO NOT cut over)

**Pass type:** Prepare + DEV rehearse + restore.  
**Cutover approval:** NOT issued. DEV left in pre-cutover state.  
**No commit / push / stash / reset / clean.**

### Start state (recorded)

| Item | Value |
|---|---|
| Branch | `feature/java-backend-integration` |
| Commit | `56a3ae8a51c4c2285c53d1cf39622c260cd846b9` |
| Working tree | Large pre-existing dirty set preserved (paths only; see `git status` at pass start). New uncommitted artifacts under `database/migrations/20261206090000_*`, `scripts/dev/acd_g_r04_01_cutover/`, demo dirs, and this report. |

### Write-path matrix detail (acd07 / acd08 / acd09 only)

| Operation | Who replaces R04 | Java key / check (evidence) | BFF permits replacement? | Passing proof |
|---|---|---|---|---|
| Batch create | R08 HOD / R09 / R05 / R07 | `requireBatchWrite` → `acd07.write\|manage\|write.own` — `BatchUserSecurityContext` L133–143 (`…/batch/security/UserSecurityContext.java`) | Yes — `canWriteBatchMaster` includes hod/dean/principal/coordinator (`role-policy.ts` L104–113); route `frontend/src/app/api/college/batches/route.ts` | **CONFIRMED** `docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/DEMO.md` PASS |
| Batch update | same | same `requireBatchWrite` | same helpers | API ready; no separate headed update demo this pass |
| Student assign | R08 / R09 / R05 / R07 | `requireBatchWrite` on assign repo path | Yes — `canWriteBatchAssignments` → `canWriteBatchMaster` | BFF gate CONFIRMED; assign UI previously opened for R05/R08 |
| Student remove | Matrix R08/R09 (+ allowlist R05/R07) | **NOT** `requireBatchWrite`. Allowlist in `BatchDomainService.removeRelationalAssignment` L1747–1758 + `BatchController` L547. Repo `PostgresBatchAssignmentRepository.removeAssignment` L262+ has **no** permission call | **No college DELETE BFF** | **DECISION NEEDED** (D4) |
| Timetable slot | R05 / R08 / R07 / R09 | `requireScheduleWrite` → `acd09.write\|manage\|write.own` — timetable `UserSecurityContext` L128–140 | Yes — `canWriteTimetableSlots` (`role-policy.ts` L93–101); entries route L97 | R05 control visible PASS; **R08 create FAIL** (D5) |
| Timetable root | R05 / R07 / R08 (matrix) | Relational `saveTimetable` → `requireScheduleWrite` (`PostgresTimetableRepository` ~L79). Legacy `createDraft` **no** key check | **No** — BFF POST only `college_admin`/`platform_admin` (`timetable/route.ts` L80–92). **Not enabled** this pass (D3) | D3 outcome: keep denied for replacements |
| Attendance create/mark/submit | R10 / R09 / R05 / R07 | `requireAttendanceWrite` → `acd08.write\|manage\|write.own` | Yes for those roles; **not** hod — `canWriteAttendanceCapture` | `ACD-G-R04-01-R10-ATTENDANCE` PASS |
| Attendance correction | R09 / R10 / R05 / R07 (not R08) | same `requireAttendanceWrite` | same; HOD denied | Partial; R04 temp until cutover |

---

### Step 2 — D3: Timetable root publish

**Findings**

| Item | Label | Evidence | Status |
|---|---|---|---|
| (a) Java permission on relational root create | `requireScheduleWrite` checks `acd09.write\|manage\|write.own` | `timetable/security/UserSecurityContext.java` L128–140; called from `PostgresTimetableRepository.saveTimetable` | **CONFIRMED** |
| (b) Catalogue keys | R05/R07/R08 hold `acd09.write` + `acd09.manage` (127 tenants); R09 holds `acd09.write` (not manage) | DEV `iam.role_permissions` query 2026-12-06 | **CONFIRMED** |
| (c) How roots exist today | Desk bootstrap / seed; no college UI POST. Controller: if body has `collegeId`+`termId` → relational create; else legacy `createDraft` (in-memory, validation only) | `TimetableController.java` L252–264; `TimetableDomainService.createDraft` L205+ | **CONFIRMED** |
| BFF gate | `POST /api/college/timetable` allows only `college_admin` / `platform_admin` | `frontend/src/app/api/college/timetable/route.ts` L80–92 | **CONFIRMED** |
| Replacement enablement | Not applied — no UI workflow; enabling BFF alone would expose root create without a product path; legacy draft path lacks catalogue gate | — | **CONFIRMED** no change |

**What changed:** Nothing (BFF left denied for R05/R07/R08).  

**Tests:** D7 rehearsal — `principal`/`dean`/`hod` POST root → HTTP 403 each.  

**Outcome:** **DONE** — root remains unavailable to replacement roles; report why: no real UI root workflow; keep endpoint as-is.

---

### Step 3 — D4: Student removal from batch

**Findings**

| Role | In Java DELETE allowlist? | Holds `acd07.write`/`manage` in catalogue? | Uses Decision-6 R04 write deviation? |
|---|---|---|---|
| R05 PRINCIPAL | Yes (`BatchController` L547; `removeRelationalAssignment` L1749–1756) | Yes | N/A |
| R07 DEAN | Yes | Yes | N/A |
| R08 HOD | Yes | Yes | N/A |
| R09 PROGRAM_COORDINATOR | Yes | Yes | N/A |
| R04 COLLEGE_ADMIN | Yes (allowlist) | **No** write keys on acd07 (view only) | **No** — removal path never calls `requireBatchWrite`; R04 is authorized by **role string allowlist only** |

**What changed:** No new grants (per instruction).  

**Tests:** Code inspection only (no DELETE college BFF to exercise).  

**Outcome:** **DECISION NEEDED**  
- **Decision:** Should student removal be gated by `requireBatchWrite` / `acd07.write|manage` (like assign), and should R04 be removed from the allowlist at cutover?  
- **Options:** (1) Add `requireBatchWrite` inside `removeAssignment` / domain remove and drop R04 from allowlist at cutover; (2) Keep allowlist-only and document R04 removal as a separate BFF/gateway gate; (3) Defer removal endpoint until a college UI/BFF exists.

---

### Step 4 — D5: Evidence gaps

| Demo | Result | Evidence path |
|---|---|---|
| R08 HOD timetable **slot create** (new) | **FAIL** — schedule control visible; open form FAIL (control disabled / empty version-subject-faculty options) | `docs/demos/ACD-G-R04-01-R08-TIMETABLE-SLOT/DEMO.md` (+ `demo.webm`, screenshots) |
| R07 Dean desks | **PASS** (reconfirm this pass) | `docs/demos/ACD-G-R04-01-R07-DEAN/DEMO.md` |
| R09 Program Coordinator desks | **PASS** | `docs/demos/ACD-G-R04-01-R09-COORDINATOR/DEMO.md` |
| R08 batch create → PostgreSQL | **PASS** | `docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/DEMO.md` |

**What changed:** New demo story `docs/stories/ACD-G-R04-01-R08-TIMETABLE-SLOT.demo.json` + demo artifacts.  

**Outcome:** **DONE** with honest FAIL on R08 slot create (carry-over).

---

### Step 5 — D2 + D6: Prepare cutover + rollback (unapplied at end)

#### 5a Snapshot (pre-cutover)

| Artifact | Path |
|---|---|
| Grant snapshot (documentation + verify query) | `database/migrations/20261206090000_snapshot__acd_g_r04_01_r04_grants.sql` |
| Pre Java/BFF copies | `scripts/dev/acd_g_r04_01_cutover/pre/{Batch,Attendance,Timetable}UserSecurityContext.java`, `pre/role-policy.ts` |
| Decision-6 deviation (pre) | `requireBatchWrite` / `requireAttendanceWrite` / `requireScheduleWrite` (+ faculty alloc) early-return when role is `COLLEGE_ADMIN` and write keys absent — see `pre/` copies |

**CONFIRMED** post-rollback catalogue matches snapshot: R04 `acd09.write`/`manage` = 1 tenant row each; acd07/acd08 view-only.

#### 5b Prepared cutover (uncommitted; **not applied** at end of pass)

| Artifact | Path / change |
|---|---|
| SQL retire R04 acd09 write/manage (keep view) | `database/migrations/20261206090000_acd_g_r04_01_cutover_r04_write_retire.sql` |
| SQL rollback | `database/migrations/20261206090000_rollback__acd_g_r04_01_cutover_r04_write_retire.sql` |
| Prepared Java (deviation retired) | `scripts/dev/acd_g_r04_01_cutover/prepared/*UserSecurityContext.java` |
| Prepared BFF | `scripts/dev/acd_g_r04_01_cutover/prepared/role-policy.ts` (no `college_admin` on write helpers) |
| Instructions | `scripts/dev/acd_g_r04_01_cutover/PREPARED_JAVA_BFF_PATCH.md` |
| Rehearsal harness | `scripts/dev/acd_g_r04_01_cutover/d7_rehearsal_checks.mjs` |

**Scope note:** SQL only removes R04 `acd09.write`/`manage`. acd07/acd08 R04 writes are retired by removing Java Decision-6 deviation + BFF write helpers (R04 already lacks acd07/acd08 write catalogue keys).

#### 5c Rollback design

Restores **only** snapshot: re-insert demo-tenant R04 `acd09.write`/`manage`; restore `pre/` Java + `role-policy.ts`. No new bypass.

**Outcome:** **DONE** (artifacts prepared; live tree restored to pre).

---

### Step 6 — D7: Rehearse in DEV, then restore

#### 6a Applied temporarily

1. Ran cutover SQL (deleted R04 `acd09.write`/`manage`).  
2. Applied prepared Java + `role-policy.ts` into live tree; rebuilt; restarted batch `:8086`, timetable `:8087`, attendance `:8088`.

#### 6b Checks (under temporary cutover)

Harness: `node scripts/dev/acd_g_r04_01_cutover/d7_rehearsal_checks.mjs` → **20/20 PASS** (BFF/API + desk reachability). Additional probe: relational root with `collegeId`+`termId` → HTTP 403 (permission path; message exercised G-R04-02 adm09 proof branch when acd09 write absent).  

G-R04-02 unit: `mvn test -pl services/academic-services/timetable-management-service -Dtest=GAuth01TimetablePermissionFamilyTest` → exit 0.

#### 6c Rollback executed

1. Applied rollback SQL → R04 `acd09.write`/`manage` restored (1 tenant each).  
2. Copied `pre/` → live Java + `role-policy.ts`.  
3. Rebuilt; killed 8086/8087/8088; supervisor respawned.  
4. Probe: R04 `POST /api/college/batches` and `POST …/timetable/entries` no longer return **403** (BFF write helpers restored; request reached Java — batch hit RLS with synthetic IDs → 500, proving gate open again).

#### 6d End state

DEV = pre-cutover (grants + Decision-6 deviation + BFF `college_admin` on write helpers). Prepared cutover remains in `scripts/dev/…/prepared/` and SQL files, **unapplied**.

**Outcome:** **DONE** (rehearsal + restore). D7 **did not pass in full** — see table.

---

### Final pass (E1–E6) — 2026-12-06

**Start state:** `feature/java-backend-integration` @ `56a3ae8a51c4c2285c53d1cf39622c260cd846b9`; dirty tree preserved (286 paths at start of this pass).  
**Cutover phrase:** NOT issued. DEV restored to pre-cutover after rehearsal.

#### E1 — Student removal = `requireBatchWrite` + drop R04 allowlist (prepared)

**Findings:** Live `removeRelationalAssignment` / `PostgresBatchAssignmentRepository.removeAssignment` previously used role allowlist only (**CONFIRMED** `BatchDomainService.java` ~L1746–1759; repo had no `requireBatchWrite`). Catalogue: R05/R07/R08/R09 hold `acd07.write`+`manage` (**CONFIRMED** DEV query).  

**What changed (prepared only):**  
- `prepared/PostgresBatchAssignmentRepository.java` — call `ctx.requireBatchWrite(conn)` inside remove transaction.  
- `prepared/BatchDomainService.java` + `prepared/BatchController.java` — remove `COLLEGE_ADMIN` from DELETE allowlist; keep R05/R07/R08/R09 (+ ACADEMIC_ADMIN/DEPARTMENT_HEAD/SUPER_ADMIN).  
- Prepared `BatchUserSecurityContext` already retires Decision-6 deviation.  

**Tests:** Under cutover rehearsal, gateway `DELETE …/students/{id}` for R04 → HTTP 403 (**CONFIRMED** E4).  

**Outcome:** **DONE**

#### E2 — Timetable root: replacements stay denied; R04 removed in prepared

**Findings:** BFF `POST /api/college/timetable` was `college_admin|platform_admin` (**CONFIRMED** `route.ts`). Legacy `createDraft` had no catalogue gate; baseline E4 R04 legacy draft → **HTTP 201** (**CONFIRMED** gap).  

**What changed (prepared):**  
- `prepared/timetable-route.ts` — only `platform_admin`.  
- `prepared/TimetableController.java` + `assertScheduleWrite` on repository/domain — legacy draft requires `requireScheduleWrite` (`acd09.write|manage|write.own`).  

**Tests:** Cutover E4 R04 relational root → 403; legacy draft → 403 (was 201 baseline). D7 R05/R07/R08 root BFF still 403.  

**Outcome:** **DONE**

#### E3 — R08 slot create cause + headed proofs

**Cause (CONFIRMED):**  
1. Desk bootstrap HTTP 500: Hikari missing `prepareThreshold=0` → PgBouncer `prepared statement S_N already exists` (`acd-05.err`; `DatabaseConnectionManager.java`).  
2. After that fix, desk 200 but empty dropdowns: HOD `role_assignments` had `college_id`+`department_id` together, so `iam.perm_colleges('acd09.view')` returned `{}` (requires `department_id IS NULL`); subjects were in another department than HOD scope.  

**Live fixes kept (not cutover):**  
- `timetable/.../DatabaseConnectionManager.java` — `prepareThreshold=0`, `cachePrepStmts=false`.  
- Entry POST response DTO (avoid Jackson `LocalTime` 500 after successful insert) — `TimetableController.java`.  
- Grid testids + success banner — `timetable-grid.tsx`.  
- DEV seed: second HOD assignment college-scoped (`department_id` null); subjects aligned to HOD department.  

**Demos:**  
- `docs/demos/ACD-G-R04-01-R08-TIMETABLE-SLOT/` — **PASS** (create + DB read-back).  
- `docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/` — **PASS** (create + DB read-back).  

**Outcome:** **DONE**

#### E4 — Direct gateway with R04 token (+ replacements)

**Baseline (pre-cutover):** R04 token accepted on all write paths; **legacy root draft HTTP 201** (**CONFIRMED** unexpected write).  

**Cutover:** synthetic IDs; no unexpected 200/201 for R04. Legacy draft → **403** (Java). Slot/root relational → 403. Removal → 403. Harness: `scripts/dev/acd_g_r04_01_cutover/e4_e5_gateway_checks.mjs`.  

**Tokens:** R04/R08/R10 acquired; R05/R07/R09 cookie JWT extract **MISSING** this pass (**UNVERIFIED** replacement gateway calls for those personas). R08 batch via gateway not 401/403 (422 validation).  

**Outcome:** **DONE** (with UNVERIFIED token gaps for R05/R07/R09)

#### E5 — Tenant / department scope (three targeted checks)

| Check | Result | Evidence |
|---|---|---|
| Batches other-tenant header (HOD + foreign `X-Tenant-Id`) | **PASS** (refused, not 201) | E4 harness HTTP 422 Java |
| Timetable out-of-scope IDs (HOD synthetic section/subject) | **PASS** (refused) | HTTP 500/4xx — not success |
| Attendance cross-tenant | **UNVERIFIED** | No dedicated attendance foreign-tenant probe this pass; rely on service JWT tenant + RLS |

**Code/RLS:** timetable/subject policies use `core.current_tenant_id()` + `iam.perm_colleges` / `perm_department_ids` (**CONFIRMED** `pg_policies`).  

**Outcome:** **DONE** with attendance cross-tenant **UNVERIFIED**

#### E6 — Rehearse, roll back, restore

1. Applied SQL + prepared Java/BFF; rebuilt; restarted 8086/8087/8088.  
2. Ran D7 harness **20/20 PASS**; E4/E5; G-R04-02 unit **PASS** (`GAuth01TimetablePermissionFamilyTest`); `BatchAssignmentRelationalTest` **error** = port bind vs live stack (environmental), not assertion fail.  
3. Rollback SQL + `pre/` restore; rebuild/restart; R04 batch BFF no longer 403 (500 on synthetic courseId); R04 root BFF legacy again **201**; grants match snapshot (`acd09.write/manage` = 1). Ports 8086/8087/8088/3000/8080 listening.  
4. Prepared cutover left unapplied.  

**Outcome:** **DONE**

---

### Cutover applied (owner phrase issued) — 2026-12-06 — **ROLLED BACK**

**Start state:** `feature/java-backend-integration` @ `56a3ae8a51c4c2285c53d1cf39622c260cd846b9`; dirty tree preserved (~294 paths).  
**Owner phrase:** `APPROVED ACD-G-R04-01 CUTOVER` — issued (scope: R04 writes on acd07/acd08/acd09 only, DEV).  
**Pre-apply snapshot:** **CONFIRMED** match to `20261206090000_snapshot__acd_g_r04_01_r04_grants.sql` (acd09.write/manage = 1; acd07/acd08 view*; Decision-6 active in live Java). Rollback SQL + `pre/` present.

#### What changed (then reverted)

| Change | Detail |
|---|---|
| SQL | Applied then rolled back `20261206090000_acd_g_r04_01_cutover_r04_write_retire.sql` |
| Prepared → live | All artifacts in `PREPARED_JAVA_BFF_PATCH.md` (then restored from `pre/`) |
| Tests | `BatchAssignmentRelationalTest.java` — success paths use **HOD (R08)** instead of COLLEGE_ADMIN; HTTP ports 18297/18298; kept after rollback (HOD still valid). R04-refusal assertions not left failing under Decision-6. |
| Permanent live kept | E3 `prepareThreshold`/entry DTO/testids/HOD seed; F1 audit `?::jsonb`, `DROPPED`, attendance submit/correction `requireAttendanceWrite` |

#### Checks A–F

| Check | Result | Evidence |
|---|---|---|
| **A** R10 create/mark/submit | **PASS** | Gateway 201/201/200; session `611ecef9-…` |
| **A** R10/R05/R09 corrections | **PASS** | HTTP 201 each (`acd08.write*`) |
| **A** headed R10 attendance | **PASS** | `docs/demos/ACD-G-R04-01-R10-ATTENDANCE/` |
| **B** R04 attendance create/mark/submit/correction | **PASS** | F1 clean **403** |
| **B** R04 assign / removal | **PASS** | F1 clean **403** |
| **B** R04 batch create (well-formed) | **FAIL** | HTTP **500** `prepared statement "S_37" does not exist` — **UNVERIFIED** permission (not clean 403); D7 BFF still 403 |
| **B** R04 timetable slot/root | **PASS** | D7/E4 **403** |
| **C** R04 VIEW + Wave A–C | **PASS** | D7 20/20 |
| **D** R07 attendance / R08 batch (BFF) / R05 removal | **PASS** / partial | R07 session 201; D7 R08 batch 201; R05 removal 200 once |
| **D** R05/R09 gateway batch + R08 assign | **FAIL** | HTTP 500 same pooler error on `:8086` |
| **E** d7 / e4_e5 | **PASS** | 20/20, 19/19 |
| **E** f1_closing cutover | **FAIL** | 17/24 — pooler errors |
| **F** G-R04-02 + BatchAssignmentRelationalTest | **PASS** | 3/3, 18/18 |
| Accepted: tenant-B attendance / F2 HOD scope | unchanged | UNVERIFIED / OPEN QUESTION |

**End decision:** **ROLLED BACK** (required E/F1 + D batch gateway positives failed). DEV restored to pre-cutover snapshot. Prepared cutover remains unapplied. No commit/push.

**Blocker for re-apply:** Batch Management (ACD-04) on `:8086` needs Supabase pooler `prepareThreshold=0` (same E3 fix already on timetable/attendance) — **carry-over**, not fixed this pass.

---

### Closing pass (F1) — 2026-12-06

**Start state:** `feature/java-backend-integration` @ `56a3ae8a51c4c2285c53d1cf39622c260cd846b9`; dirty tree preserved (~291 paths).  
**Cutover phrase:** NOT issued. Applied for rehearsal only; rolled back.  
**Evidence:** `docs/demos/ACD-G-R04-01-F1/`; harnesses under `scripts/dev/acd_g_r04_01_cutover/`.

#### F1.1 — Well-formed R04 refusals at the gateway

**Findings**

| Item | Label | Evidence | Status |
|---|---|---|---|
| Baseline R04 batch/attendance 2xx | R04 College Admin expected 2xx before cutover | Well-formed bodies; Java Decision-6 open then **RLS 500** — catalogue has **no** `acd07.write` / `acd08.write` for COLLEGE_ADMIN (only view*). Shape validity **CONFIRMED** via R08 batch 201 + R10/R05 attendance 201 | **CONFIRMED** gap: Decision-6 alone does not satisfy Postgres RLS |
| Cutover R04 batch create | clean permission refusal | Gateway → Java HTTP **403** `ACD4_FORBIDDEN` / `acd07.write` | **CONFIRMED** |
| Cutover R04 student assign | clean permission refusal | HTTP **403** allowlist + `requireBatchWrite` (F1 fix) | **CONFIRMED** |
| Cutover R04 attendance create/mark/submit/correction | clean permission refusal | HTTP **403** `ACD_ATTENDANCE_FORBIDDEN` / `acd08.write` (submit/correction needed F1 `requireAttendanceWrite` on those paths) | **CONFIRMED** |
| E5 batches foreign `X-Tenant-Id` | other-tenant header | Well-formed HOD create with Apex tenant header → **201 in JWT tenant A** (header ignored) | **CONFIRMED** JWT binding (not a cross-tenant write) |
| E5 timetable out-of-scope | synthetic section/subject | HTTP 500 `section_faculty` FK/scope — not success | **CONFIRMED** refused |

**What changed:** Harness `f1_closing_gateway_checks.mjs`; prepared+live assign allowlist drop R04; `requireBatchWrite` on assign; attendance `requireAttendanceWrite` on submit + correction; audit `?::jsonb`; removal status `DROPPED` (not `ENDED`).  

**Tests:** `f1_closing_gateway_checks.mjs` baseline + cutover.  

**Outcome:** **DONE**

#### F1.2 — Replacement positives at the gateway

**Findings:** Chunked `sb-*-auth-token.0/.1` cookies caused E4 MISSING tokens — fixed in harness extract (join chunks). Under cutover: R05 Principal batch **201** (`acd07.write|manage`); R07 Dean attendance session **201** (`acd08.write|manage`); R09 Program Coordinator batch **201**. Removal: R08 HOD **200**, R05 **200**, R04 **403** `ACD_FORBIDDEN` (allowlist) on batch `7b065bc7-662c-496a-81f2-05924c9b7e48`.  

**What changed:** `e4_e5_gateway_checks.mjs` + `f1_closing_gateway_checks.mjs` cookie extract only (no product auth changes).  

**Outcome:** **DONE**

#### F1.3 — Attendance cross-tenant probe

**Findings:** R10 Faculty JWT (tenant A `a0000000-0000-0000-0000-000000000001`) + foreign `X-Tenant-Id` Apex (`c33a407e-3bda-464e-9543-ca46a011aead`) on `POST …/attendance/sessions` → created row **tenant A** (header ignored) — **CONFIRMED** gateway/JWT tenant binding. Tenant-B-owned session probe: **UNVERIFIED / NOT FOUND** — `acd.attendance_sessions` count for non-demo tenants = 0.  

**Outcome:** **DONE** (partial — foreign-header binding CONFIRMED; owned-by-B session UNVERIFIED)

#### F1.4 — `BatchAssignmentRelationalTest`

**Findings:** Under cutover, tests that still use COLLEGE_ADMIN for assign fail with `BatchForbidden` / HTTP 403 — **CONFIRMED** cutover hits allowlist/`requireBatchWrite`. One error: bind address in use (port 8097). InMemory path does **not** exercise Postgres `requireBatchWrite` on removal; gateway removal proof in F1.2 covers live path.  

**Outcome:** **DONE** (environmental bind + expected COLLEGE_ADMIN failures under cutover)

#### F1.5 — Apply, test, roll back, restore

1. Baseline F1.1 on pre-cutover.  
2. Applied SQL + prepared Java/BFF; rebuilt; restarted 8086/8087/8088 (supervisor-aware).  
3. F1.1–F1.4 + D7 **20/20** + E4/E5 tokens fixed **19/19** + `GAuth01TimetablePermissionFamilyTest` **3/3 PASS**.  
4. Rollback SQL + restore `pre/`; re-applied permanent live fixes (audit `jsonb`, `DROPPED`, attendance write gates on submit/correction). Rebuild/restart. Post-check: R04 BFF batch **not 403** (500 RLS); root legacy BFF **201**; Decision-6 line present; `prepareThreshold=0` kept; acd09.write/manage = 1. Ports listening.  
5. F1 test rows soft-deleted; prepared cutover left unapplied.

**Outcome:** **DONE**

#### F2 — HOD department scope (record only)

**OPEN QUESTION** (suggested owner = product owner Niranjan): During E3, DEV HOD (R08 Head of Department) received a second, college-scoped `role_assignments` row (`department_id` null) because a department-only assignment made `iam.perm_colleges('acd09.view')` return empty for the timetable desk (function requires `department_id IS NULL`). Evidence: inventory E3 section — empty dropdowns after desk 200; college-null seed + subject department alignment restored desk/create.  

Does a department-only HOD need the timetable desk, and does the college-scoped seed weaken department scoping? **No seed/policy/code changes in F2.**

**Outcome:** **OPEN QUESTION**

---

### D7 pass/fail table (F1 closing — under temporary cutover, then rolled back)

| Check | Result | Notes |
|---|---|---|
| R04 batch create refused | **PASS** | BFF 403; gateway well-formed **clean 403** (`acd07.write`) — not 422 |
| R04 batch update refused | **PASS** | Gateway 403 (E4) |
| R04 student assign refused | **PASS** | BFF 403; gateway well-formed **clean 403** (allowlist + `requireBatchWrite`) |
| R04 student removal refused | **PASS** | Gateway **clean 403** allowlist (F1.2) |
| R04 timetable slot create refused | **PASS** | BFF 403; gateway 403 |
| R04 timetable root publish refused | **PASS** | BFF 403; gateway relational 403; legacy draft 403 |
| R04 attendance create/mark/submit refused | **PASS** | BFF 403; gateway well-formed **clean 403** each |
| R04 attendance correction refused | **PASS** | BFF 403; gateway well-formed **clean 403** |
| R04 VIEW batches/timetable/attendance | **PASS** | D7 headings |
| Replacement desks reachable | **PASS** | D7 |
| R08 batch create still works | **PASS** | BFF 201 under cutover |
| R05/R07/R09 gateway positives | **PASS** | F1.2 tokens + writes |
| R05/R08 slot create demos | **PASS** | prior E3 demos |
| Tenant / dept scope | **PARTIAL** | JWT binding CONFIRMED; tenant-B attendance session **UNVERIFIED** |
| G-R04-02 | **PASS** | Unit test 3/3 |
| Wave A–C unchanged for R04 | **PASS** | courses desk |

**D7 in full:** **PASS** for BFF/gateway write-refusal (including well-formed clean 403s), views, replacements, G-R04-02. **Not 100%** only on tenant-B-owned attendance session (NOT FOUND in DEV).  

**Cutover is NOT approved.**

---

### Exact commands — apply cutover (only after `APPROVED ACD-G-R04-01 CUTOVER`)

```text
# 1) SQL DEV only (azulbaxszsqxymqmlwfe):
database/migrations/20261206090000_acd_g_r04_01_cutover_r04_write_retire.sql

# 2) Copy ALL prepared artifacts listed in:
scripts/dev/acd_g_r04_01_cutover/PREPARED_JAVA_BFF_PATCH.md
  (includes F1 assign requireBatchWrite + R04 allowlist drop, DROPPED status,
   audit ?::jsonb; plus E1/E2 security + role-policy + timetable-route)

# 3) Also ensure live attendance PostgresAttendanceRepository keeps
#    requireAttendanceWrite on submit + correction (F1; not in prepared package)

# 4) Rebuild + restart batch :8086, timetable :8087, attendance :8088
#    (kill listeners; leave start_stack.ps1 supervisor running)

# 5) Verify:
node scripts/dev/acd_g_r04_01_cutover/d7_rehearsal_checks.mjs
node scripts/dev/acd_g_r04_01_cutover/f1_closing_gateway_checks.mjs cutover
node scripts/dev/acd_g_r04_01_cutover/e4_e5_gateway_checks.mjs cutover
mvn test -pl services/academic-services/timetable-management-service -Dtest=GAuth01TimetablePermissionFamilyTest
```

### Exact commands — roll back (DEV)

```text
# 1) SQL:
database/migrations/20261206090000_rollback__acd_g_r04_01_cutover_r04_write_retire.sql

# 2) Restore every file from scripts/dev/acd_g_r04_01_cutover/pre/
#    to the live paths in PREPARED_JAVA_BFF_PATCH.md

# 3) Re-apply permanent live-only fixes after restore:
#    - PostgresBatchAssignmentRepository audit ?::jsonb + status DROPPED
#    - attendance requireAttendanceWrite on submit/correction (kept)
#    - E3: prepareThreshold, entry DTO, testids, HOD seed (kept)

# 4) Rebuild + restart 8086/8087/8088
# 5) Confirm R04 BFF writes are not 403; root legacy may 201;
#    Decision-6 deviation log line present; acd09.write/manage = 1.
```

---

### Carry-over list

1. **F2 OPEN QUESTION (owner: Niranjan):** Department-only HOD vs college-scoped seed for `iam.perm_colleges('acd09.view')`.  
2. **Attendance write against a real tenant-B session** — UNVERIFIED (accepted; F1.3).  
3. **College DELETE BFF** for student removal — still none; gateway-only.  
4. **Timetable root product UX** — seed/desk; BFF platform-only for replacements (D3).  
5. **POTENTIAL CONCERN:** other services may lack `prepareThreshold=0` (not audited).  
6. BFF generic “Failed to create timetable slot via API Gateway” masks HTTP **409** conflict detail — UX clarity only.  
7. Demo slot day/time must stay unique vs `acd.timetable_entries` to avoid 409 in headed demos.  
8. Cutover **APPLIED in DEV only** — uncommitted; production never touched.

### End state of DEV

- Cutover **APPLIED** (third-attempt Phase 2).  
- R04 `acd09.write`/`manage` **removed**; view* retained.  
- Decision-6 temporary R04 write deviation **retired** in live Java + BFF.  
- G1 / E3 / F1 permanent live fixes **kept**.  
- Ports **8086 / 8087 / 8088 / 3000 / 8080** listening.  
- Changes **uncommitted** (no push).

---

## G1 + re-apply (2026-12-06)

### Start state

| Item | Value |
|---|---|
| Branch | `feature/java-backend-integration` |
| Commit | `56a3ae8a51c4c2285c53d1cf39622c260cd846b9` |
| Working tree | ~300 dirty paths preserved (no stash/reset/clean); G1 edits uncommitted |
| Owner approval line for PART 2 | **empty** — does not contain `APPROVED ACD-G-R04-01 CUTOVER` |

### PART 1 — G1 batch pooler (PgBouncer) fix — **PASS**

| Item | Evidence |
|---|---|
| Timetable reference | `timetable/.../DatabaseConnectionManager.java` L90–91 (`prepareThreshold=0`, `cachePrepStmts=false`) |
| Attendance reference | `attendance/.../DatabaseConnectionManager.java` L88–89 |
| Batch change | `batch/.../config/DatabaseConnectionManager.java` L87–90 — same two Hikari properties; only data source in batch service |
| Rebuild / restart | `mvn package -pl …/batch-management-service`; kill `:8086` under `start_stack.ps1` supervisor → HEALTHY |
| Classfile | `prepareThreshold` / `cachePrepStmts` present in `target/classes/.../DatabaseConnectionManager.class` |
| Proof | R08 HOD, gateway `:8080`, **64** calls (mix list/create/assign/remove), concurrent wave **22**; statuses **200×36, 201×28**; HTTP 500 **0**; pooler `prepared statement … does not exist` **0** |
| Evidence paths | `docs/demos/ACD-G-R04-01-G1/DEMO.md`, `g1_results.json`, `created_ids.json`; script `scripts/dev/acd_g_r04_01_cutover/g1_batch_pooler_proof.mjs` |
| Test records | 17 rows in `acd.batches` (batches table) created then soft-deleted (`deleted_at=now()`); assignment removals via gateway DELETE |

### PART 2 — Cutover re-apply — see section below (ran later same day; **ROLLED BACK**)

---

## Cutover re-apply (Part 2) — 2026-12-06

### Start state

| Item | Value |
|---|---|
| Branch | `feature/java-backend-integration` |
| Commit | `56a3ae8a51c4c2285c53d1cf39622c260cd846b9` |
| Working tree | ~301 dirty paths preserved (no stash/reset/clean) |
| Owner approval | **CONFIRMED** — `APPROVED ACD-G-R04-01 CUTOVER — re-apply — …` |
| Pre-cutover grants | Matched snapshot: R04 `acd09.write`/`manage` = 1 demo tenant; acd07/acd08 view* |
| Decision-6 in live Java | **CONFIRMED** active (batch L140, timetable L139/153, attendance L127) |
| G1 still present | **CONFIRMED** `batch/.../DatabaseConnectionManager.java` L89–90; neither `prepared/` nor `pre/` contains that file |
| Rollback SQL / `pre/` | **CONFIRMED** present (same files tested earlier) |

### Applied (then rolled back)

1. SQL `20261206090000_acd_g_r04_01_cutover_r04_write_retire.sql` — deleted R04 `acd09.write`/`manage`
2. Copied all 13 prepared artifacts from `PREPARED_JAVA_BFF_PATCH.md` (G1/E3/F1 attendance kept)
3. Rebuilt + restarted `:8086` / `:8087` / `:8088`; ports 8086/8087/8088/3000/8080 UP

### Check A (attendance positives) — **FAIL → ROLLBACK**

| Check | Result | Evidence |
|---|---|---|
| R10 Faculty create session | **PASS** | HTTP 201; session `1f84683b-bcd8-41d0-880f-a21e9ee82d61` (`acd.attendance_sessions`); key `acd08.write.own` |
| R10 mark | **PASS** | HTTP 201; record later seen as `96d7d496-7a50-45c6-811a-312c7ebf060d` (`acd.attendance_records`) |
| R10 submit | **PASS** | HTTP 200 |
| R10 correction | **FAIL** | HTTP **404** `ACD_ATTENDANCE_NOT_FOUND` vs seed `EXISTING_RECORD=81dd67d3-1d5f-4d8e-8061-a67648610011` — row **NOT FOUND** in DEV |
| R05 Principal correction | **FAIL** | HTTP **500** `ACD_ATTENDANCE_INTERNAL_ERROR` (same seed id); any 500 is FAIL |
| R09 Coordinator correction | **PASS** | HTTP 201; correction `7b1e8e15-e897-4dbb-b2d6-513df5b165ea`; key `acd08.write` |
| Headed `ACD-G-R04-01-R10-ATTENDANCE` | **NOT RUN** | Stopped after A failure |

Evidence: `docs/demos/ACD-G-R04-01-CUTOVER/part2_a_results.json`; script `scripts/dev/acd_g_r04_01_cutover/part2_a_attendance_positives.mjs`

### Checks B–F — **NOT RUN** (outcome rule: any A failure → rollback; no retry)

### Rollback performed

1. Rollback SQL — R04 `acd09.write`/`manage` restored (tenant_rows=1 each)  
2. Restored all `pre/` → live paths; re-applied F1 permanent bits on `PostgresBatchAssignmentRepository` (`requireBatchWrite` on assign, `DROPPED`, `?::jsonb`)  
3. G1 + E3 + F1 attendance `requireAttendanceWrite` intact  
4. Rebuild + restart 8086/8087/8088; Decision-6 active again; ports UP  

### Tests changed

None (cutover did not stay applied; no R04 refusal asserts added to `BatchAssignmentRelationalTest`).

### Pass/fail table A–F

| Check | Result |
|---|---|
| A Attendance positives + R10 demo | **FAIL** (corrections); demo not run |
| B R04 refusals | **NOT RUN** |
| C R04 VIEW + Wave A–C | **NOT RUN** |
| D Replacement positives + demos | **NOT RUN** |
| E Harnesses (d7 / e4 / f1 cutover) | **NOT RUN** |
| F Unit tests + R04 asserts | **NOT RUN** |
| Cutover left | **ROLLED BACK** |

### Inventory columns

**R04 still writes?** / **Cutover** remain **Yes (temp) / Held** — Decision 6 **not** resolved.

---

## Third attempt (2026-12-06)

### Start state

| Item | Value |
|---|---|
| Branch | `feature/java-backend-integration` |
| Commit | `56a3ae8a51c4c2285c53d1cf39622c260cd846b9` |
| Working tree | ~301 dirty paths preserved |
| G1 | **CONFIRMED** still in live `batch/.../DatabaseConnectionManager.java` L89–90 |
| Stack | Started for H3; left running after STOP (pre-cutover) |
| Phase 2 approval | Present (`APPROVED ACD-G-R04-01 CUTOVER — re-apply (third attempt)…`) but **Phase 2 not entered** |

### H1 — R05 correction 500 diagnosis

| Item | Finding |
|---|---|
| Request (prior run) | `POST /api/v1/academics/attendance/corrections` as R05 Principal; body targeted fixed `recordId=81dd67d3-1d5f-4d8e-8061-a67648610011` + `sessionId=a0000000-…000081` (`part2_a_attendance_positives.mjs` L155–160 old) |
| Target | Seed attendance record **NOT FOUND** in `acd.attendance_records` (CONFIRMED) |
| R10 same target | HTTP **404** `ACD_ATTENDANCE_NOT_FOUND` from attendance service (:8088) |
| R05 response | HTTP **500** `ACD_ATTENDANCE_INTERNAL_ERROR` from attendance service catch-all (`AttendanceController.java` L387–394); gateway passed through |
| Exception text | **UNVERIFIED** — attendance logs use NOP SLF4J; `acd-06.log` has no stack for the event |
| Classification | **(a) TEST-FIXTURE** — target record missing/invalid. R05 500 is a secondary symptom of the bad fixture (not proven against a valid target → not PRODUCT DEFECT for cutover gate) |

### H2 — Test script fix (test code only)

| File | Change |
|---|---|
| `scripts/dev/acd_g_r04_01_cutover/part2_a_attendance_positives.mjs` | Removed `EXISTING_RECORD` / `EXISTING_SESSION`; R10 marks **3** students this run; R10/R05/R09 each correct one in-run `recordId`; `pickRecordIds` from `data.records[]` |
| `scripts/dev/acd_g_r04_01_cutover/f1_closing_gateway_checks.mjs` | Removed fixed record/session constants; cutover R04 correction probe builds in-run faculty fixture first |
| `scripts/dev/acd_g_r04_01_cutover/part2_h3_replacement_positives.mjs` | **Added** — H3/D gateway+BFF replacements with in-run batch/session IDs |

### H3 — Pre-flight (PRE-CUTOVER) — **FAIL → STOP before Phase 2**

| Check | Result | Classification |
|---|---|---|
| A R10 create/mark/submit | **PASS** | — |
| A R10/R05/R09 corrections (in-run records) | **PASS** (all HTTP 201; keys `acd08.write.own` / `acd08.write\|manage` / `acd08.write`) | Confirms H1=(a) |
| A Headed `ACD-G-R04-01-R10-ATTENDANCE` | **PASS** | — |
| D R05/R09 batch GW; R08 assign/remove; R05 remove; R07 session; R08 BFF batch | **PASS** (12/12) | — |
| D Headed R07 Dean / R09 Coordinator / R08 batch create | **PASS** | — |
| D Headed R05 timetable slot create | **FAIL** | **PRODUCT DEFECT** — UI `timetable-slot-create-error`: “Failed to create timetable slot via API Gateway.” (`docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/DEMO.md` step 9; screenshot `09_slot_create_success.png`) |
| D Headed R08 timetable slot create | **FAIL** | **PRODUCT DEFECT** — same success-banner timeout / create via gateway failure (`…R08-TIMETABLE-SLOT/DEMO.md` step 9) |

Evidence: `part2_a_results.json`, `part2_h3_d_results.json`, `part2_h3_demos.json`, demo dirs under `docs/demos/`.

### Phase 2 — continued after free day/time demos — **APPLIED**

H3 D R05/R08 timetable headed re-run **PASS** (Saturday 09:00 / Monday 16:00 — prior 409 was TEST-FIXTURE clash). Owner said continue → Phase 2 applied.

#### Applied

1. SQL retire R04 `acd09.write`/`manage`  
2. All prepared artifacts from `PREPARED_JAVA_BFF_PATCH.md` (G1/E3/F1 kept)  
3. Rebuild + restart 8086/8087/8088  

#### Verify A–F

| Check | Result |
|---|---|
| A Attendance positives + R10 demo | **PASS** (unique session times; in-run records) |
| B R04 refusals (GW + BFF) | **PASS** — F1 clean 403s; D7 403s; E4 synthetic-shape refusals (some 422/400 on fake IDs — well-formed path is F1/D7) |
| C R04 VIEW + Wave A–C | **PASS** — D7 headings |
| D Replacements + headed demos | **PASS** — API/BFF 12/12; R05/R08 slot, R07, R09, R08 batch demos PASS |
| E Harnesses | **PASS** — d7 20/20; e4 19/19; f1 23/24 with only accepted tenant-B UNVERIFIED |
| F Unit tests | **PASS** — `GAuth01TimetablePermissionFamilyTest`; `BatchAssignmentRelationalTest` (+ R04 assign L200–206, removal L209–225) |
| Cutover left | **APPLIED** |

#### Tests changed

`BatchAssignmentRelationalTest.java` — R04 assign refusal in `testUnauthorizedCallersAreRejected` (L200–206); new `testCollegeAdminR04RemovalRefusedAfterCutover` (L209–225).

### Pass/fail (third attempt overall)

| Gate | Result |
|---|---|
| H1 / H2 / H3 (after free slots) | **PASS** |
| Phase 2 A–F | **PASS** (accepted: tenant-B UNVERIFIED) |
| Cutover left | **APPLIED** |

### Inventory columns

**R04 still writes? = No (403)** / **Cutover = Applied** — Decision 6 **resolved**.
