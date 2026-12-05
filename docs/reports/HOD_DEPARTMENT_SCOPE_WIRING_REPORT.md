# HOD department-scope wiring report

**Date:** 2026-12-05  
**Branch:** `feature/java-backend-integration` (local commits only; not pushed)

## Plain-language summary

Heads of Department (role code R08) must only see their own college department(s). Course Management (ACD-01) is the source of that list. User Management, Directory, and Reporting ask ACD-01 using the signed-in person’s verified identity. They never trust a department id from the browser. If ACD-01 fails or returns no departments, the desk fails closed.

## Contract

| Code | Plain-language |
|---|---|
| ACD-01 | Course Management service (port 8083) |
| `GET /api/v1/courses/hod-department-scope` | “Which departments does this Head of Department own?” |
| Gateway | Front door (port 8080); does **not** send a department header; consumers pull |

Write-up: `docs/cadm/cadm-02/final_seven/ACADEMIC_MODULES_HOD_DEPARTMENT_SCOPE_CONTRACT.md`  
Tests: `HodDepartmentScopeTest`, `PostgresHodDepartmentScopeTest`

## Consumers

| Code | Plain-language | Behaviour |
|---|---|---|
| CADM-02 | College User Management | Already called ACD-01 (`HttpHodDepartmentScopeClient`) |
| CADM-04 | College Directory | Already called ACD-01 (`HodScopeAdapter`) |
| CADM-06 | College Reporting | Wired this pass (`HttpHodDepartmentScopeClient`); removed trusted test department header path |

## DEV seed (owner-approved synthetic)

| Item | Value |
|---|---|
| Auth email | `hod.campx@gmail.com` (existing; not created) |
| Scripts | `scripts/dev/cadm_hod_r08_seed.sql` / `.mjs` + `_rollback.sql` |
| Ledger | `docs/reports/HOD_R08_SEED_LEDGER.json` |
| Marker | preferences / names tagged synthetic (`campx_synthetic`, `[SYNTHETIC]`) |
| HRM schema | unchanged |

## Headed proof (1440×900)

Runner: `node scripts/demo/hod_department_scope_headed.mjs`  
Evidence: `docs/cadm/evidence/hod_department_scope/` — **16 PASS / 0 FAIL**

| Story ID | Plain-language | Label |
|---|---|---|
| CADM-02-US-009 | Permission / limited-view posture | Demo-verified |
| CADM-02-US-015 | Reach User Administration | Demo-verified |
| CADM-02-US-018 | Out-of-department detail hidden | Demo-verified |
| CADM-02-US-019 | HOD limited list with ACD-01 scope | Demo-verified |
| CADM-02-US-031 | Required UI states | Demo-verified |
| CADM-02-US-035 | Persona security pack | Demo-verified |
| CADM-02-US-037 | Headed checklist film | Demo-verified |
| CADM-04-US-013 | Own-department student directory search | Demo-verified |
| CADM-04-US-040 | Raise finding own dept; deny other dept | Demo-verified |
| CADM-06 report run | Real report definition for HOD | **Carry-over** (none exists; synthetic desk-open only) |

## Runtime notes for proof

- CADM-04 allowlist must include R08 (`CAMPX_CADM04_ALLOWLIST` / `-Dcampx.cadm04.allowlist`).
- Student search needs Student Module (STM-01) on port 8093.
- Clear process `CAMPX_CADM06_ALLOWLIST` before CADM-06 unit tests (env pollutes empty-allowlist asserts).
