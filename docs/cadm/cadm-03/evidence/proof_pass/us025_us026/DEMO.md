# CADM-03-US-025 & US-026 Proof Pass (Principal Approval Queue)

- Req A (Approved): `5528ba97-1423-401e-9004-9510a40a9925`
- Req B (Rejected): `ffa8da79-295f-4cd1-a3fe-a65450dc379d`
- Req C (SoD approver=target refused): `c955dc7d-c98e-4d52-9440-92fcfc6a394c`

| Check | Result | Detail |
|---|---|---|
| Seed Req A (R35 AWAITING_APPROVAL) | PASS | id=5528ba97-1423-401e-9004-9510a40a9925 status=AWAITING_APPROVAL |
| Seed Req B (R36 AWAITING_APPROVAL) | PASS | id=ffa8da79-295f-4cd1-a3fe-a65450dc379d status=AWAITING_APPROVAL |
| Seed Req C (target=R05 SoD test) | PASS | id=c955dc7d-c98e-4d52-9440-92fcfc6a394c status=AWAITING_APPROVAL |
| Requester R04 cannot approve own request | PASS | http=403 code=FORBIDDEN |
| R05 approver==target refused (SoD) | PASS | http=409 code=CADM03_SOD_VIOLATION detail="Approver must be distinct from requester and target." |
| US-025 R05 headed Approve | PASS | http=200 status=APPROVED |
| US-026 R05 headed Reject with reason | PASS | http=200 status=REJECTED |
| R04 applies approved Req A | PASS | http=200 status=ACTIVE |
| DB decisions recorded | PASS | [{"request_id":"5528ba97-1423-401e-9004-9510a40a9925","decider_user_id":"c05a0000-0000-4000-8000-000000000005","decision":"APPROVED","reason":"Approved","status":"ACTIVE"},{"request_id":"ffa8da79-295f-4cd1-a3fe-a65450dc379d","decider_user_id":"c05a0000-0000-4000-8000-000000000005","decision":"REJECTED","reason":"Rejected","status":"REJECTED"}] |

Note: UI `/college/access/approvals` Reject button submits fixed `reason: "Rejected"` (no custom reason input field in UI).

Generated: 2026-12-02T11:51:12.527Z