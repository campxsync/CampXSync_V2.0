# CADM-02 Wave C — Academic Modules Contract Dependency (C1 / D-02)

**Date:** 2026-12-02  
**Owner decision D-02:** **OPTION A** — Academic Modules owns authoritative HOD→department scope  
**Baseline:** Wave B findings + `a275701`

---

## Classification

# CONTRACT UNAVAILABLE — EXTERNAL DEPENDENCY

No Academic Modules read API/DTO/gateway route for HOD person→department scope was found in-repo (reconfirmed Wave C).

Per D-02:

- Interim `iam.role_assignments.department_id` is **not** Release-1 source of truth.
- `core.departments.head_employee_id` and `iam.department_access` are **not** approved substitutes.
- **Do not seed R08** until this contract exists and is verified.

---

## Required contract (from D-02 / US-019)

| Requirement | Status |
|---|---|
| Resolve authenticated HOD → authorized department ID(s) | Missing API |
| Preserve tenant + college boundaries | Missing API |
| Support read-only CADM-02 list/detail scoping | CADM-02 consumer ready against interim only — must retarget |
| Prevent out-of-department disclosure | Java filter exists; must bind to Academic Modules source |
| Academic Modules ownership preserved | Dependency on Academic Modules service owner |

---

## Integration contract placeholder (for Academic Modules owner)

When delivered, CADM-02 will consume a **read-only** response shaped approximately as:

| Field | Notes |
|---|---|
| `tenantId` | Must match gateway-verified tenant |
| `collegeId` | Must match gateway-verified college |
| `userId` / `personId` | Maps to CADM-02 actor |
| `departmentIds[]` | Authoritative UUID(s) in `core.departments` (or Academic Modules equivalent with FK) |
| Validity window | Optional |

CADM-02 will then replace interim `loadActorDepartmentId` SQL and the `departmentScopeSource` string.

---

## Affected stories (remain open for R08)

US-009, US-015, US-018, US-019, US-031, US-035, US-037 — R08 cells.

**US-019:** stays **PARTIAL**.

---

## Owner / service action required

Academic Modules service owner must publish and verify the contract. Until then Wave C continues independent workstreams only (C2–C6).
