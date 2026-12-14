# HRM-08 HR Analytics & Reports Service (`:8122`) — Gate G0 Read-Only Inventory Report

**Document:** `docs/hrm/hrm-08/STEP0_INVENTORY_REPORT.md`  
**Date:** 2026-12-14  
**Story / Gate:** `US-051` / `HRM08-OD-06` (Gate `G0` — Read-Only Inventory)  
**Branch & Baseline Commit:** `feature/java-backend-integration` @ `6a31a17a`  
**Target Environment:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`) ONLY — **ZERO** code, schema, IAM, or git mutations performed in Gate `G0`. Production (`ekspahbsbwdpraaqfqui`) and legacy staging (`kpwdvvcschankgggitnj`) untouched.

**Authoritative Inputs Read in Full:**
1. Service Blueprint V1.1.1: `D:\CampXSync\Documentation\HRMS\MicroServices\hrm_08_hr_analytics_reports_service_blueprint_v1_1_1.md`
2. Architecture Diagram V1.1.1: `D:\CampXSync\Documentation\HRMS\MicroServices\hrm_08_hr_analytics_reports_service_blueprintV1.1.png`
3. V1.1.1 Change Log & Carry-Over Register: `D:\CampXSync\Documentation\HRMS\MicroServices\HRM08_V1_1_1_CHANGE_LOG.md`
4. User Stories Backlog (53 stories, 14 columns incl. `Depends_On`): `D:\CampXSync\CampXSync_V2.0\docs\user-stories\HRM08_USER_STORIES_V1_1_1.csv` (`48` MVP stories `US-001`–`US-040`, `US-045`–`US-052`; `5` strictly `HELD`: `US-041`–`US-044`, `US-053`)
5. Master Enterprise RBAC Matrix (`v3.0.2`): `D:\CampXSync\Documentation\OverAllArchitecture\CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md`

---

## 0. Active Workspace MCP Servers & Tooling Routing Audit

| MCP Server / Tool | Workspace Status (2026-12-14) | Routing & Fallback Strategy |
|---|---|---|
| **`Supabase MCP`** | **UNAVAILABLE IN CURRENT SESSION** (`call_mcp_tool` not exposed in tool declarations after system server restart at `2026-12-14T06:25:19Z`) | **Fallback used in G0:** Read-only Node `pg` client (`g0_dev_inventory.mjs` / `g0_dev_inventory_2.mjs`) connected directly to DEV `azulbaxszsqxymqmlwfe` via `SUPABASE_JDBC_URL`/`SUPABASE_USER`/`SUPABASE_PASSWORD` with explicit safety guard aborting on any non-DEV ref. If Supabase MCP reconnects before G3/G6, DDL apply and live RLS verification will route through it; otherwise will use owner-approved `psql`/Node `pg` runner against `azulbaxszsqxymqmlwfe`. |
| **`StitchMCP`** | **UNAVAILABLE IN CURRENT SESSION** (`call_mcp_tool` not exposed) | Will re-check before Gate `G5` UI coding (`US-032`..`US-035`). If still unavailable in G5, will log explicitly and build the 4 Next.js workspaces directly using the locked CampXSync design tokens (`hrm-07` / `hrm-05` layout grammar). |
| **`ChatGPT MCP`** | **UNAVAILABLE IN WORKSPACE** | Not configured in workspace. **Review Gate Strategy:** Self-check + **CodeRabbit** (`code-reviewer` / CLI) at end of each code gate (`G3`–`G6`) + mandatory human owner STOP at every gate (`G0`, `G3`, `G4`, `G5`, `G6`). |
| **`browser` subagent / Headed Playwright** | **AVAILABLE** | Ready for Gate `G5` `1440x900` headed Playwright verification across all 4 HRM-08 workspaces. |

---

## 1. DEV Target, Port & Schema Verification

1. **DEV Supabase Ref:** Confirmed **`azulbaxszsqxymqmlwfe`** (`core.tenants` has **`14`** active tenants with `deleted_at IS NULL`).
2. **Port `:8122`:** Verified **FREE** — `0` occurrences in `services/api-gateway/.../GatewayConfig.java` and `scripts/dev/start_stack.ps1` (current HRM ports end at `HRM-07 :8121`).
3. **Existing `hrm.analytics_*` Tables:** Verified **`0` tables** (`SELECT tablename FROM pg_tables WHERE schemaname = 'hrm' AND tablename LIKE 'analytics_%'` returned `[]`). Clean greenfield namespace for all 11 `hrm.analytics_*` tables.
4. **Shared Platform Tables & Helpers Confirmed Live:**
   - `sys.outbox_events` (reused; zero `analytics_intelligence_outbox` table)
   - `audit.events` & `audit.log_event(...)`
   - `core.current_tenant_id()`, `core.current_employee_id()`, `core.can_access_college(uuid)`
   - Existing service-local JWT helper pattern (`hrm.hrm07_jwt_claims()`, `hrm.hrm07_jwt_role()`, `hrm.hrm07_jwt_tenant_id()`, `hrm.hrm07_jwt_college_id()`, `hrm.hrm07_jwt_department_id()`, `hrm.hrm07_jwt_sub()`) — HRM-08 will mirror this with pinned `SET search_path = hrm, core, iam, pg_temp` and fail-closed `NULL`/false returns when JWT claims are absent.

---

## 2. RBAC & 14 Canonical `hrm08.*` Permission Keys (Blueprint V1.1.1 §5.5)

### 2.1 Live DEV `iam.permissions` & `iam.role_template_permissions` Audit
- **Existing `hrm08.*` rows in DEV:** ONLY **`6` legacy draft keys** exist (`2026-10-20`): `hrm08.export`, `hrm08.manage`, `hrm08.review`, `hrm08.view`, `hrm08.view.all`, `hrm08.write`.
- **Legacy Over-Grant Warning:** In DEV today, `COLLEGE_ADMIN (R04)` and `HOD (R08)` hold legacy `hrm08.view.all` and `hrm08.export`, while **`REPORT_USER (R29)`**, **`AUDITOR (R28)`**, and **`SERVICE_CLIENT (R27)`** have **`0`** `hrm08.*` bindings.
- **Canonical Blueprint V1.1.1 §5.5 Keys Present in DEV:** **`0 / 14`**.
- **Required Action in Gate G3 (Additive RBAC Migration):**
  1. Preserve the 6 legacy rows untouched (strictly **ignored** by HRM-08 Java guards and `FORCE RLS`, identical to HRM-07).
  2. Seed all **`14` canonical `hrm08.*` permission keys** into `iam.permissions`, `iam.role_template_permissions`, and `iam.role_permissions` across all active tenants (matching Blueprint V1.1.1 §5.5 verbatim):
     - `hrm08.kpi.manage` (`R17`)
     - `hrm08.policy.manage` (`R17`)
     - `hrm08.report_def.manage` (`R17`)
     - `hrm08.governance.approve` (`R17`, `R05` ONLY — institution-level `college_id IS NULL` required for tenant-wide changes; single-college `R05` `college_id IS NOT NULL` approves college-level items only per `HRM08-OD-14`)
     - `hrm08.dashboard.read` (`R17`, `R18`, `R05`, `R08`, `R04`, `R29` ONLY)
     - `hrm08.dashboard.read_sensitive` (`R17`, `R18`, `R05` ONLY)
     - `hrm08.self.read` (all employee-linked roles matching `hrm07.self.exit` staff set; `0` on `R02`, `R03`, `R27`, `R28`, `R37`, `R40`)
     - `hrm08.report.statutory` (`R17`, `R18`, `R05` ONLY — `STATUTORY_PF_ESI_PT_SUMMARY` restricted to `R17` ONLY in service/policy)
     - `hrm08.report.export` (`R17`, `R18`, `R05`, `R08`, `R04`, `R29` ONLY — NO `R28`, NO Self)
     - `hrm08.schedule.manage` (`R17` ONLY)
     - `hrm08.sync.trigger` (`R17`, `R27`)
     - `hrm08.intelligence.consume` (`R27` — per-client isolated via `iam.api_client_grants` for `INTELLIGENCE` scope only)
     - `hrm08.institutional_reporting.consume` (`R27` — per-client isolated via `iam.api_client_grants` for `CADM_06` scope only)
     - `hrm08.audit.read` (`R28`, `R17`)

### 2.2 Role Templates, Per-Client `R27` Isolation & `R04`/`R05` Scope Representation
| Role | Live `iam.role_templates` Code & ID | Live DEV `iam.role_assignments` Scope Observation |
|---|---|---|
| **`R29` Reporting/Analytics User** | `REPORT_USER` (`R29`, `kind = 'staff'`) | Present in `iam.role_templates`; needs canonical `hrm08.dashboard.read` (`A1`/`A2`, zero appraisal metrics) + `hrm08.report.export` (`A1`/`A2` only). |
| **`R28` Auditor** | `AUDITOR` (`R28`, `kind = 'staff'`) | `2` assignments (`1` tenant-wide, `1` college-scoped); needs `hrm08.audit.read` ONLY (zero export/write). |
| **`R27` Service / API Client** | `SERVICE_CLIENT` (`R27`, `kind = 'service'`) | **`iam.api_clients` + `iam.api_client_grants` ALREADY EXIST in DEV** with per-client `permission_id`, `college_id`, `department_id`, `resource_scope jsonb`, and `valid_to`. Enables strict per-client isolation between `INTELLIGENCE` (`hrm08.intelligence.consume`) and `CADM_06` (`hrm08.institutional_reporting.consume`) without any new IAM tables! |
| **`R04` College Admin** | `COLLEGE_ADMIN` (`R04`, `scope_note = 'College/Campus'`) | **`10 / 10`** live DEV assignments carry `college_id IS NOT NULL` (UUID). `FORCE RLS` will bind `R04` strictly to `college_id = hrm.hrm08_jwt_college_id()` (`A1` only). |
| **`R05` Principal (`HRM08-OD-14`)** | `PRINCIPAL` (`R05`, `scope_note = 'Institution'`) | **`1 / 1`** live DEV assignment currently has `college_id IS NOT NULL`. **Scope rule confirmed:** `iam.role_assignments.college_id IS NULL` (or JWT `college_id` absent/null) = **Institution-level `R05`** (may approve tenant-wide governance & tenant-wide `A4`); `college_id IS NOT NULL` = **Single-college `R05`** (restricted to own `college_id`, returns `403` on tenant-wide governance changes or cross-college `A4`). |

---

## 3. Upstream Service Contracts & Carry-Over Verifications (Blueprint §9, Appendix A, Change Log §2)

| Upstream / Dependency | Live Verified State in Repo & DEV DB | Finding / Gap vs. Blueprint V1.1.1 | Proposed Minimal Additive Action (Zero Regressions) |
|---|---|---|---|
| **`HRM-01` (`:8115`)** | `GET /api/v1/hrm/01/analytics/workforce` delegates to `getDirectoryProjection(..., limit=100)` (`employeeNo`, `status`, `collegeId`, `departmentId`, `designationId`, `designationName`, `departmentName`). | Missing `qualification` (from `core.person_qualifications`), `campusId`, `gender`, `cadre`/`employmentType`, `joinDate`, `asOfDate` historical assignment attribution (`US-046`), and unpaginated/paginated >100 support for active headcount reconciliation (`US-047`). | **Gate G5 (Minimal Additive Read-Only `R27` Endpoint):** Add `GET /api/v1/hrm/01/integrations/hrm08/workforce-snapshot?asOfDate=...` (read-only, zero mutation, re-run full `HRM-01` Maven suite). |
| **`HRM-02` (`:8116`)** | `GET /api/v1/hrm/02/balances`, `POST /api/v1/hrm/02/integrations/employees/summary:batch`. Schema has `hrm.leave_types(is_paid, is_duty_leave, gender_restriction)` and `hrm.leave_policies(accrual_type, annual_quota)`. DEV currently has only `SYNTH_CL_*` rows. | `LEAVE_UTILIZATION_PCT` must exclude non-accruing leave types. | Exclude any leave type with `is_paid = false` (LWP/LOP), `is_duty_leave = true` (OD/Duty), or `accrual_type IN ('NONE','EVENT_BASED','MANUAL')` / `annual_quota <= 0`, **plus** tenant-configurable `excluded_leave_type_codes` in `hrm.analytics_policies` (default placeholder: `["LWP","LOP","OD","DUTY","MATERNITY","PATERNITY","STUDY","SABBATICAL"]`). |
| **`HRM-03` (`:8117`)** | `GET /api/v1/hrm/03/integrations/analytics/projections` exists. | Already provides read-only attendance projections for `HRM-08`. | Consume directly in Gate `G5` (`US-011`). |
| **`HRM-04` (`:8118`)** | **Verified `HRM08-OD-07`:** `Hrm04DomainService.enforceDepartmentScopeIfHod` (L1216–1224) enforces `403 HRM04_HOD_DEPT_DENIED` on cross-department reads. `GET /api/v1/hrm/04/integrations/analytics/summary` exists. | **Read-only observation (do NOT modify `HRM-04`):** L1217 returns early if `ctx.getDepartmentId() == null` — logged as 1-line carry-over note for `HRM-04`. | Consume `/integrations/analytics/summary` in Gate `G5` (`US-012`), ensuring `0` appraisal comment text ever enters `HRM-08`. |
| **`HRM-05` (`:8119`)** | **Verified `PF/ESI/PT` Wage Visibility Gate:** `Hrm05DomainService.requireFixationReader` (L78–83) allows `R17`, `R18`, `R05`, `R31`, and `R28` (with `R28` amounts masked by default); `R04`/`R08` hard-denied. `requireFin06Consumer` (L93) allows `R27`, `R15`/`R16`, `R17`. `GET /api/v1/hrm/05/integrations/analytics/compensation-summary` exists. | `HRM-05` grants unmasked individual wage visibility to `R17`, `R18`, `R05`, `R31`; however per Blueprint V1.1.1 `STATUTORY_PF_ESI_PT_SUMMARY` stays **`R17` ONLY** until owner explicitly confirms whether `R05`/`R31` should also be allowed. | Consume `/integrations/analytics/compensation-summary` (anonymized bands) + add minimal read-only `R27` `PF/ESI/PT` statutory summary endpoint in Gate `G5` if needed (`US-012`), re-running `HRM-05` Maven suite. |
| **`HRM-06` (`:8120`)** | `GET /api/v1/hrm/06/integrations/analytics/recruitment-funnel` exists. | Ready for read-only consumption. | Consume directly in Gate `G5` (`US-013`). |
| **`HRM-07` (`:8121`)** | `GET /api/v1/hrm/07/integrations/analytics/attrition-summary` exists (live in Gate G5/G6 of HRM-07). | Ready for read-only consumption (already k-anonymized with `< 3` suppression; HRM-08 applies its stricter `k >= 5` + `l`-diversity). | Consume directly in Gate `G5` (`US-013`). |
| **`HRM-09` (Training)** | **NOT DEPLOYED** (`0` module directories under `services/hrm-services/`). | Expected carry-over (`US-013`, `US-047`). | Degrade gracefully with `sourceStatus: "UNAVAILABLE"` and `0` errors on other KPIs. |
| **`STM-06` (`:8098`)** | `DocumentDomainService` supports signed download URLs (`300s`), `retentionPolicyCode`, and `expiresAt`. | **Encryption-at-Rest Note (`HRM08-OD-15`):** `STM-06` relies on Supabase Storage platform AES-256 encryption at rest (no separate app-layer envelope KMS wrapper today). | Store generated exports via `STM-06` with general TTL (`7d` placeholder) vs. shorter `A4` TTL (`1d` placeholder); log app-layer envelope KMS as external carry-over if required beyond Supabase Storage AES-256. |
| **`COMM-01`** | **UNBUILT** (`services/communication-services/` has `0` Java files). | Scheduled report link-only notifications (`US-027`) cannot send live emails yet. | Persist link-only notification events into `sys.outbox_events` (zero file attachments, zero inline result rows); mark `COMM-01` delivery as external carry-over. |
| **Token Key Storage (`US-010`)** | Process env has `CAMPX_INTERNAL_SECRET`, `SUPABASE_*`. No dedicated `HRM08_TOKEN_HMAC_MASTER_KEY` env var yet. | Per-tenant `HMAC-SHA256` `subject_token` keys require a non-DB secret backing. | Derive per-tenant HMAC key via `HKDF/HMAC(HRM08_TOKEN_HMAC_MASTER_KEY, tenant_id)` with env var `HRM08_TOKEN_HMAC_MASTER_KEY` (falling back in DEV ONLY to `CAMPX_INTERNAL_SECRET` with startup warning; never persisted in DB or logged). |

---

## 4. Owner-Locked Decisions (`APPROVED G0`, 2026-12-14)

1. **Flagged Placeholder Policy Defaults (`is_placeholder_default = true`, zero hard-coded numbers in Java):**
   - **APPROVED (aligned strictly to Blueprint V1.1.1):**
     - `k_anonymity_min_cohort = 5` (hard floor `>= 5`; option `10`), `exit_reason_l_min = 2`, `exit_reason_max_share_pct = 90`
     - `ay_start_mmdd = '06-01'`, `ay_end_mmdd = '05-31'` (placeholder); `fy_start_mmdd = '04-01'`, `fy_end_mmdd = '03-31'`
     - `snapshot_refresh_cadence = 'NIGHTLY'`, `stale_data_threshold_hours = 36`
     - `export_retention_ttl_days = 7`, `a4_export_retention_ttl_days = 1`
     - `a4_dual_approval_row_threshold = NULL` (fails closed -> requires second approver until `R17` sets it)
     - `export_row_cap = 50000`, `export_timeout_seconds = 120`, `dashboard_page_cap = 100`, `max_date_span_months = 24`, `max_query_dimensions = 3`
     - `excluded_leave_type_codes = ["LWP","LOP","OD","DUTY","MATERNITY","PATERNITY","STUDY","SABBATICAL"]` (combined with `HRM-02` metadata flags `is_paid = false`, `is_duty_leave = true`, `accrual_type IN ('NONE','EVENT_BASED','MANUAL')`, `annual_quota <= 0`)
2. **`STATUTORY_PF_ESI_PT_SUMMARY` Role Scope (`US-024`):**
   - **APPROVED:** Strictly **`HR Manager (R17)` ONLY** (+ mandatory distinct second approver per `US-049`).
3. **Additive `G3` RBAC Migration (14 Canonical `hrm08.*` Keys):**
   - **APPROVED:** Exact Blueprint V1.1.1 §5.5 role bindings above (preserving and ignoring the 6 legacy `hrm08.*` rows). Sync `CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` and track `docs/user-stories/HRM08_USER_STORIES_V1_1_1.csv` in git during `G3`.
4. **Minimal Additive Read-Only `R27` Endpoints on `HRM-01` (and `HRM-05` if needed) in Gate `G5`:**
   - **APPROVED:** Strictly read-only with full downstream Maven regression re-runs; `HRM-04` untouched.
5. **Gateway Rate Limits (`US-005`):**
   - **APPROVED:** `hrm08` = `60 req/min` (burst `20`); `hrm08-export` = `10 req/min` (burst `3`).

---

*End of Gate `G0` Read-Only Inventory Report (`0` code, DB, or git changes performed).*
