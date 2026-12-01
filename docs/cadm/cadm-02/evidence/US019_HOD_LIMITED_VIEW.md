# CADM-02-US-019 — HOD limited view with department scope

**Date:** 2026-12-01  
**Done level:** partially completed

## Delivery

| Clause | Status |
|---|---|
| Department scope from Academic Modules | **NOT FOUND** — interim source `iam.role_assignments.department_id` for HOD/R08 |
| Out-of-department denied / not revealed | **Yes** — list filter + detail returns empty item (404 path) |
| Contact mask DEFAULT | **Yes** — `first***@domain` / username `f***` via `Cadm02ContactMask` |
| No edit/action controls | **Yes** — limited actors treated as read-only in UI posture |
| Headed R08 demo | **NOT VERIFIED** — no HOD login seed / no HOD role_assignments on DEV |

## Tests

- `Cadm02ContactMaskTest` PASS
- Full module `mvn test` PASS
- `npx tsc --noEmit` PASS

## Blocker for Demo-verified

Seed an R08 HOD persona with `department_id` on `iam.role_assignments`, or confirm Academic Modules department-scope API, then re-run headed demo.
