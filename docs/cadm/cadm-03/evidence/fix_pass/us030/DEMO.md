# CADM-03-US-030 Fix Pass (Assign & Revoke Headed Proof)

| Check | Result | Detail |
|---|---|---|
| (a) student2 initially denied /faculty | PASS | url=http://localhost:3000/access-denied?reason=forbidden gw={"status":200,"role":"STUDENT","roles":["STUDENT"]} |
| (b) R04 assigns R10 -> ACTIVE + matched wording | PASS | id=96299f4a-7b75-4c97-8260-ba9243b0b135 msg="Request applied (ACTIVE). Assigned — takes effect at next sign-in/refresh for web pages; API gateway identity cache may lag up to 5 minutes." footer="Role changes take effect at next sign-in/refresh for web pages (API gateway identity cache may lag up to 5 minutes for grants and revocations)." |
| (c) After sign-out/sign-in /faculty granted immediately (0s UI lag) | PASS | url=http://localhost:3000/faculty gwAfterAssign={"status":200,"role":"STUDENT","roles":["STUDENT"]} |
| (d) R04 revokes R10 in headed UI | PASS | http=200 |
| (e) After revoke /faculty immediately denied (0s UI lag; Gateway cache recorded) | PASS | immediateUrl=http://localhost:3000/access-denied?reason=forbidden deniedImmediate=true deniedRelogin=true gwAfterRevoke={"status":200,"role":"STUDENT","roles":["STUDENT"]} |

Generated: 2026-12-02T18:41:31.554Z