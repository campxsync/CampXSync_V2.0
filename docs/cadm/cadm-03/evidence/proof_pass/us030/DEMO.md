# CADM-03-US-030 Proof Pass (Access Only After Confirmation + Browser Sign-In/Refresh)

- Role tested: `R10` (`FACULTY`) on `student2` (`bdf7a805-ff27-4ecd-862e-4c0c7b7090ae`)
- Request ID: `9f0d6c48-6d29-4642-bd7e-3182322b633f`

| Check | Result | Detail |
|---|---|---|
| (a) Target user initially denied /faculty | PASS | initial=http://localhost:3000/student url=http://localhost:3000/access-denied?reason=forbidden deniedBanner=true |
| (b) R04 assigns R10 -> ACTIVE + takes-effect wording | PASS | http=201 id=9f0d6c48-6d29-4642-bd7e-3182322b633f status=ACTIVE msg="Request applied (ACTIVE). Assigned — takes effect at next sign-in/refresh." |
| (c) Before sign-in/refresh access still absent | PASS | url=http://localhost:3000/access-denied?reason=forbidden deniedBanner=true |
| (d) After sign-in/refresh /faculty access works immediately | FAIL | url=http://localhost:3000/access-denied?reason=forbidden deniedBanner=true resolve={"success":true,"role":"student","destination":"/student"} |
| Cleanup revoke R10 | PASS | {"status":200,"body":{"id":"9f0d6c48-6d29-4642-bd7e-3182322b633f","status":"REVOKED","auditEventId":"693ff0ef-caef-4160-b58a-726a59bd70ba"}} |

Generated: 2026-12-02T11:57:17.179Z