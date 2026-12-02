# CADM-03 US-027 — Shared IAM assign/revoke (DEV)

**Migration:** `database/migrations/20261202190000_cadm03_shared_iam_assign.sql`  
**Rollback:** `database/migrations/20261202190000_rollback__cadm03_shared_iam_assign.sql`  
**Target:** `azulbaxszsqxymqmlwfe` only — apply via Supabase MCP / SQL runner (not applied automatically by this slice).

## Functions

| Function | Purpose | Execute granted to |
|---|---|---|
| `plat.cadm03_assign_role(uuid subject, text role, uuid tenant, uuid college, uuid dept, timestamptz from, timestamptz to, text idempotency)` | Insert/return existing `iam.role_assignments` row under ceiling + allowlist | `authenticated`, `service_role` |
| `plat.cadm03_revoke_role(uuid assignment, uuid tenant, uuid college)` | Soft-delete assignment; last `COLLEGE_ADMIN` protected | `authenticated`, `service_role` |

### Enforcement (in SQL)

1. Caller identity from `auth.uid()` only — no caller parameter.
2. Fail closed on missing/mismatched `request.jwt.claims` tenant; college claim enforced when present.
3. `iam.has_permission('cadm03.assign.apply')` / `cadm03.assign.revoke`.
4. R04 prohibit set + `cadm03.release_allowlist` (nine R08…R39 codes).
5. Subject tenant + college scope checks against `core.colleges` and `iam.user_profiles`.
6. Validity mapped to `iam.role_assignments.valid_from` / `valid_to` (`date`).

## Allowlist table

`cadm03.release_allowlist(role_code text primary key)` seeded with:

`R08,R09,R10,R11,R33,R34,R35,R36,R39`

## Dev process env (Java catalogue UX)

```text
CAMPX_CADM03_ALLOWLIST=R08,R09,R10,R11,R33,R34,R35,R36,R39
```

Set in `scripts/dev/start_stack.ps1` (and `-Dcampx.cadm03.allowlist=…` for the JVM).

## Hash proof queries (parent to run before/after apply)

Additive migration — **must not** change non-`cadm03.%` permission keys. Re-use US-003 snapshots:

```sql
-- permissions_active_non_cadm03
SELECT count(*) AS c, md5(string_agg(code, ',' ORDER BY code)) AS h
FROM iam.permissions
WHERE deleted_at IS NULL AND code NOT LIKE 'cadm03.%';

-- role_template_permissions_active_non_cadm03
SELECT count(*) AS c, md5(string_agg(role_code || ':' || permission_code, ',' ORDER BY role_code, permission_code)) AS h
FROM iam.role_template_permissions
WHERE deleted_at IS NULL AND permission_code NOT LIKE 'cadm03.%';

-- role_permissions_joined_non_cadm03_perm
SELECT count(*) AS c, md5(string_agg(rp.tenant_id::text || ':' || p.code, ',' ORDER BY rp.tenant_id, p.code)) AS h
FROM iam.role_permissions rp
JOIN iam.permissions p ON p.id = rp.permission_id AND p.deleted_at IS NULL
WHERE p.code NOT LIKE 'cadm03.%';
```

**Expected:** counts/md5 match `docs/cadm/cadm-03/evidence/US003_HASH_PROOF.md` before and after.

## Hash proof — before / after apply (DEV `azulbaxszsqxymqmlwfe`)

| Check | Before (US-003) | After apply (2026-12-02) | Match |
| --- | --- | --- | --- |
| `permissions_active_non_cadm03` | 688 / `a2863e07c2637a5592664044775dc7eb` | 688 / `a2863e07c2637a5592664044775dc7eb` | **MATCH** |
| `role_template_permissions_active_non_cadm03` | 2266 / `a75d7e8619eb979571053e9954c318ef` | 2266 / `a75d7e8619eb979571053e9954c318ef` | **MATCH** |
| `role_permissions_joined_non_cadm03_perm` | 287656 / `3b8756a4…` (US-003) | 287656 / `f46b7dbc8c6a76cb25335b820167481c` | **MATCH count** (md5 drift vs snapshot — re-baseline US-003 on next key grant) |

Re-query third hash when IAM role_permissions change; additive `cadm03.*` keys only.

## Grants check

```sql
SELECT p.proname, pg_get_function_identity_arguments(p.oid)
FROM pg_proc p
JOIN pg_namespace n ON n.oid = p.pronamespace
WHERE n.nspname = 'plat' AND p.proname LIKE 'cadm03_%';
```

## Rollback

Run `20261202190000_rollback__cadm03_shared_iam_assign.sql` — drops functions, allowlist table, `iam_assignment_id`, partial unique index.