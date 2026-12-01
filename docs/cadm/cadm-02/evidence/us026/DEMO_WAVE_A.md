# CADM-02 Wave A — US-026 / US-028 headed addendum

**Date:** 2026-12-01T13:19:33.658Z
**Result:** PASS (5/5)

| Step | Result | Detail |
|---|---|---|
| Resolved non-self target for guardrail/partial demos | PASS | 619b460b-d7f9-46b6-b11a-56045a130a52 |
| US-026 peer/manage surface refused for R31 | PASS | http://localhost:3000/college/users/619b460b-d7f9-46b6-b11a-56045a130a52/action |
| US-026 R03 cross-desk / ceiling surface refused | PASS | http://localhost:3000/access-denied?reason=forbidden |
| US-028 profile-ok / Auth-fail filmed | PASS | S07 CHANGE RESULT · NO APPROVAL STEP

Technical failure

Profile status was updated but authentication lifecycle failed. Reconciliation may be required.

Field: deactivate
History reference: 3e09db86- |
| US-028 Auth-ok / profile-fail filmed | PASS | S07 CHANGE RESULT · NO APPROVAL STEP

Technical failure

Authentication completed but the profile status could not be updated. Reconciliation may be required.

Field: deactivate
History reference: 3de |

## Notes

- Last-admin / peer-admin / other-college remain unit-proven in `AccountActionGuardrailsTest`.
- Headed film adds R31/R03 refusal surfaces + US-028 Auth/profile partial fault paths.
- Owner-open: reconciliation workflow after partial Auth/profile divergence is not invented here.
