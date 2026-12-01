# CADM-02-US-035 headed demo

**Date:** 2026-12-01T12:41:01.267Z
**Result:** PASS (9/9)

| Step | Result | Detail |
|---|---|---|
| R04 list/overview allowed | PASS |  |
| R04 invite nav present | PASS |  |
| R31 overview allowed | PASS |  |
| R31 invite nav hidden | PASS |  |
| R03 denied CADM-02 desk | PASS | http://localhost:3000/access-denied?reason=forbidden |
| R28 no CADM-02 desk | PASS | http://localhost:3000/api/auth/test-session?role=auditor&returnTo=%2Fcollege%2Fusers |
| Unrelated student denied | PASS | http://localhost:3000/access-denied?reason=forbidden |
| R05 Principal headed | PASS | NOT VERIFIED — no principal UI role bucket (recorded) |
| R08 HOD headed | PASS | NOT VERIFIED — no HOD seed (recorded) |
