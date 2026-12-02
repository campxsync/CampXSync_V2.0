# CADM-03-US-037 & US-013 Proof Pass

- Delegation ID: `bf5a9aac-2791-4b37-b682-50e0da8007e6`
- R04 assignment (other): `4b2f1de2-c3f3-4ed7-9d98-56c9dc6492ff`
- R31 assignment (own delegation): `1bd21119-fe6d-4e09-8344-9c077fb7d278`

| Check | Result | Detail |
|---|---|---|
| Setup: R04 issues R39 delegation to R31 | PASS | delId=bf5a9aac-2791-4b37-b682-50e0da8007e6 |
| Setup: R04 creates ACTIVE assignment reqOther | PASS | reqOther=4b2f1de2-c3f3-4ed7-9d98-56c9dc6492ff |
| R31 creates ACTIVE assignment reqOwn under own delegation | PASS | reqOwn=1bd21119-fe6d-4e09-8344-9c077fb7d278 |
| US-037 R31 revoke of R04 assignment REFUSED | PASS | http=403 code=CADM03_DELEGATION_REVOKE_SCOPE detail="You may only revoke assignments made under your own delegation." |
| US-037 R31 revoke of own-delegation assignment SUCCEEDS | PASS | http=200 status=REVOKED |
| US-013 detail API returns history vs UI display recorded | PASS | apiHistoryRows=5 uiHistoryText="History timeline is not available in Release 1 read screens." |

Generated: 2026-12-02T12:13:34.756Z