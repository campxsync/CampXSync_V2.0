# IADM-02 — College-setting delegation contract (CADM-01)

**Status:** FINAL (IADM-02-US-048 close-out, 2026-11-30)  
**Service:** IADM-02 on port **8100**, gateway prefix **`/api/v1/iadm/02`**  
**Date:** 2026-11-30

### Plain-language glossary

| Term | Meaning |
|---|---|
| Lookup | CADM-01 asks “may this college change this item?” |
| DELEGATED_VALID | Yes — college may edit that one item while the grant is current |
| NOT_DELEGATED | No grant (or locked / off catalogue) |
| AMBIGUOUS | Conflicting active rows or active row not on catalogue — refuse |
| EXPIRED | Active row’s valid-until has passed (computed at lookup time) |
| REVOKED | Latest relevant record was revoked |
| LOOKUP_UNAVAILABLE | Missing verified identity, internal error, or service down — refuse |
| Profile field | College contact field on `core.colleges` (website / email / phone) |

---

## Identity rules (non-negotiable)

- **Institute** (`X-Tenant-Id`) and **college** (`X-College-Id`) come only from **verified identity / gateway headers**.
- Never accept institute or college from the request **body** as authority.
- Gateway-signed HMAC service-to-service call required.

---

## Endpoints

| Operation | Method / path | Notes |
|---|---|---|
| Delegation lookup | `GET /api/v1/iadm/02/consumer/delegation-lookup?itemKey={key}` | Headers: `X-Tenant-Id`, `X-College-Id`. **Not audited.** |
| Effective college config | `GET /api/v1/iadm/02/consumer/effective-college-config` | Same identity headers. Settings + profile-field states. |
| List / grant / revoke / renew | `/api/v1/iadm/02/delegations` (+ `/{id}/revoke`, `/{id}/renew`) | R01 / R03 UI desks |
| Delegable catalogue | `GET /api/v1/iadm/02/delegable-catalogue` | Owner-approved items |

**US-038 apply delegated setting write:** **DEFERRED**. Profile-field writes: **CADM-01** writes `core.colleges` **after** a valid lookup.

---

## Lookup response shape

```json
{
  "schemaVersion": 1,
  "outcome": "DELEGATED_VALID",
  "itemKey": "website",
  "tenantId": "…",
  "collegeId": "…",
  "delegationId": "…",
  "validFrom": "2026-11-30T12:00:00Z",
  "validUntil": "2027-02-28T12:00:00Z",
  "scope": "COLLEGE",
  "version": "not supplied",
  "reason": "Delegation is active and valid"
}
```

### Example — each of the six outcomes

**1. Delegated and valid**

```json
{ "outcome": "DELEGATED_VALID", "itemKey": "website", "scope": "COLLEGE", "reason": "Delegation is active and valid" }
```

**2. Not delegated**

```json
{ "outcome": "NOT_DELEGATED", "itemKey": "email", "reason": "No delegation has been granted" }
```

**3. Ambiguous**

```json
{ "outcome": "AMBIGUOUS", "itemKey": "website", "reason": "More than one active record for the same college and item" }
```

**4. Expired**

```json
{ "outcome": "EXPIRED", "itemKey": "website", "reason": "Delegation validity has ended" }
```

**5. Revoked**

```json
{ "outcome": "REVOKED", "itemKey": "website", "reason": "Delegation was revoked" }
```

**6. Lookup unavailable**

```json
{ "outcome": "LOOKUP_UNAVAILABLE", "itemKey": "website", "reason": "Verified institute and college identity are required" }
```

Any other outcome or transport error ⇒ CADM-01 **must refuse**.

---

## Effective college configuration states (US-037)

Per setting / profile field:

| State | Meaning |
|---|---|
| College-managed | Delegation currently DELEGATED_VALID |
| Inherited from IADM | Platform value; not delegated / not locked |
| Locked by IADM policy | `locked_against_college_change = true` |
| Unavailable / delegation not confirmed | LOOKUP_UNAVAILABLE / AMBIGUOUS / not delegated profile fields |

IADM values always win unless a college delegation is currently valid.

---

## Permission keys (additive `cfg.*`)

| Key | Meaning | Holders |
|---|---|---|
| `cfg.delegation.view` | View list | R01, R03 (own institute), R28 |
| `cfg.delegation.grant` | Grant / renew | R01, R03 (own institute) |
| `cfg.delegation.revoke` | Revoke with reason | R01, R03 (own institute) |
| `cfg.delegation.catalogue` | Maintain catalogue | R01 only |

Existing keys/grants unchanged (before/after hash of pre-existing `cfg.*` rows).

---

## Audit

Audited: grant, revoke, renew, (future) applied / refused setting changes.  
**Not** audited: plain lookups.

---

## CADM-01 hand-off (binding for US-048)

1. Replace `UnavailableDelegationLookup` with an HTTP adapter calling `consumer/delegation-lookup`.
2. Pass verified `X-Tenant-Id` + `X-College-Id` through the gateway; never body authority.
3. Use `consumer/effective-college-config` for desk states.
4. Do **not** call a setting apply API (US-038 deferred). After `DELEGATED_VALID`, CADM-01 may write its own profile fields on `core.colleges`.
