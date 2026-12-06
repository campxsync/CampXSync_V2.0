# CADM-04 — Authoritative HOD→Department Assignment Contract (F2)

**Status:** DELIVERED (F2)  
**Date:** 2026-12-06  
**Owner decision:** F2 D2 — CADM-04 owns authoritative HOD-to-Department mapping; Academic timetable consumes it.  
**Host:** CADM-04 Directory Service, port **8110**  
**Plain labels:** Head of Department (**HOD** / **R08**); Student & Faculty Administrative Directory (**CADM-04**); Timetable / Academic Planning (`acd09.*`).

---

## Endpoint

| Item | Value |
|---|---|
| Method | `GET` (read-only) |
| Path | `/api/v1/cadm/04/hod-department-scope` |
| Gateway | `/api/v1/cadm/04` → `http://localhost:8110/api/v1/cadm/04` |

---

## Request identity

| Claim | Source | Rule |
|---|---|---|
| `tenantId` | Gateway `X-Tenant-Id` | Required; never from query/body |
| `collegeId` | Gateway `X-College-Id` | Required; never from query/body |
| `userId` | Gateway `X-User-Id` | Auth profile id; never from query/body |

HMAC required when internal auth is enabled.

---

## Response

**200 OK** (exactly one active assignment)

```json
{
  "tenantId": "<uuid>",
  "collegeId": "<uuid>",
  "userId": "<uuid>",
  "departmentIds": ["<uuid>"],
  "resolution": "RESOLVED",
  "source": "CADM-04; core.departments.head_employee_id → hrm.employees → iam.user_profiles"
}
```

**403 fail-closed**

| Code | Meaning |
|---|---|
| `CADM04_HOD_SCOPE_MISSING` | No headship rows |
| `CADM04_HOD_SCOPE_INACTIVE` | Only inactive department/employee headship |
| `CADM04_HOD_SCOPE_AMBIGUOUS` | More than one active department |

---

## Derivation (existing columns only — no new table)

| Table | Columns |
|---|---|
| `core.departments` | `id`, `tenant_id`, `college_id`, `head_employee_id`, `status`, `deleted_at` |
| `hrm.employees` | `id`, `tenant_id`, `person_id`, `status`, `deleted_at` |
| `iam.user_profiles` | `id`, `tenant_id`, `person_id`, `deleted_at` |

Active assignment requires department `ACTIVE` and employee `ACTIVE`.

**Assignment writes** continue through college department administration (`head_employee_id`). CADM-04 does not take authentication ownership and does not run timetable business logic.

---

## Consumers

| Consumer | Behaviour |
|---|---|
| CADM-04 directory (internal) | Fail closed on unresolved/ambiguous |
| Timetable service (`acd09.*`) | HTTP client; bind dept; deny cross-dept CRUD |

Legacy ACD-01 `GET /api/v1/courses/hod-department-scope` remains for CADM-02/06 until migrated.
