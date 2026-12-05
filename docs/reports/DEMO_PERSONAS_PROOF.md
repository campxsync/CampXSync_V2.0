# DEV demo personas proof (no secrets)

**Date:** 2026-12-05  
**Project:** CampXSync-Architecture-Dev (`azulbaxszsqxymqmlwfe`) — confirmed before writes  
**Branch:** `feature/java-backend-integration` (local commits only)

## How accounts were created

| Step | Plain-language | Detail |
|---|---|---|
| Auth | Supabase Auth Admin create-user | `POST /auth/v1/admin/users` with `email_confirm=true` (same path as Principal seed). MCP has no create-user tool; SQL into `auth.users` was **not** used. |
| Profile / role | Supabase MCP `execute_sql` | `scripts/dev/demo_personas_link.sql` |
| Passwords | gitignored `.env.audit` only | Keys listed below; never printed or committed |
| Permission grants | Unchanged | Before hash `811aa7087e78a4672fa0d77bb85f8ce5` (2315 grants) = after hash (same) |

## Accounts (emails only)

| Role code | Plain name | Email | Scope |
|---|---|---|---|
| R02 | System Admin | system.admin@campx-demo.test | Platform (`plat.platform_admins`) |
| R07 | Dean | dean@campx-demo.test | College |
| R24 | Facility Manager | facility.manager@campx-demo.test | College |
| R28 | Auditor | auditor@campx-demo.test | College |
| R34 | Department Staff | department.staff@campx-demo.test | College |
| R35 | Academic Records Officer | academic.records@campx-demo.test | College |
| R38 | Provisioning / IAM Operator | iam.operator@campx-demo.test | College |
| R39 | Faculty Advisor | faculty.advisor@campx-demo.test | College (distinct from `FACULTY_EMAIL`) |

Env keys: `SYSTEM_ADMIN_EMAIL`/`_PW`, `DEAN_EMAIL`/`_PW`, `FACILITY_MANAGER_EMAIL`/`_PW`, `AUDITOR_EMAIL`/`_PW`, `DEPARTMENT_STAFF_EMAIL`/`_PW`, `ACADEMIC_RECORDS_OFFICER_EMAIL`/`_PW`, `IAM_OPERATOR_EMAIL`/`_PW`, `FACULTY_ADVISOR_EMAIL`/`_PW`.

## Verification

| Check | Result |
|---|---|
| Seed run 1 | 8 created; password sign-in OK for each |
| Seed run 2 (idempotent) | 8 `created=false`; sign-in still OK |
| Teardown | Dry-run only (`node scripts/dev/demo_personas_teardown.mjs`) — listed deletes, performed none |
| Grant hash | Unchanged |

Scripts: `scripts/dev/demo_personas_seed.mjs`, `demo_personas_link.sql`, `demo_personas_teardown.mjs`  
Ledger: `docs/reports/DEMO_PERSONAS_LEDGER.json`

## Headed denials (1440×900)

Runner: `node scripts/demo/demo_personas_denial_headed.mjs`  
Evidence: `docs/reports/evidence/demo_personas_denial/`

| Story | Plain-language | Label |
|---|---|---|
| CADM-05-US-025 | Campus Resources denials for R07/R24/R28/R34/R35/R38/R39 | Demo-verified (named steps) |
| CADM-06-US-012 | Reporting denials for R02 + same set | Demo-verified (named steps); allowlist empty by default in code |
| CADM-04 R28/R38 | Directory access denied | Demo-verified denial steps |
| CADM-04-US-009 | Rate-limit scrape protection | Partial (Academic assigned-classes gap remains) |
| CADM-04-US-049 | Synthetic demo pack | Partial (no College User Management operator queue) |
