# Read-only report — FORCE RLS on `core.colleges` (CHANGES CADM-01 item 3)

**Date:** 2026-12-01  
**DEV project:** `azulbaxszsqxymqmlwfe`  
**DDL performed:** **none** (report only)

## Current state

| Setting | Value |
|---|---|
| RLS enabled | true |
| FORCE RLS | **false** |
| SELECT policies for `authenticated` | historically **absent** — IADM-01 added `SECURITY DEFINER` helpers (`plat.iadm01_*`) because direct SELECT under RLS returned no rows |

## Who writes `core.colleges` today

| Writer | Role / path | Operations |
|---|---|---|
| **IADM-01 Tenant Lifecycle** (`:8099`) via `plat` SECURITY DEFINER helpers | Platform / institution onboarding | INSERT college, UPDATE name/profile/status |
| **Institute Admin / college-admin path** (`institute-admin-service`, legacy college-admin) | Institution onboarding / college CRUD | INSERT / UPDATE via JDBC repositories |
| **CADM-01 College Profile** (`:8107`) | R04 College Admin after valid IADM delegation | UPDATE `website` / `email` / `phone` (+ `row_version`) only |
| Seeds / migrations | Operators | Demo inserts / soft-deletes |

## Who reads (would also break under FORCE without policies)

| Reader | Notes |
|---|---|
| API Gateway identity resolver | SELECT college id for tenant |
| CADM-01 profile/history | SELECT college row under elevated/privileged read |
| IADM-02 / IADM-03 | JOIN / EXISTS checks for college↔tenant |
| Frontend `resolve-role` (legacy deviation) | SELECT college for session |

## What would break if FORCE RLS were turned on **without** new policies

1. **Table owner / service JDBC** would suddenly obey RLS — current writers that rely on owner bypass or empty-policy + elevate would see **0-row UPDATE/INSERT** or hard denials.
2. **CADM-01 delegated profile saves** would fail unless an UPDATE policy allows college-scoped profile-field changes for the verified college.
3. **IADM-01 helpers** that are already `SECURITY DEFINER` may continue if they set a role that bypasses RLS — but any non-definer path breaks.
4. **Gateway / session college resolution** SELECT would fail without a SELECT policy → login/context breakage.
5. Cross-college write refusal already exists at the **application** layer (`CADM01_SCOPE_DENIED`) and prior authenticated UPDATE → 0 rows proof; FORCE RLS is hardening, not the only control.

## Recommendation

**Do not FORCE RLS yet.** Sequence if the owner later approves DDL:

1. Inventory every writer/reader and map to additive RLS policies (SELECT/UPDATE/INSERT) scoped by `core.current_tenant_id()` + college assignment / platform admin — **no wildcards**.
2. Keep SECURITY DEFINER helpers only where intentional; document which paths elevate.
3. Add CADM-01-specific UPDATE policy limited to profile columns + own college.
4. Prove: same-college update succeeds; cross-college / cross-tenant update = 0 rows; FORCE on; re-run CADM headed save + IADM-01 onboarding smoke.

Until then: leave FORCE **false**; keep app-level college scope + existing RLS as soft isolation.
