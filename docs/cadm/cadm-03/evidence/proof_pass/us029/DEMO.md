# CADM-03-US-029 Proof Pass (Concurrent Assign / Revoke)

| Check | Result | Detail |
|---|---|---|
| Seed Race 1 ACTIVE assignment | PASS | id=c97c5812-f442-48f8-9785-26c3330c226c |
| Race 1 (concurrent double-revoke): 1 wins, 1 fails safely | PASS | [{"status":200,"body":{"id":"c97c5812-f442-48f8-9785-26c3330c226c","status":"REVOKED","auditEventId":"4317faeb-2c89-4e01-bd93-029bc532968a"}},{"status":503,"body":{"errorCode":"CADM03_SERVICE_UNAVAILABLE","detail":"Roles and access action is temporarily unavailable.","action":"Roles & Access action","nextStep":"Try again shortly. If it continues, share the request reference with support.","requestReference":"6d801b45-49af-43c3-9125-c204d301f640"}}] |
| Race 1 DB clean (REVOKED, IAM soft-deleted, no duplicate transition) | PASS | {"status":"REVOKED","row_version":6,"iam_assignment_id":"847a056d-c1c7-4201-853c-9bc519d79f00","deleted_at":"2026-12-02T11:51:56.054Z"} |
| Seed Race 2 APPROVED request | PASS | id=9ac510b5-e7bb-43a5-9ab7-d7edfc349929 |
| Race 2 (concurrent apply vs cancel): 1 wins, 1 fails safely | PASS | [{"op":"apply","status":200,"body":{"id":"9ac510b5-e7bb-43a5-9ab7-d7edfc349929","status":"ACTIVE","auditEventId":"0c51cbb6-32d0-4c9b-9571-ed0fef8701b8"}},{"op":"cancel","status":503,"body":{"errorCode":"CADM03_SERVICE_UNAVAILABLE","detail":"Roles and access action is temporarily unavailable.","action":"Roles & Access action","nextStep":"Try again shortly. If it continues, share the request reference with support.","requestReference":"504b1612-c7c9-470e-94b1-0b2c76d14a06"}}] |
| Race 2 DB clean (no half-applied state) | PASS | {"status":"ACTIVE","row_version":6,"iam_assignment_id":"7e64855c-3e2e-4f2f-a10e-31cfdf22245c","deleted_at":null} |

See `result.json` for full HTTP responses, `row_version`, `status_history`, and `iam.role_assignments` read-back.

Generated: 2026-12-02T11:52:07.350Z