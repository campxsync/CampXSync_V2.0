# CADM-02-US-009 — DDL review HOLD (do not apply)

**Date:** 2026-12-01  
**DEV:** `azulbaxszsqxymqmlwfe`  
**File reviewed:** `database/migrations/20261201163000_cadm02_foundation_keys.sql`  
**Status:** **HOLD — not applied**

## 1. Uniqueness / indexes

| Table | Unique / notable indexes |
|---|---|
| `iam.permissions` | PK `(id)`; **partial unique** `uq_permissions_code (code) WHERE deleted_at IS NULL` |
| `iam.role_template_permissions` | PK `(id)`; **partial unique** `uq_role_template_permissions_role_code_permission_code (role_code, permission_code) WHERE deleted_at IS NULL` |
| `iam.role_permissions` | PK `(id)`; unique `(tenant_id, id)`; unique `(tenant_id, role_id, permission_id)`; non-unique `permission_id` index. **No `deleted_at` column** |

Migration `NOT EXISTS … deleted_at IS NULL` matches the partial uniques. `role_permissions` anti-join is correct (hard uniqueness, no soft-delete).

## 2. Existing CADM-02 permission keys

| State | Count |
|---|---|
| Active `cadm02.%` | **0** |
| Soft-deleted `cadm02.%` | **0** |
| Exact three keys | **none** |

## 3. Existing CADM-02 role-template mappings

| State | Count |
|---|---|
| Active templates for proposed pairs / `cadm02.%` | **0** |
| Soft-deleted | **0** |

## 4. Materialized grant blast radius (DEV)

Active `iam.roles` with codes `COLLEGE_ADMIN` / `PRINCIPAL` / `HOD` / `REGISTRAR`:

| Role | Role rows | Distinct tenants |
|---|---:|---:|
| COLLEGE_ADMIN | 127 | 127 |
| PRINCIPAL | 127 | 127 |
| HOD | 127 | 127 |
| REGISTRAR | 127 | 127 |
| **Total role rows** | **508** | **127** |

Projected `iam.role_permissions` inserts if applied (6 template pairs × matching roles):

| Role | Projected grant rows | Tenants |
|---|---:|---:|
| COLLEGE_ADMIN (3 keys) | 381 | 127 |
| PRINCIPAL (1 key) | 127 | 127 |
| HOD (1 key) | 127 | 127 |
| REGISTRAR (1 key) | 127 | 127 |
| **Total** | **762** | **127** |

Tenant IDs: **127 distinct** (not listed). No sensitive payload exposed.

## 5. Consistency with application model

**Consistent with CADM-01 / IADM-02 foundation migrations:** same pattern — insert catalog keys → role-template rows → materialize `iam.role_permissions` for **all** active tenant roles matching template `role_code`.

CADM-01 already has materialized grants across DEV tenants (same all-tenant approach). No change to that model is required for CADM-02.

## 6. Before-state hashes (deterministic)

**Method (document and re-use after apply):**

```sql
-- A. Active permissions excluding cadm02.*
SELECT COUNT(*), md5(COALESCE(string_agg(code, ',' ORDER BY code), ''))
FROM iam.permissions
WHERE deleted_at IS NULL AND code NOT LIKE 'cadm02.%';

-- B. Active role-template grants excluding cadm02.*
SELECT COUNT(*), md5(COALESCE(string_agg(role_code || ':' || permission_code, ',' ORDER BY role_code, permission_code), ''))
FROM iam.role_template_permissions
WHERE deleted_at IS NULL AND permission_code NOT LIKE 'cadm02.%';

-- C. All role_permissions whose permission is non-cadm02
SELECT COUNT(*), md5(COALESCE(string_agg(
  rp.tenant_id::text || ':' || rp.role_id::text || ':' || rp.permission_id::text, ','
  ORDER BY rp.tenant_id::text, rp.role_id::text, rp.permission_id::text), ''))
FROM iam.role_permissions rp
JOIN iam.permissions p ON p.id = rp.permission_id
WHERE p.code NOT LIKE 'cadm02.%';
```

| Hash name | Row count | md5 |
|---|---:|---|
| `permissions_active_non_cadm02` | 685 | `a610253a767dc7400f27be9fbe231b75` |
| `role_template_permissions_active_non_cadm02` | 2260 | `ba0fe4b0b8094b31be4a3ab7cada7135` |
| `role_permissions_joined_non_cadm02_perm` | 286894 | `9416522375e9f733a7f637e39215d9a5` |

After apply, A/B/C must be **unchanged**. Cadm02-only counts should become: 3 permissions, 6 templates, 762 role_permissions (if no concurrent edits).

## 7. Rollback — current vs proposed

**Current comments in migration (BROAD / unsafe for future):**

```sql
DELETE FROM iam.role_permissions WHERE permission_id IN (SELECT id FROM iam.permissions WHERE code LIKE 'cadm02.%');
DELETE FROM iam.role_template_permissions WHERE permission_code LIKE 'cadm02.%';
DELETE FROM iam.permissions WHERE code LIKE 'cadm02.%';
```

Problems: `LIKE 'cadm02.%'` would delete **any** later CADM-02 keys/templates/grants, not only this migration’s three keys / six pairs.

**Proposed rollback (exact attribution to this migration’s catalog):**

```sql
BEGIN;

DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id
  AND p.code IN (
    'cadm02.users.view',
    'cadm02.users.manage',
    'cadm02.history.view'
  );

DELETE FROM iam.role_template_permissions
WHERE (role_code, permission_code) IN (
  ('COLLEGE_ADMIN', 'cadm02.users.view'),
  ('COLLEGE_ADMIN', 'cadm02.users.manage'),
  ('COLLEGE_ADMIN', 'cadm02.history.view'),
  ('PRINCIPAL', 'cadm02.users.view'),
  ('HOD', 'cadm02.users.view'),
  ('REGISTRAR', 'cadm02.users.view')
);

DELETE FROM iam.permissions
WHERE code IN (
  'cadm02.users.view',
  'cadm02.users.manage',
  'cadm02.history.view'
)
AND deleted_at IS NULL;

COMMIT;
```

Today there are **no** pre-existing CADM-02 rows, so this does not delete foreign history. If any CADM-02 rows appear **before** apply, re-run checks 2–3 before approving.

Optional safer apply variant: capture inserted permission UUIDs into a one-off review note at apply time; rollback by those IDs only.

## 8. Scope guard (confirmed not done)

- No changes to `iam.user_profiles`
- No FORCE RLS
- No edits to existing non-cadm02 permissions/grants
- Migration **not applied**

## Proposed SQL corrections (file not modified; HOLD)

1. Replace rollback comments with the exact-IN rollback above (and/or ship a sibling `20261201163000_rollback__cadm02_foundation_keys.sql`).
2. Optionally narrow the materialize `p.code LIKE 'cadm02.%'` filter to the same exact three codes so a future concurrent `cadm02.*` key is not auto-materialized by this script.
3. Evidence doc hash section should include hash **C** (`role_permissions`), not only A/B.

Example materialize filter correction:

```sql
AND p.code IN (
  'cadm02.users.view',
  'cadm02.users.manage',
  'cadm02.history.view'
)
```

## Unresolved risks

1. **All-tenant materialization (127 × 762 grants)** — intentional per CADM-01 pattern, but large DEV blast radius; no per-tenant opt-in.
2. **No apply-time ID journal** — attribution relies on exact code/pair lists; concurrent manual CADM-02 inserts between review and apply would be entangled.
3. **Soft-deleted twins later** — partial unique allows a new active row beside a soft-deleted same `code`; rollback above leaves soft-deleted orphans untouched (acceptable; document).
4. **After-hash of 286k `role_permissions` rows** — worked today; re-run may be slow; method must stay identical.
5. **Java matrix vs DB grants** — Java currently authorizes by role letter mapping until keys exist in DB; after apply, confirm runtime paths that read `iam.role_permissions` / templates actually enforce `cadm02.*` (separate from this DDL hold).

**STOP. Awaiting explicit owner approve before any apply.**
