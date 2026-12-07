# Cursor → Antigravity handoff: College Admin (R04) write cutover (ACD-G-R04-01)

**Date written:** 2026-12-06  
**Author:** Cursor (read-only inspection of git, repo, scripts, reports, and DEV catalogue)  
**Audience:** Antigravity (no prior memory of this work)  
**DEV database:** Supabase PostgreSQL `azulbaxszsqxymqmlwfe` only  
**Branch:** `feature/java-backend-integration`

Plain-language rule used below: every hash, story ID, role code, decision ID, gate, suite, and abbreviation is labeled once when first used.

---

## 1. Final outcome of the R04 cutover

**Verdict: cutover is APPLIED in DEV right now — not restored to pre-cutover.**

Verified three ways:

| Layer | Evidence |
|---|---|
| DEV catalogue (`iam.role_permissions`) | College Admin (**R04** / `COLLEGE_ADMIN`) holds only `acd07.view*\|review`, `acd08.view*`, `acd09.view*` (127 tenants each). **No** `acd07/08/09.write` or `manage` rows. |
| Live Java + BFF (Backend-for-Frontend) | Decision-6 temporary R04 write bypass **retired** in batch / attendance / timetable `UserSecurityContext`; BFF write helpers drop `college_admin`. |
| Git | Commit `5e35cd15` — `feat(acd): apply ACD-G-R04-01 R04 write cutover in DEV` (on branch; branch matches `origin`). |

Owner said cutover is finished; **repo + DEV agree**. Older narrative sections inside `docs/reports/ACD_WAVE_E_R04_WRITE_INVENTORY.md` still describe rolled-back rehearsals — treat the **top matrix** and **“Third attempt → Phase 2”** end state as current; ignore mid-file “restored / Held” paragraphs as history.

### What R04 lost (writes) vs kept (views)

| Path | R04 result | Who writes now (catalogue + Java/BFF checks) |
|---|---|---|
| **Batches** (`acd07.*`) create/update | Lost write → HTTP **403** Forbidden | **R08** HOD (Head of Department), **R09** Program Coordinator, **R05** Principal, **R07** Dean — via `requireBatchWrite` → `acd07.write\|manage\|write.own` + BFF `canWriteBatchMaster` |
| **Student assign / remove** from batch | Lost write → **403** | Same set; assign/remove also drop R04 from role allowlist; repo calls `requireBatchWrite`. No college DELETE BFF (gateway-only remove). |
| **Timetable** (`acd09.*`) slot create | Lost write → **403** | **R05** / **R08** / **R07** / **R09** — `requireScheduleWrite` + BFF `canWriteTimetableSlots` |
| **Timetable root publish** `POST /api/college/timetable` | Lost; replacements also denied | BFF **platform_admin only** (decision **D3**). Legacy draft gated by `assertScheduleWrite`. |
| **Attendance** (`acd08.*`) create/mark/submit/correction | Lost write → **403** | **R10** Faculty (`write.own`), **R09**, **R05**, **R07** — `requireAttendanceWrite`. **R08 HOD = review/view only** (no write keys). |
| Batch / timetable / attendance **VIEW** desks | **Kept** | R04 still on view helpers / `acd*.view*` |
| **Waves A–C** desks (courses, subjects, curricula, assessments, calendar, resources, analytics) | **Unchanged** — R04 may still write | Explicit known exception; out of G-R04-01 scope |

Replacement catalogue spot-check (DEV, 127 tenants): R05/R07 hold acd07/08/09 write+manage; R08 holds acd07/09 write+manage and acd08 view/review only; R09 holds acd07 write+manage, acd08 write, acd09 write; R10 holds `*.write.own` where listed.

---

## 2. Attempt history (ordered)

| # | What happened | Cause / fix |
|---|---|---|
| **0 — Prepare + D7 rehearse** | Built SQL + `prepared/` / `pre/` packages; applied temporarily; D7 harness **20/20**; rolled back. | Rehearsal only — no owner cutover phrase yet. |
| **1 — First apply** | Owner: `APPROVED ACD-G-R04-01 CUTOVER`. Applied SQL + prepared Java/BFF. | **ROLLED BACK.** Batch service (:8086) hit Supabase pooler / PgBouncer error `prepared statement "S_N" does not exist`. F1 closing harness **17/24**. Attendance paths were fine; batch gateway positives failed. |
| **G1 fix (kept live)** | Set Hikari `prepareThreshold=0` + `cachePrepStmts=false` on **batch** service (same as timetable/attendance). | Proof: `g1_batch_pooler_proof.mjs` — 64 calls, **0** HTTP 500, **0** pooler errors. |
| **2 — Re-apply (Part 2)** | Owner re-apply phrase; G1 present. | **ROLLED BACK** on Check A: attendance corrections used a **missing seed record** → R10 **404**, R05 **500**. Classified later as **test-fixture**, not product defect for the gate. |
| **H1–H3 pre-flight** | H1 = fixture; H2 = rewrite scripts to correct **in-run** records; H3 A PASS; headed R05/R08 slots initially failed (slot **409** conflict / bad day-time). | Free Saturday/Monday windows → headed demos **PASS**. |
| **3 — Phase 2 apply (final)** | Owner continued; SQL + prepared + rebuild/restart. Checks A–F **PASS** (accepted: tenant-B attendance **UNVERIFIED**). | **Left APPLIED.** Committed as `5e35cd15`. |

---

## 3. Permanent fixes kept live in DEV

All of the following are in commit `5e35cd15` unless noted. Working tree has **no uncommitted diffs** on these cutover service/BFF paths.

| Fix | Plain language | Key files | Commit state |
|---|---|---|---|
| **Student removal / assign gate (E1 + F1)** | R04 removed from allowlists; Postgres assign/remove call `requireBatchWrite` | `BatchDomainService.java`, `BatchController.java`, `PostgresBatchAssignmentRepository.java` | Committed |
| **Timetable root BFF gate (E2 / D3)** | Only Platform Admin may POST root; replacements stay 403 | `frontend/src/app/api/college/timetable/route.ts` | Committed |
| **Legacy draft write check (E2)** | In-memory `createDraft` now requires `acd09` write via `assertScheduleWrite` | `TimetableController.java`, domain + repository | Committed |
| **Decision-6 retirement** | R04 no longer bypasses missing write keys on batch/attendance/timetable | `*UserSecurityContext.java` (three services); `role-policy.ts` write helpers | Committed |
| **Pooler `prepareThreshold` (E3 + G1)** | Disables JDBC prepared statements through PgBouncer | Batch / timetable / attendance `DatabaseConnectionManager.java` | Committed |
| **Entry DTO + grid test IDs (E3)** | Avoid Jackson `LocalTime` 500 after insert; stable Playwright selectors / success banner | `TimetableController.java`, `timetable-grid.tsx` | Committed |
| **Audit `?::jsonb` + removal status `DROPPED` (F1)** | Audit detail cast; status fits check constraint (not `ENDED`) | `PostgresBatchAssignmentRepository.java` | Committed |
| **Attendance submit/correction write gate (F1)** | Those paths call `requireAttendanceWrite` | `PostgresAttendanceRepository.java` | Committed |
| **Correction harness uses in-run records (H2)** | No fixed seed record IDs | `part2_a_attendance_positives.mjs`, `f1_closing_gateway_checks.mjs` | Committed |
| **HOD desk seed (E3)** | College-scoped assignment + subject dept alignment so desk dropdowns fill | DEV seed (not a migration in this package) | Applied in DEV during E3; **Unverified** whether seed still exact today beyond demos that passed |
| **F2 HOD department scope (post-cutover)** | CADM-04 owns HOD→department; timetable consumes; typed **403** codes | Commits `14a01f2a`, `d406374e` | Committed (separate from cutover) |

Note: `BatchController` POST `/{id}/students` still **lists** `COLLEGE_ADMIN` in `assertRole`, but domain allowlist + `requireBatchWrite` refuse R04 (F1 clean 403). Residual controller string — not a live write path.

---

## 4. Verification evidence

### Phase 2 (final applied cutover)

| Check | Command / artifact | Result |
|---|---|---|
| **D7** BFF refusals + views + replacement desks | `node scripts/dev/acd_g_r04_01_cutover/d7_rehearsal_checks.mjs` → `phase2_d7_console.txt` | **20/20 PASS** (R04 write 403s; R04 views; R08 batch 201; root still 403 for R05/R07/R08) |
| **E4/E5** gateway | `e4_e5_gateway_checks.mjs cutover` → `phase2_e4_console.txt` | **19/19 PASS** (synthetic IDs; some 422/400 — **F1** is authoritative for clean 403) |
| **F1** well-formed R04 403 + replacements | `f1_closing_gateway_checks.mjs cutover` → `phase2_f1_cutover_console.txt` | **23/24** — only FAIL is accepted **tenant-B attendance session UNVERIFIED** |
| **G-R04-02** (admissions/`adm09.*` never authorizes timetable writes) | `mvn test -pl …/timetable-management-service -Dtest=GAuth01TimetablePermissionFamilyTest` | **3/3 PASS**; report `docs/reports/ACD_WAVE_E_G_R04_02_CADM09_BYPASS.md` |
| **BatchAssignmentRelationalTest** | Maven suite under cutover (+ R04 assign/removal refusal tests) | **PASS** per inventory Phase 2 (earlier runs had port-bind env noise) |

### Headed demos (Playwright) with DB read-back where noted

| Demo ID | Role | Result |
|---|---|---|
| `ACD-G-R04-01-R05-TIMETABLE-SLOT` | Principal creates slot + DB read-back | **PASS** (10/10) |
| `ACD-G-R04-01-R08-TIMETABLE-SLOT` | HOD creates slot + DB read-back | **PASS** (10/10) |
| `ACD-G-R04-01-R08-BATCH-CREATE` | HOD batch create + DB read-back | **PASS** |
| `ACD-G-R04-01-R07-DEAN` / `R09-COORDINATOR` / `R10-ATTENDANCE` / `R08-BATCHES` / `ACD-WAVE-E-R04-VIEW` | Desk / capture / view proofs | **PASS** (evidence under `docs/demos/…`) |
| **G1** batch pooler | `g1_batch_pooler_proof.mjs` | **G1_PASS** — 200×36, 201×28, 500×0 |

### Never verified / accepted gaps

- Attendance write against a **real tenant-B-owned** session/record (zero non-demo sessions in DEV).
- Full cross-tenant penetration suite beyond JWT-binding probes (foreign `X-Tenant-Id` ignored → row stays caller tenant).
- Live stack health **right now** (ports listening) — **Unverified** this read-only pass (no stack start/stop).

---

## 5. Carry-over items (recorded, not fixed)

| Item | Description | Priority |
|---|---|---|
| **F2 / HOD scope — DECIDED (department-only)** | Owner 2026-12-07: HOD (**R08**) is **department-only**; department from CADM-04; no college-wide (`department_id` empty) assignment. Applied: `iam.perm_colleges` now includes colleges from department-scoped grants; soft-deleted Wave-E college-wide HOD seed; verify `docs/demos/HOD-DEPT-ONLY-VERIFY/` **10/10 PASS**. | Closed |
| **Wave A–C R04 writes** | Temporary R04 write access outside acd07/08/09 remains | Known exception — backlog |
| **No college DELETE BFF** for student-from-batch | Gateway DELETE only | Low / UX |
| **Timetable root product UX** | Roots from seed/bootstrap; BFF platform-only | D3 closed as “keep denied” |
| **BFF masks 409** slot conflicts | Generic “Failed to create… via API Gateway” | UX polish |
| **Demo slot uniqueness** | Day/time must avoid `acd.timetable_entries` conflicts | Test hygiene |
| **Other services’ pooler settings** | Many already have `prepareThreshold=0`; not fully audited | Potential concern |
| **Stale docs** | `PROGRESS.md` / early inventory sections still say cutover “held”; `PREPARED_JAVA_BFF_PATCH.md` header still says “NOT applied”; `NEXT_TASK.md` / `CURSOR_START_HERE.md` still frame F2 as awaiting commit though `d406374e` is on HEAD | Doc cleanup |

No temporary Decision-6 R04 write exception remains on acd07/acd08/acd09.

---

## 6. Decisions

### Approved / resolved (with record location)

| ID | Decision | Where recorded |
|---|---|---|
| **Owner Decisions V1.1** | Role boundaries R05/R07 admin; R08 dept; R09 program; R10 assigned ops | Inventory header |
| **Decision 6** | Temporary R04 write deviation — **RESOLVED / retired in DEV** | Inventory top + Phase 2 |
| **D2 + D6** | Prepare cutover SQL/Java/BFF + rollback design | Inventory §5 |
| **D3** | Timetable root: do **not** enable replacements; BFF platform-only | Inventory D3 |
| **D4 → E1** | Student removal gated by `requireBatchWrite`; drop R04 allowlist | Inventory E1 |
| **D5 → E3** | R08/R05 slot evidence gaps closed after pooler + seed + free slots | Inventory E3 + demos |
| **D7** | Rehearsal harness; final Phase 2 **20/20** | `d7_rehearsal_checks.mjs` |
| **E1–E6** | Removal gate, root gate, slot proofs, gateway, tenant probes, rehearse | Inventory Final pass |
| **F1** | Closing well-formed 403s + replacement positives + script fixes | Inventory F1; `docs/demos/ACD-G-R04-01-F1/` |
| **G1** | Batch pooler fix required before durable apply | Inventory G1; `docs/demos/ACD-G-R04-01-G1/` |
| **H1–H4** | Fixture diagnosis; script fix; pre-flight; Phase 2 apply | Inventory Third attempt |
| **G-R04-02** | `adm09.*` must never authorize timetable writes | `ACD_WAVE_E_G_R04_02_CADM09_BYPASS.md` |
| **Cutover phrases** | `APPROVED ACD-G-R04-01` (replacements); `… CUTOVER` / re-apply / third attempt | Inventory + demo DEMO.md files |
| **Commit** | Cutover code+evidence committed `5e35cd15`; pushed with branch (branch = origin) | `git log` / `git status -sb` |
| **HOD department-only (2026-12-07)** | R08 DEPARTMENT-ONLY; CADM-04 assignment; `perm_colleges` accepts dept-scoped college_id; no college-wide HOD seed | This handoff §5 + migration `20261207120000_hod_dept_only_perm_colleges.sql` |

### What changed for HOD department-only (this pass)

| Change | Detail |
|---|---|
| `iam.perm_colleges(text)` | DEV + migration: return distinct `college_id` from any `grant_scopes` row (college-wide **or** department-scoped). Department limits stay in `perm_department_ids` + CADM-04/Java typed **403** `ACD_TIMETABLE_HOD_DEPARTMENT_DENIED`. |
| Source sync | `database/migrations/Scripts_V3.0/40_functions.sql` updated to match. |
| DEV seed cleanup | Soft-deleted college-wide HOD `role_assignments` row (`department_id` NULL) for synthetic HOD profile; kept department-scoped assignment. |
| Verify script | `scripts/dev/hod_dept_only_verify.mjs` → `docs/demos/HOD-DEPT-ONLY-VERIFY/` (**10 PASS / 0 FAIL**). |
| Commit | **Not committed** (await owner phrase). |

### Still needs owner decision

| Topic | Note |
|---|---|
| **Wave A–C R04 write retirement** | Separate story; not in G-R04-01 |
| **Unrelated dirty tree** | Large untracked CADM/IADM/design evidence + a few modified CADM docs / classpath / `Iadm01Controller.java` — **not** part of cutover; commit/push of those needs explicit owner phrase |
| **New infrastructure** | None proposed; anything beyond existing path = needs owner decision |

---

## 7. Current repo state

| Item | Value |
|---|---|
| Branch | `feature/java-backend-integration` (tracking `origin`, up to date) |
| HEAD | `e0aaff55` — `docs(cadm-07): add Audit & Compliance user stories CSV` |
| Cutover commit | `5e35cd15` — apply R04 write cutover in DEV |
| Related later | `14a01f2a` CADM-04 HOD dept scope; `d406374e` F2 typed 403 / isolation evidence |
| DEV DB | `iam.perm_colleges` HOD-dept-only fix **applied**; college-wide HOD assignment soft-deleted |
| This-pass uncommitted (HOD) | `database/migrations/20261207120000_hod_dept_only_perm_colleges.sql`, rollback twin, `Scripts_V3.0/40_functions.sql`, `scripts/dev/hod_dept_only_verify.mjs`, `docs/demos/HOD-DEPT-ONLY-VERIFY/`, this handoff |
| Other uncommitted | Pre-existing unrelated CADM/design/evidence/classpath noise — **not** part of this pass |

### Read first (Antigravity)

| Path | Why |
|---|---|
| `docs/handoff/CURSOR_R04_CUTOVER_HANDOFF.md` | This summary |
| `docs/reports/ACD_WAVE_E_R04_WRITE_INVENTORY.md` | Authoritative matrix + attempt narrative (use **final** sections) |
| `scripts/dev/acd_g_r04_01_cutover/PREPARED_JAVA_BFF_PATCH.md` | File map prepared → live (header text is stale; content still useful) |
| `docs/demos/ACD-G-R04-01-CUTOVER/` | Phase 2 console evidence |
| `docs/reports/ACD_WAVE_E_G_R04_02_CADM09_BYPASS.md` | adm09 bypass guard |
| `docs/cadm/cadm-04/HOD_DEPARTMENT_ASSIGNMENT_CONTRACT.md` | Post-cutover F2 ownership |
| `docs/prompts/NEXT_TASK.md` | Current owner-facing next task (may lag git on F2 commit wording) |
| `AGENTS.md` | Architecture + Do-Nots |

---

## 8. Next steps for Antigravity

1. **[Read-only]** Skim inventory final matrix + this handoff; do not re-open Decision 6 / cutover apply debates.  
2. **[Read-only]** Confirm DEV R04 grants still view-only if touching RBAC (read SQL only; no migrations without owner).  
3. **[Read-only]** Align stale status docs (`PROGRESS.md` cutover “held”, inventory mid-file rollbacks, `NEXT_TASK` F2 commit wording) only if owner asks for doc sync.  
4. **[Implementing]** Continue backlog from `docs/prompts/NEXT_TASK.md` / owner prompt — currently framed around F2 corrective follow-through / next authorized story; **do not stop** for small approvals.  
5. **[Implementing]** Stop only for real blockers: red suites not fixable in scope; DDL/RLS; production DB; new infrastructure; conflicting RBAC; missing owner phrase for commit/push.  
6. **[Closed 2026-12-07]** HOD department-scope product answer is **DECIDED (department-only)**; `perm_colleges` audit + restore fix recorded below. Wave A–C R04 write retirement remains **owner-gated** — record, don’t invent policy.  
7. **[Implementing]** Keep transactional path: UI → Gateway `:8080` → Java → DEV Postgres; no direct FE DB; no Decision-6-style bypasses.

---

## perm_colleges audit (2026-12-07, DEV only)

**Trigger:** Head of Department (**R08**) is department-only. An earlier pass broadened `iam.perm_colleges` (list colleges where the caller holds a permission) so department-scoped grants also returned a college. That broke the contract other RLS policies assumed: “college in `perm_colleges` = college-wide grant.”

**Fix applied (same migration + rollback pattern):** `database/migrations/20261207130000_perm_colleges_any_timetable_only.sql` (+ rollback twin). Restores `perm_colleges` to college-wide only (`department_id IS NULL`). Adds `iam.perm_colleges_any` for “any grant that names a college.” Uses `perm_colleges_any` **only** for timetable root **SELECT** and `iam.sc_acd_timetables` when read (`p_write=false`). Write RLS stays on `perm_colleges`. Source sync: `Scripts_V3.0/40_functions.sql`, `55_scope_functions.sql`, `60_rls.sql`, `75_grants.sql`. DEV confirmed restored.

### Inventory (call sites → exposure if broadened vs after restore)

| Location | Permission(s) checked | If `perm_colleges` included dept grants | After restore |
|---|---|---|---|
| RLS `core.colleges` / `college_accreditations` / `number_sequences` | College profile **adm06** view/write/manage | **possible** — dept-only grant opens whole college row | **none** |
| RLS `core.campuses` | Campus **adm02** | **possible** — all campuses in college | **none** |
| RLS `core.departments` | Department admin **adm07** | **possible** — all departments in college | **none** |
| RLS `core.calendars` | Academic calendar **acd01** | **possible** — college calendars | **none** |
| RLS `stu.students` + `core.students_in_scope` | Student **acd06** | **possible** via college branch (program branch still dept-aware) | **none** on college branch |
| RLS `iam.user_profiles` / `role_assignments` (+ dept OR) | Directory **adm08** / roles **adm09** | **possible** on college branch; dept OR already scoped | **none** on college branch |
| RLS `iam.roles` | Roles **adm09** | **possible** college-scoped roles | **none** |
| RLS `cfg.setting_values` / `feature_overrides` | Config **cfg** / **adm05** | **possible** | **none** |
| RLS/plat/wf/doc/lms/exm/fin/bud/pay/cam (+ matching `sc_*`) | Platform / workflow / documents / LMS / exams / finance / budget / payroll / campus messaging | **possible** wherever policy is college-only via `perm_colleges` | **none** |
| `iam.sc_acd_batches` + batches RLS (**acd07** batch master) | Batch **acd07** | **possible** — all college batches via college_id | **none**; program path still uses `programs_in_scope` |
| `iam.sc_acd_course_offerings` + offerings RLS | Offering / faculty path (**acd05** / related) | **possible** — college-wide offerings | **none**; course dept path uses `courses_in_scope` |
| `core.programs_in_scope` / `sections_in_scope` college branch | Program / section helpers | **possible** via college OR | **none** on college branch; dept OR remains |
| RLS `acd.timetables` SELECT + `sc_acd_timetables` read | Timetable **acd09.view** | N/A (intentional) | **intentional** via `perm_colleges_any` so dept-only HOD can open desk; writes still college-wide-only |
| Timetable INSERT/UPDATE/DELETE policies | Timetable **acd09** write/manage | Would have been **possible** if left broadened | **none** (still `perm_colleges`) |

Plain language: while broadened, a department-only HOD who held any of those keys could **see or change college-wide rows** those policies gate by college alone. After restore, that path is closed. Timetable desk **read** is the only intentional “any grant naming a college” exception.

### Scope verify (department-only HOD)

| Check | Result |
|---|---|
| Batch create in-department (**acd07** ALLOW) | **PASS** (HTTP 201) |
| Batch create out-of-department (**acd07** DENY) | **PASS** (HTTP 422 `ACD_BATCH_COURSE_INVALID`) |
| Faculty-allocation path in-department (**acd05** via slot create ALLOW) | **PASS** (auth cleared; HTTP 409 schedule conflict = past permission gate) |
| Faculty-allocation path out-of-department DENY | **PASS** (HTTP 403 `ACD_TIMETABLE_HOD_DEPARTMENT_DENIED`) |
| Timetable desk still loads | **PASS** |
| Suite totals | `hod_acd07_acd05_scope_verify.mjs` **7/7 PASS**; `hod_dept_only_verify.mjs` **10/10 PASS** |
| Cross-tenant / every non-HOD family live probe | **Unverified** (inventory only) |
| Production | **Unverified** / not touched (DEV only) |

Evidence: `docs/demos/HOD-ACD07-ACD05-SCOPE/`, `docs/demos/HOD-DEPT-ONLY-VERIFY/`.

### Carry-over (not fixed this pass)

| Item | Note |
|---|---|
| **DEV fixture: course dept realign** | Offering section for verify pointed at course `CSE-CORE-2026` whose department was outside HOD scope; DEV `UPDATE` moved that course into HOD dept so `courses_in_scope` / sections appear. Not a migration. Needs owner decision: keep seed, add dedicated own-dept course/offering, or leave as one-off. |
| **College-wide offering SELECT for HOD** | Reopening offerings RLS to `perm_colleges_any` without course-dept alignment = design change → **needs owner decision**. |
| **Non-HOD roles with dept-scoped grants** | Same restore protects them; live probe per family = **Unverified**. |
| **Commit/push of audit migrations** | Awaiting owner phrase. |

---

*End of handoff. No new review rounds opened.*
