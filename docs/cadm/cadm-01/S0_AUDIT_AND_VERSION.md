# CADM-01-US-008 / US-009 — Shared audit + version check

## CADM-01-US-008 — Shared audit evidence

**Story:** Shared audit evidence for every change — **CADM-01-US-008**  
**Status:** **API-ready** (write path + fail-closed; no real CADM-01 data change yet because S2 saves are HOLD)

### Plain language

Every college change must leave evidence in the one shared audit (`audit.events` via `audit.log_event`). If audit cannot be confirmed, the change is not reported as successful. History is read later through the IADM-08 (Audit, Health & Operations) search path — CADM-01 does not invent a second history table.

### Implementation

| Path | Behaviour |
|---|---|
| `DurableAuditWriter.append` | Calls `audit.log_event(...)` in the same transaction; returns event UUID |
| Success / blocked / failed | Mapped to audit status SUCCESS / DENIED / FAILED |
| Audit unavailable | Throws `CADM01_AUDIT_UNAVAILABLE`; save path reports not successful |
| Test probe | `POST /api/v1/cadm/01/audit-probe` writes labelled `CADM01_TEST_AUDIT_PROBE` (no profile/setting mutation) |
| History read | `GET /history` selects `audit.events` where `action LIKE 'CADM01_%'` (R04 only) |

### Tests

- Unit: `DurableAuditWriterTest.auditUnavailableRefuses` PASS
- Live labelled test event (no CADM-01 data change): `audit.log_event` → audit_id `16bf7b1f-405a-4a91-b60f-9290f4882267`, action `CADM01_TEST_AUDIT_PROBE`, DEV 2026-11-29
- Service `POST /audit-probe` available once CADM-01 is running under the gateway

## CADM-01-US-009 — Version check

**Story:** Version check on every save — **CADM-01-US-009**  
**Status:** **API-ready** (service-level; save path HOLD)

### Plain language

Two people must not silently overwrite each other. A save with a stale version is refused and changes nothing. Concurrent matching versions: exactly one wins.

### Implementation

- `VersionCheck.check(expected, current)` → OK / CADM01_VERSION_CONFLICT / REQUIRED / MISSING
- `VersionCheck.concurrentWinners` proves exactly one win
- Profile responses already expose `currentVersion` / `row_version` from `core.colleges`
- `POST /version-check` for service-level verification

### Tests

- `VersionCheckTest` — match, stale, missing expected, concurrent one-winner — PASS
