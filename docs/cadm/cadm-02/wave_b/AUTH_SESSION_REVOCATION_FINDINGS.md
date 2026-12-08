# CADM-02 Wave B — Auth Lifecycle & Session Revocation Findings (US-023 / US-024)

**Date:** 2026-12-02  
**Mode:** INVESTIGATE  
**Baseline commit:** `a275701`  
**Adapter:** `Cadm02SupabaseAuthAdapter`

---

## Session revocation classification

| Layer | Classification |
|---|---|
| **CADM-02 Auth adapter (contract)** | **NOT_SUPPORTED** |
| **End-to-end access cut-off after deactivate** | **PARTIAL** (profile status path — see §4–5) |

Adapter evidence: `revokeSessions` → unsupported; capabilities `sessionRevocation=NOT_SUPPORTED`; ban timing notes state existing access tokens remain until expiry.

---

## 1. Auth Admin operations currently supported

| Operation | Capability | Mechanism |
|---|---|---|
| Invitation | **SUPPORTED** | `POST /auth/v1/invite` |
| Admin create | **SUPPORTED** | `POST /auth/v1/admin/users` |
| Find by email | **SUPPORTED** | Admin list/filter |
| Resend invitation | **NOT_SUPPORTED** | Honest unsupported |
| Deactivate | **SUPPORTED** | `PUT …/admin/users/{id}` `ban_duration=876000h` |
| Reactivate | **SUPPORTED** | `ban_duration=none` |
| Session revocation | **NOT_SUPPORTED** | No approved Admin sign-out-all / sessions purge |
| Token refresh max delay | **NOT_VERIFIED** | UI must not claim Immediate |

Sources:
- `services/administration-services/cadm-02-user-management-service/src/main/java/com/campx/cadm/users/auth/Cadm02SupabaseAuthAdapter.java`
- `docs/cadm/cadm-02/evidence/US014_AUTH_ADAPTER.md` (Wave A updated)
- Unit: `Cadm02SupabaseAuthAdapterTest`

---

## 2. Ban / unban through approved adapter

**Yes.** Wave A implemented deactivate/reactivate on the approved CADM-02 adapter only.

- Capture (DEV default): no live Auth HTTP unless `CAMPX_CADM02_AUTH_LIVE=true`
- Live path: Admin PUT with ban_duration / none
- Domain sequence: intent audit → profile status → Auth → outcome (`Cadm02DomainService.lifecycleMutation`)
- Headed: `docs/cadm/cadm-02/evidence/us023/DEMO.md` (5/5), `us024/DEMO.md` (3/3)

---

## 3. Can active sessions be revoked?

**No — not through the existing CADM-02 integration.**

```java
public AuthResult revokeSessions(String userId, String idempotencyRef) {
    return unsupported("sessionRevocation", idempotencyRef);
}
```

Adapter comment: Admin signOut needs a user JWT; no approved `auth.sessions` purge contract in CADM-02.

Supabase platform may offer other admin session APIs; **CADM-02 has not verified or approved any**. Claiming support would invent a contract.

---

## 4. Does the application check Auth state on subsequent requests?

**Supabase Auth ban state is not re-fetched per request.** Checks are JWT crypto + PostgreSQL profile/roles (with caching).

| Layer | Behaviour | Evidence |
|---|---|---|
| API Gateway JWT | Validates signature / `exp` / tenant claims — **no** `banned_until` / ban claim | `api-gateway/.../SupabaseJwtValidator.java` |
| Gateway identity | Requires `iam.user_profiles.status = ACTIVE`; else 403 `GATEWAY_INACTIVE_MEMBERSHIP` | `JdbcIdentityResolver.java`; `ReverseProxyHandler.java` |
| Gateway cache | In-memory identity cache (~**5 minutes**); CADM-02 deactivate does **not** call `invalidate()` | `JdbcIdentityResolver.java` |
| Next.js middleware | Local ES256 verify first; no live ban check on fast path | `frontend/src/middleware.ts`, `jwt-verifier.ts` |
| BFF `resolveUserRole` | `status !== 'ACTIVE'` → `inactive_membership` | `resolve-role.ts` |
| CADM-02 service | Trusts gateway HMAC + scope; no Admin `GET user` per request | `Cadm02Controller` |

Ban blocks **new sign-in and token refresh** at GoTrue (adapter `timingNote`) when live Auth ban succeeded.

---

## 5. Can a banned user with an existing session continue accessing protected endpoints?

| Scenario | Gateway-protected APIs | Notes |
|---|---|---|
| Successful CADM-02 deactivate (profile → `INACTIVE` + capture/live Auth) | **Blocked** after identity re-resolve | Up to ~**5 min** gateway cache may still allow |
| Auth ban only (`auth-ok-profile-fail` live) while profile still ACTIVE | **May continue** until JWT `exp` / refresh denied | Gateway does not read Supabase ban |
| Capture DEV deactivate | Profile `INACTIVE`, no live Auth ban | Blocked via DB status path |
| Valid JWT + ACTIVE profile | Allowed | Expected |

**Never Immediate** remains correct: no Auth Admin session purge; no CADM-02-triggered global sign-out.

Wave B did **not** enable `CAMPX_CADM02_AUTH_LIVE` or film same-session live ban. Residual: live same-session refusal **NOT VERIFIED**.

---

## 6. CSV acceptance criteria vs behaviour

### US-023

| Clause | Status |
|---|---|
| Deactivation reversible; blocks new sign-ins | **Met** via ban (capture proven; live opt-in) |
| Sessions revoked only where verified contract supports it | **Met by honesty** — revoke **NOT_SUPPORTED**, never claimed Immediate |
| Real timing on screen | Headed timing copy present |
| Guard rails US-026 | Units + films (see US026 Wave B report) |
| Audit + result panel | Implemented |

### US-024

| Clause | Status |
|---|---|
| Reactivation restores sign-in; roles unchanged | Ban lift implemented |
| Same rails / audit / panel | Shared lifecycle path |

**Residual for COMPLETE:** owner must either (a) accept session-revoke N/A with ban semantics, and optionally authorize live Auth ban film under `CAMPX_CADM02_AUTH_LIVE`, or (b) commission a verified sessions-purge capability later.

---

## `CAMPX_CADM02_AUTH_LIVE` enablement (do not silently enable)

| Requirement | Detail |
|---|---|
| Env flag | `CAMPX_CADM02_AUTH_LIVE=true` on **CADM-02 Java service** process |
| Credentials | `CAMPX_SUPABASE_URL` + `CAMPX_SUPABASE_SERVICE_ROLE_KEY` (server-only; never BFF/browser/logs) |
| Scope | Synthetic DEV Auth users only; restore ban state after test |
| Risk | Live Auth Admin mutations on DEV project `azulbaxszsqxymqmlwfe` |
| Wave B action | **Not enabled** — investigation only |

---

## Owner decision required

1. **Close US-023/024 session-revoke clause as N/A** (mirror US-025 resend) given honest NOT_SUPPORTED + ban semantics, **or**  
2. **Commission future capability** (approved Admin session purge + same-session headed proof), then re-open verification.

Until then: keep US-023 / US-024 **PARTIAL**.
