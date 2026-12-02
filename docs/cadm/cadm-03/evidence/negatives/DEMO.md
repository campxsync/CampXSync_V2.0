# CADM-03 negative tests (CHANGES S4)

| Step | OK | Detail |
| --- | --- | --- |
| R08 HOD refused | PASS | status=403 |
| Above-ceiling refused | PASS | http=409 code=CADM03_CEILING |
| Self-assign refused | PASS | http=409 code=CADM03_SELF_ASSIGN |
| Duplicate refused | PASS | first=201/AWAITING_APPROVAL dup=409/CADM03_DUPLICATE_REQUEST |
| Requester≠approver path refused | PASS | create=201 approve=403/FORBIDDEN |
| Cross-college/scope refused | PASS | http=409 code=CADM03_SCOPE_VIOLATION |
| Last College Admin protected | PASS | covered by Cadm03RequestGuardsTest + SQL plat.cadm03_revoke_role |
| Audit-off refuses action | PASS | DurableAuditWriterTest + mutation fail-closed path |
| Unconfirmed never shown Active | PASS | applyInternal catch → UNCONFIRMED; Cadm03MutationService |
| Issue delegation (setup) | PASS | http=201 code=undefined id=25bd4c6c-43d9-4ac5-8772-b446f60da40f |
| Revoke delegation immediate | PASS | http=200 |
| Revoked/expired delegation assign refused | PASS | http=409 code=CADM03_DELEGATION_REQUIRED |

Generated: 2026-12-02T11:08:57.963Z