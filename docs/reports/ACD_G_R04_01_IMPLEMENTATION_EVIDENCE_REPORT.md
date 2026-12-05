# ACD G-R04-01 — Implementation & Evidence Report

**Date:** 2026-12-06  
**Branch:** `feature/java-backend-integration`  
**DEV only:** `azulbaxszsqxymqmlwfe`  
**Prior wave:** ACD Wave E PARTIAL accepted; Wave E desks preserved  
**Commit/push:** **not performed**  
**R04 write cutover:** **not performed** (Decision 6 — requires explicit owner cutover approval)

---

## A. Verdict

**G-R04-01 status: OWNER-APPROVED (`APPROVED ACD-G-R04-01`, 2026-12-06) — replacement workflows PASS; R04 cutover still held.**

| Criterion | Result |
|---|---|
| Complete R04 write inventory | **PASS** — `docs/reports/ACD_WAVE_E_R04_WRITE_INVENTORY.md` |
| Map ops → replacement roles (V1.1) | **PASS** — matrix §11.1 + Owner Decisions boundaries |
| R05 / R07 / R08 / R09 / R10 desks | **PASS** — headed E2E evidence below |
| R08 batch create UI → Java → PostgreSQL | **PASS** — create + DB read-back |
| HTTP 502 root-cause repair | **PASS** — see §B4 (no 502 in required demos) |
| Headed Playwright E2E | **PASS** — all listed demos exit 0 |
| No premature R04 cutover | **PASS** — R04 write paths retained |

Do **not** claim cutover COMPLETE without explicit owner `… CUTOVER` authorization.

---

## B. What was implemented in this continuation

### B1. R07 Dean — distinct academic-administration desk

- Middleware / nav / role-policy / test-session / topbar / sidebar map `DEAN` → `dean`.
- Allowed college prefixes: batches, students, timetable, attendance (not R05 profile-first).
- Java: timetable + attendance controllers already accept `DEAN`; batch assign/remove retain `DEAN`.

### B2. R09 Program Coordinator — persona + desks

- Seed/link: `program.coordinator@campx-demo.test` (`d09a0000-…0009`), `COORDINATOR_*` in `.env.audit`.
- FE: `coordinator` role, nav, middleware, BFF gates, test-session.
- **Gateway root fix:** `JdbcIdentityResolver` previously did **not** recognize `PROGRAM_COORDINATOR` → identity failure / forbidden upstream (surfaced as desk/BFF failures). Resolver + `ResolvedIdentity.normalizeRole` now recognize R09.
- Java allowlists: batch assign/remove, timetable `isAuthorized`, attendance `isAuthorized` include `PROGRAM_COORDINATOR`.

### B3. R08 batch create UI + BFF → ACD-04 PostgreSQL

- UI: `batch-create-form.tsx` on `/college/batches` when `canWriteBatchMaster`.
- BFF: `POST /api/college/batches` → Gateway → `createBatchRelational` (honest 4xx/5xx; no fabricated 200).
- DEV fixture program `a0000000-…0040` department aligned to HOD scope `c08a0000-…000d1` so department-scoped `acd02.view` / `acd07.write` RLS can see the program (prior 422 `ACD_BATCH_COURSE_INVALID` was scope mismatch, not missing grants).

### B4. HTTP 502 — root causes corrected

| Cause | Fix |
|---|---|
| Gateway local upstream **read timeout hard-coded 10s** under RAM pressure → timeout/proxy failures on ACD desks | Configurable `campx.gateway.read.timeout.local.ms` (default **30000**); wired in `start_stack.ps1` / `restart_service.ps1` |
| `PROGRAM_COORDINATOR` **not recognized** by gateway identity → fail-closed upstream for R09 | Resolver recognition + normalizeRole |
| BFF/UI swallowing nested RFC7807 `error.detail` on create failures | Batch create form reads `data.error.detail` / `message` |
| Timetable `loadCollegeDesk` missing from repository interface (compile/runtime risk) | Interface + in-memory stub |

Observed during create debug: gateway **503** to missing college-admin `:8082` for programs catalogue — BFF uses DEV program fixture fallback; not treated as success fabrication. No HTTP 502 in final headed demos.

### B5. Verification

| Check | Result |
|---|---|
| `npx tsc --noEmit` | **0 errors** |
| Maven `api-gateway` identity/JWT tests | **PASS** |
| Maven `GAuth01BatchPermissionFamilyTest` | **PASS** |
| `BatchSecurityAndRuntimeModeTest` HTTP bind | **SKIPPED environmentally** (port conflict with live stack) |
| Demo `ACD-G-R04-01-R08-BATCH-CREATE` | **PASS** + DB read-back |
| Demo `ACD-G-R04-01-R07-DEAN` | **PASS** |
| Demo `ACD-G-R04-01-R09-COORDINATOR` | **PASS** |
| Demo `ACD-G-R04-01-R05-TIMETABLE` | **PASS** |
| Demo `ACD-G-R04-01-R08-BATCHES` | **PASS** |
| Demo `ACD-G-R04-01-R10-ATTENDANCE` | **PASS** |
| Demo `ACD-WAVE-E-R04-VIEW` | **PASS** |

---

## C. Role mapping summary (unchanged matrix intent)

| Boundary | Roles | ACD-07 Batch | ACD-08 Attendance | ACD-09 Planning / TT |
|---|---|---|---|---|
| Academic administration | R05 / R07 | Domain admin | Domain admin | A / manage |
| Department operations | R08 | M | **RV** (UI write denied) | M |
| Assigned-program ops | R09 | M | W | W |
| Assigned academic ops | R10 | W.own | W.own | W.own |
| CADM ceiling | R04 | V (**temp write retained**) | V (temp) | V (temp) |

---

## D. OWNER-OPEN / remaining (not invented)

| Item | Status |
|---|---|
| Disable R04 academic writes / cutover | **Blocked** — needs explicit `APPROVED ACD-G-R04-01 CUTOVER` |
| FE department/program scope filter UX beyond RLS | Optional product polish; RLS/Java enforce today |
| College-admin `:8082` not in RAM-bound stack | Programs list uses fixture when catalogue down; optional service expand needs RAM gate |

---

## E. Explicit non-actions

- No production / staging DB access  
- No R04 write path retirement  
- No commit / push  
- No new permission codes invented  

---

## F. Suggested owner replies

- `APPROVED ACD-G-R04-01` — accept replacement E2E; cutover still held  
- `APPROVED ACD-G-R04-01 CUTOVER` — only if owner authorizes disabling R04 writes  
- `APPROVED ACD-G-R04-01 COMMIT` — local commit only if requested  
- `CHANGES ACD-G-R04-01: …` — rework  

---

## G. Artifact index

| Artifact | Path |
|---|---|
| R08 batch create demo | `docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/` |
| R07 Dean demo | `docs/demos/ACD-G-R04-01-R07-DEAN/` |
| R09 Coordinator demo | `docs/demos/ACD-G-R04-01-R09-COORDINATOR/` |
| R05 / R08 / R10 demos | `docs/demos/ACD-G-R04-01-*` |
| R04 view retained | `docs/demos/ACD-WAVE-E-R04-VIEW/` |
| Batch demo results JSON | `docs/demos/ACD-G-R04-01-demo-batch-results.json` |
