# CADM-06 Reporting & Analytics — Build Defaults & Owner Decisions

**Date:** 2026-12-04  
**Branch:** `feature/java-backend-integration` (local commits only, never pushed)  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`)  
**Governing Sources (read in place):**
- `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-06_Reporting_Analytics_Blueprint_V1.1.md`
- `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-06_v1.1_Change_log_and_Carry_Over.md`
- `D:\CampXSync\CampXSync_V2.0\docs\user-stories\CADM-06_User_Stories.csv`
- `docs/cadm/cadm-06/STEP0_REPORT.md`

---

## Service & Route Defaults (Verified in Step 0)

| Item | Value | Basis |
|---|---|---|
| Service Directory | `services/administration-services/cadm-06-reporting-service` | Mirrors `cadm-04-directory-service` & `cadm-05-campus-resources-service` |
| Service Port | `8112` | Confirmed free in Step 0 (next after `CADM-05` `:8111`) |
| API Gateway Prefix | `/api/v1/cadm/06` | Registered in `GatewayConfig.java` → `http://localhost:8112/api/v1/cadm/06` |
| Frontend Desk Route | `/college/reports` | Guarded by `CAMPX_CADM06_ALLOWLIST` in `frontend/src/middleware.ts` |
| Frontend BFF Route | `/api/college/reports` | Proxies via API Gateway `:8080` (zero direct DB access) |
| Allowlist Config | `CAMPX_CADM06_ALLOWLIST` / `-Dcampx.cadm06.allowlist` | Defaults to `""` (empty = deny all) in code; set in DEV startup only |
| Permission Keys | `cadm06.view`, `cadm06.run`, `cadm06.export`, `cadm06.manage-college-settings`, `cadm06.view-history-all`, `cadm06.view-history-own` | Additive only; non-`cadm06.*` keys & grants hash-verified unchanged |

---

## Owner-Approved Decisions (`D-01` to `D-07`)

| ID | Decision | Implementation Default |
|---|---|---|
| **D-01** | **Storage** | New schema `cadm06` with exactly two metadata-only tables (`cadm06.college_report_settings`, `cadm06.report_run_history`), `ENABLE` + `FORCE ROW LEVEL SECURITY` by `tenant_id` and `college_id`, rollback script included. Zero result rows, source payloads, or export payloads stored. |
| **D-02** | **Registry & Service Boundary** | Separate `cadm-06-reporting-service` (`:8112`, `/api/v1/cadm/06`). Code-level `ApprovedReportRegistry` ships **EMPTY** (`"No reports published for this scope."`). Startup/registration refuses any definition missing purpose, audience, source owner, published source contract, approved fields, calculation rules, scope, classification, execution timeout, or maximum size. No API or UI creates/edits definitions. |
| **D-03** | **Synthetic Fixture** | `CADM06_TEST_SYNTHETIC_REPORT` and stub source exist only in automated tests or an explicit opt-in non-production test profile (`CAMPX_CADM06_TEST_FIXTURE=true` / `-Dcampx.cadm06.testFixture=true`). Never in real catalogue or dashboard; startup refuses if requested in production (`NODE_ENV=production` / `CAMPX_ENV=production`). Reachable only in the separate "Synthetic Verification" panel with banner `TEST FIXTURE - SYNTHETIC DATA`. Synthetic rows carry unique marker values (`SYNTH_MARKER_CADM06_ROW_...`) for log-leak checks. |
| **D-04** | **Default College State** | Any published report defaults to **DISABLED** for a college until College Admin (`R04`) enables it in `cadm06.college_report_settings`. |
| **D-05** | **Allowlist & Permissions** | Additive `cadm06.*` keys granted only to College Admin (`R04`: manage+export), Principal (`R05`: view+export), Head of Department (`R08`: view+export), and Registrar (`R31`: view+export). Eleven other roles (`R01`, `R02`, `R03`, `R07`, `R10`, `R24`, `R28`, `R34`, `R35`, `R38`, `R39`) receive zero access. `CAMPX_CADM06_ALLOWLIST` defaults to empty in code. |
| **D-06** | **Carry-Over (Not Built in V1)** | API Gateway rate limiter (service-level `Cadm06RateLimiter` only in V1), 8 missing `.env.audit` DEV personas (`R02`, `R07`, `R24`, `R28`, `R34`, `R35`, `R38`, `R39` proven by API tests), scheduled execution and Kafka (disabled in V1), and `CADM-02` direct `audit.events` history read remediation (recorded as separate concern). |
| **D-07** | **Run States** | `STARTED`, `COMPLETED`, `FAILED`, `TIMED_OUT` for `CADM-06` run attempts only; source-provided data statuses shown verbatim and never mapped; recorded only when reliably determined. |

---

## Step 0 Contradictions / Notes Recorded

1. **Trusted Department Scope:** API Gateway (`:8080`) does **not** forward `X-Department-Id`, and `course-management-service` (`ACD-01`, `:8083`) is not in `scripts/dev/start_stack.ps1`. Therefore, Head of Department (`R08`) department scope fails closed in live DEV and is proven positively via the synthetic fixture (`US-014`).
2. **Candidate Reports (`CR-01`, `CR-02`, `CR-03`):** All three are **BLOCKED** in Step 0; `US-036`, `US-037`, and `US-038` remain **HELD** by design.
3. **Export Policy (`IADM-05`):** `IADM-05` (`:8103`) has no `EXPORT` policy propose/publish path; real exports remain **denied** in V1 (`US-039`, `US-040`).
