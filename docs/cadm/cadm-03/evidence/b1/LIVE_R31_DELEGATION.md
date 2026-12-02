# B1 Option A — Registrar assign under delegation then refuse after revoke

| Step | Result |
|---|---|
| R04 issue | HTTP 201 id `928cb238-…` ACTIVE, validTo +90 days, roleSubset `[R39]` |
| R31 submit+apply | HTTP 201 status **ACTIVE** id `37e5670b-…` |
| R04 revoke delegation | HTTP 200 REVOKED |
| R31 submit after revoke | HTTP 409 `CADM03_DELEGATION_REQUIRED` |

Evidence time: 2026-12-02T11:08Z DEV.
Headed UI: `docs/cadm/cadm-03/evidence/b1/DEMO.md` (R04 issue form + R31 view).
