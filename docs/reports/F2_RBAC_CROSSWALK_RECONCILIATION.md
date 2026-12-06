# F2 RBAC Crosswalk Reconciliation

**Date:** 2026-12-06  
**Scope:** HOD (R08) timetable CRUD + CADM-04 assignment ownership  
**Sources:** Enterprise RBAC Matrix v3.0 §11.1; `80_seed.sql`; Part-B permission map; live Java gates

---

## A. Existing RBAC crosswalk verification

| Check | Evidence | Result |
|---|---|---|
| Canonical HOD role | `iam.roles` seed `('HOD', 'Head of Department', 'R08', ...)` | **Exact** |
| Gateway aliases | `HOD` / `R08` / `DEPARTMENT_HEAD` | **Exact** |
| Matrix ACD-09 Academic Planning — HOD | **M** (Manage) | **Aligned** with write+manage grants |
| Seed HOD `acd09.*` | `view`, `view.all`, `write`, `manage`, `review` | **Exact** in `80_seed.sql` |
| Permission ownership | Module `acd09` Academic Planning | **Exact** |
| CRUD coverage | view / write / write / manage | **All four covered** |
| Department scope in matrix | Role note: “Department (assign with department_id)” | **Documented**; enforced in F2 Java |
| Tenant/college isolation | RLS + JWT claims + CADM-04 predicates | **Preserved** |
| Matrix vs seed consistency for HOD `acd09` | Keys present in both catalogue and grants | **Exact consistency** |

**Important:** `acd09.view` / `acd09.view.all` do **not** imply college-wide HOD access after F2. Resource-level CADM-04 department gate is independent.

---

## B. Permission-to-service mapping (evidence-backed)

| Capability | Permission family (canonical keys) | Enforcement |
|---|---|---|
| View timetable | `acd09.view` \| `acd09.view.all` \| `acd09.view.own` (+ write/manage/review as supersets) | Timetable `requireScheduleView` + HOD dept gate |
| Create timetable / slots | `acd09.write` \| `acd09.manage` \| `acd09.write.own` | `requireScheduleWrite` + HOD dept gate |
| Edit timetable / slots | `acd09.write` \| `acd09.manage` \| `acd09.write.own` | Same + existing-entry dept assert |
| Delete timetable / slots | `acd09.manage` (delete policy) / write path for soft-delete entry | `requireScheduleWrite`/`manage` + HOD dept gate |
| Resolve HOD department | CADM-04 assignment contract (not an `acd09` key) | CADM-04 `GET .../hod-department-scope` |

No new permission keys invented.

---

## C. Two authorization layers (F2)

1. **RBAC permission** — Does the HOD hold `acd09.*` for the operation?  
2. **Resource-level** — Does the timetable resource belong to the CADM-04 assigned department?

Both must succeed. A valid CRUD permission never opens another department.

---

## D. Seed / matrix deltas

| Change | Applied? |
|---|---|
| New permission keys | **No** |
| HOD grant additions | **No** (already complete) |
| Unrelated role grant edits | **No** |
| Remove `acd09.view.all` from HOD | **No** — retained for RLS draft visibility; Java dept gate constrains HOD |

---

## E. Verification table

| Verification | Expected | Actual |
|---|---|---|
| RBAC Matrix vs seed (HOD acd09) | Exact consistency | **PASS** |
| HOD CRUD permissions | All four covered | **PASS** |
| Department scope | Explicitly enforced | **PASS** (Java F2) |
| CADM-04 mapping ownership | Documented | **PASS** |
| ACD-09 (timetable) enforcement | Documented + tested | **PASS** (unit) |
| Other role grants | No unintended changes | **PASS** |
| Tenant isolation | Verified | **PASS** (predicates; live pen suite not re-run) |
