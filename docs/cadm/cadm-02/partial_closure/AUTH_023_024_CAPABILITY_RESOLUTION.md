# US-023 / US-024 — Auth capability resolution (consolidated PARTIAL closure)

**Date:** 2026-12-02  
**DEV:** `azulbaxszsqxymqmlwfe`  
**Adapter:** `Cadm02SupabaseAuthAdapter`

---

## Mechanisms (not equivalent)

| Mechanism | Status | Notes |
|---|---|---|
| Auth Admin `ban_duration=876000h` | **SUPPORTED** | Blocks new sign-in + refresh |
| Auth Admin `ban_duration=none` | **SUPPORTED** | Restores sign-in; roles unchanged |
| Profile ACTIVE/INACTIVE | Separate CADM-02 lifecycle store | Paired with Auth on success path |
| Admin `signOut(jwt)` | Requires **user JWT**, not userId | CADM-02 deactivate has target userId only |
| Immediate access-token kill | **Not available** per Supabase docs | JWT valid until expiry |
| CADM-02 `sessionRevocation` | **NOT_SUPPORTED** | Honest capability; no new architecture |

Supabase docs confirm: ban via `updateUserById` + `ban_duration`; admin signOut needs the user’s JWT; access tokens cannot be revoked until expiry.

---

## AC alignment

US-023 AC(1): “sessions are revoked **only where the verified contract supports it**.”  
Verified contract = **NOT_SUPPORTED** → no false Immediate claim; UI timing copy + capability panel state this explicitly (`cadm02-no-immediate-claim`).

US-024: reactivate restores sign-in intent via unban; role assignments untouched.

---

## Evidence

- Headed S05 timing: `evidence/partial_closure/stitch/s05_action_browser.png`  
- Stitch vs browser: `evidence/partial_closure/stitch/SIDE_BY_SIDE.html`  
- Prior deactivate/reactivate films: `evidence/us023/`, `evidence/us024/`  
- Wave C findings retained: `wave_c/AUTH_SESSION_REVOCATION_FINAL_FINDINGS.md`  
- Live Auth HTTP remains opt-in (`CAMPX_CADM02_AUTH_LIVE`); capture mode default in DEV

**No new session-revocation architecture introduced.**
