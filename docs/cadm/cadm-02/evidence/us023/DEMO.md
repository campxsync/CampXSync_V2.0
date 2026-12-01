# CADM-02-US-023 headed demo

**Date:** 2026-12-01T13:20:31.380Z
**Result:** PASS (5/5)

| Step | Result | Detail |
|---|---|---|
| R04 capability reports deactivate SUPPORTED | PASS | Verified Auth capability: deactivate = SUPPORTED.

Session revocation = NOT_SUPPORTED. Token refresh delay = NOT_VERIFIED.

This screen never claims an immediate sign-out. Ban bloc |
| R04 session revocation remains NOT_SUPPORTED | PASS | Verified Auth capability: deactivate = SUPPORTED.

Session revocation = NOT_SUPPORTED. Token refresh delay = NOT_VERIFIED.

This screen never claims an immediate sign-out. Ban bloc |
| R04 never claims immediate | PASS |  |
| R04 deactivate confirms success | PASS | S07 CHANGE RESULT · NO APPROVAL STEP

Confirmed success

Account deactivated. Sign-in is blocked after the next token refresh.

Field: deactivate
New value: —
History reference: 88 |
| R04 timing copy avoids Immediate | PASS | S07 CHANGE RESULT · NO APPROVAL STEP

Confirmed success

Account deactivated. Sign-in is blocked after the next token refresh.

Field: deactivate
New value: —
History reference: 88 |

- Target: `2e897b80-b275-48c6-9061-0ba86ea7d154`
- Auth: Admin `ban_duration` (DEV capture unless `CAMPX_CADM02_AUTH_LIVE=true`)
