# HRM-05 Payroll Fixation Service — Step 0 Read-Only Inspection Report

**Date:** 2026-12-11  
**Branch & Baseline:** `feature/java-backend-integration` (tip `9c29ce11` — *docs(registry): mark HRM-04 Built (DEV Verified) with carry-over*)  
**Target Database:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`) — strictly read-only inspection (`SELECT` via Supabase MCP; zero code, schema, IAM, registry, or git mutations performed). Banned (`kpwdvvcschankgggitnj`) and forbidden (`ekspahbsbwdpraaqfqui`) projects untouched.  
**Authoritative Baseline:** Blueprint V1.1 (`hrm_05_payroll_fixation_service_blueprint_v1_1.md`), `HRM05_USER_STORIES_V1_1_FINAL.csv` (`64` stories: `59 Planned`, `1 Architecture-Constraint [US-060]`, `4 HELD [US-061..US-064]`), and Owner Decisions `HRM05-OD-08`–`HRM05-OD-15` (APPROVED).

---

## 1. Executive Summary
- **Port & Route Availability (`:8119`, `/api/v1/hrm/05/*`):** Port **`8119`** and Gateway prefix **`/api/v1/hrm/05/*`** are completely free. Zero existing `HRM-05`, `payroll`, `fixation`, or `compensation` Java services, Gateway routes, or Next.js UI files exist in the repository.
- **DEV Database Inventory (`HRM05-OD-06`):**
  - `hrm.*` contains `105` tables (all `rowsecurity = true`) and **`0`** HRM-05 tables.
  - `fin.*` contains `44` tables (student fees, scholarships, vendor invoices, expenses, GL) and **`0`** payroll tables.
  - `pay.*` contains `17` legacy V3.0 payroll tables (`pay.employee_compensations`, `pay.payroll_runs`, `pay.payslips`, `pay.employee_loans`, etc.) with **`0` total rows** (`force_rls = false`). All `pay.*` tables remain untouched (zero destructive changes; `FIN-06` domain).
  - Proposed `16` new `hrm.*` tables (`HRM05_SCHEMA_RLS_PROPOSAL.md`) are 100% additive with `FORCE ROW LEVEL SECURITY`.
- **DEV IAM Inventory (`HRM05-OD-06` — Key Gaps Found):**
  - Only `8` legacy coarse `hrm05.*` keys exist in `iam.permissions` (`approve`, `manage`, `review`, `view`, `view.all`, `view.own`, `write`, `write.own`). **None** of the `14` V1.1 fine-grained keys (`hrm05.catalog.manage`, `hrm05.fixation.*`, `hrm05.self.read`, `hrm05.self.tax.write`, `hrm05.fin06.consume`, `hrm05.f4.unmask`, etc.) are seeded yet.
  - **`R27` (Service Client)** does not yet exist in `iam.role_templates` / `iam.roles`.
  - **`R04` (`COLLEGE_ADMIN`)** and **`R02` (`SYSTEM_ADMIN`)** have **`0`** `hrm05.*` grants (aligned with `D-RBAC-M12` admin exclusion; per `HRM05-OD-09`, `R04` needs `hrm05.self.read` + `hrm05.self.tax.write` ONLY). **`R31` (`REGISTRAR`)** also has **`0`** grants.
- **Next Gate:** **MANDATORY STOP at Gate G1** for owner sign-off on `HRM05-OD-01`–`HRM05-OD-06`, the `16`-table `FORCE RLS` DDL proposal, and the additive `14`-key IAM + `R27` service identity strategy before Prompt 2.

---

## 2. Step 0 Inspection Findings (4 Checks)

| Check | Finding | Evidence | Status |
|---|---|---|---|
| **1. Registry, Ports & Codebase** | `docs/MODULE_STATUS_REGISTRY.csv` lists `HRM-01` (`:8115`) through `HRM-04` (`:8118`); no `HRM-05` or `FIN-06` row. `services/hrm-services/pom.xml` has `hrm-01..04` only. `GatewayConfig.java` routes `/api/v1/hrm/01..04` (`:8115..:8118`); **`:8119` & `/api/v1/hrm/05` are free**. `GatewayRateLimiter.java` has `hrm02-bulk` & `hrm03-bulk` (no `hrm05` group yet). `scripts/dev/start_stack.ps1` stops ports up to `8118` and defines `CAMPX_HRM01..04_ALLOWLIST` only. `frontend/src/` has **`0`** `payroll`/`fixation`/`hrm05`/`compensation` files. | `docs/MODULE_STATUS_REGISTRY.csv`; `services/hrm-services/pom.xml`; `GatewayConfig.java:86-93`; `GatewayRateLimiter.java:52-57,200-207`; `start_stack.ps1:54-69,110` | `VERIFIED (PORT 8119 FREE)` |
| **2. DEV DB & IAM (`azulbaxszsqxymqmlwfe`)** | **0** `HRM-05` tables in `hrm.*` (105 other `hrm.*` tables, all RLS enabled) and **0** payroll tables in `fin.*` (44 fee/expense/GL tables). `pay.*` has `17` legacy V3.0 tables with **`0` rows** and `force_rls = false` (leave untouched). `iam.permissions` has `8` legacy `hrm05.*` keys (`0` of `14` V1.1 keys); `R27` role template absent; `R04`/`R02`/`R31` have `0` `hrm05.*` grants; `R08`/`R10`/`R07`/`R09`/`R15`/`R16`/`R28` hold legacy `hrm05.view` only. | Live read-only SQL against `azulbaxszsqxymqmlwfe` (`pg_tables`, `pg_stat_user_tables`, `iam.permissions`, `iam.role_template_permissions`, `iam.role_permissions`, `iam.role_templates`) | `VERIFIED (IAM GAPS NOTED)` |
| **3. Upstream (`HRM-01..04`) & Downstream (`FIN-06`) Contracts** | All 4 upstream HRM services expose live read endpoints (`HRM-01` `:8115` context/assignments/designations; `HRM-02` `:8116` `/integrations/payroll/lwp-impact`; `HRM-03` `:8117` `/integrations/payroll/facts` + `/acknowledge`; `HRM-04` `:8118` `/integrations/payroll/ratings`). **Minor gap:** `HRM-02` `lwp-impact` currently accepts `?year=YYYY` only (not `month` or `fromDate`/`toDate`). **Downstream:** Zero `FIN-06` (`fin-*`) service code or spec exists in repo; `HRM-05` defines the authoritative paginated producer + ack contract (`HRM05-OD-04`). | `Hrm01Controller.java:71-190`; `Hrm02Controller.java:245-263`; `Hrm03Controller.java:193-218`; `Hrm04Controller.java:172-175`; `services/` scan | `VERIFIED (MINOR HRM-02 PARAM GAP)` |
| **4. Frontend Auth & Routes** | `resolve-role.ts` maps `HR_MANAGER`/`R17` & `HR_OFFICER`/`R18` → `college_admin` (`iamRoleCode` preserved), `R05`→`principal`, `R08`→`hod`, `R07`→`dean`, `R09`→`coordinator`, `R31`→`registrar`, `R10`→`faculty`, `R28`→`auditor`. **`R15` (`FINANCE_MANAGER`) & `R16` (`ACCOUNTANT`) are not yet mapped in `resolve-role.ts`.** `middleware.ts` has no `/my/*` prefix guard yet and no `CAMPX_HRM05_ALLOWLIST`. `nav-config.ts` shares `college_admin` nav between `R04` and `R17`/`R18` (must gate `/college/payroll-fixation/*` by `iamRoleCode` so `R04` never sees admin links while retaining `/my/compensation`). | `frontend/src/lib/auth/resolve-role.ts:298-333,454-549`; `frontend/src/lib/nav-config.ts:73-185`; `frontend/src/middleware.ts:678-814` | `VERIFIED (NEW ROUTES + GUARD NEEDED)` |

---

## 3. Live `hrm05.*` IAM Crosswalk (DEV `azulbaxszsqxymqmlwfe` vs. V1.1 14-Key Catalogue)

### 3.1 Permission Key Inventory
| V1.1 Blueprint Key (14 Required) | Exists in DEV `iam.permissions`? | Legacy DEV Equivalent (8 Keys Found) | Proposed Prompt 2 Action |
|---|---|---|---|
| `hrm05.catalog.manage` | **No** | `hrm05.manage` | Additive insert + grant to `R17` |
| `hrm05.catalog.read` | **No** | `hrm05.view` / `hrm05.view.all` | Additive insert + grant to `R17`, `R18`, `R05`, `R27` (`FIN-06`) |
| `hrm05.fixation.write` | **No** | `hrm05.write` | Additive insert + grant to `R18`, `R17` |
| `hrm05.fixation.review` | **No** | `hrm05.review` | Additive insert + grant to `R17` |
| `hrm05.fixation.approve` | **No** | `hrm05.approve` | Additive insert + grant to `R05` (delegates validated via `hrm.approval_delegations`) |
| `hrm05.fixation.read` | **No** | `hrm05.view.all` | Additive insert + grant to `R17`, `R18`, `R05` |
| `hrm05.statutory.write` | **No** | `hrm05.write` | Additive insert + grant to `R18`, `R17` |
| `hrm05.batch.manage` | **No** | `hrm05.manage` | Additive insert + grant to `R17` (`R18` prepare via `fixation.write`) |
| `hrm05.fin06.consume` | **No** | *None* (`fin06.*` separate) | Additive insert + grant to `R27` (`FIN-06`), read-only view `R15`/`R16` |
| `hrm05.analytics.read` | **No** | *None* | Additive insert + grant to `R27` (`HRM-08`), `R17` |
| `hrm05.audit.read` | **No** | `hrm05.view` | Additive insert + grant to `R28`, `R17` |
| `hrm05.f4.unmask` | **No** | *None* | Additive insert + grant to `R17`, `R28` (scoped + audited) |
| `hrm05.self.read` | **No** | `hrm05.view.own` (0 roles granted) | Additive insert + grant to all employee-linked roles (incl. `R04`/`R08` own-only) |
| `hrm05.self.tax.write` | **No** | `hrm05.write.own` (0 roles granted) | Additive insert + grant to all employee-linked roles (incl. `R04`/`R08` own-only) |

### 3.2 Role-by-Role Crosswalk (127 DEV Tenants)
| Role | ID | Live DEV `hrm05.*` Grants (127 Tenants) | V1.1 Target Posture (`OD-09`, `OD-10`, `OD-11`) | Gap / Action Required |
|---|---:|---|---|---|
| **HR Manager** | `R17` | `manage`, `review`, `view`, `view.all`, `write` | `catalog.manage/read`, `fixation.write/review/read`, `statutory.write`, `batch.manage`, `analytics.read`, `audit.read`, `f4.unmask`, `self.read`, `self.tax.write` | Seed V1.1 keys; never grant `fixation.approve`. |
| **HR Officer** | `R18` | `view`, `view.all`, `write` | `catalog.read`, `fixation.write/read`, `statutory.write`, `self.read`, `self.tax.write` | Seed V1.1 keys; never grant `catalog.manage`, `fixation.review/approve`, `batch.manage`. |
| **Principal** | `R05` | `approve`, `view`, `view.all` | `catalog.read`, `fixation.approve/read`, `self.read`, `self.tax.write` | Seed V1.1 keys; `R05`-only delegation. |
| **Finance Manager** | `R15` | `view` | Optional read-only `fin06.consume` (view) + `self.read`, `self.tax.write`; zero pay-rule writes (`D-RBAC-M13`) | Seed self-service + optional read-only handoff view. |
| **Accountant** | `R16` | `view` | Optional read-only `fin06.consume` (view) + `self.read`, `self.tax.write`; zero pay-rule writes (`D-RBAC-M13`) | Seed self-service + optional read-only handoff view. |
| **Service Client** | `R27` | **Role absent in `iam.role_templates` / `iam.roles`** | `FIN-06`: `catalog.read`, `fin06.consume`; `HRM-08`: `analytics.read` (named owner, 90-day key expiry) | **Blocker/Gate G1:** Add `SERVICE_CLIENT` (`R27`) role template or confirm Gateway service-principal claim convention. |
| **Auditor** | `R28` | `view` | `audit.read` (amounts masked by default per `OD-10`), scoped `f4.unmask`, + own `self.read`, `self.tax.write` | Seed V1.1 keys; enforce read-only & default masking. |
| **Faculty / Dean / Prog. Coord.** | `R10`, `R07`, `R09` | `view` | `self.read`, `self.tax.write` ONLY | Seed self-service keys; RLS restricts to `employee_id = current_employee_id()`. |
| **Registrar** | `R31` | *None (0 rows)* | `self.read`, `self.tax.write` ONLY | Seed self-service keys. |
| **HOD** | `R08` | `view` | **0 admin/dept grants**; `self.read`, `self.tax.write` ONLY (`OD-09`) | Seed self-service keys ONLY; enforce 0 dept rows in Java + FORCE RLS. |
| **College Admin** | `R04` | *None (0 rows)* | **0 admin/HR grants (`D-RBAC-M12`)**; `self.read`, `self.tax.write` ONLY (`OD-09`) | Seed self-service keys ONLY; enforce 0 admin/non-self rows in Java + FORCE RLS + middleware. |
| **System Admin** | `R02` | *None (0 rows)* | Excluded (`0` grants) | Aligned. |

*(Note: `VICE_PRINCIPAL (R06)` currently holds legacy `hrm05.approve`, `view`, `view.all` in DEV; `HRM-05` will authorize approvals strictly via `hrm05.fixation.approve` (`R05`) or an active `hrm.approval_delegations` row created by `R05`.)*

---

## 4. Upstream & Downstream Integration Endpoint Map

| System | Port / Prefix | Verified Endpoint(s) | HRM-05 Usage & Contract Notes |
|---|---|---|---|
| **HRM-01** Employee Info | `:8115` `/api/v1/hrm/01` | `GET /employees?collegeId=&status=`; `POST /employees/context:batch`; `GET /employees/{id}/context`; `GET /employees/{id}/assignments?asOfDate=`; `GET /designations` | Active roster, campus, join/exit dates, designation match (`US-015`, `US-035`), pre-seal re-verification. `PAN`/bank remain exclusively in `HRM-01` (`OD-12`). |
| **HRM-02** Leave Mgmt | `:8116` `/api/v1/hrm/02` | `GET /integrations/payroll/lwp-impact?year=YYYY`; `POST /integrations/employees/summary:batch`; `GET /integrations/exit/leave-summary?employeeId=` | Approved unpaid-leave LOP source (`US-036`, `US-040`). **Note:** `lwp-impact` currently takes `year` only; HRM-05 will filter period records by `pay_period` (or accept additive `fromDate`/`toDate` in future HRM-02 update). |
| **HRM-03** Attendance | `:8117` `/api/v1/hrm/03` | `GET /integrations/payroll/facts?fromDate=&toDate=`; `POST /integrations/payroll/acknowledge`; `GET /summaries/monthly?year=&month=&employeeId=` | Unauthorized-absence LOP + overtime hours (`US-036`), stored separately from HRM-02 LOP (zero double-counting). |
| **HRM-04** Performance | `:8118` `/api/v1/hrm/04` | `GET /integrations/payroll/ratings?cycleId=` | Finalized/locked calibrated ratings (`{employeeRef, cycleId, finalRatingBand, calibratedScore, finalizedAt}`) for bulk annual increments (`US-022`, `US-037`). |
| **STM-06** Documents | `:8098` `/api/v1/documents` | Existing shared document upload/verify/download contract (`doc.documents`) | Fixation letters (`US-029`), `R05` Board resolution proofs (`US-027`), employee tax declaration proofs (`US-033`). Zero binaries in `HRM-05` DB. |
| **FIN-06** Payroll (Downstream) | *Not yet built* | **HRM-05 Producer:** `GET /api/v1/hrm/05/integrations/fin06/batches/{payPeriod}?campusId=&batchType=&page=&size=` + `POST /api/v1/hrm/05/integrations/fin06/batches/{batchId}/ack` | Paginated (`size <= 200`, up to 2,000 employees/campus) sealed `fixation_snapshots` + statutory slab version/rates (`OD-13`) + canonical RFC 8785 SHA-256 hash; idempotent `ACCEPTED` / `DISCREPANCY_REJECTED` ack (`OD-04`, `US-043`, `US-044`). |
| **HRM-08** Analytics (Downstream) | *Not yet built* | **HRM-05 Producer:** `GET /api/v1/hrm/05/integrations/analytics/compensation-summary` | k-anonymized (`k >= 3`) grade/department CTC aggregates (`US-045`). |

---

## 5. Proposed `docs/MODULE_STATUS_REGISTRY.csv` Row (Pending Build — Not Written Yet)
```csv
HRM-05,Payroll Fixation,Not started (Step 0 complete),"Proposed port :8119 (/api/v1/hrm/05/*) + dedicated hrm05 Gateway rate-limit group; 0 HRM-05 tables in hrm.* and 0 payroll tables in fin.* (17 empty legacy pay.* tables untouched; 16 new FORCE RLS hrm.* tables proposed); 8 legacy hrm05.* IAM keys in DEV (0 of 14 V1.1 keys seeded; R27 role template absent; R04/R02/R31=0 grants)",docs/reports/HRM05_STEP0_REPORT.md; docs/reports/HRM05_SCHEMA_RLS_PROPOSAL.md,"Gate G1 owner sign-off pending on HRM05-OD-01..06, 16-table FORCE RLS DDL, 14-key additive IAM migration + R27 service role; Java service, Gateway route/limiter, and Next.js UI (/college/payroll-fixation/*, /my/compensation) not yet built",2026-12-11
```

---

## 6. Gate G1 Sign-Off Checklist (Owner Confirmation Required Before Prompt 2)

| ID | Topic | Proposed Default / Resolution | Status |
|---|---|---|---|
| **HRM05-OD-01** | Statutory slabs | Tenant-configurable effective-dated `EPF`/`ESI`/`LWF`/`NPS` slabs + campus-state keyed `PT` slabs (`hrm.statutory_slabs`). | Assumed Default — **Confirm at G1** |
| **HRM05-OD-02** | Retroactive revisions | Approved revisions with `effective_from` before current open period emit structured arrear-eligibility & BigDecimal delta metadata in `fixation_snapshots` for `FIN-06` proration. | Assumed Default — **Confirm at G1** |
| **HRM05-OD-03** | Out-of-band fixations | Total CTC outside `[min_ctc, max_ctc]` rejected (`422`) unless `exception_flag = true` + `exception_justification`, routing for mandatory `R05` approval. | Assumed Default — **Confirm at G1** |
| **HRM05-OD-04** | `FIN-06` batch handoff & ack | Paginated `GET /integrations/fin06/batches/{payPeriod}` (`size <= 200`) + idempotent `POST .../ack` (`ACCEPTED` / `DISCREPANCY_REJECTED`) with canonical RFC 8785 JCS SHA-256 checksum. | Assumed Default — **Confirm at G1** |
| **HRM05-OD-05** | Employee tax declarations | Versioned per-FY tax declarations submitted via `/my/compensation` during open `hrm.tax_declaration_windows` with `STM-06` proof refs, verified by `R18`/`R17` (no self-verification). | Assumed Default — **Confirm at G1** |
| **HRM05-OD-06** | DEV DDL, `FORCE RLS`, 14-key IAM & `R27` | Approve `16` additive `hrm.*` tables (`HRM05_SCHEMA_RLS_PROPOSAL.md`), leave `17` empty legacy `pay.*` tables untouched, seed `14` V1.1 `hrm05.*` IAM keys (keeping `R04`/`R08` at `0` admin grants + own-record `self.*` only), and **confirm `R27` (`SERVICE_CLIENT`) additive role template** for `FIN-06`/`HRM-08`. | **Sign-off Required at G1** |
| **HRM05-OD-07** | 7–8+ year statutory retention/purge | Keep `US-062` `HELD` (zero automated purge/hard-delete in MVP). | `HELD` (Legal/Finance) |
| **HRM05-OD-08..15** | V1.1 Locked Decisions | CTC bands (`OD-08`), `R04`/`R08` self-service only (`OD-09`), `R28` masked default (`OD-10`), 2-stage SoD (`OD-11`), `HRM-01` owns PAN/bank (`OD-12`), `FIN-06` owns proration/math/net pay (`OD-13`), `SUPPLEMENTARY` batches (`OD-14`), `SALARY_HOLD` in `HRM-05` (`OD-15`). | **APPROVED (V1.1 Locked)** |
