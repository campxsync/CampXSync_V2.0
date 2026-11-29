# CADM-01-US-006 — Delegation lookup (fail closed) — Partial

**Story:** Delegation lookup that fails closed — **CADM-01-US-006**  
**Slice:** S0  
**Status:** **Partial** — contract pending on IADM-02 (Platform Configuration & Policy)

## Plain language

Before CADM-01 can allow any edit, it must ask IADM whether that college setting or profile field is delegated to the college. Until that contract exists, every lookup must say “unavailable”, and every setting must show **Unavailable / delegation not confirmed**. No fake “delegated” results.

## What was built

| Piece | Path | Notes |
|---|---|---|
| Interface | `…/delegation/DelegationLookup.java` | One method: lookup(tenant, college, itemKey) |
| Outcomes | `DelegationOutcome` | DELEGATED_VALID, NOT_DELEGATED, AMBIGUOUS, EXPIRED, REVOKED, LOOKUP_UNAVAILABLE |
| Production wiring | `UnavailableDelegationLookup` | Always LOOKUP_UNAVAILABLE; `contractPending=true` |
| Result labels | `DelegationResult.settingStateLabel()` | Non-valid → Unavailable / delegation not confirmed |
| Unit tests | `DelegationLookupTest` | All six outcomes + timeout-as-unavailable via test-only stub |

## What is explicitly NOT built

- No adapter to IADM-02 (or any HTTP/SQL delegation catalogue)
- No reuse of rolled-back Wave A / Wave F `cfg.setting_delegations` design as live code
- No invented CADM-01 delegation table or route

## Evidence

- Maven unit tests: `DelegationLookupTest` PASS (module suite green 2026-11-29)
- Effective-config API marks every item `contractPending` / state Unavailable

## Status meaning

**Partial** = component and fail-closed behaviour ready; live IADM contract still missing. Resume adapter work when the owner confirms the IADM-02 college-delegation story set.
