# CADM-05 Slice S0 — Foundation, Migration & Hash Proof

**Target DB:** Development Supabase `azulbaxszsqxymqmlwfe` (never staging or production)  
**Migration:** `database/migrations/20261204180000_cadm05_foundation_keys_and_iadm01_campus_read.sql`  
**Rollback:** `database/migrations/20261204180000_rollback__cadm05_foundation_keys_and_iadm01_campus_read.sql`

## Non-CADM-05 Permission Hash Proof (Before vs After)

| Check | Before Count | Before MD5 | After Count | After MD5 | Match |
|---|---|---|---|---|---|
| `iam.permissions` (non-`cadm05.%`) | 699 | `1e384f386dd3776c250b7eb589f6651b` | 699 | `1e384f386dd3776c250b7eb589f6651b` | **YES** |
| `iam.role_template_permissions` (non-`cadm05.%`) | 2290 | `b7e361bb335efc3e1c1e8b84393d6795` | 2290 | `b7e361bb335efc3e1c1e8b84393d6795` | **YES** |
| `iam.role_permissions` (non-`cadm05.%`) | 290704 | `da1d5000201a7ac965d466c5596cc1be` | 290704 | `da1d5000201a7ac965d466c5596cc1be` | **YES** |

## Additive `cadm05.*` Counts
- `cadm05.*` permissions: **2** (`cadm05.resources.view`, `cadm05.detail.view`) — zero write keys.
- `cadm05.*` role template grants: **8** (`R04` College Admin 2, `R05` Principal 2, `R08` Head of Department 2, `R31` Registrar 2).
- Denied roles (`R03`, `R28`, `R07`, `R10`, `R24`, `R34`, `R35`, `R38`, `R39`): **0** grants.

## IADM-01 Read-Only Campus Helpers (`plat`)
- `plat.iadm01_list_campuses(uuid, uuid, text, text, int, int)` (`SECURITY DEFINER`)
- `plat.iadm01_get_campus(uuid, uuid, uuid)` (`SECURITY DEFINER`)
- Zero `cadm05` tables and zero `cadm05` audit tables created.
