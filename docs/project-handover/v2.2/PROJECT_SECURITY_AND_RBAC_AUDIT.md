# Project Security and RBAC Audit (V2.2)

**Inspection date:** 2026-12-10 (V2.2 HRMS Wave Update)  
**Tip:** `feature/java-backend-integration` @ `17840b87`  
**No secrets printed. No branch switch/commit/push.**  


## Layers distinguished

| Layer | Meaning |
| --- | --- |
| Target architecture | UI→Gateway→Java→Postgres→Intelligence (AGENTS.md) |
| Documented | Agreement, RBAC matrix v3, wave reports |
| Inspected implementation | Tip source VERIFIED |
| Runtime-tested | NOT run this session |

## Allowlists — code default vs start_stack

| Desk | Env var | Code default (middleware) | `start_stack.ps1` if unset | Affected routes |
| --- | --- | --- | --- | --- |
| CADM-04 Directory | `CAMPX_CADM04_ALLOWLIST` | empty → deny | (set in stack if present) | `/college/directory*` |
| CADM-05 Resources | `CAMPX_CADM05_ALLOWLIST` | empty → deny | `R04,R05,R08,R31` | `/college/resources*` |
| CADM-06 Reports | `CAMPX_CADM06_ALLOWLIST` | empty → deny | `R04,R05,R08,R31` | `/college/reports*` |
| CADM-07 Audit desk | `CAMPX_CADM07_ALLOWLIST` | empty → deny | `R04,R05,R08,R10,R31` | `/college/audit-compliance*` (**page missing**) |
| CADM-08 Integrations | `CAMPX_CADM08_ALLOWLIST` | empty → deny | `R04,R05` (owner decision; was R31 earlier then narrowed) | `/college/integrations*` |

**Production guidance:** keep empty (deny-all). Do **not** recommend enabling prod allowlists.

Also: `CAMPX_CADM08_HISTORY_SAVE` / `REAL_FLOWS` / `TEST_FIXTURE` — code defaults off/false; start_stack sets true for non-prod (VERIFIED script).

## AuthN / AuthZ (inspected)

| Control | Finding | Class |
| --- | --- | --- |
| Supabase Auth + cookies | Login/middleware | VERIFIED |
| JWT → Gateway claims | AGENTS + gateway code | DOCUMENTED + PARTIAL inspect |
| HMAC `X-Gateway-*` | Required | DOCUMENTED |
| Client college/tenant headers | Must not authorize | DOCUMENTED; CADM guards REPORTED |
| R31 Registrar distinct | nav + resolve-role | VERIFIED |
| Residual `@/lib/db` | faculty, student pages, resolve-role, attendance report, etc. | VERIFIED path list |
| RLS / FORCE RLS | Scripts + module Step0 proofs | DOCUMENTED / REPORTED; live NOT VERIFIED |
| Cross-tenant penetration | Not run | NOT STARTED / DOCUMENTED gap |
| CADM-07 security surface | Guard without service | PARTIAL / misleading |

## Residual direct SQL (VERIFIED grep on tip)

- `frontend/src/lib/auth/resolve-role.ts`
- `frontend/src/app/(dashboard)/college/faculty/page.tsx`
- `frontend/src/app/api/college/faculty/route.ts`
- `frontend/src/app/api/college/attendance/report/route.ts`
- `frontend/src/app/(dashboard)/student/page.tsx`
- `frontend/src/app/api/student/**` (address, corrections, history, admissions/documents)

## Risks

| ID | Risk | Priority |
| --- | --- | --- |
| S-01 | Residual FE SQL | HIGH |
| S-02 | No penetration suite | HIGH before prod |
| S-03 | CADM-07 nav to missing desk | MEDIUM |
| S-04 | Non-prod allowlist/history/REAL_FLOWS if leaked to prod | CRITICAL if misconfigured |
| S-05 | Secrets for CADM-08 connectors | BLOCKED facility |

Secrets: retrieve via approved vault / `.env.audit` **names only**.

---

## V2.2 Update — HRMS Wave (`HRM-01`–`HRM-04`) RBAC, `Row-Level Security (RLS)` & Allowlist Posture

1. **`College Admin (R04)` Exclusion from `HRM-04` (`D-RBAC-M12`, `HRM04-OD-11`):**
   - `College Admin (R04)` holds **`0`** `hrm04.*` grants in `iam.role_permissions` and `iam.role_template_permissions`.
   - `R04` is explicitly denied at Next.js `middleware.ts`, BFF routes (`403 HRM04_FORBIDDEN_R04`), Java `Hrm04SecurityContext` (`403 HRM04_FORBIDDEN_ROLE`), and PostgreSQL `FORCE Row-Level Security (RLS)` policies (`role NOT IN ('COLLEGE_ADMIN', 'R04')`).
2. **`Segregation of Duties (SoD)` (`D-RBAC-M13`):**
   - Enforced across `HRM-01`–`HRM-04`: `requester != approver`, `Head of Department (R08)` escalates to `Principal (R05)`, `HR Manager (R17)` is blocked from routine line approvals, `Principal (R05)` own leave/attendance/appraisal is approved externally and recorded by `HR Manager (R17)`.
   - In `HRM-04`, three-actor separation (`Rater != Calibrator != Final Approver Principal (R05)`) is enforced for standard appraisals, with `HRM04-OD-16 Option (b)` governing `Principal (R05)`-rated appraisals (`R08`, `R17`, `R18`, unassigned staff) via independent HR calibration and an extra `audit.events` entry.
3. **`Auditor (R28)` Shared-Audit-Only Access (`HRM-03`, `HRM-04`):**
   - `Auditor (R28)` reads audit trails exclusively via `audit.events` (`/api/v1/hrm/04/audit`), with zero direct raw punch reads (`HRM-03`) and zero `P4` calibration notes or 360-peer identities (`HRM-04`).
4. **Empty-Default Middleware Allowlists (`frontend/src/middleware.ts`):**
   - `CAMPX_HRM01_ALLOWLIST`, `CAMPX_HRM02_ALLOWLIST`, `CAMPX_HRM03_ALLOWLIST`, and `CAMPX_HRM04_ALLOWLIST` all default to `""` (deny all) in code; non-production overrides are set in `scripts/dev/start_stack.ps1`.
5. **Dual-Secret HMAC Rotation & `SecurityMasker`:**
   - `GatewayHmacVerifier` (`logger/`) supports `CAMPX_INTERNAL_SECRET` + `CAMPX_INTERNAL_SECRET_PREVIOUS` zero-downtime rotation.
   - All four services set `SET LOCAL ROLE authenticated` + `request.jwt.claims` + `prepareThreshold=0` on HikariCP and redact PII/tokens via `SecurityMasker`.
