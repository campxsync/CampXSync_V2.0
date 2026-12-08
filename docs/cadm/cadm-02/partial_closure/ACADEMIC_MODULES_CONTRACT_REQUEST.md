# Academic Modules — HOD Department-Scope Contract Request (CADM-02 D-02)

**Date:** 2026-12-02  
**Requester:** CADM-02 closure (College User Management)  
**Owner decision preserved:** D-02 Option A — Academic Modules is authoritative  
**Status:** **CONTRACT UNAVAILABLE** in-repo and in DEV (`azulbaxszsqxymqmlwfe`) as of this date

---

## Why CADM-02 needs this

US-019 (and R08 cells in US-009 / US-015 / US-018 / US-031 / US-035 / US-037) require HOD limited view scoped to authorised department(s). CADM-02 must **consume** that scope read-only. It must **not** become SoT for HOD academic assignments or alter Academic Modules permissions.

> Read-only refers to CADM-02's consumption of the authoritative Academic Modules department-scope contract. It does not restrict HOD's academic permissions within Academic Modules.

---

## Minimum interface (proposed)

| Item | Requirement |
|---|---|
| Transport | Via API Gateway → Academic Modules service (no frontend→DB) |
| Auth | Gateway-verified tenant, college, user identity (HMAC path) |
| Method | `GET` (read-only) |
| Suggested path | `/api/v1/academic/.../hod-department-scope` (exact path owned by Academic Modules) |
| Inputs | Authenticated `userId` (or personId mapping), `tenantId`, `collegeId` from gateway claims — **not** client-supplied college overrides |
| Success body | `{ tenantId, collegeId, userId, departmentIds: UUID[], validFrom?, validTo?, sourceRevision? }` |
| Empty scope | Explicit empty `departmentIds: []` (CADM-02 shows limited empty copy; does not invent scope) |
| Errors | 401/403 without leaking other departments; 404 only if actor unknown per Academic Modules rules |
| Isolation | Strict tenant + college; never cross-tenant IDs |
| Non-goals | CADM-02 must not write academic structures or HOD academic grants |

---

## Acceptance tests Academic Modules should provide

1. HOD with one department → exact UUID returned.  
2. HOD with multiple departments → all authorised IDs; none extra.  
3. Non-HOD → empty or 403 per Academic Modules policy (document which).  
4. Wrong college / forged college ignored; gateway claims win.  
5. Cross-tenant probe refused.  
6. Contract version / revision field stable for CADM-02 cache invalidation (optional).

---

## Explicitly rejected substitutes (do not use without new owner decision)

- `iam.role_assignments.department_id` (interim)  
- `core.departments.head_employee_id`  
- `iam.department_access`

---

## CADM-02 unblock sequence after delivery

1. Verify contract in DEV.  
2. Retarget `loadActorDepartmentId` / department scope source string.  
3. Owner authorises D-04 R08 seed.  
4. Headed R08 limited-view + out-of-dept denial films.  
5. Close dependent PARTIAL criteria.
