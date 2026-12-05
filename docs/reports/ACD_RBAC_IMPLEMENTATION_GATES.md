# ACD RBAC Implementation Gates

**Date:** 2026-12-05  
**Branch:** `feature/java-backend-integration`  
**Mode:** Documentation only. Design decisions accepted (Owner Decisions V1.1); **implementation not authorized** by this file.  
**Companions:** `ACD_RBAC_CROSSWALK_VERIFICATION.md`, `ACD_BUILD_PLAN.md`

### Documentation closure vs implementation closure

| | Documentation (this pass) | Implementation (future task) |
|---|---|---|
| Crosswalk & V1.1 decisions | **Closed** in verification + build plan | Not started |
| Shared auth / identity / RLS / desks / grants | Described as gates | Not started |
| Runtime DEV Course RLS state | Gate defined | **REQUIRES RUNTIME VERIFICATION** (no DB connect this pass) |

---

## IAM mechanism inspection (READ-ONLY)

### Summary classification

| Capability | Classification | Notes |
|---|---|---|
| DB permission evaluation `iam.has_permission` / `grant_scopes` / `perm_*` | **VERIFIED EXISTING** | `database/migrations/Scripts_V3.0/40_functions.sql` ≈L303–333 |
| Per-service Java `UserSecurityContext.hasPermission` → SQL `SELECT iam.has_permission(?)` | **VERIFIED EXISTING** in CADM/IADM pattern; **NOT FOUND** as shared library used by ACD | CADM-02 example below; ACD Course context lacks `hasPermission` |
| Permission matrix constants per module | **VERIFIED EXISTING** (per-service copies) | e.g. `Cadm02PermissionMatrix`, `Cadm03PermissionMatrix`, … — **not** one shared ACD jar |
| Gateway strip client identity headers + reinject verified claims | **VERIFIED EXISTING** | `GatewayHmacProtocol.STRIPPED_INBOUND_HEADERS`; `ReverseProxyHandler` ≈L448–464 |
| Gateway JDBC identity resolution | **VERIFIED EXISTING** | `JdbcIdentityResolver.resolveIdentity` |
| HMAC internal auth verifiers | **PARTIALLY IMPLEMENTED** | Present under many CADM/IADM/ACD trees (copied); enforcement depends on `campx.internal.auth.enabled` |
| ACD Java permission-key checks | **NOT FOUND** (role-name checks dominate) | Course `enforceRbac` role allow-list; Batch/Subject `assertRole`/`checkRole` |
| ACD shared authorization helper module | **NOT FOUND** | No single `campx-authz` (or similar) consumed by all ten ACD services |
| Live grant state / DEV Course RLS active policy | **REQUIRES RUNTIME VERIFICATION** | Part-B holders are CSV-REPORTED; Course `acd01` vs `acd03` policy apply state unknown without DB |

### Evidence (paths / symbols)

| Finding | Path | Detail |
|---|---|---|
| SQL permission API | `database/migrations/Scripts_V3.0/40_functions.sql` | `iam.has_permission`, `iam.perm_all`, `iam.perm_colleges`, `iam.perm_department_ids`, `iam.has_permission_in` |
| CADM-style Java check | `services/administration-services/cadm-02-user-management-service/.../UserSecurityContext.java` | `hasPermission` / `requirePermission` ≈L76–93; comment: never trust role-name matrices |
| Same pattern | CADM-03/04/05/06 and IADM services | Parallel `UserSecurityContext.hasPermission` + `*PermissionMatrix` classes |
| ACD Course security context | `services/academic-services/course-management-service/.../security/UserSecurityContext.java` | `applyClaimsAndRole` / `executeInTransaction` only; **no** `hasPermission` |
| ACD Course domain RBAC | `.../course/service/CourseDomainService.java` | `enforceRbac` ≈L1179–1244 — **role names** |
| Gateway strip list | `logger/src/main/java/com/campx/logger/security/GatewayHmacProtocol.java` | ≈L35–42 |
| Gateway reinject | `api-gateway/.../ReverseProxyHandler.java` | ≈L448–464 |
| Identity resolver | `api-gateway/.../identity/JdbcIdentityResolver.java` | `resolveIdentity` |
| Recommendation (design only) | — | Reuse **pattern** `executeInTransaction` + `SELECT iam.has_permission(?)` (+ scope helpers). Prefer **one shared helper** over ten more CADM-style copies. **Do not invent package name here.** |

---

## Gate register

**Progressive enforcement rule:** G-AUTH-01 (shared authorization contract) and G-ID-01 (trusted identity) apply to **every ACD service that a wave delivers**. Clear them **for the services in that wave** before those services are implementation-ready. They are **not** permanently limited to Wave A, and an earlier wave does **not** wait for unrelated later-wave services. Establishing the shared contract/library once (first use, typically Wave A) is a one-time setup; subsequent waves **reuse** it and wire their own services.

| Gate ID | Required outcome | Evidence now | Remaining work | Dependencies | Applies to wave(s) | Owner / runtime? |
|---|---|---|---|---|---|---|
| **G-DOC-01** | V1.1 decisions recorded; build plan B1–B4 aligned; detailed module RBAC rows consistent; G-AUTH-02 wave applicability precise (Course yes / Subject no) | Docs pass + consistency + G-AUTH-02 precision | None for docs | — | — | **Documentation closed** |
| **G-XW-01** | Services in-scope for a wave use accepted crosswalk families (not repo-number keys) | **PASS Wave A (2026-12-05)** — Course enforces `acd03.*`; Subject enforces `acd04.*` (`Acd04Permissions` + satellite `requirePermission`). Design table remains V1.1. | Annotate/enforce per later-wave service | G-AUTH-01 (for that wave’s services) | **Each wave (progressive)** | Owner design done; **Wave A impl closed** |
| **G-AUTH-01** | Shared ACD authorization contract available; each wave’s services call it (`iam.has_permission` + scope) | **PASS Wave A/B/C (2026-12-05)** — Calendar + LR reuse `iam.has_permission` under RLS JWT claims. Evidence: Wave C closure + live PG suites. | Later waves reuse | G-ID-01 for those services | **Each wave (progressive)**; Wave A+B+C done | Later waves reuse |
| **G-AUTH-02** | **Shared permission-family resource-type enforcement** (distinct from ordinary G-AUTH-01 checks): where one key family covers more than one resource type/service, a grant for one type must not authorize the other. Applies to **`acd03.*`** (Course ≠ Curriculum), **`acd09.*`** (Assessment ≠ Timetable schedule ≠ Calendar term-planning), and combined Timetable ops that also need **`acd05.*`** for `section_faculty`. **Does not apply to Subject Management (`acd04.*`)** — Subject uses G-AUTH-01 ordinary actor/permission/tenant-college/resource-scope checks only. | **PASS Wave A/B/C (2026-12-05)** — Calendar: `CALENDAR`+`acd01` ≠ `TERM`+`acd09`. LR: N/A shared ACD family (`lms07` only). Evidence: `GAuth02CalendarResourceTypeTest` + Wave C closure. | Timetable later wave | G-AUTH-01 | **A/B/C CLOSED** for applicable services; **E** Timetable — **not** Subject | Wave C closed |
| **G-ID-01** | Wave’s ACD services reject unverified client identity; HMAC/verified claims; no default-admin header fallback | **PASS Wave A/B/C (2026-12-05)** — Calendar + LR postgres-mode `fromHeaders` fail-closed. | Later-wave services | May need gateway STOP | **Each wave (progressive)** | **Wave A + B + C closed** |
| **G-R04-01** | Replacement desks for R05/R07/R08/R09/R10 + E2E before R04 write cutover | **PARTIAL 2026-12-06** — R05/R08/R10 desks + headed E2E PASS; inventory complete; R04 writes retained | R09 persona; R07 distinct desk; batch create UI; then owner cutover | G-AUTH-01, product UX | **E** (cutover still HELD) | Owner cutover approval |
| **G-R04-02** | `adm09.*` cannot bypass academic timetable writes | Matrix/CADM-09 dual claim documented | CADM workflow uses ACD authority; grant review | G-XW-01, G-AUTH-01 | Timetable / **E** | Impl + grant review |
| **G-MEM-01** | Java auth on in-memory Curriculum/Calendar/Learning Resources/Assessment | **PASS Wave B+C (2026-12-05)** — Curriculum, Assessment, Calendar, Learning Resources auth on postgres path. | None | G-AUTH-01 | **B+C closed** | Wave C closed |
| **G-CRS-01** | DEV Course RLS live policy identified (`acd01` vs `acd03`) | **PASS 2026-12-05** — live DEV (`azulbaxszsqxymqmlwfe`): `courses`/`course_versions`/`course_prerequisites` = **`acd03.*`**; `course_program_map` = **`acd01.*`** (Option C). Evidence: `docs/reports/ACD_G_CRS_01_COURSE_RLS_DEV_VERIFICATION.md` | Owner review; then G-CRS-02 prep for program_map only (do **not** apply `V20261011`) | None | **A (Course Management only)** | **Closed (verification)** |
| **G-CRS-02** | Corrective Course RLS to `acd03.*` if needed; then retarget Course tests | **PASS 2026-12-05** — applied `acd_course_program_map_rls_acd03` on DEV; live `course_program_map` = `acd03.*` Option C retained; protected course tables unchanged. Evidence: `ACD_G_CRS_02_COURSE_RLS_CORRECTIVE_MIGRATION_IMPLEMENTATION.md` | None for gate | G-CRS-01 | **A (Course Management only)** | **Closed (verification)** |
| **G-LR-01** | Learning Resources on `lms.*` + `lms07.*` auth | **PASS Wave C (2026-12-05)** — `lms.resources` + Java `lms07` + live PG 3/3 + headed demo. Evidence: Wave C closure. | None | G-AUTH-01, G-MEM-01 | **C** | **Closed** |
| **G-CAL-01** | Calendar wired to `core.*` + `acd.calendar_terms` with op-level keys | **PASS Wave C (2026-12-05)** — `core.calendars*` + `acd.calendar_terms` + `acd01`/`acd09` split + live PG 2/2 + headed demo. Evidence: Wave C closure. | None | G-AUTH-01, G-MEM-01 | **C** | **Closed** |
| **G-RAM-01** | Host RAM/JVM budget for +4 ACD services in `start_stack.ps1` | B4 closed | Measure/approve heap plan | — | **D** | **PASS 2026-12-05** — free RAM ≥3 GB; supervisor +8084/8089/8090/8091 verified (`ACD_WAVE_D_G_RAM_01_CAPACITY.md`) |
| **G-EXP-01** | No ACD-10 export until matrix capability; UI fail-closed (View ≠ export) | Decision 11 | Disable/hide export; no workaround | — | **D** | **PASS 2026-12-05** — Java/BFF/UI deny-all; headed demo export-denied |
| **G-ALIAS-01** | `ACADEMIC_ADMIN` not used as security decision; accounts mapped | Decision 12 | Inventory mappings; remove bypasses on services as waves land | G-AUTH-01; cutover ties to G-R04-01 | **Each wave (progressive)** | Impl |
| **G-DEF-01** | Resolve `acd08.manage.own` RLS reference without inventing key | Finding recorded | Investigate policy; fail closed | May need migration approval | Attendance (when that auth path is hardened) | Owner if DDL |
| **G-TEST-01** | Regression, tenant isolation, and scope tests for auth changes in the wave | **PASS Wave A/B/C (2026-12-05)** — Calendar + LR suites green; live PG Calendar 2/2, LR 3/3; headed `ACD-WAVE-C-CALENDAR` + `ACD-WAVE-C-LEARNING-RESOURCES` PASS. | Later waves | Prior gates for that wave | **Each wave exit** | Wave C closed |

---

## Wave dependency sketch

```
G-DOC-01 (done)

Shared (progressive — clear for services IN the wave, not for all future services):
  G-AUTH-01  (contract bootstrap once, then reuse)
  G-ID-01
  G-XW-01
  G-ALIAS-01 (as touched)

Wave A — Course + Subject:
  G-CRS-01 → G-CRS-02   (Course Management only; mandated sequence)
  + G-AUTH-01 / G-ID-01 / G-XW-01 for Course and for Subject
  + G-AUTH-02 for Course Management only (`acd03.*`: Course write ≠ Curriculum write)
  + Subject Management: G-AUTH-01 ordinary checks on `acd04.*` — no G-AUTH-02

Wave B — Curriculum + Assessment: **COMPLETE / PASS (2026-12-05)**
  + G-AUTH-01 / G-ID-01 / G-XW-01 for both — PASS
  + G-MEM-01 — PASS
  + G-AUTH-02 for Curriculum (`acd03.*`) and Assessment (`acd09.*` resource-type separation) — PASS
  + Evidence: docs/reports/ACD_WAVE_B_IMPLEMENTATION_CLOSURE_REPORT.md

Wave C — Calendar + Learning Resources: **COMPLETE / PASS (2026-12-05)**
  + G-AUTH-01 / G-ID-01 / G-XW-01 for both — PASS
  + G-MEM-01 — PASS
  + G-CAL-01 (op split: roots/working-days/events → `acd01.*`; terms/semester/planning → `acd09.*`) — PASS
  + G-AUTH-02 for Calendar term-planning operations on `acd09.*` — PASS
  + G-LR-01 (lms07 only; no G-AUTH-02 shared ACD family) — PASS
  + Evidence: docs/reports/ACD_WAVE_C_IMPLEMENTATION_CLOSURE_REPORT.md

Wave D — Analytics page + startup: **COMPLETE / PASS (2026-12-05)**; **owner APPROVED ACD-WAVE-D (2026-12-06)**
  + G-AUTH-01 / G-ID-01 / G-XW-01 for Analytics — PASS
  + G-RAM-01 — PASS
  + G-EXP-01 (fail-closed export; View ≠ export) — PASS
  + Evidence: docs/reports/ACD_WAVE_D_IMPLEMENTATION_CLOSURE_REPORT.md

Wave E — headed proofs Batch/Timetable/Attendance: **PARTIAL (2026-12-06)**
  + G-AUTH-01 / G-ID-01 for Batch/Timetable/Attendance PG paths — PASS
  + Timetable scheduling/modification: G-AUTH-02 on `acd09.*` — PASS
  + Faculty allocation via `acd.section_faculty`: `acd05.*` — PASS
  + G-R04-02 (`adm09.*` cannot authorize timetable writes) — PASS
  + G-R04-01 replacement desks — PARTIAL (R05/R08/R10 E2E PASS; inventory complete; cutover HELD)
  + Evidence: docs/reports/ACD_WAVE_E_IMPLEMENTATION_CLOSURE_REPORT.md + docs/reports/ACD_G_R04_01_IMPLEMENTATION_EVIDENCE_REPORT.md
```


---

## Contradictions / unresolved (documentation-honest)

1. **Course RLS / tests vs V1.1:** G-CRS-01/02 closed — live DEV Course tables including `course_program_map` use `acd03.*`. Repo `V20261011` must still **not** be applied. `PostgresCourseRepositoryTest` live writes remain blocked when the resolved admin is COLLEGE_ADMIN (view-only on `acd03.*`) — separate fixture concern, not G-CRS-02 regression.  
2. **No single shared ACD auth jar:** Existing reusable *mechanism* is SQL `iam.has_permission` + CADM-style private copies. V1.1 allows one new shared helper if needed — **owner approval** when that task is assigned.  
3. **Gateway further changes:** Strip/reinject exists; ACD header fallbacks and HMAC-off modes remain risk — may require STOP before gateway edits.  
4. **Temporary R04 write deviation:** Explicit until G-R04-01 cutover; must not be misread as permanent policy.  
5. **Working tree:** Many unrelated dirty/untracked files exist on the branch; this pass only adds/updates ACD report docs listed in the completion report.

---

## Finish

**Documentation gates for Owner Decisions V1.1: closed.**  
**Implementation gates: open.** Wait for a separate implementation task.
