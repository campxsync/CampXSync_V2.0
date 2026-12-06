# F2 Post-Commit Corrective Pass Report

**Date:** 2026-12-06  
**Branch:** `feature/java-backend-integration`  
**Environment:** DEV only (`azulbaxszsqxymqmlwfe`)  
**Baseline commit (preserved):** `14a01f2a` — `feat(domain): CADM-04 owns HOD department scope for ACD-09 timetable`  
**Overall status:** **PARTIAL** (corrective acceptance criteria verified in DEV; awaiting owner `APPROVED F2-CORRECTIVE` / commit phrase)

---

## 1. Existing commit and working-tree baseline

| Item | Status |
|---|---|
| Baseline F2 commit | `14a01f2a` preserved (no amend / reset) |
| Branch | `feature/java-backend-integration` |
| This pass | Additive corrective changes on working tree (not yet committed) |

---

## 2. Root cause of the HTTP 500 — **COMPLETE**

**Path:** HOD UI → BFF `/api/college/timetable/entries` → Gateway → ACD-09 `createSlotRelational` → Postgres.

**Cause:** `ensureSectionFacultyAssignment` ran **before** HOD department-scope enforcement. For a foreign / non-visible subject (or invalid section FK), the section_faculty INSERT failed with SQL/FK noise, wrapped as `RuntimeException`, mapped by the controller to **HTTP 500**. Authorization denial never surfaced as typed **403**.

**Secondary list-read defect (blocking persistence proof):** `findSlotResponsesByVersionId` selected `core.rooms.room_number`, which does not exist (columns are `code` / `name`) → SQLException → 500 on GET list.

**Corrections:**
1. Enforce CADM-04 department scope inside `saveEntry` **before** section_faculty upsert; remove premature ensure from `createSlotRelational`.
2. On HOD-scoped FK failure after gate, map to `ACD_TIMETABLE_HOD_DEPARTMENT_DENIED` (403).
3. Fix room join to `COALESCE(r.code, r.name)`.
4. BFF maps nested Java `error.errorCode` / `error.message` into RFC7807 `detail` / `errorCode`.
5. Relational PUT/DELETE `/entries/{id}` + BFF routes for CRUD matrix.

---

## 3. Files changed and reasons

| Path | Reason |
|---|---|
| `TimetableDomainService.java` | Reorder create; add `updateSlotRelational` |
| `PostgresTimetableRepository.java` | Dept gate before side effects; room column fix; HOD FK→403 |
| `TimetableController.java` | Relational PUT/DELETE; safer slot list DTO; RFC7807 fields |
| `InMemoryTimetableRepository.java` | Mirror HOD resource gate for unit tests |
| `F2HodTimetableAuthorizationTest.java` | Relational CRUD + mapping-change tests |
| `frontend/.../entries/route.ts` | Surface typed denial codes |
| `frontend/.../entries/[id]/route.ts` | PUT/DELETE BFF |
| `frontend/.../department/[departmentId]/route.ts` | Dept-view proxy for Java scope proof |
| `timetable-grid.tsx` | `data-testid` / `data-version-id` for headed contracts |
| `scripts/demo/f2_hod_timetable_auth_headed.mjs` | Corrective headed proof (dept-scope codes) |
| Docs / this report | Evidence + handover |

---

## 4. CADM-04 mapping implementation and evidence — **COMPLETE**

Unchanged ownership: `core.departments.head_employee_id` → employees → `iam.user_profiles`.  
Contract: `GET /api/v1/cadm/04/hod-department-scope`.  
Unit: `HodDepartmentAssignmentUnitTest` PASS.  
Headed: other-dept view returns `ACD_TIMETABLE_HOD_DEPARTMENT_DENIED` after CADM-04 bind.

---

## 5. ACD-09 authorization implementation and evidence — **COMPLETE**

Two layers preserved: RBAC `acd09.*` + CADM-04 department resource gate.  
Client department IDs never authorize.  
Headed foreign-subject create: **403** + `errorCode=ACD_TIMETABLE_HOD_DEPARTMENT_DENIED` (not 500).

---

## 6. HOD CRUD acceptance matrix

| Operation | Own department | Other department |
|---|---|---|
| View | **ALLOW** (200 department BFF) | **DENY** 403 `ACD_TIMETABLE_HOD_DEPARTMENT_DENIED` |
| Create | **ALLOW** 201 + list idSeen=true | **DENY** 403 `ACD_TIMETABLE_HOD_DEPARTMENT_DENIED` |
| Edit | **ALLOW** 200 | **DENY** fail-closed 404/403 |
| Delete | **ALLOW** 200 + soft-delete DB | **DENY** 403 `ACD_TIMETABLE_HOD_DEPARTMENT_DENIED` |

DB soft-delete confirmation (DEV): slot `24021800-3b50-4d59-82d4-a5effaee0af4` `deleted_at` set after headed delete.

---

## 7. RBAC crosswalk reconciliation — **COMPLETE**

No new keys. Prior `docs/reports/F2_RBAC_CROSSWALK_RECONCILIATION.md` remains valid: HOD has `acd09.view|write|manage`; college-wide privilege blocked by resource gate.

---

## 8. Mapping lifecycle and isolation test results

| Scenario | Result |
|---|---|
| Active assignment | PASS (unit + headed own CRUD) |
| Missing / inactive / ambiguous | PASS (`F2HodTimetableAuthorizationTest` + CADM-04 unit) |
| Mapping change | PASS (`mappingChangeAffectsSubsequentAuthorization`) |
| Client dept manipulation | PASS (unit + headed other-dept view) |
| Cross-college missing college | PASS (unit) |
| Cross-tenant | PARTIAL — predicates preserved; live pen suite not re-run this pass |

---

## 9. Regression test results

| Suite | Result |
|---|---|
| `F2HodTimetableAuthorizationTest` | PASS |
| `HodDepartmentAssignmentUnitTest` | PASS |
| `TimetableRelationalServiceTest` | PASS |
| `frontend` `tsc --noEmit` | PASS |

---

## 10. Updated headed DEV demonstration — **COMPLETE**

- Runner: `node scripts/demo/f2_hod_timetable_auth_headed.mjs`
- Evidence: `docs/demos/F2-HOD-TIMETABLE-AUTH/DEMO.md` — **13 PASS / 0 FAIL**
- Video / screenshots under `docs/demos/F2-HOD-TIMETABLE-AUTH/`

Root POST BFF role-gate is recorded as a **note only** — department-scope proof uses department view + entries APIs.

---

## 11. Outstanding issues

| Item | Status |
|---|---|
| Commit / push of corrective pass | **NOT STARTED** (await owner) |
| CADM-02/06 still on legacy ACD-01 scope host | Known residual (out of F2 corrective scope) |
| Live cross-tenant penetration suite | Not re-run this pass |
| Foreign edit of non-existent id returns 404 before dept message | Acceptable fail-closed; delete path returns typed 403 |

**Do not claim F2 COMPLETE for production release** until owner approves this corrective evidence and authorizes commit.
