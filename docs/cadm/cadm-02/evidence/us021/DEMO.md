# CADM-02-US-021 headed demo

**Date:** 2026-12-01T12:07:45.517Z
**Result:** PASS (6/6)

| Step | Result | Detail |
|---|---|---|
| R04 same-college email refused neutrally | PASS | S06 CHANGE RESULT · NO APPROVAL STEP

Blocked by authority

This email cannot be used.

Field: invite
Code: CADM02_EMAIL_EXISTS |
| R04 same-college keeps typed email | PASS |  |
| R04 other-college email refused neutrally | PASS | S06 CHANGE RESULT · NO APPROVAL STEP

Blocked by authority

This email cannot be used.

Field: invite
Code: CADM02_EMAIL_EXISTS |
| R04 other-college keeps typed email | PASS |  |
| R04 same message for both locations | PASS | same="This email cannot be used." other="This email cannot be used." |
| R04 timing class comparable (ratio < 4) | PASS | sameMs=1066 otherMs=1054 ratio=1.01 |

- Same-college email: `demo.invite.1796126674042@demo.campxsync.test`
- Other-college email: `robert.vance@apex.edu`
