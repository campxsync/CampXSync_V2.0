# Academic Modules — HOD Department Scope Contract (D-02 Option 1)

**Status:** DELIVERED  
**Date:** 2026-12-02  
**Owner decision:** D-02 Option A — Academic Modules authoritative; Option 1 — derive from existing columns (no new table).  
**Host:** Course Management Service (ACD-01), port **8083**  
**Plain labels:** Head of Department (**HOD** / RBAC code **R08**); College Admin User Management (**CADM-02**); Academic Course Management (**ACD-01**).

---

## Endpoint

| Item | Value |
|---|---|
| Method | `GET` (read-only) |
| Path | `/api/v1/courses/hod-department-scope` |
| Alias | `/api/v1/academics/courses/hod-department-scope` (same controller normalisation) |
| Gateway | Existing prefix `/api/v1/courses` → `http://localhost:8083/api/v1/courses` (no gateway change) |

Literal path segment registered **before** `/{id}` (same pattern as `search` and `catalog`).

---

## Request identity

| Claim | Source | Rule |
|---|---|---|
| `tenantId` | Gateway-verified `X-Tenant-Id` | Required; never from query/body |
| `collegeId` | Gateway-verified `X-College-Id` | Required; never from query/body |
| `userId` | Gateway-verified `X-User-Id` | Auth user id (`iam.user_profiles.id`); never from query/body |

HMAC (`X-Gateway-Timestamp`, `X-Gateway-Signature`) required when internal auth is enabled.

---

## Response

**200 OK**

```json
{
  "tenantId": "<uuid>",
  "collegeId": "<uuid>",
  "userId": "<uuid>",
  "departmentIds": ["<uuid>", "..."]
}
```

| Case | Behaviour |
|---|---|
| User heads one or more departments | `departmentIds` lists those UUIDs |
| User heads none / no matching rows | `departmentIds: []` — **not** an error |
| Missing/invalid identity | `401` or `403` |
| Caller not allowed | `403` |

Never return other tenants’ or other colleges’ departments.

---

## Derivation (Option 1 — existing columns only)

Verified in `database/migrations/Scripts_V3.0/20_tables.sql`:

| Table | Columns used |
|---|---|
| `core.departments` | `id`, `tenant_id`, `college_id`, `head_employee_id`, `deleted_at` |
| `hrm.employees` | `id`, `tenant_id`, `person_id`, `deleted_at` |
| `iam.user_profiles` | `id`, `tenant_id`, `person_id`, `deleted_at` |

Chain:

`core.departments.head_employee_id` → `hrm.employees.id` → `hrm.employees.person_id` → `iam.user_profiles.person_id` where `iam.user_profiles.id` = Auth `userId`.

Filters: `deleted_at IS NULL` on department, employee, and profile; `tenant_id` and `college_id` match claims; `head_employee_id IS NOT NULL`.

**No** new tables, migrations, or DDL.

---

## Caller rule

Only **CADM-02 (User Management)** may call this contract, using the repo’s gateway-HMAC service-to-service pattern (same family as CADM-01 → IADM-02). Allowed caller roles at ACD-01: `HOD`, `R08`, `DEPARTMENT_HEAD`, `COLLEGE_ADMIN`, `SUPER_ADMIN` (CADM-02 forwards the verified actor).

CADM-02 fail-closed: empty list, timeout, or HTTP error ⇒ limited-view actor sees **no** users (never fall back to interim `iam.role_assignments.department_id` or full college list).

---

## Source string (CADM-02 honesty)

`departmentScopeSource` =  
`GET /api/v1/courses/hod-department-scope (ACD-01; core.departments.head_employee_id → hrm.employees → iam.user_profiles)`
