# Academic Modules — Final Contract-Delivery Escalation (CADM-02 D-02)

**Date:** 2026-12-02  
**Status:** **RESOLVED**  
**Resolution contract:** [`ACADEMIC_MODULES_HOD_DEPARTMENT_SCOPE_CONTRACT.md`](./ACADEMIC_MODULES_HOD_DEPARTMENT_SCOPE_CONTRACT.md)  
**Owner decision preserved:** D-02 Option A (Academic Modules authoritative); Option 1 (derive from existing columns; no new table).

---

## Verdict (updated)

D-02 Option 1 is **implemented** on Course Management Service (**ACD-01**, port **8083**):

| Item | Status |
|---|---|
| Contract document | **DELIVERED** — `ACADEMIC_MODULES_HOD_DEPARTMENT_SCOPE_CONTRACT.md` |
| Endpoint | `GET /api/v1/courses/hod-department-scope` (literal before `{id}`) |
| Derivation | `core.departments.head_employee_id` → `hrm.employees` → `iam.user_profiles` |
| CADM-02 consumer | Fail-closed multi-dept list; interim IAM query **removed** |
| D-04 synthetic Head of Department (**HOD** / **R08**) seed | **EXECUTED** (DEV only) |
| Headed R08 verification | **PASS** — `final_seven/evidence/r08_hod/DEMO.md` |

---

## Historical note (pre-resolution)

This escalation previously recorded **CONTRACT NOT FOUND**. That finding remains historically accurate for the pre-implement audits; it is superseded by the Option 1 delivery linked above.

Carry-over items (not blockers for resolution):

1. College-admin writer field named `headUserId` actually stores an **employee** id (not fixed this pass).  
2. Conflicting historical course-management-service test counts (19 vs 46) — not reconciled; current measure reported in closure report.  
3. No head-to-IAM-user resolver existed before this Option 1 endpoint.
