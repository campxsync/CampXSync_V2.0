# CADM-03-US-029 Fix Pass (Safe 409 Conflict Race)

| Check | Result | Detail |
|---|---|---|
| Seed Race 1 ACTIVE | PASS | id=559c02fa-bd75-446d-94a2-400289904d0e |
| Race 1 (double-revoke): 1x200 + 1x409 (zero 503) | PASS | [{"status":409,"body":{"errorCode":"CADM03_STATUS_CONFLICT","detail":"This request or assignment was updated concurrently. Reload and try again.","action":"Roles & Access action","nextStep":"Try again or contact your institute administrator if this continues.","requestReference":"4b26cabf-671a-4e98-a276-c4ff0d9a9917"}},{"status":200,"body":{"id":"559c02fa-bd75-446d-94a2-400289904d0e","status":"REVOKED","subjectUserId":"2e897b80-b275-48c6-9061-0ba86ea7d154","auditEventId":"79c43fba-d44b-4697-be90-f69621509c16"}}] |
| Race 1 DB clean (REVOKED, IAM soft-deleted) | PASS | {"status":"REVOKED","row_version":6,"iam_assignment_id":"bd650eed-b9dd-4926-a6ed-1270c535cd3a","deleted_at":"2026-12-02T18:23:57.254Z"} |
| Seed Race 2 APPROVED | PASS | id=179a2a7f-445f-4281-9c62-296c7ced2476 |
| Race 2 (apply vs cancel): 1x200 + 1x409 (zero 503) | PASS | [{"op":"apply","status":200,"body":{"id":"179a2a7f-445f-4281-9c62-296c7ced2476","status":"ACTIVE","subjectUserId":"2e897b80-b275-48c6-9061-0ba86ea7d154","auditEventId":"7dce8ca5-b5f6-4020-afb7-eddbc6732471"}},{"op":"cancel","status":409,"body":{"errorCode":"CADM03_STATUS_CONFLICT","detail":"This request or assignment was updated concurrently. Reload and try again.","action":"Roles & Access action","nextStep":"Try again or contact your institute administrator if this continues.","requestReference":"9dfa898f-072a-41a0-b834-8a9200cf287b"}}] |
| Race 2 DB clean (no half-applied state) | PASS | {"status":"ACTIVE","row_version":6,"iam_assignment_id":"6abfed14-34a8-49e7-a96c-da6230038d2b","deleted_at":null} |
| Conflict audit check | PASS | sawConflictCode=true auditRows=2 |

Generated: 2026-12-02T18:24:09.884Z