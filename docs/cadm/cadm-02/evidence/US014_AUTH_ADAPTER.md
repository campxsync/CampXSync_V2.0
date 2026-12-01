# CADM-02-US-014 — Supabase Auth adapter (server-side only)

**Date:** 2026-12-01 (updated Closure Wave A)  
**DEV:** `azulbaxszsqxymqmlwfe`  
**Done level target:** API-ready (tests + evidence)

## Honest capabilities (Wave A)

| Operation | Capability |
|---|---|
| Invitation (`POST /auth/v1/invite`) | **SUPPORTED** |
| Admin create (`POST /auth/v1/admin/users`) | **SUPPORTED** (fallback) |
| Find by email | **SUPPORTED** |
| Resend invitation | **NOT_SUPPORTED** → `CADM02_AUTH_UNSUPPORTED` |
| Deactivate | **SUPPORTED** — Admin `PUT …/admin/users/{id}` with `ban_duration=876000h` |
| Reactivate | **SUPPORTED** — `ban_duration=none` |
| Session revocation | **NOT_SUPPORTED** (Admin signOut needs user JWT; no approved sessions purge) |
| Token refresh / max delay | **NOT_VERIFIED** (UI must not claim Immediate) |

Reported via `GET /api/v1/cadm/02/auth/capabilities` (`cadm02.users.view`).

## Credential & delivery rules

| Rule | Evidence |
|---|---|
| Service role from server env only | `CAMPX_SUPABASE_URL` + `CAMPX_SUPABASE_SERVICE_ROLE_KEY` |
| Never in BFF / browser / toString / logs | `Cadm02SupabaseAuthAdapterTest` **PASS** |
| DEV default = capture (no live Auth HTTP) | `CAMPX_CADM02_AUTH_LIVE` unset/false |
| Live Auth HTTP opt-in | `CAMPX_CADM02_AUTH_LIVE=true` |

## Status

**API-ready** — Wave A implemented ban/unban; session revoke remains honest NOT_SUPPORTED.
