# CADM-04 Close-Out Report (Updated After Route Guard Fix)

**Date:** 2026-12-04  
**Branch:** `feature/java-backend-integration` (local commits only, never pushed)  
**Agreement checked:** `docs/AGREEMENT_V2.1.md` (Version: V2.1 – FINAL Agreement)  
**Target DB:** Development Supabase `azulbaxszsqxymqmlwfe` only

## Reconciled Story Counts (53 Total)
- **Demo-verified:** 29 (`US-012`, `US-014`, `US-016` upgraded after headed 1440x900 run + negative `/college/*` tests)
- **Screen-ready:** 5
- **API-ready:** 7
- **Partial:** 7
- **HELD:** 5

## Route Guard Fix & Headed Verification (`1440x900`)
- Updated `frontend/src/middleware.ts` to allow V1 `CAMPX_CADM04_ALLOWLIST` roles (`R05`, `R08`, `R31`, `R10`, excluding `DEAN` / `R03` / `R28`) on `/college/directory` and `/college/directory/*` only.
- Headed Playwright results (`docs/cadm/cadm-04/evidence/headed/ROLES_GUARD_RESULTS.json`): **12/12 PASS** (`R05` Principal, `R08` HOD, `R31` Registrar, `R10` Faculty on `/college/directory`; `R05` & `R31` view-only search; `R08` unresolved scope fail-closed; `R10` limited lookup; `R03` denied on `/college/directory`; `R10` denied on `/college/users`, `R08` denied on `/college/access`, `R05` denied on `/college/students`).
- `cadm-04-directory-service` unit tests: **21/21** passed. Frontend `tsc --noEmit`: **0 errors**.

## Carry-Over Register (Do Not Build in This Pass)
1. Gateway-level rate limiter (`CADM-04-US-009` enforced at CADM-04 service ingress today).
2. `R28` Auditor and `R38` Provisioning/IAM Operator demo accounts in `.env.audit` (`US-028`, `US-047`, `US-049`).
3. Academic Modules assigned-classes contract for `R10` Faculty (`US-015`).
4. HRM-01 Employee Information runtime service (`US-011`, `US-018`, `US-036` HELD).
5. `GatewaySubjectIntegrationTest.testRouteSubjectVersionDiffViaGateway` order-dependence in full `api-gateway` suite (passes standalone `1/1` on `9d5eacf` and `HEAD`).
