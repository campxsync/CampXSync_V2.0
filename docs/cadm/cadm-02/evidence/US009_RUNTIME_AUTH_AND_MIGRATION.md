# CADM-02-US-009 — Runtime auth check + corrected migration (HOLD)

**Date:** 2026-12-01  
**DEV:** `azulbaxszsqxymqmlwfe`  
**DDL status:** **NOT APPLIED** (HOLD remains)

---

## Check 1 — Runtime authorization vs DB IAM grants

### Finding (before wiring)

| Layer | Path | Consumes DB grants? |
|---|---|---|
| CADM-02 controller (prior) | `Cadm02PermissionMatrix.canView/canViewHistory(role)` | **NO** — role-name map only |
| CADM-02 unit tests | `Cadm02PermissionMatrixTest` | **NO** — not proof of DB auth |
| IADM services (reference) | `UserSecurityContext.checkPermission` → `SELECT iam.has_permission(?)` | **YES** |
| DB function | `iam.has_permission` → `iam.grant_scopes` → `role_assignments` + `role_permissions` | Authoritative |

Java matrix unit tests alone are **not** accepted as proof of database-driven authorization.

### Code path now (wired for post-apply)

| Artifact | Behavior |
|---|---|
| `UserSecurityContext.hasPermission / requirePermission` | `SELECT iam.has_permission(?)` under `SET LOCAL ROLE authenticated` + JWT claims |
| `Cadm02DomainService.requireDbPermission` | Opens tenant-scoped transaction; fails closed |
| `Cadm02Controller` `/overview`, `/users`, `/history` | Calls `requireDbPermission` with `cadm02.users.view` / `cadm02.history.view` |
| `Cadm02PermissionMatrix` | Vocabulary / expected holders only — **not** runtime authority |

### Live DEV probes (pre-apply; keys absent)

`iam.has_permission` under authenticated JWT claims:

| Persona | Actor | view | manage | history |
|---|---|---|---|---|
| R04 COLLEGE_ADMIN | `campxsync@gmail.com` / `70a8ffae-…` | **f** | **f** | **f** |
| R05 PRINCIPAL | `c05a0000-…0005` | **f** | **f** | **f** |
| R08 HOD | — | **NO_SEEDED_HOD_ASSIGNMENT** (`HOD_ASSIGNMENTS=0`) | — | — |
| R31 REGISTRAR | `c31a0000-…0031` | **f** | **f** | **f** |
| R03 INSTITUTION_ADMIN | `7351a4ca-…` | **f** | **f** | **f** |
| R28 AUDITOR | `2435dc12-…` | **f** | **f** | **f** |

Expected **after** apply (via templates → materialize → `grant_scopes`):

| Persona | view | manage | history |
|---|---|---|---|
| R04 | allow | allow | allow |
| R05 | allow | deny | deny |
| R08 (when assignment exists) | allow | deny | deny |
| R31 | allow | deny | deny |
| R03 | deny (no template) | deny | deny |
| R28 | deny (no template) | deny | deny |

### Cross-tenant denial (DB grant path)

Using existing `cadm01.profile.view` as control (already materialized):

| Probe | Result |
|---|---|
| R04 home tenant `a0000000-…0001` → `iam.has_permission('cadm01.profile.view')` | **t** |
| Same R04 user, foreign tenant `61e9b962-…` → `cadm01.profile.view` | **f** |
| Same foreign tenant → `cadm02.users.view` (pre-apply) | **f** |

Conclusion: `grant_scopes` is tenant-bound via `core.current_tenant_id()`; cross-tenant permission evaluation is denied. CADM-02 will inherit this once keys exist and Java calls `iam.has_permission`.

### Post-apply persona re-probe (run after owner approve)

Repeat the DO-block probe in the DDL review notes; expect R04 view/manage/history = t; R05/R31 view = t, manage/history = f; R03/R28 all f; R04 foreign tenant cadm02 keys = f.

---

## Check 2 — Migration rollback safety (corrected files)

| File | Change |
|---|---|
| `database/migrations/20261201163000_cadm02_foundation_keys.sql` | Materialize filter uses exact three codes; attribution notes; before hashes; after-apply verification queries |
| `database/migrations/20261201163000_rollback__cadm02_foundation_keys.sql` | Exact-code / exact-pair DELETE only (no `LIKE 'cadm02.%'`) |

### Before-state hashes (preserved)

| Set | Count | md5 |
|---|---:|---|
| permissions_active_non_cadm02 | 685 | `a610253a767dc7400f27be9fbe231b75` |
| role_template_permissions_active_non_cadm02 | 2260 | `ba0fe4b0b8094b31be4a3ab7cada7135` |
| role_permissions_joined_non_cadm02_perm | 286894 | `9416522375e9f733a7f637e39215d9a5` |

### After-apply verification queries

```sql
-- A/B/C must equal before-state hashes above
SELECT COUNT(*), md5(COALESCE(string_agg(code, ',' ORDER BY code), ''))
FROM iam.permissions WHERE deleted_at IS NULL AND code NOT LIKE 'cadm02.%';

SELECT COUNT(*), md5(COALESCE(string_agg(role_code || ':' || permission_code, ',' ORDER BY role_code, permission_code), ''))
FROM iam.role_template_permissions WHERE deleted_at IS NULL AND permission_code NOT LIKE 'cadm02.%';

SELECT COUNT(*), md5(COALESCE(string_agg(
  rp.tenant_id::text || ':' || rp.role_id::text || ':' || rp.permission_id::text, ','
  ORDER BY rp.tenant_id::text, rp.role_id::text, rp.permission_id::text), ''))
FROM iam.role_permissions rp
JOIN iam.permissions p ON p.id = rp.permission_id
WHERE p.code NOT LIKE 'cadm02.%';

-- Catalog counts for this migration only
SELECT COUNT(*) FROM iam.permissions
WHERE deleted_at IS NULL
  AND code IN ('cadm02.users.view','cadm02.users.manage','cadm02.history.view'); -- expect 3

SELECT COUNT(*) FROM iam.role_template_permissions
WHERE deleted_at IS NULL
  AND permission_code IN ('cadm02.users.view','cadm02.users.manage','cadm02.history.view'); -- expect 6

SELECT COUNT(*) FROM iam.role_permissions rp
JOIN iam.permissions p ON p.id = rp.permission_id
WHERE p.code IN ('cadm02.users.view','cadm02.users.manage','cadm02.history.view'); -- expect 762 on review snapshot
```

### Concurrent-write / attribution

- Forward script is idempotent (`NOT EXISTS` on active keys/pairs/grants).
- No prefix materialization of future `cadm02.*` keys.
- Rollback deletes only the three codes + six template pairs.
- Re-check zero pre-existing CADM-02 rows immediately before apply.

### Not done

- Migration **not applied**
- FORCE RLS / `iam.user_profiles` untouched
- No push

---

## Residual risks before approve

1. Until DDL is applied, every CADM-02 desk call will 403 on `iam.has_permission` (keys absent) — expected fail-closed.
2. R08 still has **zero** seeded HOD assignments in DEV; post-apply live proof for R08 remains blocked until a persona exists.
3. After-apply persona probes still required before claiming Demo-verified authorization.
