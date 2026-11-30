# CADM-01-US-006 — Delegation lookup (fail closed) — Demo-verified

**Story:** Delegation lookup that fails closed — **CADM-01-US-006**  
**Slice:** S0 → S2  
**Status:** **Demo-verified** (live IADM-02 adapter)

## Plain language

Before CADM-01 allows any edit, it asks IADM-02 whether that college may change that one item. Exactly six outcomes are accepted. Anything else (or a transport error) means refuse. Decisions are never cached beyond the current request.

## What was built

| Piece | Path | Notes |
|---|---|---|
| Interface | `…/delegation/DelegationLookup.java` | lookup(tenant, college, itemKey) |
| Outcomes | `DelegationOutcome` | DELEGATED_VALID, NOT_DELEGATED, AMBIGUOUS, EXPIRED, REVOKED, LOOKUP_UNAVAILABLE |
| Live adapter | `HttpIadm02DelegationLookup` | Gateway-HMAC GET `/api/v1/iadm/02/consumer/delegation-lookup` |
| Factory | `DelegationLookupFactory` | Default live; `CAMPX_CADM01_FORCE_UNAVAILABLE_LOOKUP=true` forces stub |
| Fail-closed stub | `UnavailableDelegationLookup` | Kept for tests / forced deny |
| Unit tests | `DelegationLookupTest`, `HttpIadm02DelegationLookupTest` | Six outcomes + unknown + transport |

## IADM-02 companion fix

Consumer lookup elevates after verified institute+college headers so catalogue and delegation rows are visible under RLS. Without that, College Admin always saw NOT_DELEGATED.

## Evidence

- Maven: CADM-01 suite PASS; `HttpIadm02DelegationLookupTest` PASS
- Headed: `docs/cadm/cadm-01/evidence/DEMO_S2.md` (editable after grant; blocked after revoke)
