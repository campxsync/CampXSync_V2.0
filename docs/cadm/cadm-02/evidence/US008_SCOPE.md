# CADM-02-US-008 — College scope from verified identity

**Date:** 2026-12-01

## Rules enforced

| Rule | Implementation |
|---|---|
| College/tenant only from verified gateway identity | `CollegeScopeGuard.resolve` uses `auth` headers only |
| Client `collegeId` / `selectedCollegeId` query ignored unless identical | Mismatch → `CADM02_SCOPE_VIOLATION` |
| Forged different college refused | Unit test `forgedClientCollegeIsRefused` |
| R03 after handover refused | `CADM02_R03_REFUSED` (handover live check in US-011) |
| Missing verified college denied | `CADM02_SCOPE_DENIED` |

## Tests

`mvn test` in `cadm-02-user-management-service` — `CollegeScopeGuardTest` + `Cadm02HealthAndHmacTest`.
