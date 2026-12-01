# CADM-02-US-009 — Additive permission keys

**Date:** 2026-12-01

## Final key names

| Key | Holders |
|---|---|
| `cadm02.users.view` | R04, R05, R08 (limited categories), R31 |
| `cadm02.users.manage` | R04 only |
| `cadm02.history.view` | R04 only (DEFAULT) |

No keys for R03 or R28. Matrix letters A/AS are not keys. No wildcards.

## Delivery

| Layer | Status |
|---|---|
| Java `Cadm02PermissionMatrix` + unit tests | **PASS** (`Cadm02PermissionMatrixTest`) |
| Controller checks view/history by key | Wired |
| SQL migration file | Prepared: `database/migrations/20261201163000_cadm02_foundation_keys.sql` |
| DEV apply + before/after hash of existing keys | **BLOCKED — awaiting owner DDL approval** |

## Hash proof (run after owner approves apply)

```sql
SELECT md5(string_agg(code, ',' ORDER BY code))
FROM iam.permissions WHERE deleted_at IS NULL AND code NOT LIKE 'cadm02.%';

SELECT md5(string_agg(role_code || ':' || permission_code, ',' ORDER BY 1))
FROM iam.role_template_permissions
WHERE deleted_at IS NULL AND permission_code NOT LIKE 'cadm02.%';
```

Before and after hashes of **non-cadm02** rows must be identical.
