# CADM-02-US-032 — Live permission revocation (Wave A)

**Date:** 2026-12-01  
**DEV:** `azulbaxszsqxymqmlwfe`

## Finding

Live mid-session revocation of `cadm02.users.manage` is **not executed** in Wave A.

| Option | Result |
|---|---|
| DEV `fault=revoked` | Already filmed (prior headed 7/7) — **not** equivalent to live key revoke |
| Delete/update `iam.role_permissions` for `cadm02.users.manage` | Would revoke manage for **all** COLLEGE_ADMIN grants sharing that role materialization — shared IAM impact |
| Per-user permission grant revoke | **NOT FOUND** as a CADM-02-owned approved mechanism; IADM/CADM-03 ownership |
| CADM-03 role/permission administration | **NOT FOUND** / Held (US-040–042) |

## Stop condition (prompt §9)

Required owner decision before mutating shared `iam.role_permissions` or authorizing an IADM permission-management path for a synthetic actor.

## Residual classification

**PARTIAL** — DEV fault proof remains; live key revoke **NOT VERIFIED**.
