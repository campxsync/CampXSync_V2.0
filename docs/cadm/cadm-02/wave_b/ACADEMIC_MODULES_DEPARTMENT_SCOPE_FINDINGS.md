# CADM-02 Wave B — Academic Modules Department-Scope Findings (D-02)

**Date:** 2026-12-02  
**Mode:** INVESTIGATE (read-only; no contract invented)  
**Baseline commit:** `a275701`  
**DEV:** `azulbaxszsqxymqmlwfe` (`ACTIVE_HEALTHY`)

---

## Classification

# CONTRACT NOT FOUND

*(Secondary framing: **CONTRACTS CONTRADICT** among non-authoritative candidates — US-019/Blueprint “Academic Modules” vs IAM interim vs `core.departments.head_employee_id`. Primary label remains NOT FOUND for the required Academic Modules read contract.)*

No authoritative **Academic Modules** API, DTO, gateway route, or read contract was found that supplies HOD (R08) person → department scope for CADM-02 limited view.

Wave B deepens Wave A (`docs/cadm/cadm-02/evidence/US019_ACADEMIC_MODULES_CONTRACT.md`) by inventorying **competing non-authoritative candidates**. None of those candidates may be silently promoted.

### Frontend / gateway readiness gaps (even after D-02)

| Gap | Evidence | Impact |
|---|---|---|
| BFF view allow-list omits HOD | `frontend/src/app/api/college/users/route.ts` — `CADM02_VIEW_ROLES = college_admin \| principal \| registrar` | Seeded HOD still blocked at BFF until allow-list + role bucket fixed |
| HOD folded to `faculty` UI role | `resolve-role.ts` maps `HOD` → `faculty` | No distinct limited-view CADM-02 bucket (unlike Wave A `principal`) |
| Gateway does not forward `X-Department-Id` | `ReverseProxyHandler` injects user/tenant/college/role only | CADM-02 re-queries IAM in JDBC (by design today) |

---

## Answers to investigation questions

| # | Question | Finding |
|---|---|---|
| 1 | Which service owns department **assignment** (HOD↔dept)? | **NOT FOUND** as Academic Modules. Competing: IAM `role_assignments.department_id` (CADM-02 interim consumer); college-admin COL-02 writes `core.departments.head_employee_id` to **`hrm.employees`** (not IAM profile / Auth user). |
| 2 | Which service owns the authoritative **department identifier**? | Master row store is `core.departments` (tenant-scoped UUID). Writers include `college-admin-service` `PostgresDepartmentRepository`. Academic services **consume** department IDs (FK / filters / `X-Department-Id`) but do not publish CADM-02 HOD scope. |
| 3 | How is a user's HOD assignment represented? | Role catalogue: `iam.roles` code `HOD` / `R08`. Live DEV assignments: **`hod_assignments = 0`**. Organizational head column: `core.departments.head_employee_id` → **`with_head = 0`** on DEV (57 departments). |
| 4 | How is department scope supplied downstream? | Academic services: request header `X-Department-Id` and/or body/query `departmentId` (caller-supplied / gateway-forwarded). CADM-02: SQL on `iam.role_assignments.department_id` for HOD/R08 only (`Cadm02DomainService.loadActorDepartmentId`). |
| 5 | How is tenant scope preserved? | CADM-02: `UserSecurityContext` + college scope from verified gateway identity (`CollegeScopeGuard`). DB FKs on `core.departments` / IAM tables are `(tenant_id, id)`. Academic services typically take `tenantId` from gateway headers. |
| 6 | How does CADM-02 consume that scope? | Interim only: filter list/detail to profiles whose `iam.user_profiles.department_id` equals actor HOD assignment `department_id`; mask contacts; refuse out-of-dept detail without revealing existence. Source string exposed as `departmentScopeSource = iam.role_assignments.department_id (interim; Academic Modules NOT FOUND)`. |
| 7 | Which backend component enforces department restrictions? | `Cadm02DomainService.listUserMaps` / `getUser` when `Cadm02PermissionMatrix.isLimitedViewActor` (R08/HOD). Not Academic Modules. |

---

## Evidence — Academic Modules gap

| Probe | Result | Path / query |
|---|---|---|
| Academic Modules HOD-scope API | **NOT FOUND** | Searched `services/academic-services/**` — course/curriculum/subject/batch/calendar/timetable consume dept IDs; no HOD assignment feed for CADM-02 |
| Blueprint requirement | Academic structures / R08 limited scope attributed to Academic Modules | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CampXSync_CADM-02_Detailed_Blueprint_V1.1.md` |
| CSV AC US-019 (1) | “Department scope is read-only from Academic Modules” | `docs/user-stories/CampXSync_CADM-02_User_Stories.csv` |
| Step 0 | R08 scope from Academic Modules; no HOD seed | `docs/cadm/cadm-02/STEP0_REPORT.md` |
| Wave A stop | Contract NOT FOUND; interim not promoted | `docs/cadm/cadm-02/evidence/US019_ACADEMIC_MODULES_CONTRACT.md` |

---

## Competing candidates (explicitly NOT authoritative)

### C1 — CADM-02 interim IAM assignment scope

```text
SELECT ra.department_id
FROM iam.role_assignments ra
JOIN iam.roles r ON r.id = ra.role_id
WHERE ra.user_id = ? AND HOD/R08 AND ra.department_id IS NOT NULL
```

- **Code:** `services/administration-services/cadm-02-user-management-service/.../Cadm02DomainService.java` (`loadActorDepartmentId`, `listUsers` `departmentScopeSource`)
- **Status:** Interim implementation only. Prompt + Wave A forbid silent promotion.
- **DEV:** 0 HOD/R08 assignments.

### C2 — College Admin departments head employee

- **Table:** `core.departments.head_employee_id`
- **Owner writer:** `college-admin-service` `PostgresDepartmentRepository` — validates head against **`hrm.employees`**, not `iam.user_profiles`
- **DEV:** 57 departments, **0** with `head_employee_id` set
- **Not** an Academic Modules contract; wrong identity domain for CADM-02 Auth/profile users without an approved mapping

### C3 — `iam.department_access`

- Columns: `user_id`, `department_id`, `access_level` (`READ`/`WRITE`/`ADMIN`)
- RLS keyed to `adm09.*` permission helpers
- **DEV:** **0** rows
- No CADM-02 consumer; not documented as R08 HOD scope source

### C4 — Academic inbound department-sync ACK

- Example: `POST /api/v1/courses/events/department-sync` returns ACK — event ingest, not HOD person→dept read API for CADM-02

---

## What is missing (minimum contract fields from US-019 ACs only)

Required **read-only** Academic Modules (or owner-approved substitute) contract must allow CADM-02 to:

1. Resolve the authenticated HOD user’s **authorised department id(s)** for the active tenant/college.
2. Filter college user list/detail to that department without revealing out-of-department existence.
3. Remain **read-only** (no CADM-02 write of academic structures).
4. Preserve tenant isolation.

Suggested interface shape (documentation only — **not implemented**):

| Field | Purpose |
|---|---|
| `tenantId` | Tenant isolation |
| `collegeId` | College scope |
| `userId` / `personId` | HOD identity (must map to CADM-02 actor) |
| `departmentId` | Authoritative department UUID (`core.departments.id` or Academic Modules equivalent) |
| `asOf` / validity | Optional assignment window |

---

## Owner / service that must provide it

| Option | Owner |
|---|---|
| A. Publish Academic Modules HOD-scope read API | Academic Modules service owner |
| B. Approve interim `iam.role_assignments.department_id` as Release-1 source of truth | Product owner (D-02) |
| C. Approve alternate source (e.g. mapped `head_employee_id` ↔ IAM user) with written contract | Owner + HRM/CADM departments + IAM |

Until A, B, or C is decided, **do not seed R08** as if any candidate were authoritative (D-04 blocked).

---

## Affected CADM-02 stories

| Story | Impact |
|---|---|
| US-019 | AC (1) blocked; limited-view code exists against interim only |
| US-009 | R08 view-key live proof blocked (no HOD assignment) |
| US-015, US-018 | R08 headed cells open |
| US-031, US-035, US-037 | R08 limited / persona / checklist cells open |

---

## Minimum owner decision required

1. **Choose scope source:** Academic Modules contract **or** approve interim IAM `role_assignments.department_id` **or** approve a different documented source.  
2. Only after (1): authorize synthetic R08 seed (D-04) and headed verification.

**Workstream B (R08 seed): STOPPED** — no authoritative usable contract.
