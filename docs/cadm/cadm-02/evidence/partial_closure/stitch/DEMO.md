# CADM-02 PARTIAL closure — Stitch / persona headed

**Date:** 2026-12-02T07:49:16.768Z
**Result:** PASS (8/8)

| Step | Result | Detail |
|---|---|---|
| S05 never claims immediate sign-out | PASS | This screen never claims an immediate sign-out. Ban blocks new sign-in and refresh; existing access tokens remain until expiry. Session revocation remains NOT_S |
| S05 Stitch reference present | PASS | docs/design/stitch/cadm-02/s05_account_action/screen.png |
| US-026 self-guard blocked on screen | PASS | S07 CHANGE RESULT · NO APPROVAL STEP

Blocked by authority

You cannot deactivate or change your own account.

Field: deactivate
History reference: 98779dd7-7f49-4584-894e-88f236343226
Code: CADM02_GU |
| S07 blocked Stitch reference present | PASS | docs/design/stitch/cadm-02/s07_action_result_blocked/screen.png |
| Panel-8 handover-absent capture | PASS | http://localhost:3000/college/users?fault=handover-absent |
| Panel-8 revoked capture | PASS | http://localhost:3000/college/users?fault=revoked |
| R05 overview reachable | PASS | http://localhost:3000/college/users |
| R05 history not manage-exposed | PASS | http://localhost:3000/college/users/history |

Side-by-side: `SIDE_BY_SIDE.html`
