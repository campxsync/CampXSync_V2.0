# CADM-02-US-014 — Supabase Auth adapter (server-side only)

**Date:** 2026-12-01  
**DEV:** `azulbaxszsqxymqmlwfe`  
**Done level target:** API-ready (tests + evidence)

## Honest capabilities (Step 0)

| Operation | Capability |
|---|---|
| Invitation (`POST /auth/v1/invite`) | **SUPPORTED** |
| Admin create (`POST /auth/v1/admin/users`) | **SUPPORTED** (fallback) |
| Find by email | **SUPPORTED** |
| Resend invitation | **NOT_SUPPORTED** → `CADM02_AUTH_UNSUPPORTED` |
| Deactivate / reactivate | **NOT_SUPPORTED** → `CADM02_AUTH_UNSUPPORTED` |
| Session revocation | **NOT_SUPPORTED** → `CADM02_AUTH_UNSUPPORTED` |
| Token refresh / max delay | **NOT_VERIFIED** (UI must not claim Immediate) |

Reported via `GET /api/v1/cadm/02/auth/capabilities` (`cadm02.users.view`).

## Credential & delivery rules

| Rule | Evidence |
|---|---|
| Service role from server env only | `CAMPX_SUPABASE_URL` + `CAMPX_SUPABASE_SERVICE_ROLE_KEY` |
| Never in BFF / browser / toString / logs | `Cadm02SupabaseAuthAdapterTest.toStringAndMessagesNeverContainServiceRoleKey` **PASS** |
| DEV invite default = capture (no live email) | `CAMPX_CADM02_AUTH_LIVE` unset/false → `CADM02_AUTH_CAPTURED` + `notificationDeferred=true` |
| Live invite opt-in only | `CAMPX_CADM02_AUTH_LIVE=true` required for Auth Admin HTTP |
| Idempotency ref accepted | Invite / create / unsupported lifecycle ops carry `idempotencyRef` |
| Credentials never stored | No persistence of service role or invitation tokens |

## Java delivery

| Artifact | Role |
|---|---|
| `Cadm02SupabaseAuthAdapter` | Invite / create / find; explicit unsupported for resend/deactivate/reactivate/revoke |
| `AdapterBackedAuthGate` | Bridges adapter into `InviteAuditSequence` (US-012) |
| `Cadm02DomainService.authCapabilities()` | Capability map for UI honesty |
| `Cadm02DomainService.unsupportedLifecycleMutation` | Idempotent `CADM02_AUTH_UNSUPPORTED` for deactivate/reactivate/resend |
| `GET …/auth/capabilities` | Capability probe behind HMAC + college scope |

## Tests

`mvn test -pl services/administration-services/cadm-02-user-management-service` — **PASS**

Including `Cadm02SupabaseAuthAdapterTest`:

- honest capabilities
- capture-mode invite/create (no live call)
- unsupported ops → `CADM02_AUTH_UNSUPPORTED`
- service-role key absent from `toString` / result detail / capabilities

## Status

**API-ready (tests + evidence)** — live Auth Admin invite remains opt-in (`CAMPX_CADM02_AUTH_LIVE`); UI invite wiring lands in S4 US-020.
