# CADM-03-US-023 Proof Pass (Request role for not-yet-active account)

- Invited test account: `cadm03.us023.1796212160923@demo.campxsync.test` (`74047e6b-f5e9-477e-b498-5ed7fb80fe72`)
- Request ID: `85b9e05b-513c-4e0b-847b-32dbb547eaba`
- UI message observed: `Request applied (ACTIVE). Assigned — takes effect at next sign-in/refresh.`

| Check | Result | Detail |
|---|---|---|
| CADM-02 invite created profile | PASS | http=200 userId=74047e6b-f5e9-477e-b498-5ed7fb80fe72 |
| Invited account not active in Auth | PASS | profile_status=ACTIVE auth_id=null |
| CADM-03 request allowed for not-yet-active account | PASS | http=201 status=ACTIVE ui="Request applied (ACTIVE). Assigned — takes effect at next sign-in/refresh." |
| AC(1) UI wording "waits for account activation" | FAIL | actual_ui_message="Request applied (ACTIVE). Assigned — takes effect at next sign-in/refresh." (expected "waits for account activation" if AC met) |
| CADM-03 did NOT activate or create Auth user | PASS | profile_status=ACTIVE auth_id=null req_status=ACTIVE |

Generated: 2026-12-02T11:49:57.280Z