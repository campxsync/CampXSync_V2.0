# CADM-03-US-003 — Permission key hash proof (DEV)

**Applied:** 2026-12-02 via Supabase MCP `apply_migration` name `cadm03_foundation_keys_and_schema`  
**Target:** `azulbaxszsqxymqmlwfe` (CampXSync-Architecture-Dev) only  
**Migration:** `database/migrations/20261202180000_cadm03_foundation_keys_and_schema.sql`  
**Rollback:** `database/migrations/20261202180000_rollback__cadm03_foundation_keys_and_schema.sql`

## Before-state (non-cadm03.*)

| Snapshot | Count | MD5 |
|---|---:|---|
| Active permissions excluding `cadm03.%` | 688 | `a2863e07c2637a5592664044775dc7eb` |
| Active role-template grants excluding `cadm03.%` | 2266 | `a75d7e8619eb979571053e9954c318ef` |
| Role-permissions joined to non-`cadm03.%` permission | 287656 | `3b8756a464dfa7e94ed1f4f7604390a1` |

## After-state (non-cadm03.* must be unchanged)

| Snapshot | Count | MD5 | Result |
|---|---:|---|---|
| Active permissions excluding `cadm03.%` | 688 | `a2863e07c2637a5592664044775dc7eb` | **MATCH** |
| Active role-template grants excluding `cadm03.%` | 2266 | `a75d7e8619eb979571053e9954c318ef` | **MATCH** |
| Role-permissions joined to non-`cadm03.%` permission | 287656 | `3b8756a464dfa7e94ed1f4f7604390a1` | **MATCH** |

## Additive cadm03.* inventory (after)

| Item | Expected | Observed |
|---|---:|---:|
| Active `cadm03.*` permission keys | 6 | 6 (see list below) |
| Active role-template pairs | 8 | 8 |
| Materialized `iam.role_permissions` for cadm03 keys | — | 1016 |

### Exact keys

1. `cadm03.access.view`
2. `cadm03.request.submit`
3. `cadm03.request.approve`
4. `cadm03.assign.apply`
5. `cadm03.assign.revoke`
6. `cadm03.delegate.manage`

### Grants by role template

| Role code | Keys |
|---|---|
| COLLEGE_ADMIN (R04) | view, submit, apply, revoke, delegate |
| PRINCIPAL (R05) | view, approve |
| REGISTRAR (R31) | view |
| HOD (R08) / INSTITUTION_ADMIN (R03) / AUDITOR (R28) | **none** |

**Verdict:** Existing permission keys and grants **unchanged** (hash proof). Only additive `cadm03.*` keys.
