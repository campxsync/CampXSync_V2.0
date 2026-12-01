# CADM-02-US-010 — Profile record storage (reuse, RLS, version)

**Date:** 2026-12-01  
**DEV project:** `azulbaxszsqxymqmlwfe`

## Decision: reuse first

| Item | Evidence |
|---|---|
| Table | `iam.user_profiles` (linked to Supabase Auth user `id`) |
| New CADM-02 profile table | **Not created** |
| Version column | `row_version integer NOT NULL` (exists) |
| Credential / token / invite / secret columns | **None** (information_schema scan empty) |
| Second audit store | **None** — history remains shared-audit only (`auditStore=shared-audit-only`) |

## Schema / RLS (live)

| Flag | Value |
|---|---|
| `relrowsecurity` | **true** |
| `relforcerowsecurity` | **false** |
| Existing policies | `user_profiles_{select,insert,update,delete}` via `adm08.view.all` / `adm08.write` / `adm08.manage` + `core.current_tenant_id()` / `iam.perm_colleges` |

**FORCE on shared table:** report-only file `database/migrations/20261201170000_cadm02_user_profiles_force_rls_REPORT_ONLY.sql` — **not applied**. Story requires FORCE on *new* objects; no new object was added. Changing FORCE on shared `iam.user_profiles` needs explicit owner DDL approval (same caution as CADM-01 colleges FORCE report).

**Account category (staff\|faculty):** Blueprint Panel 11 OWNER-OPEN — API returns `accountCategory: null` + `accountCategoryStatus: OWNER-OPEN`. No invented column.

## Database-level cross-college refuse (application bypassed)

Probe as `SET LOCAL ROLE authenticated` with JWT claims for a **different** college than the target row:

```
US010_RLS_PROBE updated=0 visible=0 before_ver=2 after_ver=2
```

Target profile `c07a0000-0000-4000-8000-000000000007` (college `a0000000-0000-0000-0000-000000000002`) was **not** updated under wrong-college claim `c33a407e-3bda-464e-9543-ca46a0110001`. Row version unchanged.

## Java delivery

| Artifact | Role |
|---|---|
| `PostgresUserProfileRepository` | Safe SELECT/UPDATE on `iam.user_profiles`; always `tenant_id` + `college_id`; optimistic `row_version` |
| `ProfileVersionConflictException` | Stale version → `CADM02_VERSION_CONFLICT` |
| `Cadm02DomainService` | `listUsers` / `getUser` / `updateDisplayFields` via `UserSecurityContext` (`SET LOCAL ROLE authenticated` + JWT claims) |
| Unit tests | `PostgresUserProfileRepositoryTest`, `ProfileVersionConflictTest` |

## Status

**API-ready (tests + evidence)** for reuse / no-credentials / version / cross-college DB refuse.  
**Partial note:** FORCE RLS on the *existing* shared table remains false pending owner DDL decision; category column OWNER-OPEN.
