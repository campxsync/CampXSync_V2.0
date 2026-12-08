# Project Security and RBAC Audit (V2.1)

**Inspection date:** 2026-12-08  
**Tip:** `feature/java-backend-integration` @ `7568a4d723808aa1fb9f2c4bad3dd90541bad152`  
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
