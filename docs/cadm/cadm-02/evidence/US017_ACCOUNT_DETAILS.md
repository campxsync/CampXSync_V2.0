# CADM-02-US-017 — User account details (S03)

**Date:** 2026-12-01
**Done level:** partially completed (headed PASS; Stitch side-by-side deferred; R05 NOT VERIFIED)

## Delivery

| Clause | Status |
|---|---|
| Permitted account/profile facts | Yes — account / directory / roles sections |
| Never password/token/invite secret | Yes — API + UI copy; headed scan |
| No role → access message | Yes — `accessMessage` when empty role list |
| Distinct account vs directory vs roles | Yes |

- GET `/api/v1/cadm/02/users/{id}` wired
- Headed: `docs/cadm/cadm-02/evidence/us017/DEMO.md`
