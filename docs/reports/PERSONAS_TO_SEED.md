# DEV Personas (owner-seeded demo accounts)

**Branch:** `feature/java-backend-integration`  
**Checked against:** `.env.audit` email keys only (passwords never printed)  
**Date:** 2026-12-05  

## Already present (long-standing)

| Variable | Email (public) | Typical use |
|---|---|---|
| `PLATFORM_ADMIN_EMAIL` | platformadmin.campx@gmail.com | Platform Admin / Super Admin (R01) |
| `COLLEGE_ADMIN_EMAIL` | campxsync@gmail.com | College Admin (R04 / R31 in some desks) |
| `FACULTY_EMAIL` | faculty.campx@gmail.com | Faculty (R10) — distinct from Faculty Advisor |
| `STUDENT1_EMAIL` / `STUDENT2_EMAIL` | student*.campx@gmail.com | Student personas |
| `REGISTRAR_PILOT_EMAIL` | registrar.pilot.campx@gmail.com | Registrar pilot |
| `INSTITUTION_ADMIN_EMAIL` | inistituteadmin.campx@gmail.com | Institution Admin (R03) |
| `PRINCIPAL_EMAIL` | principal.campx@gmail.com | Principal (R05) |
| `HOD_EMAIL` | hod.campx@gmail.com | Head of Department (R08) — department seed applied |

## Wave-2 demo personas (created 2026-12-05 — temporary DEV)

| Role code | Plain-language role | Email | Env keys |
|---|---|---|---|
| **R02** | System Admin | system.admin@campx-demo.test | `SYSTEM_ADMIN_EMAIL` / `SYSTEM_ADMIN_PW` |
| **R07** | Dean | dean@campx-demo.test | `DEAN_EMAIL` / `DEAN_PW` |
| **R24** | Facility Manager | facility.manager@campx-demo.test | `FACILITY_MANAGER_EMAIL` / `FACILITY_MANAGER_PW` |
| **R28** | Auditor | auditor@campx-demo.test | `AUDITOR_EMAIL` / `AUDITOR_PW` |
| **R34** | Department Staff | department.staff@campx-demo.test | `DEPARTMENT_STAFF_EMAIL` / `DEPARTMENT_STAFF_PW` |
| **R35** | Academic Records Officer | academic.records@campx-demo.test | `ACADEMIC_RECORDS_OFFICER_EMAIL` / `ACADEMIC_RECORDS_OFFICER_PW` |
| **R38** | Provisioning / IAM Operator | iam.operator@campx-demo.test | `IAM_OPERATOR_EMAIL` / `IAM_OPERATOR_PW` |
| **R39** | Faculty Advisor | faculty.advisor@campx-demo.test | `FACULTY_ADVISOR_EMAIL` / `FACULTY_ADVISOR_PW` |

Proof (no secrets): `docs/reports/DEMO_PERSONAS_PROOF.md`  
Seed / teardown: `scripts/dev/demo_personas_seed.mjs`, `demo_personas_link.sql`, `demo_personas_teardown.mjs` (teardown dry-run only so far)

## Missing accounts to seed

**None** for the eight Wave-2 denial personas listed above.

## Head of Department (R08) — department seed applied (DEV synthetic)

See `docs/reports/HOD_R08_SEED_LEDGER.json`. Auth account pre-existed; no HRM schema change.
