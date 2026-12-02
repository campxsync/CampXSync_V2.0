# CADM-03-US-023 Proof Pass (Request role for not-yet-active account)

- Invited test account: `cadm03.us023.1796236497891@demo.campxsync.test` (`31601f22-e1fa-431b-af30-d852caefd888`)
- Request ID: `e26a61c3-4c29-44c6-a7cf-2cafadae9305`
- UI message observed: `Request recorded (ACTIVE) — waits for account activation. No effective access until the account is activated.`

| Check | Result | Detail |
|---|---|---|
| CADM-02 invite created profile | PASS | http=200 userId=31601f22-e1fa-431b-af30-d852caefd888 |
| Invited account not active in Auth | PASS | profile_status=ACTIVE auth_id=null |
| CADM-03 request allowed for not-yet-active account | PASS | http=201 status=ACTIVE ui="Request recorded (ACTIVE) — waits for account activation. No effective access until the account is activated." |
| AC(1) UI wording "waits for account activation" | PASS | actual_ui_message="Request recorded (ACTIVE) — waits for account activation. No effective access until the account is activated." (expected "waits for account activation" if AC met) |
| CADM-03 did NOT activate or create Auth user | PASS | profile_status=ACTIVE auth_id=null req_status=ACTIVE |

Generated: 2026-12-02T18:35:59.347Z