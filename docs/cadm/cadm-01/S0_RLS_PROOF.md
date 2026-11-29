# CADM-01-US-004 — Least-privilege / row-level security proof

**Story:** Least-privilege data access with row-level security, no new data store — **CADM-01-US-004**  
**Slice:** S0  
**Date:** 2026-11-29  
**DB:** Development only (`azulbaxszsqxymqmlwfe`)

## Plain language

CADM-01 must use the existing application database role that cannot bypass row-level security (RLS — database rules that limit which rows a session can see or change). It must not invent a second configuration or audit store. A write aimed at another college must be refused even if the application layer were bypassed.

## Evidence

### (1) Transaction-scoped college / tenant context

`UserSecurityContext.executeInTransaction` runs:
- `SET LOCAL ROLE authenticated`
- `SELECT set_config('request.jwt.claims', '{"sub":"<userId>","tenant_id":"<tenantId>","user_role":"..."}', true)`

### (2) No parallel store

Reads: `core.colleges`, `cfg.setting_definitions` (effective list), `audit.events` (history).  
Writes (when S2 resumes): same tables + `audit.log_event` only. No CADM-01 history table.

### (3) Additive schema only

US-005 migration adds permission keys only. No new domain table. Rollback script present.

### (4) Database-level write refusal

| Attempt | Result | Evidence |
|---|---|---|
| Cross-tenant `UPDATE core.colleges` as `authenticated` with R04 College Admin JWT claims for tenant `a000…0001` against college owned by tenant `c33a…` | **0 rows updated** — refused | DEV `DO` block 2026-11-29 → `cross_tenant_college_write_refused` |
| Same-tenant other college for this R04 | Not a valid negative for this persona: `iam.perm_colleges('adm06.write')` already lists every college in the demo tenant | Documented; application layer still refuses forged `selectedCollegeId` via `CADM01_SCOPE_DENIED` |

### Finding (no DDL applied)

`core.colleges`: **RLS enabled = true**, **FORCE RLS = false**. Enabling FORCE requires owner-approved DDL — not done in this story. Application path always uses `SET LOCAL ROLE authenticated`, so the live path is still subject to policies.

## Status

**API-ready** — transaction context + cross-tenant DB refuse proved; FORCE RLS remains an open hardening item pending DDL approval.
