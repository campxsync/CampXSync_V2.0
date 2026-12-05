# DEV Personas Still Missing (owner seeds — do not create here)

**Branch:** `feature/java-backend-integration`  
**Checked against:** `.env.audit` email keys only (passwords never printed)  
**Date:** 2026-12-05  

Wave 2 headed proofs for Campus Resources (CADM-05), Reporting (CADM-06), and Directory (CADM-04) need accounts the Product Owner seeds in DEV. This file lists what is still missing. **Do not invent accounts, emails, or passwords.**

## Already present in `.env.audit` (not requested)

| Variable | Email (public) | Typical use |
|---|---|---|
| `PLATFORM_ADMIN_EMAIL` | platformadmin.campx@gmail.com | Platform Admin (R01) |
| `COLLEGE_ADMIN_EMAIL` | campxsync@gmail.com | College Admin (R04 / R31 in some desks) |
| `FACULTY_EMAIL` | faculty.campx@gmail.com | Faculty Advisor / faculty persona (R10 / R32 in STM desks) |
| `STUDENT1_EMAIL` / `STUDENT2_EMAIL` | student*.campx@gmail.com | Student personas |
| `REGISTRAR_PILOT_EMAIL` | registrar.pilot.campx@gmail.com | Registrar pilot |
| `INSTITUTION_ADMIN_EMAIL` | inistituteadmin.campx@gmail.com | Institution Admin (R03) |
| `PRINCIPAL_EMAIL` | principal.campx@gmail.com | Principal (R05) |
| `HOD_EMAIL` | hod.campx@gmail.com | Head of Department (R08) email key exists — **department seed still needed** (see below) |

## Missing accounts to seed

| Role code | Plain-language role | Suggested `.env.audit` key | Needed for |
|---|---|---|---|
| **R02** | System Admin | `SYSTEM_ADMIN_EMAIL` (+ password key) | CADM-05-US-025 and CADM-06-US-012 headed denial proofs (browser sign-in as a denied role) |
| **R07** | Dean | `DEAN_EMAIL` | Same headed denial packs |
| **R24** | Facility Manager | `FACILITY_MANAGER_EMAIL` | Same headed denial packs |
| **R28** | Auditor | `AUDITOR_EMAIL` | CADM-04 / CADM-05 / CADM-06 denial and read-only proofs |
| **R34** | Department Staff | `DEPARTMENT_STAFF_EMAIL` | CADM-05-US-025 / CADM-06-US-012 headed denials |
| **R35** | Academic Records Officer | `ACADEMIC_RECORDS_OFFICER_EMAIL` | Same headed denial packs |
| **R38** | Provisioning / Identity and Access Management Operator | `IAM_OPERATOR_EMAIL` or `PROVISIONING_EMAIL` | CADM-04-US-009 / US-049 and CADM-05/06 denial packs |
| **R39** | Faculty Advisor (directory/resources allowlist context) | `FACULTY_ADVISOR_EMAIL` (distinct from STM `FACULTY_EMAIL` if role codes differ) | CADM-05-US-025 / CADM-06-US-012 headed denials |

## Head of Department (R08) — email present, department seed incomplete

| Item | Status | Needed for |
|---|---|---|
| `HOD_EMAIL=hod.campx@gmail.com` | Present in `.env.audit` | Sign-in possible |
| Department membership / department-scope seed for that account | **Still missing / not verified** as a complete Head of Department (R08) department seed | CADM-04-US-009, US-013, US-040, US-049; CADM-02 HOD-scope stories; CADM-06 HOD withholding proofs that need a real department |

Owner action: seed a Head of Department (R08) user linked to a known college department in DEV (and document the department UUID in a gitignored seed note if needed). Without that department seed, HOD-scoped headed proofs remain carry-over even though the email key exists.

## Wave 2 end check

At the end of this pass, re-read `.env.audit`. If the missing emails above appear, run headed proofs for:

- CADM-05-US-025  
- CADM-06-US-012  
- CADM-04-US-009, CADM-04-US-049  

If they are still absent, record those stories as carry-over in `PENDING_RECONCILIATION.csv` (do not wait).
