# CADM-03 B1 Registrar delegation — headed demo

**Date:** 2026-12-02T10:59:00.256Z
**Result:** FAIL (0 pass / 1 fail)

| Step | Result | Detail |
|---|---|---|
| demo-exception | FAIL | page.goto: net::ERR_CONNECTION_REFUSED at http://localhost:3000/api/auth/test-session?role=college_admin&returnTo=%2Fcollege%2Faccess%2Fdelegations
Call log:
  - navigating to "http://localhost:3000/api/auth/test-session?role=college_admin&returnTo=%2Fcollege%2Faccess%2Fdelegations", waiting until "domcontentloaded"
 |

## Screenshots

- `r04_delegations_issue.png` — College Admin issue/revoke desk
- `r31_delegations_view.png` — Registrar own-delegation view

## Stories

US-034..038 Option A (fixed 90-day subset, no re-delegation).
