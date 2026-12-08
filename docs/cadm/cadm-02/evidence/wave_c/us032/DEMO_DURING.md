# CADM-02 Wave C — US-032 API/headed (during)

**Date:** 2026-12-02T07:32:50.261Z
**Result:** PASS (3/3)

| Step | Result | Detail |
|---|---|---|
| during: synth invite-audit REFUSED | PASS | HTTP 403 {"errorCode":"CADM02_AUTHORITY_REVOKED","detail":"Your authority for this action was withdrawn Return to the overview or contact your institute administrator.","action":"Invite user","nextStep":"Return to the overview or |
| during: peer invite-audit ALLOWED | PASS | HTTP 409 {"success":false,"authCalled":true,"resumed":false,"idempotencyRef":"7f6e32bf-92ff-49c8-8ab5-d7928adda9d2","intentAuditId":"14556adb-3e20-42bd-baa8-5a01c0f51c91","authCode":"CADM02 |
| Headed peer invite reachable during soft-end | PASS | http://localhost:3000/college/users/invite |
