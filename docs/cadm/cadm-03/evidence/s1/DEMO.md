# CADM-03 S1 read desks — headed demo

**Date:** 2026-12-02T10:27:54.702Z
**Result:** PASS (14 pass / 0 fail)

| Step | Result | Detail |
|---|---|---|
| R04 overview | PASS | overview=1 note=1 |
| R04 catalogue | PASS |  |
| R04 assignments | PASS |  |
| R04 effective | PASS |  |
| R05 overview | PASS | overview=1 note=1 |
| R05 catalogue | PASS |  |
| R05 assignments | PASS |  |
| R05 effective | PASS |  |
| R31 overview | PASS | overview=1 note=1 |
| R31 catalogue | PASS |  |
| R31 assignments | PASS |  |
| R31 effective | PASS |  |
| R08 HOD UI forbidden or empty | PASS | ui=0 api403=true |
| R03 no CADM-03 access | PASS | ui=0 api403=true |

## Personas

- R04 `COLLEGE_ADMIN_EMAIL`
- R05 `PRINCIPAL_EMAIL`
- R31 `REGISTRAR_PILOT_EMAIL`
- R08 `HOD_EMAIL` — expect BFF 403
- R03 `INSTITUTION_ADMIN_EMAIL` — expect BFF 403

Screenshots: `docs\cadm\cadm-03\evidence\s1`