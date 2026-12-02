# CADM-03-US-005 — Own schema with FORCE RLS (DEV)

**Schema:** `cadm03`  
**Applied:** 2026-12-02 with US-003 foundation migration on `azulbaxszsqxymqmlwfe`

## Tables (workflow only — no role/permission/credential tables)

| Table | Purpose |
|---|---|
| `cadm03.assignment_requests` | Role assignment workflow requests |
| `cadm03.assignment_decisions` | Approve / reject decisions |
| `cadm03.delegations` | Registrar delegation records (S4 / HOLD B1) |
| `cadm03.status_history` | Workflow status history (not shared audit) |

Each table has `tenant_id` + `college_id` (where applicable).

## FORCE RLS (verified after apply)

| Table | RLS enabled | FORCE RLS |
|---|---|---|
| `assignment_requests` | true | true |
| `assignment_decisions` | true | true |
| `delegations` | true | true |
| `status_history` | true | true |

Policies match JWT `tenant_id` (or `iam.is_platform_admin()`).

**Retention:** TBC (carry-over US-042).  
**Rollback:** sibling rollback migration drops schema and soft-deletes exact cadm03 keys.
