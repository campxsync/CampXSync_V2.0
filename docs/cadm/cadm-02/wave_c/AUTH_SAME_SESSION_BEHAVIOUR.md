# CADM-02 Wave C — Auth Same-Session Behaviour (C6 / US-023–024)

**Date:** 2026-12-02  
**Owner decision:** Session revoke remains **OPEN** (not N/A). Investigate same-session behaviour.  
**Live Auth flag:** `CAMPX_CADM02_AUTH_LIVE` **not enabled** this wave (no silent enablement).

---

## Classification reminder

| Layer | Verdict |
|---|---|
| Adapter `sessionRevocation` | **NOT_SUPPORTED** |
| Gateway profile cut-off after deactivate | **PARTIAL** |
| Equating profile gate with Auth session revoke | **Forbidden** (owner instruction) |

---

## Observed / code-verified behaviour

### A. After CADM-02 deactivate (default capture DEV)

1. Lifecycle sets `iam.user_profiles.status = INACTIVE` then Auth capture (no live ban).  
2. Existing JWT remains cryptographically valid until `exp`.  
3. Gateway `JdbcIdentityResolver` requires ACTIVE profile → **403** `GATEWAY_INACTIVE_MEMBERSHIP` after cache refresh.  
4. Gateway identity cache TTL ≈ **5 minutes** — same session may continue briefly.  
5. CADM-02 deactivate does **not** invalidate that cache.  
6. Middleware / local JWT path does **not** re-query Auth ban.

**This is profile-state enforcement, not Auth session revocation.**

### B. After live Auth ban only (profile still ACTIVE)

- Would require `CAMPX_CADM02_AUTH_LIVE=true` + service role on CADM-02 JVM.  
- Gateway JWT validator does **not** read GoTrue ban.  
- Same JWT may access gateway-protected APIs until `exp` / refresh failure at GoTrue.  
- **Not filmed** this wave (flag off).

### C. Combined success path (live)

Ban blocks new sign-in and refresh; profile INACTIVE blocks after cache; still **Never Immediate**; no Admin session purge.

---

## Same-session probe status

| Probe | Result |
|---|---|
| Capture deactivate + actor session | Profile path documented; actor usually different from target |
| Target same-session after ban | **NOT EXECUTED** — needs synthetic target login + live or capture coordination |
| Session revoke API | Explicit unsupported |

---

## Residual owner decision (US-023/024)

Do **not** mark session revocation COMPLETE or N/A without a further explicit decision plus evidence.

Optional next: authorize synthetic live same-session film under `CAMPX_CADM02_AUTH_LIVE` with restore, **or** accept profile-gate + honest NOT_SUPPORTED as Demo-verified bar.
