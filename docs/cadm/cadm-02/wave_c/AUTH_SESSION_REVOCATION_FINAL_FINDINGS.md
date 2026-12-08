# CADM-02 Wave C Final — Auth / Session Behaviour (US-023 / US-024)

**Date:** 2026-12-02  
**Mode:** INVESTIGATE / VERIFY (no new Auth architecture)  
**DEV:** `azulbaxszsqxymqmlwfe`  
**Live Auth flag:** `CAMPX_CADM02_AUTH_LIVE` not enabled this wave

---

## Mechanisms distinguished

| # | Mechanism | What it does | Immediate JWT kill? |
|---|---|---|---|
| 1 | Supabase Auth ban/unban | Admin `ban_duration` / `none` via `Cadm02SupabaseAuthAdapter` | **No** — blocks new sign-in + refresh; existing access token until `exp` |
| 2 | Profile ACTIVE/INACTIVE | `iam.user_profiles.status` in lifecycle mutation | **No** — JWT unchanged |
| 3 | Gateway identity re-resolution | `JdbcIdentityResolver` requires ACTIVE profile | Rejects with ineligible after resolve |
| 4 | Gateway identity cache | ~**5 min** TTL (`CACHE_TTL_MS`); `invalidate(userId)` exists but CADM-02 deactivate does **not** call it | Same session may succeed until cache miss |
| 5 | Existing JWT validity | Crypto validate only; **no** ban claim check | Remains valid until `exp` |
| 6 | Browser session | Cookies / test-session remain until logout/expiry | Not cleared by CADM-02 deactivate |
| 7 | Protected API after transitions | See scenarios below | Layer-dependent |

**Adapter contract:** `sessionRevocation = NOT_SUPPORTED` (`revokeSessions` → unsupported).

---

## Scenario matrix (verified against code + prior capture evidence)

### A. Synthetic user banned (live Auth) — profile still ACTIVE

| Step | Expected |
|---|---|
| Existing JWT | Still validates at gateway |
| Gateway identity | Still ACTIVE profile → **may allow** APIs |
| New sign-in / refresh | Denied by GoTrue when live ban applied |
| Classification | Auth ban ≠ session revoke; ≠ gateway deny |

**Live same-session probe:** **NOT EXECUTED** (flag off; no silent enablement).

### B. Profile becomes INACTIVE (CADM-02 deactivate success path; capture DEV)

| Step | Expected |
|---|---|
| Profile | `INACTIVE` |
| Auth | Capture: no live ban |
| Existing JWT | Still valid cryptographically |
| Gateway after cache miss | **403** `GATEWAY_INACTIVE_MEMBERSHIP` / ineligible |
| Gateway within cache TTL | May still allow (~5 min) |
| Browser session | Still present; UI may show errors on API |

**Evidence:** Wave A/B deactivate headed (capture); gateway source `JdbcIdentityResolver.java` L179–181, L54–59.

### C. Existing JWT + ACTIVE profile (no deactivate)

Allowed — baseline.

### D. Equivalence claims (forbidden)

| Claim | Verdict |
|---|---|
| Gateway 403 after identity re-resolve = session revocation | **False** — profile gate |
| Ban = immediate JWT invalidation | **Not verified / not claimed** |
| Profile INACTIVE = Auth session purge | **False** |

---

## US-023 / US-024 acceptance posture

| Clause | Result |
|---|---|
| US-023 (1) reversible; blocks new sign-ins; sessions revoked **only where contract supports** | Ban/profile path **PASS**; session revoke honest **NOT_SUPPORTED** → clause met by honesty |
| US-023 (2) real timing; never Immediate | **PASS** (UI + adapter timingNote) |
| US-023 (3)–(4) rails + audit + panel | **PASS** (prior headed) |
| Stitch side-by-side | Deferred / prior Wave A index |
| Live Auth same-session film | **NOT EXECUTED** → residual for optional owner film |
| US-024 | Same; unban restores sign-in intent |

**Proposed status:** remain **PARTIAL** until owner either (a) accepts NOT_SUPPORTED session revoke as sufficient for Demo-verified under AC1 wording, or (b) authorizes live same-session probe evidence. **Do not mark N/A without further explicit decision** (owner OPEN decision stands).

---

## Sources

- `Cadm02SupabaseAuthAdapter.java`
- `JdbcIdentityResolver.java`
- `wave_b/AUTH_SESSION_REVOCATION_FINDINGS.md`
- `wave_c/AUTH_SAME_SESSION_BEHAVIOUR.md`
- `evidence/us023/DEMO.md`, `us024/DEMO.md`
