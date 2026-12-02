# CADM-03 live apply → revoke evidence

- Subject: `619b460b-d7f9-46b6-b11a-56045a130a52` role `R39`
- Request id: `b77c549b-3113-4bdc-ba74-25d435c9bb1f`
- Submit status: `ACTIVE`
- Revoke status: `REVOKED`

| Step | OK | Detail |
| --- | --- | --- |
| submit+auto-apply | PASS | http=201 id=b77c549b-3113-4bdc-ba74-25d435c9bb1f status=ACTIVE |
| auto ACTIVE | PASS | submit returned ACTIVE |
| revoke | PASS | http=200 status=REVOKED |

SQL read-back: `LIVE_DB_READBACK.md` (request REVOKED; IAM soft-deleted; `CADM03_*` in `audit.events`).  
College UI: `05_college_audit_cadm03_rows.png`. IADM-08 platform desk still `persistence=none` (carry-over).

Generated: 2026-12-02T10:49:48.429Z