# CADM-02 Wave C Final — D-02 / D-04 Contract Boundary

**Date:** 2026-12-02  
**Owner decisions preserved:** D-02 **Option A**; D-04 **conditional** on D-02 contract

---

## Boundary statement (mandatory wording)

> **Read-only refers to CADM-02's consumption of the authoritative Academic Modules department-scope contract. It does not restrict HOD's academic permissions within Academic Modules.**

CADM-02 must only consume authorised department scope to enforce limited College User Management view. CADM-02 must **not** change academic structures, modify HOD academic permissions, become SoT for HOD academic assignments, or impose new restrictions on HOD academic responsibilities.

---

## Confirmed truths (rechecked Wave C final)

| Assertion | Status |
|---|---|
| D-02 Option A remains approved | **Yes** — not reopened |
| Academic Modules owns authoritative HOD→department scope | **Yes** — contract still **UNAVAILABLE** |
| CADM-02 consumes read-only when contract exists | **Yes** — consumer design only |
| Interim `iam.role_assignments.department_id` not promoted | **Yes** |
| `core.departments.head_employee_id` / `iam.department_access` not substituted | **Yes** |
| R08 not seeded | **Yes** |
| D-04 remains conditional | **Yes** |

---

## HOD UI / BFF readiness (intact, no seed)

| Check | Result |
|---|---|
| Distinct `hod` role bucket | **PASS** — `resolve-role.ts` |
| Not silently mapped to `faculty` | **PASS** |
| BFF `CADM02_VIEW_ROLES` includes `hod` | **PASS** |
| Manage/history still college_admin only | **PASS** |
| Routes limited to `/college/users*` | **PASS** — middleware |
| No faculty desk inheritance | **PASS** — nav/middleware |
| Live R08 headed dept-scope | **BLOCKED** — D-02 contract + D-04 seed |

Evidence: `wave_c/HOD_UI_BFF_READINESS.md`, `wave_c/ACADEMIC_MODULES_CONTRACT_DEPENDENCY.md`

---

## External dependency

**Academic Modules** must deliver and verify the HOD→department scope read contract before D-04 seed and US-019 / R08 acceptance cells can close.
