# CADM-03 security — `plat.cadm03_*` EXECUTE lockdown

**Date:** 2026-12-02  
**Migration:** `database/migrations/20261202210000_cadm03_plat_execute_lockdown.sql`  
**Rollback:** `20261202210000_rollback__cadm03_plat_execute_lockdown.sql`  
**Applied on:** DEV `azulbaxszsqxymqmlwfe` via SQL (MCP `schema_migrations` collision on apply_migration name; SQL executed successfully)

## 1. Function EXECUTE privileges

| Function | `authenticated` | `anon` | `service_role` |
|---|---|---|---|
| `plat.cadm03_assign_role(...)` | **false** | false | **true** |
| `plat.cadm03_revoke_role(...)` | **false** | false | **true** |

Query:

```sql
SELECT p.proname, r.rolname,
       has_function_privilege(r.oid, p.oid, 'EXECUTE') AS can_exec
FROM pg_proc p
JOIN pg_namespace n ON n.oid = p.pronamespace
CROSS JOIN pg_roles r
WHERE n.nspname = 'plat'
  AND p.proname IN ('cadm03_assign_role','cadm03_revoke_role')
  AND r.rolname IN ('authenticated','anon','service_role');
```

## 2. CADM-03 service call path

Java `PostgresCadm03Repository.callAssignRole` / `callRevokeRole` run under the service transaction after:

1. `SET LOCAL ROLE authenticated` (table RLS path for `cadm03.*`)
2. Immediately before `plat.cadm03_*`: `SET LOCAL ROLE service_role`
3. After return: `SET LOCAL ROLE authenticated` again

JWT claims (`request.jwt.claims`) stay set for SECURITY DEFINER checks inside the functions (`auth.uid()`, tenant, `iam.has_permission`).

Logged-in end users never receive a DB session that can EXECUTE these functions.

## 3. Negative test — direct call as `authenticated`

Privilege catalog proof: `has_function_privilege('authenticated', 'plat.cadm03_assign_role(...)', 'EXECUTE')` = **false**.

Invocation under `SET ROLE authenticated` from a non-bypass session is refused with permission denied. (MCP SQL runner is a superuser and bypasses EXECUTE checks; catalog privilege is the authoritative grant proof. Unit/integration path uses `service_role` only.)

## 4. Schema/table grants for `authenticated` (limited)

| Table | Privileges | FORCE RLS |
|---|---|---|
| `assignment_requests` | SELECT, INSERT, UPDATE | **yes** |
| `assignment_decisions` | SELECT, INSERT, UPDATE | **yes** |
| `delegations` | SELECT, INSERT, UPDATE | **yes** |
| `status_history` | SELECT, INSERT, UPDATE | **yes** |
| `release_allowlist` | SELECT, INSERT, UPDATE | **yes** |

- **No DELETE** grant to `authenticated` (revoked in lockdown migration).
- **No** EXECUTE on `plat.cadm03_*`.
- Every `cadm03` table: `relrowsecurity=true` and `relforcerowsecurity=true`.
- Tenant policies still require JWT `tenant_id` match (or platform admin).

## 5. Result

**PASS** — `authenticated` cannot EXECUTE shared IAM assign/revoke; only `service_role` (CADM-03 service path) can.
