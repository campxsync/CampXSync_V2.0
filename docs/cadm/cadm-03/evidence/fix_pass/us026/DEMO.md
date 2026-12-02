# CADM-03-US-026 Fix Pass (Required Reject Reason + Requester Detail)

| Check | Result | Detail |
|---|---|---|
| R04 seeded AWAITING_APPROVAL request | PASS | id=1abb6050-c0d6-422b-9f1b-370c1c895ff1 |
| API rejects empty reject reason (400) | PASS | {"status":400,"body":{"errorCode":"CADM03_BAD_REQUEST","detail":"A rejection reason between 3 and 500 characters is required.","action":"Roles & Access action","nextStep":"Try again or contact your institute administrator if this continues.","requestReference":"20650639-9eea-48d5-806e-09ca4b80b046"}} |
| UI blocks Reject without reason | PASS | Enter a rejection reason (3–500 characters) before rejecting. |
| R05 headed Reject with custom reason succeeds | PASS | {"id":"1abb6050-c0d6-422b-9f1b-370c1c895ff1","status":"REJECTED","subjectUserId":"2e897b80-b275-48c6-9061-0ba86ea7d154","auditEventId":"9cbfcf3f-0e2c-4e5f-bd21-3c17cc968239"} |
| DB stored exact rejection reason | PASS | {"decision":"REJECTED","reason":"Missing HOD endorsement for the requested term"} |
| Requester R04 sees rejection reason on request detail | PASS | status="REJECTED" reason="Missing HOD endorsement for the requested term" |

Generated: 2026-12-02T18:34:34.678Z