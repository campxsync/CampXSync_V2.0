# F2 Closure Report — HOD Department Mapping & Timetable Authorization

**Date:** 2026-12-06  
**Branch:** `feature/java-backend-integration`  
**Environment:** DEV only (`azulbaxszsqxymqmlwfe`)  
**Status:** **PARTIAL → headed DEV proof PASS** — code + unit + headed 10/10; await owner `APPROVED F2`  
**Commit/push:** **Not performed** (await owner authorization)  
**Headed evidence:** `docs/demos/F2-HOD-TIMETABLE-AUTH/DEMO.md` (2026-12-06T06:11:05Z) — **10 PASS / 0 FAIL**

---

## 1. Approved decisions implemented

| Decision | Implementation |
|---|---|
| D1 — HOD timetable CRUD within assigned department only | Timetable service binds CADM-04 department; create/edit/delete/view paths deny cross-department |
| D2 — CADM-04 owns authoritative HOD→department mapping | CADM-04 resolves from existing `core.departments.head_employee_id` (no new table); exposes consumption contract |
| Fail closed (missing / inactive / ambiguous) | CADM-04 returns 403 with `CADM04_HOD_SCOPE_*`; timetable maps to forbid |
| No duplicate mapping in ACD | Timetable consumes CADM-04 over HTTP; does not invent assignment store |
| Never trust client department ID | Client dept compared to CADM-04 assignment only; mismatch → deny |

---

## 2. Files inspected (minimum set)

- `docs/cadm/cadm-02/final_seven/ACADEMIC_MODULES_HOD_DEPARTMENT_SCOPE_CONTRACT.md`
- CADM-04 Blueprint V1.1 (external Documentation tree) §7
- `docs/reports/ACD_WAVE_E_R04_WRITE_INVENTORY.md` §F2
- `docs/reports/ACD_RBAC_CROSSWALK_VERIFICATION.md`
- `database/migrations/Scripts_V3.0/80_seed.sql` (HOD `acd09.*` grants)
- `database/migrations/Scripts_V3.0/60_rls.sql` (`timetables_*`, `timetable_entries_*`)
- CADM-04 `HodScopeAdapter`, `Cadm04Controller`, directory service
- Timetable `UserSecurityContext`, `TimetableController`, `PostgresTimetableRepository`, `TimetableDomainService`
- ACD-01 `PostgresCourseRepository.listHodDepartmentIds` (legacy D-02 host; retained for CADM-02/06)

---

## 3. Files created / modified

### Created
| Path | Purpose |
|---|---|
| `cadm-04-directory-service/.../assignment/HodDepartmentAssignment.java` | Assignment snapshot + resolution enum |
| `cadm-04-directory-service/.../assignment/HodAssignmentException.java` | Fail-closed errors |
| `cadm-04-directory-service/.../assignment/HodDepartmentAssignmentRepository.java` | Authoritative read from existing columns |
| `timetable-management-service/.../scope/HodDepartmentScopeClient.java` | Consumption interface |
| `timetable-management-service/.../scope/HttpCadm04HodDepartmentScopeClient.java` | CADM-04 HTTP client |
| `timetable-management-service/.../scope/HodDepartmentScopeException.java` | Client fail-closed errors |
| `timetable-management-service/.../scope/HodDepartmentAuthorization.java` | Resource-level dept checks |
| `.../F2HodTimetableAuthorizationTest.java` | F2 scenario unit tests |
| `.../HodDepartmentAssignmentUnitTest.java` | CADM-04 assignment unit tests |
| `docs/reports/F2_HOD_DEPARTMENT_TIMETABLE_AUTHORIZATION_REPORT.md` | This report |
| `docs/reports/F2_RBAC_CROSSWALK_RECONCILIATION.md` | RBAC reconciliation |

### Modified
| Path | Change |
|---|---|
| CADM-04 `HodScopeAdapter` | Local authoritative resolve (no ACD-01 HTTP) |
| CADM-04 `Cadm04DomainService` / `Cadm04Controller` | `GET .../hod-department-scope` contract |
| CADM-04 fail-closed / read-desk tests | Stub local repository |
| Timetable `UserSecurityContext` | `withDepartment` |
| Timetable `TimetableDomainService` | Bind CADM-04 scope; HOD create/edit/delete/view gates |
| Timetable `TimetableController` | Pass college identity; HOD-scoped routes; health before role gate |
| Timetable `PostgresTimetableRepository` | Dept enforce on entry write/delete; desk subject/section filter |
| `TimetableForbiddenException` | Coded constructor |

---

## 4. Database migrations / seed changes

| Item | Result |
|---|---|
| New tables | **None** (constraint: no invented structures) |
| DDL / RLS changes | **None** (no unapproved DDL) |
| `80_seed.sql` HOD grants | **Already consistent** — see RBAC reconciliation |

Physical mapping ownership remains `core.departments.head_employee_id` (written by college department admin flows). CADM-04 owns the **authoritative resolution + consumption contract**.

---

## 5. CADM-04 implementation details

**Derivation (unchanged columns):**  
`core.departments.head_employee_id` → `hrm.employees` → `iam.user_profiles.id` (= Auth user)

**Active filters:** department `status = ACTIVE`, employee `status = ACTIVE`, soft-delete nulls.

**Resolution outcomes:**

| Outcome | HTTP | Code |
|---|---|---|
| Exactly one active dept | 200 | `RESOLVED` + `departmentIds:[one]` |
| None | 403 | `CADM04_HOD_SCOPE_MISSING` |
| Only inactive rows | 403 | `CADM04_HOD_SCOPE_INACTIVE` |
| More than one active | 403 | `CADM04_HOD_SCOPE_AMBIGUOUS` |

**Contract:** `GET /api/v1/cadm/04/hod-department-scope` (Gateway → `:8110`)  
Identity from gateway headers only (`X-User-Id`, `X-Tenant-Id`, `X-College-Id`).

Legacy ACD-01 `GET /api/v1/courses/hod-department-scope` remains for CADM-02/06 until those consumers are migrated; F2 timetable path uses CADM-04 only.

---

## 6. ACD-09 (timetable / `acd09.*`) integration

Repo service: **ACD-05 Timetable** (`:8087`); matrix permission family: **`acd09.*`**.

For every HOD operation:

1. Authenticate (gateway identity headers)
2. Resolve CADM-04 assignment (`HttpCadm04HodDepartmentScopeClient`)
3. Bind `UserSecurityContext.departmentId` (never from client)
4. Verify resource (subject/section/entry/timetable dept) matches
5. Enforce `acd09.view|write|manage` catalogue gates (unchanged)
6. Deny outside assigned department

Applies to desk bootstrap, relational slot create/delete, legacy draft create/update/delete, `/department/{id}` view.

---

## 7. API contracts

| Contract | Owner | Consumers |
|---|---|---|
| `GET /api/v1/cadm/04/hod-department-scope` | CADM-04 (**new authoritative**) | Timetable (F2); directory internal |
| `GET /api/v1/courses/hod-department-scope` | ACD-01 (legacy D-02) | CADM-02, CADM-06 (unchanged this pass) |

---

## 8. RBAC changes

**None required.** HOD already holds:

- View: `acd09.view` (+ `acd09.view.all`)
- Create/Edit: `acd09.write`
- Delete: `acd09.manage`

See `docs/reports/F2_RBAC_CROSSWALK_RECONCILIATION.md`.

---

## 9. Test execution

| Suite | Result |
|---|---|
| `F2HodTimetableAuthorizationTest` (14 scenarios) | **PASS** |
| `GAuth01TimetablePermissionFamilyTest` | **PASS** |
| `TimetableControllerIntegrationTest` | **PASS** (after health-before-role fix) |
| `TimetableServiceTest` (targeted run) | **PASS** |
| CADM-04 `HodDepartmentAssignmentUnitTest` + fail-closed + read desks | **PASS** (`CADM04_EXIT=0`) |
| Full timetable module (earlier full run) | Integration 401s fixed; re-targeted suite EXIT=0 |
| Live DEV headed Playwright | **PASS** — `docs/demos/F2-HOD-TIMETABLE-AUTH/` (10/10); video `demo.webm` |
| Notes on deny probes | Other-dept root POST → BFF 403 (role); foreign subject slot → non-201 fail-closed |

F2 scenario coverage in unit tests:

| Scenario | Result |
|---|---|
| HOD views/creates/edits/deletes own dept | PASS |
| HOD views/creates/edits/deletes other dept | DENY |
| Missing / inactive / ambiguous assignment | DENY |
| Client manipulates department ID | DENY |
| Non-HOD roles unaffected | PASS |
| Missing college context | DENY |

---

## 10. Security / tenant isolation

- Tenant/college predicates on CADM-04 SQL
- Gateway HMAC still required when internal auth enabled
- Client department ID never authorizes
- RLS policies unchanged (college-scoped `perm_colleges` for timetable roots remains); Java resource gate enforces department for HOD
- **Note:** Department-only `iam.role_assignments` still yield empty `perm_colleges('acd09.view')` — Wave E college-null assignment seed remains the RLS practicality for desk root rows; F2 Java gate prevents cross-dept use of that college visibility

---

## 11. DEV deployment status

- Stack started; CADM-04 `:8110` + timetable `:8087` + gateway `:8080` + UI `:3000` healthy
- Headed runner: `node scripts/demo/f2_hod_timetable_auth_headed.mjs` → **10 PASS / 0 FAIL**
- Screenshots show HOD (R08) desk + “Timetable entry added successfully.”

---

## 12. Outstanding issues

1. CADM-02 / CADM-06 still call ACD-01 scope endpoint (legacy) — migrate in a follow-up if owner wants single consumer path.
2. Optional future: RLS policy extension for department-scoped timetable roots (requires DDL approval).
3. Foreign-subject deny returned gateway 500 (fail-closed, not 201) — prefer typed 403 in a polish pass.

---

## Definition of Done checklist

| Criterion | Status |
|---|---|
| CADM-04 owns authoritative mapping contract | **COMPLETE** |
| ACD timetable consumes CADM-04 | **COMPLETE** |
| HOD CRUD dept-scoped | **COMPLETE** (code + unit + headed create) |
| Cross-dept deny | **COMPLETE** (unit + headed deny probes) |
| Missing/invalid fail closed | **COMPLETE** (unit) |
| RBAC/seed reconciled | **COMPLETE** (no seed delta) |
| Automated tests | **COMPLETE** |
| Docs updated | **COMPLETE** |
| DEV verification headed | **COMPLETE** (10/10) |
