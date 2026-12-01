# CADM-02-US-012 — Durable audit intent and outcome

**Date:** 2026-12-01  
**DEV:** `azulbaxszsqxymqmlwfe`  
**Store:** shared `audit.log_event` → `audit.events` (no CADM-02 audit table)

## Sequence (DEFAULT)

1. Caller verified: scope + handover + `cadm02.users.manage`
2. **Durable audit intent** (`CADM02_INVITE_INTENT`) — must return event id
3. Profile write step (service transaction; invite persistence completes in US-020/US-014)
4. External Auth gate (stub until US-014) with idempotency ref — **only if intent confirmed**
5. **Durable audit outcome** (`CADM02_INVITE_OUTCOME`) — must return event id
6. Success reported **only** when outcome confirmed and Auth succeeded

If intent unavailable → Auth **not** called.  
If outcome unconfirmed → response detail `The result could not be confirmed` (never success).

## Event names (Step 0 contract style)

| Action | Use |
|---|---|
| `CADM02_INVITE_INTENT` | Intent before irreversible Auth |
| `CADM02_INVITE_OUTCOME` | Outcome after Auth |
| `CADM02_ACTION_BLOCKED` | Reserved |
| `CADM02_AUDIT_PROBE` | Reserved |

Payload fields: `phase`, `outcome`, `idempotencyRef`, `fieldNames`, `actorId`, `collegeId`, `entityRef` — **no email/token/secret values**.

## Java delivery

| Artifact | Role |
|---|---|
| `DurableAuditWriter` | `audit.log_event`; fault switches for unavailable / outcome-unconfirmed |
| `AuditPort` / `SharedAuditPort` | Injectible boundary |
| `ExternalAuthCallGate` | Irreversible-call gate (`AdapterBackedAuthGate` / US-014; RecordingStub in unit tests) |
| `InviteAuditSequence` | Intent → profile → Auth → outcome |
| `POST /api/v1/cadm/02/invite/audit-sequence` | API probe (`fault=intent-unavailable\|outcome-unconfirmed`) |

## Tests

| Case | Result |
|---|---|
| Success (intent+outcome+Auth) | `InviteAuditSequenceTest.successWritesIntentOutcomeAndCallsAuth` **PASS** |
| Intent unavailable | Auth call count 0; profile not written **PASS** |
| Outcome unconfirmed | Auth may have run; `success=false`; detail confirmed text **PASS** |
| Writer faults | `DurableAuditWriterTest` **PASS** |
| Full module suite | `mvn test -pl …/cadm-02-user-management-service` **PASS** |

## Live DEV write (shared audit)

| Phase | action | id |
|---|---|---|
| Intent | `CADM02_INVITE_INTENT` | `71428595-86d0-4306-9068-40f6e4afb705` |
| Outcome | `CADM02_INVITE_OUTCOME` | `dd5906c3-cf93-4175-8a42-9e9913384287` |

Read-back `detail` contains field **names** and UUID refs only (idempotencyRef `us012-live-probe`).

## Status

**API-ready (tests + evidence)** — Auth adapter delivered in US-014 (`AdapterBackedAuthGate`).
