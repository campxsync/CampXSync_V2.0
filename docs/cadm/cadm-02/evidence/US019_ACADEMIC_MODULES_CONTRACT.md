# CADM-02-US-019 — Academic Modules department-scope contract (Wave A)

**Date:** 2026-12-01  
**Finding:** **NOT FOUND**

## Search summary

No authoritative Academic Modules API/schema was found that owns **HOD (R08) person → department assignment** for CADM-02 limited view.

CADM-02 continues to expose interim source:

`departmentScopeSource = iam.role_assignments.department_id (interim; Academic Modules NOT FOUND)`

## Stop condition

Do **not** invent a competing department-scope contract. Do **not** seed R08 as if the interim field is authoritative without owner approval (D-02 / D-04).

## Blocked acceptance criteria

| AC | Status |
|---|---|
| (1) Department scope read-only from Academic Modules | **Blocked** — contract NOT FOUND |
| (2)–(4) Out-of-dept deny, contact mask, no edit | Implemented against interim source; headed R08 **NOT VERIFIED** (no seed) |
| Stitch side-by-side | Covered in Wave A index for list chrome; R08 limited state still open |

## Owner decision required

Approve interim `iam.role_assignments.department_id` **or** supply Academic Modules read contract, then authorize R08 synthetic seed.
