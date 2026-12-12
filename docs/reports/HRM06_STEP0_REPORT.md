# HRM-06 Recruitment & Onboarding Service — Step 0 Read-Only Inspection Report

**Date:** 2026-12-12  
**Branch & Baseline:** `feature/java-backend-integration` (tip `e6e5d788` — *feat(hrm-05): Stitch-standard UI rebuild in (dashboard), content integrity restore & Part 3 evidence close-out*)  
**Target Database:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`) — strictly read-only inspection (`SELECT` via Supabase MCP; zero code, schema, IAM, registry, or git mutations performed). **Banned:** `kpwdvvcschankgggitnj` | **Forbidden:** `ekspahbsbwdpraaqfqui` (untouched).  
**Authoritative Baseline:** Blueprint V1.1 (`hrm_06_recruitment_onboarding_service_blueprint_v1_1.md`), `HRM06_USER_STORIES_V1_1_FINAL.csv` (`45` stories: `40 Planned`, `1 Architecture-Constraint [US-041]`, `4 HELD [US-042..US-045]`), and Locked V1.1 Owner Decisions `HRM06-OD-01`–`OD-04`, `OD-07`–`OD-16`.

---

## 1. Executive Summary
- **Port & Route Availability (`:8120`, `/api/v1/hrm/06/*`):** Port **`8120`** and Gateway prefix **`/api/v1/hrm/06/*`** are completely free. Zero existing `HRM-06`, recruitment, HR-onboarding, or careers Java services, Gateway routes, rate-limit groups, or Next.js UI/BFF files exist in the repository (only IADM-01 tenant/college onboarding files exist).
- **DEV Database Inventory (`HRM06-OD-06`):**
  - `hrm.*` contains `121` tables (`121` RLS enabled, `64` `FORCE RLS`) and **`0`** `hrm.rec_*` tables.
  - `12` legacy V3.0 recruitment/onboarding tables exist in `hrm.*` (`candidate_applications`, `candidates`, `interview_evaluations`, `interview_panelists`, `interview_rounds`, `interviews`, `job_descriptions`, `job_postings`, `offers`, `onboarding_tasks`, `onboardings`, `recruitment_channels`) — all **`0` exact rows** (`COUNT(*) = 0`) with `force_rls = false`. Proposed approach: **leave all `12` legacy tables untouched** (zero destructive DDL, matching HRM-05 leaving 17 empty `pay.*` tables untouched) and create `13` new additive `hrm.rec_*` tables with `100% FORCE ROW LEVEL SECURITY`.
  - Shared platform tables verified live: `sys.outbox_events`, `audit.events`, `doc.documents`, `hrm.employees`, `hrm.designations`, `hrm.approval_delegations`.
  - **Tenant Slug Discovery:** `core.tenants` has `code` (`text`) and `profile` (`jsonb`), **no dedicated `slug` column**. `/careers/{tenantSlug}` will resolve against `LOWER(core.tenants.code)` (or `profile->>'careers_slug'`).
- **DEV IAM Inventory (`HRM06-OD-06` — 3 Critical Discoveries for Gate G1):**
  1. **`R30` Role Template Collision:** In DEV `iam.role_templates`, `catalogue_id = 'R30'` is currently **`GUEST`** (`kind='staff'`, `scope_note='Restricted read'`), and `R32` is `APPLICANT` (`kind='student'`). **`CANDIDATE` does NOT exist** in `iam.role_templates`. Gate G1 must approve adding a new `CANDIDATE` role template (recommended: `catalogue_id = 'R40'`, keeping `R30` alias compatibility in HRM-06 JWT/security context without mutating legacy `GUEST`).
  2. **`R04` (`COLLEGE_ADMIN`) Legacy Over-Grant:** Across all `127` DEV tenants, `R04` currently holds legacy `hrm06.view` and `hrm06.view.all`. Per `D-RBAC-M12` & `HRM06-OD-07`, HRM-06 must authorize `R04` **strictly** via `hrm06.readiness.read` (`R2` campus readiness only; zero `R3`/`R4` or write) and ignore legacy `hrm06.view.all`.
  3. **0 of 17 V1.1 `hrm06.*` Keys Seeded:** Only `11` legacy coarse keys exist (`9` `hrm06.*` + `2` `recruit.*`). `R27` (`SERVICE_CLIENT`) **already exists** (seeded during HRM-05 on 2026-12-11) and only needs the additive `hrm06.analytics.read` grant.
- **Downstream Contract Gaps Identified:**
  - `HRM-01` (`:8115`): `POST /onboarding-handoff` exists (new-hire create only); internal/re-hire `UPDATE_EXISTING_MASTER` (`OD-13`) can compose `GET /employees` + `PATCH /employees/{id}` + `POST /employees/{id}/assignments` + `/status`.
  - `HRM-05` (`:8119`): `POST /fixations` supports `NEW_HIRE` CTC-band fixations, but has no dedicated onboarding intake endpoint or grade-less `consolidated_pay` field yet (confirm thin additive `HRM-05` intake or `CONSOLIDATED` component convention at G1).
  - `STM-06` (`:8098`): `POST /upload` requires `studentId`; CADM-07 added `POST /cadm07/evidence`. Recommend thin additive `POST /api/v1/documents/hrm06/upload` + `POST /api/v1/documents/hrm06/download-token` on STM-06 reusing the `doc.documents` + `scanStatus` pattern.
- **Next Gate:** **MANDATORY STOP at Gate G1** for owner sign-off on `HRM06-OD-06` (DDL, `17`-key IAM, `CANDIDATE` role template, `HRM-05`/`STM-06` thin intake endpoints) before Prompt 2.

---

## 2. Step 0 Inspection Findings (All 4 Checks)

| Check | Finding | Evidence | Status |
|---|---|---|---|
| **1. Registry, Ports & Codebase** | `docs/MODULE_STATUS_REGISTRY.csv` lists `HRM-01` (`:8115`)..`HRM-05` (`:8119`); no `HRM-06` row. `services/hrm-services/pom.xml` lists `hrm-01..05` only. `GatewayConfig.java` routes `/api/v1/hrm/01..05` (`:8115..:8119`); **`:8120` and `/api/v1/hrm/06/*` are free**. `GatewayRateLimiter.java` has `hrm02-bulk`, `hrm03-bulk`, `hrm05` (no `hrm06-public`/`hrm06-internal`). `scripts/dev/start_stack.ps1` kills ports up to `8119` and sets `CAMPX_HRM01..05_ALLOWLIST` only. `frontend/src/` and `services/` contain **`0`** HRM-06 / recruitment / careers files. | `docs/MODULE_STATUS_REGISTRY.csv:46-50`; `services/hrm-services/pom.xml:22-28`; `GatewayConfig.java:86-95`; `GatewayRateLimiter.java:52-58,203-213`; `start_stack.ps1:54-73,114` | `VERIFIED (PORT 8120 FREE)` |
| **2. DEV DB & IAM (`azulbaxszsqxymqmlwfe`)** | `database/migrations/` has **`0`** HRM-06 migrations. Live `hrm.*` has `121` tables (`121` RLS, `64` `FORCE RLS`), **`0`** `hrm.rec_*` tables, and **`12` empty legacy V3.0 tables** (`COUNT(*) = 0`, `force_rls = false`). `core.tenants` has `code` + `profile` (no `slug` column). `iam.permissions` has `11` legacy keys (`9` `hrm06.*`, `2` `recruit.*`) and **`0` of `17` V1.1 keys**. `R27` (`SERVICE_CLIENT`) exists; `R30` is occupied by `GUEST` (`CANDIDATE` absent); `R04` holds legacy `hrm06.view.all`; `R21` (`LIBRARIAN`) & `R24` (`FACILITY_MANAGER`) exist (no dedicated `IT_*` role template; `R38` is `IAM_OPERATOR`). | Live read-only SQL against `azulbaxszsqxymqmlwfe` (`pg_class`, `pg_policies`, `information_schema.columns`, `iam.permissions`, `iam.role_templates`, `iam.role_template_permissions`, `iam.role_permissions`) | `VERIFIED (G1 DECISIONS NEEDED)` |
| **3. Downstream Handoffs (`HRM06-OD-04`)** | `HRM-01` (`:8115`) exposes `POST /onboarding-handoff` (new-hire create) and `GET/PATCH /employees/{id}` + `/assignments` + `/status` (internal/re-hire update). `HRM-05` (`:8119`) exposes `POST /fixations` (`NEW_HIRE` CTC-band) but lacks a dedicated `HRM-06` consolidated-pay intake endpoint. `STM-06` (`:8098`) exposes student `/upload` and `CADM-07` `/cadm07/evidence`, but lacks a non-student `hrm06` upload/download-token route. | `Hrm01Controller.java:71-196`; `Hrm01DomainService.java:50-120`; `Hrm05Controller.java:142-169`; `DocumentController.java:231-257,530-555` | `VERIFIED (MINOR ADAPTER GAPS)` |
| **4. Frontend Auth & Routes** | `resolve-role.ts` maps `R17`/`R18` → `college_admin` (`iamRoleCode` preserved), `R05` → `principal`, `R08` → `hod`, `R10` → `faculty`, `R31` → `registrar`, `R28` → `auditor`, but lacks `CANDIDATE`, `VICE_PRINCIPAL` (`R06`), `LIBRARIAN` (`R21`), `FACILITY_MANAGER` (`R24`). `nav-config.ts` has no `/college/recruitment/*` or `/my/careers` entries. `middleware.ts` does not yet allow public `/careers/*`, has no `CAMPX_HRM06_ALLOWLIST` (empty-default deny-all), and has no `/careers/my-applications` or `/my/careers` guards. | `frontend/src/lib/auth/resolve-role.ts:298-336,464-556`; `frontend/src/lib/nav-config.ts:74-214`; `frontend/src/middleware.ts:17-28,708-768,842-860` | `VERIFIED (NEW ROUTES + GUARDS NEEDED)` |

---

## 3. Live `hrm06.*` IAM Crosswalk (DEV `azulbaxszsqxymqmlwfe` vs. V1.1 17-Key Catalogue)

### 3.1 Permission Key Inventory (`17` V1.1 Keys Required)
| # | V1.1 Blueprint Key | Exists in DEV `iam.permissions`? | Legacy DEV Equivalent (`11` Keys Found) | Target Role Grants (Additive Prompt 2) |
|---:|---|---|---|---|
| 1 | `hrm06.config.manage` | **No** | `hrm06.manage` | `R17` (`HR_MANAGER`) |
| 2 | `hrm06.requisition.request` | **No** | `hrm06.write` / `hrm06.review` | `R08` (`HOD` dept-scoped), `R18`, `R17` |
| 3 | `hrm06.requisition.approve` | **No** | `hrm06.approve` | `R05` (`PRINCIPAL`) |
| 4 | `hrm06.posting.manage` | **No** | `hrm06.write` / `recruit.write` | `R18`, `R17` |
| 5 | `hrm06.ats.manage` | **No** | `hrm06.manage` / `hrm06.execute` | `R18`, `R17` |
| 6 | `hrm06.ats.review` | **No** | `hrm06.review` | `R08` (`HOD` dept-scoped) |
| 7 | `hrm06.interview.schedule` | **No** | `hrm06.execute` / `hrm06.write` | `R18`, `R17` |
| 8 | `hrm06.interview.evaluate` | **No** | *None* | `R10` (`FACULTY`), `R08` (`HOD`), `EXTERNAL_PANELIST` (round-scoped token) |
| 9 | `hrm06.offer.write` | **No** | `hrm06.write` | `R18`, `R17` |
| 10 | `hrm06.offer.approve` | **No** | `hrm06.approve` | `R05` (`PRINCIPAL`), plus `R06` (`VICE_PRINCIPAL`) / `R31` (`REGISTRAR`) strictly under `OD-09` fallback |
| 11 | `hrm06.onboarding.manage` | **No** | `hrm06.manage` / `hrm06.execute` | `R18`, `R17` |
| 12 | `hrm06.onboarding.task.complete` | **No** | *None* | `R21` (`LIBRARIAN`), `R24` (`FACILITY_MANAGER`), `R38` (`IAM_OPERATOR`/IT), `R18`, `R17` |
| 13 | `hrm06.onboarding.handoff` | **No** | `hrm06.manage` | `R17` (`HR_MANAGER`) ONLY |
| 14 | `hrm06.readiness.read` | **No** | `hrm06.view` | `R04` (`COLLEGE_ADMIN` `R2`-only per `OD-07`), `R17`, `R18`, `R05` |
| 15 | `hrm06.analytics.read` | **No** | *None* | `R27` (`SERVICE_CLIENT` / `HRM-08`), `R17` |
| 16 | `hrm06.audit.read` | **No** | *None* | `R28` (`AUDITOR`), `R17` |
| 17 | `hrm06.candidate.self` | **No** | `hrm06.view.own` / `hrm06.write.own` | `CANDIDATE` (`R40`/`R30` alias) + employee-linked roles for `/my/careers` (`OD-13`) |

### 3.2 Role-by-Role Crosswalk (`127` DEV Tenants)
| Role | Catalogue ID | Live DEV `hrm06.*` / `recruit.*` Grants | V1.1 Target Posture | Gap / Action Required |
|---|---:|---|---|---|
| **HR Manager** | `R17` | `hrm06.manage`, `review`, `view`, `view.all`, `write`; `recruit.read`, `write` | `M` — config, reqs, ATS, offers, onboarding, Day-1 handoff, Board-ref record (`R17 != drafter`) | Seed V1.1 keys; never grant `offer.approve` or `requisition.approve`. |
| **HR Officer** | `R18` | `hrm06.execute`, `view`, `view.all`, `write`; `recruit.read`, `write` | `W/X` — reqs, postings, ATS, interviews, offer draft/release, doc verify | Seed V1.1 keys; never grant `config.manage`, `offer.approve`, or `onboarding.handoff`. |
| **Principal** | `R05` | `hrm06.approve`, `view`, `view.all` | `A` — requisition/offer/exception/withdrawal/BGV-override approval | Seed V1.1 keys; enforce `approver != drafter/reviewer/panelist`. |
| **Vice Principal** | `R06` | `hrm06.approve`, `view`, `view.all` | `A (Fallback)` — offer approval ONLY when `R05` sat on panel (`OD-09`) | Seed `hrm06.offer.approve`; enforce `R05`-on-panel condition in Java + RLS. |
| **Registrar** | `R31` | *None (`0` rows)* | `A (Fallback)` — offer approval ONLY when `R05` sat on panel (`OD-09`) | Seed `hrm06.offer.approve` (fallback-guarded) + `hrm06.candidate.self`. |
| **HOD** | `R08` | `hrm06.review`, `view`, `view.all` | `RV` — dept-scoped req requests, screening, blind scorecards; zero offer approval | Seed `requisition.request`, `ats.review`, `interview.evaluate`, `candidate.self`; ignore `view.all`. |
| **Faculty / Panelist** | `R10` | *None (`0` rows)* | `RV (scoped)` — assigned interview rounds + COI + blind scorecards + `/my/careers` | Seed `interview.evaluate` (round-scoped) + `candidate.self`. |
| **College Admin** | `R04` | **`hrm06.view`, `hrm06.view.all`** *(over-broad legacy)* | `V` — `R2` campus readiness ONLY (`D-RBAC-M12`, `OD-07`); zero `R3`/`R4` or write | Seed `hrm06.readiness.read` ONLY; enforce `0` `R3`/`R4` rows in Java + `FORCE RLS`. |
| **Auditor** | `R28` | *None (`0` rows)* | `V / AU` — read-only compliance trail (`R4` Gov IDs & CTC masked) | Seed `hrm06.audit.read` ONLY; zero write grants. |
| **Service Client** | `R27` | *Exists in `iam.role_templates` (`0` `hrm06.*`)* | Service scope — `HRM-08` anonymized funnel + outbox relay polling | Seed `hrm06.analytics.read` (and outbox read scope). |
| **Candidate** | **`R30` Collision** | **`R30` = `GUEST` in DEV** (`0` `CANDIDATE` rows) | Self (`C/U/V`) — apply, track, withdraw, accept/decline offer, joining form | **Gate G1:** Add `CANDIDATE` template (`R40`, keeping `R30` alias in Gateway/HRM-06) + `hrm06.candidate.self`. |
| **Campus Task Owners** | `R21`, `R24`, `R38` | *None (`0` rows)* | Task-scoped — close assigned `LIBRARY` (`R21`), `FACILITIES` (`R24`), `IT` (`R38`) readiness tasks | Seed `hrm06.onboarding.task.complete` (scoped to `owner_group`). |
| **System Admin** | `R02` | *None (`0` rows)* | Excluded (`0` grants) | Aligned. |

---

## 4. Downstream Handoff Contract Map (`HRM06-OD-04`, `OD-12`, `OD-13`)

| System | Port / Prefix | Verified Live Endpoints | HRM-06 Integration Usage & Gaps |
|---|---|---|---|
| **HRM-01** Employee Info | `:8115` `/api/v1/hrm/01` | `GET /designations`; `GET /employees?q=&status=&collegeId=`; `POST /onboarding-handoff` (`Idempotency-Key` → `createEmployee`); `PATCH /employees/{id}`; `POST /employees/{id}/assignments`; `POST /employees/{id}/status`; `POST /employees/{id}/contacts`, `/emergency-contacts`, `/qualifications`, `/document-refs`, `/identifiers` | **Requisition validation:** `GET /designations`. **Day-1 New Hire (`CREATE`):** `POST /onboarding-handoff` + `/emergency-contacts`, `/qualifications`, `/document-refs`. **Internal/Re-Hire (`UPDATE_EXISTING_MASTER`, `OD-13`):** lookup via `GET /employees?q=`, then `PATCH /employees/{id}` + `POST /employees/{id}/assignments` (and `/status` reactivation if former employee). Map `REGULAR` → `PERMANENT`. |
| **HRM-05** Payroll Fixation | `:8119` `/api/v1/hrm/05` | `GET /pay-grades`; `POST /fixations` (`fixation_reason = 'NEW_HIRE'`, `employeeId`, `payGradeId`, `effectiveFrom`, `exceptionFlag`) | **Offer CTC-band lookup:** `GET /pay-grades`. **Day-1 Pay Seeding:** `POST /fixations` (`fixationReason: "NEW_HIRE"`). **Gap:** HRM-05 has no dedicated `consolidated_pay` field for `CONTRACT`/`GUEST`/`VISITING` offers (`OD-15`) or `/integrations/onboarding-intake` wrapper. Confirm at G1 whether to add a thin additive `POST /api/v1/hrm/05/integrations/onboarding-intake` endpoint on HRM-05 or seed via a `CONSOLIDATED` pay grade/component. |
| **STM-06** Documents | `:8098` `/api/v1/documents` | `POST /upload` (student-scoped); `POST /cadm07/evidence` (module-scoped, returns `documentId`, `mimeType`, `sizeBytes`, `scanStatus`, `classification`, `module`); `POST /cadm07/download-token`; `GET /download?token=` | **Resumes (`PDF/DOCX <= 5MB`), Offer PDFs, Signed Offers, Pre-Joining Gov IDs/Certs.** **Gap:** No `hrm06` upload/download-token endpoint exists on STM-06 yet (student `/upload` requires `studentId`). Recommend adding a thin additive `POST /api/v1/documents/hrm06/upload` + `POST /api/v1/documents/hrm06/download-token` on STM-06 (`:8098`) in Prompt 2 reusing the `cadm07/evidence` storage + `doc.documents` + `scanStatus` path. |
| **CADM-02 / HRM-09 / HRM-08** | Outbox & Pull API | `sys.outbox_events` (`OnboardingCompletedHandoff`); `GET /api/v1/hrm/06/integrations/outbox/pending` + `/ack` (`R27`); `GET /api/v1/hrm/06/integrations/analytics/recruitment-funnel` (`R27` `HRM-08`, `R17`) | Zero Kafka (`US-042` `HELD`); zero direct employee IAM provisioning (`US-041` Architecture-Constraint). |

---

## 5. Proposed `docs/MODULE_STATUS_REGISTRY.csv` Row (Pending Build — Not Written Yet)
```csv
HRM-06,Recruitment & Onboarding,Not started (Step 0 complete),"Proposed port :8120 (/api/v1/hrm/06/*) + hrm06-public & hrm06-internal Gateway rate-limit groups; 0 hrm.rec_* tables in DEV (12 empty legacy recruitment tables untouched; 13 new FORCE RLS hrm.rec_* tables proposed); 11 legacy hrm06.*/recruit.* IAM keys in DEV (0 of 17 V1.1 keys seeded; R27 SERVICE_CLIENT exists; R30 occupied by GUEST so additive CANDIDATE role template proposed; R04 holds legacy view.all to be superseded by R2-only readiness.read)",docs/reports/HRM06_STEP0_REPORT.md; docs/reports/HRM06_SCHEMA_RLS_PROPOSAL.md,"Gate G1 owner sign-off pending on HRM06-OD-06 (13-table FORCE RLS DDL, 17-key additive IAM + CANDIDATE role template, thin additive STM-06 hrm06 upload & HRM-05 consolidated-pay intake); Java service, Gateway public/internal routes & limiters, and Next.js UI (/college/recruitment/*, /careers/*, /my/careers) not yet built",2026-12-12
```

---

## 6. Gate G1 Sign-Off Checklist (Owner Confirmation Required Before Prompt 2)

| # | Gate Item | Discovery / Proposed Default | Status |
|---:|---|---|---|
| **G1-1** | **13-Table `FORCE RLS` DDL (`HRM06-OD-06`)** | Approve `13` additive `hrm.rec_*` tables (`HRM06_SCHEMA_RLS_PROPOSAL.md`), `100% FORCE RLS` (incl. `PUBLIC_CAREERS` posting-only policy), append-only trigger on `hrm.rec_stage_history`, and leave the `12` empty legacy V3.0 recruitment tables untouched. | **Sign-off Required at G1** |
| **G1-2** | **17-Key Additive `hrm06.*` IAM Migration** | Seed all `17` V1.1 `hrm06.*` keys across `iam.permissions`, `iam.role_template_permissions`, and `127` DEV tenants; grant `R04` **only** `hrm06.readiness.read` (ignoring legacy `hrm06.view.all`); grant `R27` `hrm06.analytics.read`; grant `R21`/`R24`/`R38` `hrm06.onboarding.task.complete`. | **Sign-off Required at G1** |
| **G1-3** | **`R30` Collision (`GUEST` vs `CANDIDATE`)** | DEV `R30` is `GUEST` (`kind='staff'`). **Recommended:** Add additive `CANDIDATE` template (`catalogue_id = 'R40'`, `kind = 'candidate'`) while accepting both `CANDIDATE` and `R30` claims in HRM-06/Gateway without mutating legacy `GUEST`. | **Sign-off Required at G1** |
| **G1-4** | **Tenant Slug Resolution (`/careers/{tenantSlug}`)** | `core.tenants` has `code` and `profile` (no `slug` column). **Recommended:** Resolve `tenantSlug` case-insensitively via `LOWER(core.tenants.code)` or `LOWER(core.tenants.profile->>'careers_slug')` in Gateway. | **Confirm at G1** |
| **G1-5** | **Thin Additive `STM-06` & `HRM-05` Intake Hooks** | Approve thin additive `POST /api/v1/documents/hrm06/upload` + `/download-token` on `STM-06` (`:8098`, reusing `cadm07/evidence` storage path) and `POST /api/v1/hrm/05/integrations/onboarding-intake` on `HRM-05` (`:8119`) for consolidated-pay contract offers (`OD-15`). | **Confirm at G1** |
| **G1-6** | **V1.1 Locked Decisions & HELD Scope** | `HRM06-OD-01`–`OD-04`, `OD-07`–`OD-16` locked; `US-041` permanently excluded; `US-042`–`US-045` (`Kafka`, `OD-05` DPDP purge, `Redis`, AI resume parsing/mobile apps) remain `HELD`. | **APPROVED (V1.1 Locked)** |
