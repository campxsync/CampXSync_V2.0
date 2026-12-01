# CADM-02-US-018 headed demo

**Date:** 2026-12-01T11:56:32.992Z
**Result:** PASS (6/6)

| Step | Result | Detail |
|---|---|---|
| R31 readonly banner | PASS |  |
| R31 no invite nav | PASS |  |
| R31 invite page has no submit | PASS |  |
| R31 direct write BFF refused 403 | PASS | {"status":403,"errorCode":"FORBIDDEN","blocked":true} |
| R03 no CADM-02 desk | PASS | http://localhost:3000/access-denied?reason=forbidden |
| R28 no CADM-02 controls | PASS | http://localhost:3000/api/auth/test-session?role=auditor&returnTo=%2Fcollege%2Fusers |

- R05 Principal: **NOT VERIFIED** (no principal UI role bucket)
- R08 HOD: **NOT VERIFIED** (no HOD seed); unit matrix covers no-manage
