# CADM-02 — Final Seven Story Closure Report

**Date:** 2026-12-02  
**Mode:** IMPLEMENT (D-02 Option 1 + D-04 + headed R08)  
**Branch:** `feature/java-backend-integration`  
**Environment:** DEV `azulbaxszsqxymqmlwfe` only  
**Target stories:** US-009 (Permission keys), US-015 (College overview S01), US-018 (Read-only + denial), US-019 (HOD limited view), US-031 (Required UI states), US-035 (Security / persona pack), US-037 (Full headed checklist)  
**Plain labels:** Head of Department (**HOD** / **R08**); College Admin User Management (**CADM-02**); Course Management Service (**ACD-01**)

---

## A. Executive verdict

**D-02 Option 1 delivered.** Academic Modules (hosted on **ACD-01**) publish read-only  
`GET /api/v1/courses/hod-department-scope` derived from existing columns (no new table).  
**CADM-02** consumes it fail-closed with multi-department `IN` filtering.  
**D-04** synthetic **HOD** / **R08** seed applied on DEV. Headed R08 verification **10/10 PASS**.

Escalation marked **RESOLVED:** `docs/cadm/cadm-02/final_seven/ACADEMIC_MODULES_CONTRACT_ESCALATION.md` → contract  
`docs/cadm/cadm-02/final_seven/ACADEMIC_MODULES_HOD_DEPARTMENT_SCOPE_CONTRACT.md`.

---

## B. What was done

1. **Contract MD** — request/response, derivation, caller, fail-closed rules.  
2. **ACD-01** — JDBC `listHodDepartmentIds`, controller literal route, unit tests (7).  
3. **CADM-02** — `HttpHodDepartmentScopeClient` (gateway-HMAC S2S, CADM-01 pattern); removed interim `iam.role_assignments.department_id` query; `departmentIds` list filter; honesty `departmentScopeSource`.  
4. **Tests** — CADM-02 limited-view + ACD-01 HOD unit; live Postgres HOD tests present (skip without JDBC guard).  
5. **D-04 seed** — person / employee / profile / HOD role / `head_employee_id` on one dept + other-dept user; `HOD_EMAIL` / `HOD_PW` in `.env.audit`.  
6. **Headed R08** — `docs/cadm/cadm-02/final_seven/evidence/r08_hod/` (DEMO.md, PNGs, video, JSON payloads).

---

## C. Story-by-story (Final Seven)

| Story | Plain name | Final status | R08 evidence |
|---|---|---|---|
| **US-009** | Permission keys | **COMPLETE** | Headed: limited posture; invite nav absent; matrix still covers view-only |
| **US-015** | College overview (S01) | **COMPLETE** | Headed: HOD reaches `/college/users`; Limited view posture |
| **US-018** | Read-only + denial | **COMPLETE** | Headed: no College Admin invite/manage; detail/out-of-scope refused |
| **US-019** | HOD limited view | **COMPLETE** | ACD-01 source string; list count=1 own dept; other-dept user not listed; detail 404 no existence |
| **US-031** | Required UI states | **COMPLETE** | Limited-view empty/scope path exercised; prior Panel-8 retained |
| **US-035** | Security / persona pack | **COMPLETE** | Live R08 cells via headed + Maven limited-view tests |
| **US-037** | Full headed checklist | **COMPLETE** | R08 film + checklist artifacts under `final_seven/evidence/r08_hod` |

**3 HELD stories (US-040–042): untouched.**

---

## D. Test counts (measured this pass)

| Suite | Before (reported baseline) | After (measured now) |
|---|---|---|
| CADM-02 Maven (`cadm-02-user-management-service`) | **69 / 69** | **75 / 75** (0 fail, 0 skip) — +6 HOD limited-view / parse tests |
| Frontend `npx tsc --noEmit` | **0 errors** | **0 errors** |
| Course Management (**ACD-01**) Maven | Conflicting historical **19/19** vs **46** — **not reconciled** | **121 tests, 0 failures, 36 skipped** (in-memory / guard-skipped live); includes **HodDepartmentScopeTest 7/7**. Live JDBC suite is env-sensitive (pooler); Option 1 join also proven via DEV SQL + headed call to ACD-01 |

---

## E. Headed R08 evidence

| Check | Result |
|---|---|
| HOD reaches User Administration | PASS |
| List limited to own department (1 item = HOD self) | PASS |
| Other-department user not listed | PASS |
| Out-of-department detail does not reveal existence (404 / null item) | PASS |
| Contacts masked (`h***@gmail.com`, `contactMasked: true`) | PASS |
| College Admin invite/manage not available | PASS |
| `departmentScopeSource` names ACD-01 contract | PASS |

Path: `docs/cadm/cadm-02/final_seven/evidence/r08_hod/DEMO.md`

---

## F. Story-count reconciliation

| Bucket | Previous | New | Notes |
|---|---|---|---|
| **COMPLETE** | 31 | **38** | +7 Final Seven |
| **PARTIAL** | 7 | **0** | Final Seven cleared |
| **N/A** | 1 | **1** | US-025 unchanged |
| **HELD** | 3 | **3** | US-040–042 untouched |
| **Total** | 42 | **42** | |

---

## G. Carry-over list

1. **College-admin `headUserId` naming** — field named `headUserId` actually stores an **employee** id; not fixed this pass.  
2. **Conflicting course-management-service historical test counts** (19 vs 46) — not reconciled; current measure is 121/0/36 under clean in-memory env.  
3. **No head-to-IAM-user resolver existed before this** — Option 1 endpoint is the first published resolver.  
4. **ACD-01 not in `start_stack.ps1`** — must be launched separately on **8083** with `CAMPX_PERSISTENCE_MODE=postgres` for CADM-02 S2S.  
5. **Live Postgres Maven for ACD-01** — skipped without `CAMPX_TEST_ENV` + JDBC; with JDBC, unrelated RLS/pooler tests can fail (pre-existing / env). HOD live class skips cleanly when seed/guard missing.  
6. **HOD list currently shows HOD self only** in seed — enough to prove scope; additional in-dept peers optional for richer films.

---

## H. Governance

- Local commit allowed for this IMPLEMENT task; **no push**.  
- No new tables, migrations, gateway routes, RBAC matrix changes, or other six Academic services touched.
