# CADM-02-US-035 — Security and persona test pack

**Date:** 2026-12-01
**Done level:** partially completed (unit matrix + headed smoke PASS; R05/R08 NOT VERIFIED; cross-college DB pen suite not re-run this slice)

## Matrix (offline + guards)

| Actor | list | details | create | edit | deactivate | reactivate | history |
|---|---|---|---|---|---|---|---|
| R04 | allow | allow | allow | allow | allow | allow | allow |
| R05 | allow | allow | deny | deny | deny | deny | deny |
| R08 | allow | allow | deny | deny | deny | deny | deny |
| R31 | allow | allow | deny | deny | deny | deny | deny |
| R03 | deny | deny | deny | deny | deny | deny | deny |
| R28 | deny | deny | deny | deny | deny | deny | deny |
| STUDENT | deny | deny | deny | deny | deny | deny | deny |

## Other clauses

| Clause | Status |
|---|---|
| Forged college refused | Yes — CollegeScopeGuardTest |
| Unsigned gateway call refused | Yes — Cadm02HealthAndHmacTest |
| No frontend direct DB | Yes — Cadm02FrontendBoundaryScanTest |
| No role-grant path | Yes — Cadm02NoRoleGrantPathTest |
| Log scrub / safe errors | Yes — Cadm02SafeErrorsTest |
| R05/R08 live headed | NOT VERIFIED (seed/UI gap) |

- Headed: docs/cadm/cadm-02/evidence/us035/DEMO.md
