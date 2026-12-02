# CADM-03 DEV persona matrix (S1)

Credentials live in repo-root `.env.audit` only — **never commit or print passwords**.

| RBAC | Resolve role (test-session) | Email var | Password var | CADM-03 S1 BFF |
|---|---|---|---|---|
| R04 College Admin | `college_admin` | `COLLEGE_ADMIN_EMAIL` | `COLLEGE_ADMIN_PW` | Allowed (read) |
| R05 Principal | `principal` | `PRINCIPAL_EMAIL` | `PRINCIPAL_PW` | Allowed (read) |
| R31 Registrar | `registrar` | `REGISTRAR_PILOT_EMAIL` | `REGISTRAR_PILOT_PW` | Allowed (read) |
| R08 HOD | `hod` | `HOD_EMAIL` | `HOD_PW` | **403** at BFF (explicit refuse) |
| R03 Institution Admin | `institution_admin` | `INSTITUTION_ADMIN_EMAIL` | `INSTITUTION_ADMIN_PW` | **403** at BFF |

| R28 Auditor | `auditor` | `AUDITOR_EMAIL` | `AUDITOR_PW` | **403** at BFF — headed `docs/cadm/cadm-03/evidence/s2/r28_forbidden.png` |