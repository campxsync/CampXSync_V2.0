# CADM-02-US-035 — Security and persona test pack

**Date:** 2026-12-02 (PARTIAL consolidated closure refresh)  
**Done level:** partially completed — **R08 BLOCKED** (D-02/D-04); all other matrix actors evidenced

## Matrix (offline + guards)

| Actor | list | details | create | edit | deactivate | reactivate | history | Live headed |
|---|---|---|---|---|---|---|---|---|
| R04 | allow | allow | allow | allow | allow | allow | allow | PASS (prior) |
| R05 | allow | allow | deny | deny | deny | deny | deny | **PASS** `wave_a/r05/` + `partial_closure/stitch/r05_*` |
| R08 | allow | allow | deny | deny | deny | deny | deny | **BLOCKED** — no seed |
| R31 | allow | allow | deny | deny | deny | deny | deny | PASS (prior) |
| R03 | deny | deny | deny | deny | deny | deny | deny | PASS (prior) |
| R28 | deny | deny | deny | deny | deny | deny | deny | unit + prior |
| STUDENT | deny | deny | deny | deny | deny | deny | deny | unit |

## Other clauses

| Clause | Status |
|---|---|
| Forged college refused | Yes — CollegeScopeGuardTest |
| Unsigned gateway call refused | Yes — Cadm02HealthAndHmacTest |
| No frontend direct DB | Yes — Cadm02FrontendBoundaryScanTest |
| No role-grant path | Yes — Cadm02NoRoleGrantPathTest |
| Log scrub / safe errors | Yes — Cadm02SafeErrorsTest |
| Automated tests | Cadm02PersonaMatrixTest + full module 69/69 |

Headed smoke: `docs/cadm/cadm-02/evidence/us035/DEMO.md` (prior) + partial_closure R05 captures.
