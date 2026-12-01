# CADM-02-US-011 — Handover gate

**Date:** 2026-12-01  
**DEV project:** `azulbaxszsqxymqmlwfe`

## Authoritative signal

| Item | Value |
|---|---|
| Table | `plat.college_cadm_handovers` |
| Predicate | `status = 'COMPLETED' AND deleted_at IS NULL` |
| Scope keys | `tenant_id` + `college_id` (from verified identity) |
| Not used | Account existence, invitation sent, client flags |

Matches IADM-01 `TenantLifecycleService.isHandoverCompleted`.

## Live DEV proof

| Case | college_id | EXISTS COMPLETED |
|---|---|---|
| completed | `a787519c-0a4c-452d-9781-c90d9a5542c0` | **true** |
| missing | `e731514f-ac77-4cb6-b3f2-00d1ba3ecddb` | **false** |

## Java delivery

| Artifact | Behavior |
|---|---|
| `HandoverGate` | SQL + `CADM02_HANDOVER_REQUIRED` |
| `Cadm02DomainService.isHandoverCompleted` | Live DB check under `SET LOCAL ROLE authenticated` |
| `Cadm02Controller` | Every non-health route: resolve scope with live flag; refuse if not COMPLETED |
| Unit tests | `HandoverGateTest` |

R03 after COMPLETED still refused by `CollegeScopeGuard` (`CADM02_R03_REFUSED`).

## Status

**API-ready (tests + evidence)**
