# Gateway college-header and test-session proof

| Step | Result | Detail |
|---|---|---|
| Direct CADM rejects unsigned/forged college header | PASS | status=401 body={"errorCode":"CADM01_MISSING_INTERNAL_AUTH","detail":"You are not authorized for this action.","nextStep":"Reload the page or contact your institute administrat |
| Gateway overview ignores forged X-College-Id | PASS | status=200 collegeId=a0000000-0000-0000-0000-000000000002 forged=b0000000-0000-0000-0000-000000000099 |
| Test-session disabled in production even if ENABLE_TEST_SESSION=true | PASS | fail-closed |
| Test-session allowed in development | PASS | DEV path |
