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
| Java vocabulary `Cadm02PermissionMatrix` | Offline expected holders only |
| Runtime auth | **`iam.has_permission` via `UserSecurityContext`** (not role-name matrix) |
| Controller | `requireDbPermission` for view/history |
| SQL migration | Corrected exact-code materialize + sibling exact rollback — **HOLD, not applied** |
| Pre-apply persona DB probes | Documented in `US009_RUNTIME_AUTH_AND_MIGRATION.md` |
| DEV apply + after-hash | **BLOCKED — awaiting owner DDL approval** |

## Before-state hashes (2026-12-01)

| Set | Count | md5 |
|---|---:|---|
| permissions_active_non_cadm02 | 685 | `a610253a767dc7400f27be9fbe231b75` |
| role_template_permissions_active_non_cadm02 | 2260 | `ba0fe4b0b8094b31be4a3ab7cada7135` |
| role_permissions_joined_non_cadm02_perm | 286894 | `9416522375e9f733a7f637e39215d9a5` |

Full after-apply verification SQL: `US009_RUNTIME_AUTH_AND_MIGRATION.md`.
