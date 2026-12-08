# CADM-02 Wave C — US-032 API/headed (before)

**Date:** 2026-12-02T07:32:51.701Z
**Result:** FAIL (1/2)

| Step | Result | Detail |
|---|---|---|
| before: synth invite-audit ALLOWED | FAIL | HTTP 403 {"errorCode":"CADM02_AUTHORITY_REVOKED","detail":"Your authority for this action was withdrawn Return to the overview or contact your institute administrator.","action":"Invite use |
| before: peer invite-audit ALLOWED | PASS | HTTP 409 {"success":false,"authCalled":true,"resumed":false,"idempotencyRef":"3cfae02b-4754-48d4-bd8c-561f2dda8e46","intentAuditId":"20b1b0f8-f6d1-4593-95ed-a549f630434c","authCode":"CADM02 |
