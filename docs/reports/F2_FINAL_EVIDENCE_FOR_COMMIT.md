# F2 Final Evidence Pack — Ready for Commit Approval

**Date:** 2026-12-06  
**Branch:** `feature/java-backend-integration`  
**Baseline (preserved):** `14a01f2a` — do not amend  
**Owner:** `APPROVED F2-CORRECTIVE` (commit held until explicit commit phrase)  
**Environment:** DEV (`azulbaxszsqxymqmlwfe`) only  

---

## 1. RBAC crosswalk reconciliation — **COMPLETE**

Authoritative write-up: `docs/reports/F2_RBAC_CROSSWALK_RECONCILIATION.md`

| Source | Evidence |
|---|---|
| Enterprise Matrix §11.1 | HOD (R08) Academic Planning **M**; department-scoped |
| Permission catalogue | Module `acd09` keys `view|view.all|view.own|write|write.own|manage|review|approve` |
| `80_seed.sql` catalogue | Lines **66–73** (`acd09.*`) |
| `80_seed.sql` role | Line **563** `HOD` / `R08` / “Department (assign with department_id)” |
| `80_seed.sql` HOD grants | Lines **1581–1585**: `acd09.manage|review|view|view.all|write` |
| Invented keys / new grants | **None** |
| Layer split | RBAC `acd09.*` ≠ CADM-04 department scope |

**D3 limitation (separate):** BFF `POST /api/college/timetable` remains platform_admin-only (`Timetable root publish is not available for this role.`). Not used as dept-scope proof.

---

## 2. Missing / inactive / ambiguous fail-closed — **COMPLETE**

| Test | Suite | Result |
|---|---|---|
| `hodMissingAssignment_deny` | `F2HodTimetableAuthorizationTest` | PASS (403 / HOD_SCOPE) |
| `hodInactiveAssignment_deny` | same | PASS (`CADM04_HOD_SCOPE_INACTIVE`) |
| `hodAmbiguousAssignment_deny` | same | PASS (`CADM04_HOD_SCOPE_AMBIGUOUS`) |
| `requireSingleDepartment_failClosedWhenMissing` | `HodDepartmentAssignmentUnitTest` | PASS |
| `adapterFailsClosedOnInactive` | same | PASS |
| `consumptionContractFailsClosedOnAmbiguous` | same | PASS |
| Contract codes | `docs/cadm/cadm-04/HOD_DEPARTMENT_ASSIGNMENT_CONTRACT.md` | Documented |

Surefire: F2 suite **tests=22 failures=0 errors=0**; CADM-04 suite **tests=8 failures=0 errors=0**.  
Capture: `docs/reports/_f2_closure_evidence_tests.txt`

---

## 3. Cross-tenant and cross-college isolation — **COMPLETE** (unit + predicates)

| Control | Evidence |
|---|---|
| CADM-04 SQL | `WHERE d.tenant_id = ? AND d.college_id = ? AND up.id = ?` in `HodDepartmentAssignmentRepository` |
| `crossTenantResolve_failClosedMissing` | CADM-04 unit PASS → `CADM04_HOD_SCOPE_MISSING` |
| `crossCollegeResolve_failClosedMissing` | CADM-04 unit PASS → `CADM04_HOD_SCOPE_MISSING` |
| `crossCollegeMissingCollegeContext_deny` | Timetable unit PASS |
| `crossCollegeWrongCollegeAssignment_deny` | Timetable unit PASS |
| `crossTenantContext_cannotReuseOwnDepartmentBinding` | Timetable unit PASS (403) |
| Live RLS / pen suite | **Not re-run** — owner-recorded: live penetration testing was not rerun; cross-tenant and cross-college evidence is **unit tests + SQL predicates** only |

---

## 4. Prior corrective headed proof (still valid)

`docs/demos/F2-HOD-TIMETABLE-AUTH/DEMO.md` — **13 PASS / 0 FAIL**  
Foreign-subject create: **403** `ACD_TIMETABLE_HOD_DEPARTMENT_DENIED` (not 500).  
Own CRUD + list read-back + soft-delete DB verified.

---

## 5. Change summary for commit (when authorized)

**Intent:** Correct F2 authorization failure surfacing and complete CRUD/isolation evidence without redesign.

### Java — timetable (`acd09` service :8087)
- Dept-scope **before** `section_faculty` side effects (fixes HTTP 500 → typed 403)
- Relational PUT/DELETE `/entries/{id}`
- Slot list DTO + `core.rooms` column fix (`code`/`name`)
- RFC7807-compatible error fields
- Unit tests: relational CRUD, mapping change, cross-tenant/college

### Java — CADM-04
- Isolation unit tests (cross-tenant / cross-college / null identity)
- Mapping ownership unchanged (existing columns only)

### Frontend BFF
- Typed denial mapping on entries
- `entries/[id]` PUT/DELETE
- `department/[departmentId]` GET proxy
- Timetable desk `data-testid` / `data-version-id` contracts

### Docs / demo
- Corrective headed runner + DEMO
- RBAC crosswalk re-verified with seed line cites
- `F2_CORRECTIVE_PASS_REPORT.md`, this pack

### Explicitly unchanged
- Baseline commit `14a01f2a`
- No new tables / permission keys / seed invent
- D3 root publish BFF role gate

---

## 6. Suggested commit message (on owner commit phrase)

```
fix(domain): F2 HOD timetable auth returns typed 403 and completes isolation evidence

Enforce CADM-04 department scope before section_faculty side effects; prove
fail-closed mapping and cross-tenant/college isolation. Preserve 14a01f2a.
```

---

## 7. Owner next phrase

| Action | Phrase |
|---|---|
| Commit corrective delta only | `APPROVED F2-CORRECTIVE COMMIT` |
| Rework | `CHANGES F2-CORRECTIVE: …` |

**No push** unless separately instructed.
