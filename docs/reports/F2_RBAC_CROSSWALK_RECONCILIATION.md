# F2 RBAC Crosswalk Reconciliation

**Date:** 2026-12-06 (re-verified for F2 corrective closure evidence)  
**Scope:** HOD (R08) timetable CRUD + CADM-04 assignment ownership  
**Sources:** Enterprise RBAC Matrix v3.0 §11.1; Part-B permission catalogue; `database/migrations/Scripts_V3.0/80_seed.sql`; live Java gates  
**Seed invent?** **No** — keys and HOD grants pre-existed; F2 adds resource-level dept gate only

---

## A. Triangulation — Matrix ↔ catalogue ↔ seed

| Artifact | HOD / ACD-09 fact | Evidence locus |
|---|---|---|
| Enterprise Matrix §11.1 | Academic Planning (**ACD-09** keys) — HOD **M** (Manage); department-scoped note | Matrix role posture R08 |
| Part-B / permission catalogue | Module `acd09` = Academic Planning; keys `view`, `view.all`, `view.own`, `write`, `write.own`, `manage`, `review`, `approve` | Catalogue module map (see `docs/reports/ACD_RBAC_CROSSWALK_VERIFICATION.md`) |
| `80_seed.sql` permission catalogue | Same `acd09.*` keys inserted | Lines **66–73** |
| `80_seed.sql` role identity | `('HOD', 'Head of Department', 'R08', 'staff', 'Department (assign with department_id)')` | Line **563** |
| `80_seed.sql` HOD→acd09 grants | `manage`, `review`, `view`, `view.all`, `write` | Lines **1581–1585** |
| Repo service numbering note | Timetable **service** is ACD-05 (:8087); matrix/RLS key family for timetable tables is **`acd09.*`** (Academic Planning) | `ACD_RBAC_CROSSWALK_VERIFICATION.md` §timetable dual-ID note — **keys follow matrix** |

### Exact HOD `acd09` grant set (seed)

```
('HOD', 'acd09.manage'),
('HOD', 'acd09.review'),
('HOD', 'acd09.view'),
('HOD', 'acd09.view.all'),
('HOD', 'acd09.write'),
```

| Operation | Matrix posture | Seed keys that satisfy Java gate | College-wide? |
|---|---|---|---|
| View | M includes view | `acd09.view` / `view.all` (+ write/manage supersets) | **No** — CADM-04 dept gate |
| Create | M | `acd09.write` / `manage` | **No** |
| Update | M | `acd09.write` / `manage` | **No** |
| Delete | M | `acd09.write` / `manage` (+ soft-delete path) | **No** |

**Not invented:** `acd09.write.own` exists in catalogue (line 73) but is **not** granted to HOD in seed — HOD uses `write`/`manage`. F2 did not add grants.

**Important:** `acd09.view` / `acd09.view.all` do **not** imply college-wide HOD timetable access after F2. Layer-2 CADM-04 department authorization is mandatory.

---

## B. Two authorization layers (must both pass)

1. **RBAC (Layer 1):** `UserSecurityContext.requireScheduleView|Write` → `iam.has_permission('acd09.*')`  
2. **Resource (Layer 2):** CADM-04 `hod-department-scope` → bind `departmentId` → subject/section/entry must match

Gateway aliases accepted for HOD identity: `HOD` / `R08` / `DEPARTMENT_HEAD` (and frontend bucket `hod`).

---

## C. D3 — Root timetable publish (documented limitation)

| Item | Status |
|---|---|
| Decision | Root `POST /api/college/timetable` remains **platform_admin-only** BFF role gate |
| Message | `Timetable root publish is not available for this role.` |
| F2 proof | **Must not** be cited as department-scope evidence |
| HOD publish path | Slot CRUD via `/api/college/timetable/entries` (+ department view BFF) under CADM-04 scope |

---

## D. Seed / matrix deltas applied by F2

| Change | Applied? |
|---|---|
| New permission keys | **No** |
| HOD grant additions/removals | **No** |
| Unrelated role grant edits | **No** |

---

## E. Verification table (re-check)

| Verification | Expected | Actual |
|---|---|---|
| Matrix vs catalogue vs seed (HOD acd09) | Exact consistency | **PASS** |
| HOD CRUD permission coverage | View/create/update/delete keys present | **PASS** |
| No college-wide HOD timetable via view.all alone | Dept gate required | **PASS** |
| No duplicate / invented keys | None | **PASS** |
| CADM-04 mapping not an acd09 key | Separate contract | **PASS** |
| D3 root publish separated | Documented limitation | **PASS** |
