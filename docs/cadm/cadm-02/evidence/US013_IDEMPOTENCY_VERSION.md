# CADM-02-US-013 — Idempotency and version checks

**Date:** 2026-12-01  
**Done level target:** API-ready (tests + evidence)

## API delivery

| Capability | Status |
|---|---|
| Invite/create accepts `idempotencyRef` | **Yes** — `InviteAuditSequence` + `POST …/invite/audit-sequence` |
| Retry resumes without duplicate Auth call | **Yes** — `IdempotencyStore`; second call `resumed=true`, `authCalled=false` |
| Edit accepts idempotency + `expectedVersion` | **Yes** — `PATCH /api/v1/cadm/02/users/{id}` |
| Stale version → conflict | **Yes** — `CADM02_VERSION_CONFLICT` (409); repository `row_version` check |
| Concurrent edits — one wins | **Yes** — unit test `staleVersionRefusedAndConcurrentOneWins` |
| Deactivate / reactivate accept idempotency | **Yes** — endpoints exist; body returns `CADM02_AUTH_UNSUPPORTED` (honest US-014 capability) idempotently |

## Tests

`mvn test -pl services/administration-services/cadm-02-user-management-service` — **PASS**  
Including `IdempotencyAndVersionTest` (invite retry, deactivate idem key, concurrent version).

## Visual / browser demonstration

**NOT COMPLETE — UI flow not implemented for US-013 behaviors.**

Observed frontend state (shell only, S1 US-006):

| Screen | Finding |
|---|---|
| `/college/users/list` | Shell loads; shows empty/unavailable or raw JSON; **no** idempotent retry control |
| `/college/users/invite` | Form chrome only; submit **disabled** (“Invite (service not ready)”); **no** live invite |
| Account action / edit | **No** wired version token save or conflict UI |

Therefore:

- Do **not** treat API responses or unit tests as a visual demo.
- Idempotent retry and version-conflict **cannot** yet be demonstrated through the rendered CADM-02 interface.
- Visible headed demo of those flows is deferred until S3/S4 UI mutations are implemented.

## Status

**API-ready (tests + evidence)** with explicit **visual demo NOT COMPLETE**.
