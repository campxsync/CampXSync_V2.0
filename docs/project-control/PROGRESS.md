# CampXSync — Current Progress (source of truth for status)

**Branch:** `feature/java-backend-integration`  
**Updated:** 2026-12-19 (HRM-08 HR Analytics & Reports Service `:8122` — Gates `G0 -> G3 -> G4 -> G5 -> G6` Complete & DEV Verified; `53` stories: `44` Completed / `1` Completed with variance [`US-050`] / `2` Partially Completed / `1` Architecture-Constraint / `5` HELD)

## HRM-08 — HR Analytics & Reports Service (`:8122`, `/api/v1/hrm/08/*`) — Gates G0–G6 Complete (19-12-2026)

**Authorized by:** owner gate-by-gate approvals (`7471659b` G0+G3, `APPROVED G4 & COMMIT G4` -> `ce25f278`, Stitch UI Redesign + `APPROVED G5 & COMMIT G5` -> `26dcd8e6`, Gate G6 pending `APPROVED G6 & COMMIT G6`). DEV `azulbaxszsqxymqmlwfe` only; local commits only; no push.

| Item | Result |
|---|---|
| Overall | **Built (DEV Verified — Gate G6 Complete) with carry-over** — `53` stories (`44` Completed, `1` Completed with variance [`US-050` p95 `2032 ms` vs `<= 800 ms`], `2` Partially Completed [`US-013` HRM-09 unbuilt, `US-027` COMM-01 unbuilt], `1` Architecture-Constraint [`US-040`], `5` HELD [`US-041`..`US-044`, `US-053`]) |
| Service & Gateway | `services/hrm-services/hrm-08-hr-analytics-service` `:8122` (Java 1.8 plain JDK `HttpServer`, DB-leased `ScheduledExecutorService`, dual-secret HMAC, `Hrm08SecurityMasker`, `JsonUtil` 32-depth cap, `openapi.yaml` `1.1.1-g6`); Gateway `/api/v1/hrm/08/*` + `hrm08` (`60/min`) & `hrm08-export` (`10/min`) limiters |
| Database & IAM | `11/11` `hrm.analytics_*` tables with `ENABLE + FORCE ROW LEVEL SECURITY` + append-only `SQLState 42501` trigger on `analytics_export_jobs` + service-only `analytics_workforce_snapshots`; `14` canonical `hrm08.*` IAM keys seeded (6 legacy draft keys preserved untouched); `0` rows on all 11 tables for empty JWT and cross-tenant JWT |
| Privacy, Tiering & SoD | `k >= 5` + exit-reason `l`-diversity + deterministic complementary suppression (`PARENT_TOTAL_FALLBACK`) + differencing guard; `R04` college `A1`, `R08` own-dept `A2` incl. own-dept appraisal (`OD-07`), `R29` `A1`/`A2` operational excl. appraisal at any level, `R28` read-only `/audit-trail` (`403` on writes/exports), `PF/ESI/PT` `R17`-only, dual-approval SoD (`OD-14`, `NULL` threshold fails closed); per-client `R27` `INTELLIGENCE` vs `CADM_06` (`A1`-only) isolation + `sys.outbox_events` |
| UI & Stitch | Stitch project `1146753012265723044` (design system `assets/de674de640a243c28ca63f3714c15dfa`) inside `(dashboard)` shell: `/my/analytics`, `/college/hr-analytics/{overview,reports,admin}` (`zero @/lib/db`, path-traversal & forged-header-stripping BFF `hrm08-gateway.ts`, empty-default `CAMPX_HRM08_ALLOWLIST`) |
| Suites & Proofs | HRM-08 Maven **18/18 PASS** (`Hrm08ArchitectureConformanceUnitTest` 3/3, `Hrm08PrivacyAndCalendarUnitTest` 6/6, `Hrm08TierProjectionUnitTest` 5/5, `G3`/`G4`/`G5`/`G6` live DEV suites incl. 20-thread concurrency `0` failures); Gateway `GatewayHrm08RouteAndRateLimitTest` **1/1 PASS**; `tsc --noEmit` **0**; `RESTART_PROOF.json` **PASS**; Headed Playwright `1440x900` **4/4 PASS** (`PLAYWRIGHT_G5_RESULTS.json`); Evidence pack `docs/hrm/hrm-08/evidence/ACCEPTANCE_EVIDENCE_PACK.md` & `G6_SECURITY_AND_NFR_RESULTS.json` |
| Carry-Overs | `US-050` latency variance (`p95 = 2032 ms` vs `<= 800 ms` target — re-measure in prod-like env & tune connection pool); `US-024` `asOfDate` stored on filing record only (effective date is run date until `HRM-01` adds historical roster endpoint); external services unbuilt: `HRM-09` Training (`US-013`, degrades cleanly with `sourceStatus: "UNAVAILABLE"`) and `COMM-01` Notification Service (`US-027`, link-only event queued in `sys.outbox_events`); `US-041`..`US-044` & `US-053` remain `HELD`; unconfirmed tenant policy placeholders configurable via `PUT /api/v1/hrm/08/policies` |

## HRM-07 — Exit Management Service (`:8121`, `/api/v1/hrm/07/*`) — Gates G3–G6 Complete (14-12-2026)

**Authorized by:** owner gate-by-gate approvals (`APPROVED STEP 0`, `APPROVED G3 & COMMIT G3`, `APPROVED G4 & COMMIT G4`, `APPROVED G5 & COMMIT G5`, Gate G6 close-out). DEV `azulbaxszsqxymqmlwfe` only; local commits only (`2eb2707b` G3, `f9f7d574` G4, `f3abdff8` G5, plus G6 close-out); no push.

| Item | Result |
|---|---|
| Overall | **Built (DEV Verified — Gate G6 Complete) with carry-over** — `47` stories (`37` Completed, `1` Architecture-Constraint [`US-042`], `5` Partially Completed [`US-010`, `US-019`, `US-026`, `US-029`, `US-047`], `4` HELD [`US-043`..`US-046`]) |
| Service & Gateway | `services/hrm-services/hrm-07-exit-management-service` `:8121` (Java 1.8 plain JDK `HttpServer`, DB-leased `ScheduledExecutorService`, dual-secret HMAC, `SecurityMasker`, `openapi.yaml`); Gateway `/api/v1/hrm/07/*` + `hrm07` & `hrm07-verify` (`15/min`, burst `5`, sole unauthenticated `GET /public/verify-letter` returning tier `E1` only); thin additive zero-DDL hooks on `HRM-01` (Option A status map), `HRM-05`, and `STM-06` |
| Database & IAM | `13/13` `hrm.exit_*` tables with `ENABLE + FORCE ROW LEVEL SECURITY` + `3` append-only triggers (`SQLState 42501` on `exit_stage_history`, `exit_closure_snapshots`, `exit_post_closure_addenda`); `IT_ASSETS -> IT Manager (R41)` (`0` `R38`); `Registrar (R31)` escalated-only `E3`; undelegated `R06`/`R07`/`R31` denied (`403` + `0` RLS rows); `Auditor (R28)` read-only `/audit-trail` with `E3` masked |
| UI & Stitch | Stitch `projects/13163487919165686888` (`4` desktop screens); Next.js `/my/exit`, `/college/exit-management/{cases,clearances,closure}` (zero `@/lib/db`, path-traversal & forged-header-stripping BFF proxy `hrm07-gateway.ts`, empty-default `CAMPX_HRM07_ALLOWLIST`) |
| Suites & Proofs | HRM-07 Maven **16/16 PASS** (`6` unit/sec + `2` G3 live/restart + `3` G4 workflow/SoD + `2` G5 integrations/gaps + `3` G6 security/NFR/30-parallel-clearances/conformance); Gateway **62/62 PASS** (`GatewayHrm07PublicVerifyAndRateLimitTest` `3/3`); STM-06 **144/144 PASS**; HRM-01/02/05 **0 regressions**; Supabase MCP `13/13` FORCE RLS verified; `tsc --noEmit` **0**; `RESTART_PROOF.json` **PASS**; Headed Playwright `1440x900` **7/7 PASS** (`docs/hrm/hrm-07/evidence/headed/RESULTS.json`) |
| Carry-Overs | External services unbuilt: `COMM-01` mailer (`US-010`, `US-019`, `US-026`, `US-029`) and `CADM-02` outbox listener/restore consumer (`US-026`, `US-047`); flagged `UNCONFIRMED_PLACEHOLDER` tenant policy defaults (`OD-01`, `OD-02`, `OD-10`, `OD-14`, `DEATH_IN_SERVICE`) configurable by `R17` via `PUT /policies`; `US-043`..`US-046` remain `HELD` |

## HRM-07 — Pre-Build RBAC Matrix Amendment (`CXS-RBAC-AMD-HRM07-01`) (13-12-2026)

**Authorized by:** owner HRM-07 RBAC Matrix Amendment prompt + commit sign-off. DEV `azulbaxszsqxymqmlwfe` only; local commit only; no push; HRM-07 microservice build not started yet.

| Item | Result |
|---|---|
| Overall | **Completed (DEV Verified)** — RBAC/IAM foundation, guards, code sync & master RBAC Matrix v3.0.1 |
| Canonical Roles & Guards | Allocated verified next free ID **`R41` = `IT Manager` (`IT_MANAGER`)** (`R40` already occupied by `CANDIDATE` per `4ea3a276`); seeded across `iam.role_templates` + `14` active DEV tenants in `iam.roles`; `iam.role_grant_rules` binds `INSTITUTION_ADMIN -> IT_MANAGER` (matching `R37`/`R38`; `R01` retains identical `R02`/`R03` + privileged-session posture); `College Admin (R04)` blocked in `iam.role_grant_rules` (`42501`), `cadm03.is_prohibited_cadm03_target`, `plat.cadm03_assign_role` / `plat.cadm03_revoke_role`, `IADM-03 GrantorCeiling`, and `CADM-03 CeilingReader` |
| 19 Canonical `hrm07.*` Keys | Seeded all `19` Blueprint V1.1.1 §4.2 `hrm07.*` keys across `127` DEV tenant role sets (`0` superseded keys; `7` legacy `hrm07.*` keys preserved untouched); `IT_MANAGER (R41)` holds **only** `hrm07.clearance.sign` + own-record `hrm07.self.exit`; `Registrar (R31)` is sole holder of `hrm07.interview.read_escalated` + `R05` delegate bindings; `IAM_OPERATOR (R38)` has `0` `hrm07.clearance.sign`; `FACILITY_MANAGER (R24)` retains `hrm07.clearance.sign`; Run-2 idempotency delta = `0` |
| Migrations & Matrix | `database/migrations/20261213113000_hrm07_rbac_amendment_r41_it_manager_and_permissions.sql` (+ `.rollback.sql` & `20261213113000_snapshot__hrm07_rbac_amendment.json`, applied via Supabase MCP as `hrm07_rbac_amendment_r41_it_manager_and_permissions`); `CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` updated to `v3.0.1` (`0` diff lines between external & repo mirror) |
| Suites | **240 / 240 Maven tests PASS (`0` failures)** — `cadm-02` `75/75`, `cadm-03` `39/39`, `iadm-03` `47/47`, `api-gateway` `79/79` (`GatewayIdentityResolutionTest` `34/34`, `GatewayRateLimiterTest` `15/15`, `GatewaySecurityTest` `30/30`) |

## HRM-06 — Recruitment & Onboarding Service (`:8120`, `/api/v1/hrm/06/*`) (12-12-2026)

**Authorized by:** owner Prompts 1 & 2 of 2 + Gate G1 sign-off (`G1-1`..`G1-6`). DEV `azulbaxszsqxymqmlwfe` only; local commits only; no push.

| Item | Result |
|---|---|
| Overall | **Built (DEV Verified)** — `45` stories (`10` Demo-verified, `30` API-ready, `1` Architecture-Constraint [`US-041`], `4` HELD [`US-042..045`]) |
| Service & Gateway | `services/hrm-services/hrm-06-recruitment-onboarding-service` `:8120` (Java 1.8 JDK `HttpServer`, DB-leased JDK `ScheduledExecutorService`, dual-secret HMAC, `SecurityMasker`, AES-256-GCM R4); Gateway `/api/v1/hrm/06` + `hrm06-public` & `hrm06-internal` limiters; thin additive hooks on `STM-06` (`/hrm06/upload`, `/download-token`) & `HRM-05` (`/integrations/onboarding-intake`) |
| Database & IAM | `13` `hrm.rec_*` tables (`100% FORCE RLS` + `PUBLIC_CAREERS` posting-only policy + append-only trigger on `rec_stage_history` + `SECURITY DEFINER` recursion helpers; `12` empty legacy recruitment tables untouched); `17` V1.1 `hrm06.*` IAM keys across `127` DEV tenants + additive `CANDIDATE` (`R40`, legacy `R30` `GUEST` untouched) |
| UI & Stitch | Stitch `12293768215980233295`; Next.js `/college/recruitment/{requisitions,pipeline,interviews,offers,onboarding}`, `/careers/[tenantSlug]`, `/careers/my-applications`, `/my/careers` (zero `@/lib/db`, empty-default `CAMPX_HRM06_ALLOWLIST`) |
| Suites & Proofs | HRM-06 Maven **8/8 PASS** (`6` unit/security + `2` live DEV RLS); STM-06 **21/21 PASS**; HRM-05 **7/7 PASS**; Gateway `GatewayRateLimiterTest` **15/15 PASS**; `tsc --noEmit` **0**; `RESTART_PROOF.json` **PASS**; Headed Playwright `1440x900` (`docs/hrm/hrm-06/evidence/headed/RESULTS.json`) |
| Reports | `docs/reports/HRM06_STEP0_REPORT.md`, `HRM06_SCHEMA_RLS_PROPOSAL.md`, `HRM06_BUILD_REPORT.md`, `HRM06_BUILD_DEFAULTS.md`; pre-build commit `14feca6b` |

## HRM-05 — Stitch UI Rebuild, Content Integrity & Evidence Close-Out (12-12-2026)

**Authorized by:** owner single-pass HRM-05 UI & evidence fix prompt. DEV `azulbaxszsqxymqmlwfe` only; local commits only; no push; HRM-06 not started.

| Item | Result |
|---|---|
| Overall | **Built (DEV Verified - Stitch UI & Evidence Closed) with carry-over** — `64` stories (`17` Demo-verified, `34` API-ready, `4` Partial [`US-035..037`, `US-040`], `4` Moved to Finance [`US-013`, `US-032..034`], `1` Architecture-Constraint [`US-060`], `4` HELD [`US-061..064`]) |
| Stitch UI & Build | Moved all 5 HRM-05 pages into `(dashboard)/` shell matching Stitch `14335906385421342602` (`CampXSync Enterprise`), INR `tabular-nums`, Auditor R28 masked pills, readiness/exclusions/ack status, no tax tab; `npm run build` EXIT 0, `tsc --noEmit` 0 |
| Suites & Load | HRM-05 Maven **32/32 PASS** (incl. 2,000-emp live seal in `1.96s`, 50 concurrent in `22ms`, 3 write-concurrency races, mid-month segments + `join_date`, exclusion auto-roll); Gateway `GatewayIdentityResolutionTest` **33/33** + `GatewayRateLimiterTest` **15/15** |
| Headed UI + Gateway | `docs/hrm/hrm-05/evidence/ui/RESULTS.json`: **`allPassed=true`** (`8/8` Gateway `:8080` real-login proofs, `12/12` desktop `1440×900` UI clicks incl. blocked→sealed `REGULAR` batch, `5/5` mobile `390×844`, `.webm` video; `CAMPX_ALLOW_TEST_SESSION=false`) |
| Report & Registry | `docs/hrm/hrm-05/HRM05_CORRECTION_REPORT.md`; Step 0 commit `b39a231c`; final local commit recorded in git log |

## HRM-05 - Payroll Fixation Service (`:8119`, `/api/v1/hrm/05/*`) (11-12-2026)

**Authorized by:** owner Prompts 1 & 2 of 2 + Gate G1 sign-off + `commit and push`. DEV `azulbaxszsqxymqmlwfe` only.

| Item | Result |
|---|---|
| Overall | **Built (DEV Verified)** - `64` stories (`10` Demo-verified, `49` API-ready, `1` Architecture-Constraint [`US-060`], `4` HELD [`US-061..064`]) |
| Service & Gateway | `services/hrm-services/hrm-05-payroll-fixation-service` `:8119` (Java 1.8 JDK `HttpServer`, `BigDecimal`, dual-secret HMAC, `SecurityMasker`); Gateway `/api/v1/hrm/05` + `hrm05` rate-limit group |
| Database & IAM | `16` `hrm.*` tables (`100% FORCE RLS`) + append-only triggers on `fixation_snapshots` & `batch_acknowledgements` (`17` legacy `pay.*` untouched); `14` V1.1 `hrm05.*` IAM keys + `R27` `SERVICE_CLIENT`; `R04`/`R08` = `0` admin grants + own-record `/my/compensation` self-service ONLY (`HRM05-OD-09`) |
| UI & Stitch | Stitch `14335906385421342602`; Next.js `/college/payroll-fixation/{catalog,fixations,approvals,batches}` & `/my/compensation` (zero `@/lib/db`, empty-default `CAMPX_HRM05_ALLOWLIST`) |
| Suites & Proofs | Maven **8/8 PASS** (unit/security 7/7 + live DEV RLS 1/1); Gateway **15/15 PASS**; `tsc --noEmit` **0**; `RESTART_PROOF.json` **PASS**; Headed Playwright `1440x900` **10/10 PASS** |
| Reports & Commits | `docs/reports/HRM05_STEP0_REPORT.md`, `HRM05_SCHEMA_RLS_PROPOSAL.md`, `HRM05_BUILD_REPORT.md`, `HRM05_BUILD_DEFAULTS.md`; pre-build `1683bee0`, build `ec577c2a` |

## CADM-07 — Final Blocker Closure (STM-06 evidence path) (07-12-2026)

**Authorized by:** owner FINAL BLOCKER CLOSURE. DEV only. No commit / push / deploy / production.

| Item | Result |
|---|---|
| Overall | **PARTIAL (await owner)** — live upload/review/download/ZIP demonstrated; retention duration still unconfigured |
| Root cause closed | Client `sizeBytes` ≠ decoded Base64 → STM-06 `SIZE_MISMATCH` mapped to `CADM07_SOURCE_UNAVAILABLE`; CADM-07 now uses `decodedBase64Length`; UI uses `atob(...).length` |
| Ops prerequisite | CADM-07 / STM-06 must inherit `CAMPX_INTERNAL_SECRET` + storage env from `.env.audit` (start_stack loads it) |
| US-033…037 | Live submit → Supabase object; orphan metadata fail-closed; SoD grant/review/approve; signed download; ZIP with `zipBase64` + per-entry ACL |
| Live RLS | `Cadm07LiveRlsIntegrationTest` **9/9** (cross-college, revoked grant, HOD dept ZIP filter, unassigned reviewer, retention gap) |
| Headed demo | `node scripts/demo/cadm07_live_headed.mjs` → **19 PASS / 0 FAIL** — `docs/cadm/cadm-07/evidence/headed-live/` |
| Browser | http://localhost:3000/college/audit-compliance — runbook `docs/cadm/cadm-07/BROWSER_DEMO_RUNBOOK.md` |
| Commit | **Uncommitted**; say `APPROVED CADM-07 COMMIT` (or `CHANGES CADM-07`) |

## CADM-07 Audit & Compliance — Constrained V1 (07-12-2026)

**Authorized by:** owner Prompt 2 of 2 (CADM-07 BUILD: CONSTRAINED V1). DEV only. No push / deploy / production.

| Item | Result |
|---|---|
| Overall | Superseded in scope by final blocker closure above (framework retained) |
| Service | `cadm-07-audit-compliance-service` `:8113` / gateway `/api/v1/cadm/07` |
| UI | `/college/audit-compliance` + BFF; allowlist middleware; legacy `/college/audit` untouched |
| Commit | **Uncommitted**; say `APPROVED CADM-07 COMMIT` (or review / `CHANGES CADM-07`) |

## F2 Corrective Pass — HOD Dept Auth (06-12-2026)

**Authorized by:** owner F2 Post-Commit Corrective Pass IMPLEMENT. DEV only. Baseline `14a01f2a` preserved.

| Item | Result |
|---|---|
| Overall | **PARTIAL (await owner)** — corrective headed **13/13 PASS** — `docs/demos/F2-HOD-TIMETABLE-AUTH/DEMO.md` |
| HTTP 500 root cause | `ensureSectionFaculty` before dept gate → fixed; foreign subject now **403** `ACD_TIMETABLE_HOD_DEPARTMENT_DENIED` |
| Dept-scope proof | Department BFF + entries APIs (not root publish role-gate) |
| HOD CRUD matrix | Own allow / other deny verified; DB soft-delete read-back |
| Report | `docs/reports/F2_CORRECTIVE_PASS_REPORT.md` |
| Suites | F2 + CADM-04 + relational + `tsc` PASS |
| Commit | Corrective changes **uncommitted**; say `APPROVED F2-CORRECTIVE COMMIT` |

## F2 — HOD Department Mapping & Timetable Authorization (06-12-2026)

**Authorized by:** owner F2 Closure IMPLEMENT prompt. Committed as `14a01f2a`.

| Item | Result |
|---|---|
| Overall | **Committed baseline** — then corrective pass above |
| CADM-04 | Authoritative resolve + `GET /api/v1/cadm/04/hod-department-scope` |
| Residual | CADM-02/06 still on legacy ACD-01 scope endpoint |

## ACD G-R04-01 — Owner approval (06-12-2026)

**Authorized by:** owner `APPROVED ACD-G-R04-01` (replacement E2E only). DEV only; **no commit**; **not pushed**; **no R04 cutover** (Decision 6 still requires explicit `… CUTOVER`).

| Item | Result |
|---|---|
| Overall | **Owner-approved replacement PASS; cutover HELD** — `docs/reports/ACD_G_R04_01_IMPLEMENTATION_EVIDENCE_REPORT.md` |
| Impl | R05/R07/R08/R09/R10 desks; R08 batch create→PG; gateway R09 identity; 502 timeout/identity fixes |
| Demos | R05 / R07 / R08 / R08-BATCH-CREATE / R09 / R10 / R04-VIEW **PASS** |
| Cutover | **Held** until explicit cutover authorization |
| Next | Cutover auth and/or `… COMMIT`, or owner-directed next story — `docs/prompts/NEXT_TASK.md` |

## ACD Wave E — Batch + Timetable + Attendance + R04 gates (06-12-2026)

**Authorized by:** owner Wave E Final Implementation & Closure IMPLEMENT prompt. DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Overall | **PARTIAL** — `docs/reports/ACD_WAVE_E_IMPLEMENTATION_CLOSURE_REPORT.md` |
| ACD-04/05/06 desks | Headed demos PASS (`ACD-WAVE-E-BATCHES/TIMETABLE/ATTENDANCE`) |
| Carry-over | Batch master PG list/create; Timetable SSR off `@/lib/db` via `/desk` |
| Auth | `acd07` / `acd09`+`acd05` / `acd08`; G-R04-02 adm09 reject PASS |
| G-R04-01 | Inventory + R04 view demo PASS; write cutover **held** (Decision 6) |
| Suites | Batch/Timetable targeted Maven EXIT=0; `tsc --noEmit` 0 |
| Residual | Empty-role → 401; attendance report BFF off `@/lib/db` via Gateway `/report`; attendance-service rebuilt/healthy `:8088` |
| Waves A–D | Unchanged COMPLETE / PASS |

## ACD Wave D — Owner approval (06-12-2026)

**Authorized by:** owner “Wave D approved” = `APPROVED ACD-WAVE-D` (no COMMIT). DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Decision | Wave D **owner-approved** COMPLETE / PASS |
| Next | Wave E IMPLEMENT delivered PARTIAL — await `APPROVED ACD-WAVE-E` / cutover auth |
| Commit/push | Not performed |

## ACD Wave D — Monitoring & Analytics + capacity gate (05-12-2026)

**Authorized by:** owner one-pass Wave D IMPLEMENT prompt + “RAM is free now, you run the remaining”. DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Overall | **COMPLETE / PASS** — `docs/reports/ACD_WAVE_D_IMPLEMENTATION_CLOSURE_REPORT.md` (owner-approved 2026-12-06) |
| ACD-10 | College `/college/academic-analytics`; `acd10.view` on PG dashboards; G-EXP-01 export fail-closed; headed demo PASS |
| Suites | Analytics targeted Maven EXIT=0; `tsc --noEmit` 0 |
| Stitch | Project `11332964713137795863` — `docs/design/stitch/acd-wave-d/INDEX.md` |
| G-RAM-01 | **PASS** — free RAM 4.06 GB at supervised start; +8084/8089/8090/8091 supervised; calendar kill→respawn; stop cleaned ports (`ACD_WAVE_D_G_RAM_01_CAPACITY.md`) |
| Waves A–C | Unchanged COMPLETE / PASS |

## ACD Wave C — DEV COLLEGE_ADMIN grants (05-12-2026)

**Authorized by:** owner “Authorize Dev Grants”. DEV `azulbaxszsqxymqmlwfe` only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Role | Tenant `a000…0001` `COLLEGE_ADMIN` |
| Keys | `acd01.write/manage`, `acd09.write/manage`, `lms07.view|view.all|view.own|write|write.own|manage|review` |
| Evidence | `docs/demos/ACD-WAVE-C-CALENDAR/DEV_GRANTS.md` |
| Demos | Calendar + LR headed PASS; creates visible in UI; DB rows `…749493` / `…736093` |

## ACD college desks — Gateway Bearer JWT fix (05-12-2026)

**Authorized by:** owner “yes fix that” after HTTP 401 diagnosis. DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Root cause | ACD BFFs/SSR used `X-User-*` without `Authorization: Bearer` → Gateway 401 |
| Fix | Six desks (`courses`…`learning-resources`) use `fetchFromGateway` / JWT from test-session |
| LR enum | Create default + BFF zod → Java `ResourceType` (`REFERENCE_LINK`); HTTP link skips mime checks |
| Verify | `tsc --noEmit` 0; headed Wave C demos PASS after grants |
| Post-fix UI | **No HTTP 401**; creates succeed with grants |

## ACD Wave C — Academic Calendar + Learning Resources (05-12-2026)

**Authorized by:** owner one-pass Wave C IMPLEMENT prompt. DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Overall | **COMPLETE / PASS** — `docs/reports/ACD_WAVE_C_IMPLEMENTATION_CLOSURE_REPORT.md` |
| Calendar (ACD-07) | PG on `core.calendars*` + `acd.calendar_terms`; G-CAL-01 `acd01`/`acd09` split; `/college/academic-calendar`; demo PASS |
| Learning Resources (ACD-08) | PG on `lms.resources`; G-LR-01 `lms07.*`; `/college/learning-resources`; demo PASS |
| Suites | Calendar + LR Maven SUCCESS (live PG Calendar 2/2, LR 3/3); `tsc --noEmit` clean |
| Stitch | Project `13444990894092674507` — `docs/design/stitch/acd-wave-c/INDEX.md` |
| Deferred | R04 cutover; Kafka; Wave E (supervisor 8084/8089/8090/8091 now in Wave D) |
| Waves A/B | Unchanged COMPLETE / PASS; gates not reopened |

## ACD Wave B — Curriculum + Assessment (05-12-2026)

**Authorized by:** owner one-pass Wave B IMPLEMENT prompt. DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Overall | **COMPLETE / PASS** — `docs/reports/ACD_WAVE_B_IMPLEMENTATION_CLOSURE_REPORT.md` |
| Curriculum | PG on `acd.curricula*`; G-AUTH-02 CURRICULUM; `/college/curricula`; demo PASS |
| Assessment | PG on `assessment_*`; G-AUTH-02 ASSESSMENT/`acd09.*`; `/college/assessments`; demo PASS |
| Suites | Curriculum 51/51; Assessment 23/23; live PG 2/2 each; `tsc --noEmit` clean |
| Deferred | Rubrics/CO-PO tables; assessment status CHECK DRAFT/ACTIVE/RETIRED; R04 cutover; Kafka; Wave C |
| Wave A | Unchanged COMPLETE / PASS; G-CRS-01/02 not reopened |

## DEV demo personas + owner defaults + delegation close-out (05-12-2026)

**Authorized by:** owner prompt 2026-12-05 (create eight `@campx-demo.test` accounts; accept OWNER_DECISIONS defaults; close IADM-02 delegation on existing evidence; US-038 deferred).

| Item | Result |
|---|---|
| DEV project | CampXSync-Architecture-Dev (`azulbaxszsqxymqmlwfe`) |
| Eight personas | Auth Admin create-user + MCP profile/role links; grant hash unchanged |
| Headed denials | CADM-05-US-025 + CADM-06-US-012 Demo-verified; CADM-04-US-009/049 remain Partial |
| Owner defaults | All seven OWNER_DECISIONS sections recorded; no builds for §2–4/6–7 |
| Delegation §5 | Close-out on existing film (`05a_r01_renew.png`, DEMO 8/8); CADM-01 live `HttpIadm02DelegationLookup` |

## HOD department-scope wiring (05-12-2026)

**Authorized by:** owner prompt — DEV synthetic seed for existing `hod.campx@gmail.com`; ACD-01 pull contract; local commits only.

| Item | Result |
|---|---|
| Contract | ACD-01 `GET /api/v1/courses/hod-department-scope`; Gateway sends no department header |
| CADM-02 / CADM-04 / CADM-06 | Pull scope with verified identity; fail closed |
| Seed | `scripts/dev/cadm_hod_r08_seed*` + `HOD_R08_SEED_LEDGER.json` (synthetic; no Auth create; no HRM DDL) |
| Headed 1440×900 | `docs/cadm/evidence/hod_department_scope/DEMO.md` **16/16** |
| Demo-verified | CADM-02-US-009,015,018,019,031,035,037; CADM-04-US-013,040 |
| Carry-over | CADM-06 R08 report-run (no owner definition; synthetic desk only) |

## CADM-03 Owner Sign-Off & Module Close-Out (03-12-2026)

**Authorized by:** owner `US-009` **ACCEPTED** decision for all 8 screens (DEV `azulbaxszsqxymqmlwfe`).

| Item | Result |
|---|---|
| `CADM-03-US-009` (Stitch vs live) | **Demo-verified** — Owner reviewed `1440×900` side-by-side images (`SIDE_BY_SIDE.html`) and `MATCH_REPORT.md` and signed off **ACCEPTED** for all 8 screens. |
| `CADM-03-US-041` (close-out umbrella) | **Demo-verified** — Closed following `US-009` owner sign-off. |
| `CADM-03-US-028` (unconfirmed timeout) | **Test-verified** (unchanged; `Cadm03UnconfirmedTimeoutTest`). |
| CADM-03 final totals | **41 Demo-verified** / **1 Test-verified** (`US-028`) (total 42). |
| `MODULE_STATUS_REGISTRY.csv` | `CADM-03` updated to `Demo-verified` (`2026-12-03`). |

## CADM-03 US-009 Stitch vs Live Measured Rework (03-12-2026)

**Authorized by:** owner `US-009` Stitch measurement & alignment prompt (frontend styling & layout only, DEV `azulbaxszsqxymqmlwfe`, no push).

| Item | Result |
|---|---|
| Measurement (`1440×900`) | Measured Stitch `s01..s08/code.html` vs live `/college/access*` via Playwright `getComputedStyle` & DOM inspection; documented in [`MATCH_REPORT.md`](../../design/stitch/cadm-03/MATCH_REPORT.md). |
| Shared shell & 8 screens | Aligned `access-shell.tsx` + all 8 screens to Stitch `#F4F7FB` surface, borderless `rounded-2xl` white cards, `#1F6FEB` primary CTAs (`12px` radius), exact `h1` titles, S01 `border-y` metrics strip, S02 5-col table + amber banner, S06 6-col `Delegation Registry` table, and S08 6-col table. Kept all `data-testid`s and behaviour unchanged. |
| Side-by-side capture | Re-captured 8/8 `1440×900` side-by-side PNGs + [`SIDE_BY_SIDE.html`](../../cadm/cadm-03/evidence/proof_pass/us009/SIDE_BY_SIDE.html) with data-difference banners and one-line remaining differences. |
| Remaining unmatchable items | Recorded in [`CARRY_OVER_REGISTER.md`](../../cadm/cadm-03/CARRY_OVER_REGISTER.md) (global `Outfit` font, `cadm03-access-nav` tab strip, unbuilt export/batch/pagination controls, real DEV UUIDs/counts, inline US-026 reject input, US-033 validity inputs). |
| Regression checks | `cd frontend; npx tsc --noEmit`: `0` errors; `cadm03_partial_closure_headed.mjs` (US-008, US-013, US-033): **5/5 PASS**. |
| `CADM-03-US-009` status | Kept `awaiting owner sign-off` (not marked verified). |

## CADM-03 Final Partial Closure Pass (03-12-2026)

**Authorized by:** owner `CADM-03 Partial` closure prompt (`IMPLEMENT`, DEV `azulbaxszsqxymqmlwfe` only, no DDL, no new infrastructure, no push).

| Item | Result |
|---|---|
| Step 0 (`MODULE_STATUS_REGISTRY.csv` & `AGREEMENT_V2.1.md`) | Created `docs/MODULE_STATUS_REGISTRY.csv` by scanning services, controllers, tables, frontend pages, and tests; added dependency-verification rule to `docs/AGREEMENT_V2.1.md`. |
| `CADM-03-US-008` (audit events) | **Demo-verified** (`docs/cadm/cadm-03/evidence/final_partial/DEMO.md`) — Confirmed `IADM-08` (`OpsDomainService.searchAudit`) already queries `audit.events` directly; headed proof of both `/platform/operations` Audit tab (`50` `CADM03_*` rows) and `/college/access/audit`. |
| `CADM-03-US-013` (history timeline) | **Demo-verified** (`docs/cadm/cadm-03/evidence/final_partial/DEMO.md`) — Replaced Release 1 placeholder in `/college/access/assignments/[id]` with ordered `cadm03-history-step-*` timeline from detail API `item.history` (`5` steps headed PASS). |
| `CADM-03-US-033` (validity window) | **Demo-verified** (`docs/cadm/cadm-03/evidence/final_partial/DEMO.md`) — Enforced `[validFrom, validTo]` in `PostgresCadm03Repository`, `Cadm03MutationService`, and normalized `Date`/string comparison in `frontend/src/lib/auth/resolve-role.ts` to match Gateway `JdbcIdentityResolver` (`15s` cache); no scheduler, no DB status mutation; displays `Expired` and grants no access (`3` unit tests + headed PASS). |
| `CADM-03-US-028` (unconfirmed timeout) | **Test-verified** (`Cadm03UnconfirmedTimeoutTest`) — Automated service-level test injects `SQLException` in `callAssignRole` after `APPLYING` and before confirmation (`503 CADM03_UNCONFIRMED`, `UNCONFIRMED`, never `ACTIVE`); no product hook, no DB function change. Live external IAM timeout not exercised (shared DB tx). |
| `CADM-03-US-009` (Stitch vs live) | **awaiting owner sign-off** (`docs/cadm/cadm-03/evidence/proof_pass/us009/DEMO.md`, `SIDE_BY_SIDE.html`) — Reworked all 8 live screens (`s01`..`s08`) + `access-shell.tsx` to match Stitch designs; preserved all `data-testid` contracts and behaviour; captured 8/8 new side-by-side images. |
| `CADM-03-US-041` (close-out umbrella) | **Partial** — Updated; remains `Partial` solely pending owner sign-off on `US-009`. |
| Builds & suites | Maven `cadm-03-roles-access-service`: **39/39** PASS; `api-gateway` `GatewayIdentityResolutionTest`: **32/32** PASS; Frontend `npx tsc --noEmit`: `0` errors. |
| CADM-03 CSV counts | **Demo-verified 39** / **Test-verified 1** (`US-028`) / **awaiting owner sign-off 1** (`US-009`) / **Partial 1** (`US-041`) (total 42). |

## CADM-03 Defect Fix Pass (03-12-2026)

**Authorized by:** owner `CADM-03 DEFECT FIX PASS` prompt (`IMPLEMENT`, DEV `azulbaxszsqxymqmlwfe`, code changes restricted to Fix Items 1–4 across frontend role resolution, CADM-03 service, and CADM-03 screens; zero DDL, zero `api-gateway` cross-service edits, no push).  
**Report:** [`docs/cadm/cadm-03/evidence/FIX_PASS_REPORT.md`](../cadm/cadm-03/evidence/FIX_PASS_REPORT.md)

| Item | Result |
|---|---|
| Part A1 & A2 | `CADM-03-US-026` set `Partial` before fix and restored `Demo-verified` after Item 3 proof; confirmed commit `e5a7c91` swept in pre-existing uncommitted Wave A–C edits of `CampXSync_CADM-02_User_Stories.csv` (`38 ++--` lines) without rewriting history. |
| Item 1 (`US-030` / `CADM-02 US-042`) | **tested** / CSV `Demo-verified` (`fix_pass/us030_lag/lag_measurement_15s.json`, `fix_pass/us030/DEMO.md`) — Owner Option 1 applied: `JdbcIdentityResolver.IDENTITY_CACHE` TTL reduced from `300s` to `15s` (`<=15s` bound tested for both assign & revoke: `fe=0s, gw=0s`); Next.js `ROLE_RESOLUTION_CACHE` stays `0s`; wording updated to `up to about 15 seconds`. `CADM-02-US-042` moved off `HOLD` (`completed`). Option 4 cross-service invalidation recorded as Release 2 carry-over. |
| Item 2 (`US-029` conflict) | **tested** / CSV `Demo-verified` (`fix_pass/us029/DEMO.md`) — Concurrent races return `409 CADM03_STATUS_CONFLICT` (zero `503`), write `CADM03_STATUS_CONFLICT` to `audit.events` (`2` rows), and leave zero half-applied DB state (7/7 PASS). |
| Item 3 (`US-026` reject reason) | **tested** / CSV `Demo-verified` (`fix_pass/us026/DEMO.md`) — Required `3–500` char reject reason validated in API (`400`) & `/college/access/approvals` UI, stored in `cadm03.assignment_decisions`, and displayed on `/college/access/assignments/[id]` (6/6 PASS). |
| Item 4 (`US-023` inactive wording) | **tested** / CSV `Demo-verified` (`proof_pass/us023/DEMO.md`) — Read-only `iam.user_profiles` check shows `"waits for account activation"` wording when target has no active sign-in account (`auth_id=null`, 5/5 PASS). |
| Builds & suites | Maven `cadm-03-roles-access-service`: **35/35** tests passed (`0` failures, `0` skipped); Frontend `npx tsc --noEmit`: `0` errors. |
| CADM-03 CSV counts | **Demo-verified 36** / **API-ready 0** / **Screen-ready 0** / **Partial 6** / **HOLD 0** (total 42; Option 4 cross-service invalidation in Release 2 carry-over). |

## CADM-03 Proof Pass & Workhorse Takeover (02-12-2026)

**Authorized by:** owner `CADM-03 PROOF PASS` prompt (`IMPLEMENT`, DEV `azulbaxszsqxymqmlwfe` test data, test/demo scripts, evidence/docs only; zero product code changes, no push).  
**Report:** [`docs/cadm/cadm-03/evidence/PROOF_PASS_REPORT.md`](../cadm/cadm-03/evidence/PROOF_PASS_REPORT.md)

| Item | Result |
|---|---|
| Takeover git check | `0` ahead, `0` behind `origin/feature/java-backend-integration` (`d1ccde0` already on `origin` per `git show-ref` / `git reflog`, contradicting prior "not pushed" notes; reported without altering history). |
| CADM-02 bookkeeping | `CADM-02-US-040` and `CADM-02-US-041` recorded as proven by CADM-03 evidence (`CampXSync_CADM-02_User_Stories.csv`, `US040_042_HELD.md`); `US-042` stays `HOLD (Release 2)`. |
| US-025 / US-026 | **tested** / CSV `Demo-verified` (`proof_pass/us025_us026/DEMO.md`) — Principal headed approve & reject + R04 `403` + R05 target SoD `409`. |
| US-037 | **tested** / CSV `Demo-verified` (`proof_pass/us037_us013/DEMO.md`) — Registrar headed revoke of R04 assignment refused (`403`), own-delegation revoke succeeded (`200 REVOKED`). |
| US-029 | **tested** / CSV `API-ready` (`proof_pass/us029/DEMO.md`) — near-simultaneous double-revoke & apply-vs-cancel races (`200` + `503` from `CADM03_STATUS_CONFLICT`; clean rollback, no half-applied state). |
| US-023 | **Partial** (`proof_pass/us023/DEMO.md`) — CADM-02 invite + CADM-03 request allowed (`auth_id=null`), but UI shows `Request applied (ACTIVE)` instead of `waits for account activation`. |
| US-028 | **Partial** (`PROOF_PASS_REPORT.md`) — cannot induce without code hook (`plat.cadm03_assign_role` shares DB tx with no savepoint or external IAM dependency). |
| US-030 | **Partial** (`proof_pass/us030/DEMO.md`) — `(a)–(c)` passed for `R10`, `(d)` failed right after sign-out & `/login` sign-in due to 5-min `ROLE_RESOLUTION_CACHE` / `IDENTITY_CACHE` TTLs. |
| US-013 | **Partial** (`proof_pass/us037_us013/DEMO.md`) — detail API returns 5 history rows; UI shows `"History timeline is not available in Release 1 read screens."` (carry-over). |
| US-009 | **Partial** (`proof_pass/us009/DEMO.md`, `SIDE_BY_SIDE.html`) — 8/8 Stitch vs live side-by-side images captured; owner sign-off pending. |
| CADM-03 CSV counts | **Demo-verified 33** / **API-ready 1** / **Screen-ready 0** / **Partial 8** / **HOLD 0** (total 42). |
| Missing `start_stack.ps1` | `STM-02` (`8094`), `STM-03` (`8095`), `STM-05` (`8097`), `ACD-01` (`8083`) recorded in `CARRY_OVER_REGISTER.md`. |

## Handoff — Cursor to Antigravity (02-12-2026)

**Document:** [`docs/HANDOFF_CURSOR_TO_ANTIGRAVITY.md`](../HANDOFF_CURSOR_TO_ANTIGRAVITY.md)  
Read-only inventory for the next agent: unpushed commits, pending approvals, stack facts, personas (no secrets), per-module counts, CADM-03 proof-pass gaps, working rules. **No push** until the owner says so.

## Owner decisions – CADM-03 Checkpoint 1 reply → S4 (02-12-2026)

**Authorized by:** owner Checkpoint 1 reply. DEV only; local commits; **not pushed**.

| Item | Result |
|---|---|
| Step 0 / CP1 | `STEP0_REPORT.md` / `CHECKPOINT1_REPORT.md` |
| B3 allowlist | **APPROVED** nine codes; SoD check **none dropped** (`B3_ALLOWLIST_SOD_CHECK.md`); DEV env + BUILD_DEFAULTS |
| Shared IAM | NEW `plat.cadm03_*` **APPLIED**; hash MATCH; rollback script present |
| Schema grants | `authenticated` USAGE/DML on `cadm03` (DEV) |
| Live cycle | `evidence/live/` request `b77c549b-…` ACTIVE→REVOKED; IAM soft-delete; `CADM03_*` in `audit.events` |
| S1–S4 demos | `evidence/s1`, `s2`, `s4`, `live` |
| Tests | Maven CADM-03 **24/24**; tsc 0 |
| US-008 | College audit UI shows events; IADM-08 `persistence=none` **gap** |
| US-034…038 | **HOLD B1** (issuer brackets ambiguous) |
| Counts | completed **28** / partially completed **9** / HOLD **5** |

## Owner decisions – CADM-02 Final Seven (D-02/D-04) (02-12-2026)

**Authorized by:** owner Final Seven closure prompt. DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| D-02 contract search | **NOT FOUND** — no invent / no interim promotion |
| D-04 R08 seed | **NOT EXECUTED** |
| Report | `docs/cadm/cadm-02/CADM-02_FINAL_SEVEN_STORY_CLOSURE_REPORT.md` |
| Escalation | `docs/cadm/cadm-02/final_seven/ACADEMIC_MODULES_CONTRACT_ESCALATION.md` |
| Seven stories | Remain **PARTIAL/BLOCKED** (US-009,015,018,019,031,035,037) |
| Counts | **31 COMPLETE / 7 PARTIAL / 3 HELD / 1 N/A** |
| Regression | Maven 69/69; tsc 0 |
| Next | Academic Modules delivers contract → integrate → D-04 → headed close |

## Owner decisions – CADM-02 Consolidated PARTIAL Closure (02-12-2026)

**Authorized by:** owner consolidated PARTIAL closure prompt. DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Report | `docs/cadm/cadm-02/CADM-02_CONSOLIDATED_PARTIAL_CLOSURE_REPORT.md` |
| Counts | **31 COMPLETE / 7 PARTIAL / 3 HELD / 1 N/A** |
| Promoted | US-010, US-023, US-024, US-026, US-036 → COMPLETE |
| Remaining PARTIAL | US-009,015,018,019,031,035,037 — Academic Modules / R08 BLOCKED |
| Stitch | `evidence/partial_closure/stitch/SIDE_BY_SIDE.html` |
| Regression | Maven 69/69; tsc 0 |
| Next | Owner review; Academic Modules contract → D-04 |

## Owner decisions – CADM-02 Closure Wave C FINAL (02-12-2026)

**Authorized by:** owner Wave C final completion & verification prompt. DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Final report | `docs/cadm/cadm-02/CADM-02_CLOSURE_WAVE_C_FINAL_REPORT.md` |
| Counts (recalculated CSV) | **26 COMPLETE / 12 PARTIAL / 3 HELD / 1 N/A** |
| D-02 / D-04 | Option A preserved; contract unavailable; R08 not seeded |
| US-026 | Last-admin + ceiling-on-target headed PASS; Stitch residual → PARTIAL |
| US-028 | O4 AC review → **COMPLETE** |
| US-032 | Synthetic assignment soft-end executed + restored → **COMPLETE** |
| US-023/024 | Session revoke NOT_SUPPORTED → PARTIAL |
| Regression | Maven 69/69; `tsc --noEmit` 0 |
| Next | Owner review; **do not start Wave D** without explicit instruction |

## Owner decisions – CADM-02 Closure Wave C interim (02-12-2026)

**Authorized by:** owner decision record + Wave C boundaries. DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Report | `docs/cadm/cadm-02/CADM-02_CLOSURE_WAVE_C_REPORT.md` |
| Counts | **25 COMPLETE / 14 PARTIAL / 3 HELD** (superseded by FINAL recalculation) |
| D-02 | Option A — Academic Modules required; contract unavailable; no R08 seed |
| C2 HOD UI/BFF | Distinct `hod` bucket + BFF view allow — ready; seed blocked |
| US-026 last-admin | Headed PASS; fixture restored |
| US-028 | O4 manual recovery documented |
| US-032 | Assignment-end feasible; live not executed |
| US-023/024 | Session revoke OPEN |
| Next | Final Wave C verification pass |

## Owner decisions – CADM-02 Closure Wave B (02-12-2026)

**Authorized by:** owner implementation prompt (Closure Wave B). DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Report | `docs/cadm/cadm-02/CADM-02_CLOSURE_WAVE_B_REPORT.md` |
| Counts | **25 COMPLETE / 14 PARTIAL / 3 HELD** (no COMPLETE promotions) |
| D-02 Academic Modules | **CONTRACT NOT FOUND** — `wave_b/ACADEMIC_MODULES_DEPARTMENT_SCOPE_FINDINGS.md` |
| R08 seed | **STOPPED** |
| Auth session revoke | **NOT_SUPPORTED** — `wave_b/AUTH_SESSION_REVOCATION_FINDINGS.md` |
| US-026 | Peer/other-college/ceiling/self headed PASS; last-admin unit-only |
| US-028 | Reconciliation **OWNER-OPEN** |
| US-032 | Runbook only; live revoke **UNEXECUTED** |
| Next | Owner decisions → Wave C |

## Owner decisions – CADM-02 Closure Wave A (01-12-2026)

**Authorized by:** owner implementation prompt (Closure Wave A). DEV only; **no commit**; **not pushed**.

| Item | Result |
|---|---|
| Report | `docs/cadm/cadm-02/CADM-02_CLOSURE_WAVE_A_REPORT.md` |
| Counts | **25 COMPLETE / 14 PARTIAL / 3 HELD** (baseline 14/25/3 preserved in gap analysis) |
| R05 | Distinct `principal` bucket; headed 6/6 |
| Stitch S01–S08 | Runtime comparison index 8/8 |
| Auth lifecycle | `ban_duration` deactivate/reactivate; session revoke NOT_SUPPORTED |
| R08 / Academic Modules | **NOT FOUND** / not seeded |
| US-032 live revoke | **STOPPED** — owner decision |
| Next | Owner review; Wave B |

## Owner decisions – CADM-02 User Management kickoff (01-12-2026)

**Authorized by:** owner (CADM-02 complete implementation execution). DEV only; local commits; **not pushed**.

| Item | Result |
|---|---|
| Branch | `feature/java-backend-integration` (no switch) |
| US-001 Step 0 | **Report delivered** — `docs/cadm/cadm-02/STEP0_REPORT.md` |
| US-002 | **Report delivered** — `docs/cadm/cadm-02/evidence/design/STITCH_INVENTORY.md` |
| US-003 / US-004 | **Design pack delivered** — Stitch project `7813714091171467349`; `docs/design/stitch/cadm-02/` |
| US-005 | **Design pack delivered** — `US005_GUARDRAIL_CHECK.md` (+ Panel 14 fixes) |
| US-006 | **partially completed** — `/college/users*` shell + BFF; design-match screenshots deferred |
| Proposed service | `cadm-02-user-management-service` port **8108** prefix `/api/v1/cadm/02` |
| Auth gaps | Resend / deactivate / reactivate / session revoke **NOT SUPPORTED** in verified adapters |
| CADM-03 | **NOT FOUND** — R2 US-040…042 remain Held |
| Personas | R08 HOD login **missing**; R05 email mismatch risk noted in Step 0 |
| US-007 | **API-ready** — service `:8108` `/api/v1/cadm/02`; HMAC refuse test PASS |
| US-008 | **API-ready** — `CollegeScopeGuard`; forged college + R03 refused |
| US-009 | **partially completed** — DEV DDL applied (`cadm02_foundation_keys`); hashes unchanged; R04/R05/R31/R03/R28 probes PASS; **R08 NOT VERIFIED** (no HOD assignment) |
| US-010 | **partially completed** — `iam.user_profiles` reuse; `row_version`; credential-column scan empty; cross-college RLS probe `updated=0`; FORCE shared-table report-only; category OWNER-OPEN |
| US-011 | **API-ready** — `HandoverGate` on `plat.college_cadm_handovers.status=COMPLETED`; completed/missing SQL proof |
| US-012 | **API-ready** — durable intent/outcome via `audit.log_event`; tests PASS; Auth via AdapterBackedAuthGate (US-014) |
| US-013 | **API-ready** — idempotency store + version conflict API/tests PASS; **visual demo NOT COMPLETE** (UI shell only) |
| US-014 | **API-ready** — `Cadm02SupabaseAuthAdapter`; capture-by-default; honest capabilities; unsupported lifecycle ops; credential log-scan PASS |
| US-015 | **partially completed** — S01 overview + headed 8/8 (R04/R31/R03); R05/R08 NOT VERIFIED; Stitch side-by-side deferred |
| US-016 | **partially completed** — S02 staff/faculty list + headed 5/5 (R04/R31); R05 NOT VERIFIED; Stitch side-by-side deferred |
| US-017 | **partially completed** — S03 account/directory/roles detail + headed 4/4 R04; R05 NOT VERIFIED; Stitch side-by-side deferred |
| US-018 | **partially completed** — read-only UI + write 403/blocked; headed 6/6 (R31/R03/R28); R05/R08 NOT VERIFIED |
| US-019 | **partially completed** — HOD dept filter + contact mask; Academic Modules NOT FOUND; R08 headed NOT VERIFIED |
| US-020 | **partially completed** — S04 invite (US-012 order, capture Auth); headed 5/5; Stitch side-by-side deferred |
| US-021 | **partially completed** — neutral duplicate-email refusal; headed 6/6; Stitch side-by-side deferred |
| US-022 | **partially completed** — display edit + audit sequence; headed 6/6; Stitch side-by-side deferred |
| US-023 | **partially completed** — deactivate honest NOT_SUPPORTED + guardrails; headed 4/4 |
| US-024 | **partially completed** — reactivate same rails / Auth NOT_SUPPORTED; headed 3/3 |
| US-025 | **Not applicable** — Auth resend NOT_SUPPORTED; no UI control; headed 2/2 |
| US-026 | **partially completed** — AccountActionGuardrails + headed self-block; Stitch deferred |
| US-027 | **partially completed** — S07 result panel outcomes; headed 4/4 |
| US-028 | **partially completed** — invite-audit fault switch; headed 3/3 |
| US-029 | **partially completed** — version conflict UI; headed 4/4 |
| US-030 | **partially completed** — S08 shared-audit history; R31 refused; headed 7/7 |
| US-031 | **partially completed** — Panel 8 DEV fault switch; headed 15/15; Stitch side-by-side deferred; R08 limited pending |
| US-032 | **partially completed** — authority revoked mid-session; headed 7/7; Stitch deferred |
| US-033 | **partially completed** — safe errors envelope; headed 6/6; Stitch deferred |
| US-034 | **partially completed** — S06 unavailable + no role-grant path; headed 5/5; Stitch deferred |
| US-035 | **partially completed** — persona matrix + headed 9/9; R05/R08 NOT VERIFIED |
| US-036 | **partially completed** — DEMO domain reuse + dry-run cleanup script |
| US-037 | **partially completed** — headed checklist maps prior demos; mega-film deferred |
| US-038 | **Report delivered** — legacy reconciliation proposal only |
| US-039 | **Report delivered** — `docs/cadm/cadm-02/CLOSE_OUT_REPORT.md` |
| US-040…042 | **Held (Release 2)** — CADM-03 NOT FOUND |
| Next | Owner review of CADM-02 close-out; R08/R05/Stitch carry-over; do not push |

## Owner decisions – CHANGES CADM-01 (01-12-2026)

**Authorized by:** owner `CHANGES CADM-01`. DEV only; local commits; **not pushed**.

| Item | Result |
|---|---|
| 1 Elevate / policy | Java-only `RESET ROLE`; policy hash unchanged `6cf720ce…`; live proof 9/9 |
| 2 Effective config | Additive `cfg.effective.college.view`; CADM compose fallback **removed**; US-007 **Partial** |
| 3 FORCE RLS | Report only — `FORCE_RLS_CORE_COLLEGES_REPORT.md`; recommend do not FORCE yet |
| 4 IADM close-out | CADM editable-after-grant linked to `DEMO_S2.md`; renew film + Stitch remain open |
| Headed re-run | `DEMO_S2.md` **15/15 PASS** |

## Owner decisions – CADM-01 S2 save pack (US-006/007/018–033, 029, 035) (30-11-2026)

**Authorized by:** owner (Continue CADM-01 … Parts 1–3). DEV only; local commits; **not pushed**.

| Item | Status |
|---|---|
| S06 Stitch | 5 outcomes under `docs/design/stitch/cadm-01/s06_*` |
| Live IADM adapter | `HttpIadm02DelegationLookup` (six outcomes; fail closed) |
| Profile writes | website/email/phone; DEFAULT validators; version + audit fault switch |
| Headed S2 | **15/15 PASS** — `docs/cadm/cadm-01/evidence/DEMO_S2.md` |
| US-020 | **DEFERRED** |
| FORCE RLS `core.colleges` | still **false** (no DDL); cross-college write refused at app + prior DB proof |
| Close-out | `docs/cadm/cadm-01/CLOSE_OUT_REPORT.md` |
| Next | Await `APPROVED CADM-01` / `APPROVED CADM-01 COMMIT`; push **not** authorized |

## Owner decisions – IADM-02 college-setting delegation (US-033–048) (30-11-2026)

**Authorized by:** owner (implement addendum). **Approval:** `APPROVED IADM-02-DELEGATION` (2026-11-30). DEV only; Stitch skipped; **not pushed**.

| Item | Status |
|---|---|
| Catalogue | OWNER-APPROVED website/email/phone |
| US-042 renew | **partially completed** (filmed `05a_r01_renew.png` + webm; not Demo-verified) |
| Identity / cross-institute | REVIEW_PROOF **13/13** — token institute; body/query spoof ignored; R03 grant/revoke/list/effective denied for DEMO |
| Locked keys at API | 403 `IADM02_DELEGATION_LOCKED` for security/IAM/billing.* probes |
| CADM consumer | Live adapter bound; IADM lookup elevate after verified headers |
| Unit / headed | IADM-02 **20/20**; headed **8/8** |
| Close-out | `docs/iadm/iadm-02/DELEGATION_CLOSE_OUT.md` |
| Next | CADM-01 S2 close-out under review; push **not** authorized |

## Owner decisions – CADM-01 R05 Principal demo user (30-11-2026)

**Authorized by:** owner (`create demo R05 user and proceed`). DEV only; local commit; no push.  
**Approval:** owner `APPROVED CADM-01 COMMIT` (2026-11-30) — tip commit **`f4b8b86`**; **not pushed**.

| Item | Status |
|---|---|
| Auth user | Created `principal.campx@gmail.com` → id `c05a0000-…0005` (existing PRINCIPAL profile/assignment) |
| Credentials | `PRINCIPAL_EMAIL` / `PRINCIPAL_PW` in `.env.audit` (not printed) |
| Middleware | Principal may open `/college/profile` only |
| Headed R05 | **16/16 PASS** — `docs/cadm/cadm-01/evidence/DEMO.md` |
| S2 / S06 | Still **HOLD** / **NO DESIGN FOUND** |
| Commit | **`f4b8b86`** local on `feature/java-backend-integration` |
| Next | Await next-module authorization; push **not** authorized |

## Owner decisions – IADM-03 restore Legacy V1.4 endpoints (28-11-2026)

**Authorized by:** owner (RESTORE THE LEGACY V1.4 ENDPOINTS; DEV only; local commit; no push).

| Item | Status |
|---|---|
| Removal / restore | Removed in `2c348a4`; restored in `969fc14`; this commit = API hash proof + demos + doc/CSV |
| Isolation | V2 never calls legacy; legacy never writes `iadm03.*`; D-03 remains owner-open |
| API hash proof | `docs/iadm/iadm-03/evidence/v2/v14_api_hash_proof.json` — V2 decisions hashes equal; 20 `iam.*` labeled legacy |
| Headed demos | `iadm03_prestep_p_headed.mjs`, `iadm03_s2_headed.mjs`, `iadm03_s3b_headed.mjs` — **PASS** |
| Unrelated note | `appoint-r03` probe → `503 IADM03_AUTH_ADMIN_UNAVAILABLE` (route restored; Auth Admin precondition) |
| Commit | **`086f3c8`** local on `feature/java-backend-integration` (owner `APPROVED IADM-03 COMMIT`, 2026-11-28) — restore body earlier in `969fc14` |
| Next | IADM-03 V1.4 restore close-out complete; **not pushed** (owner did not authorize push); await next-module authorization |

## Owner decisions – IADM-03 V2.0 Platform Identity & Access Governance (27-11-2026)

**Authorized by:** owner kickoff (IMPLEMENT, DEV only).  
**Spec:** `docs/user-stories/IADM-03-user-stories.csv` (25 rows, S0–S4) + Blueprint V1.1.

| Item | Status |
|---|---|
| Step 0 US-016 inventory | **completed** — `docs/iadm/iadm-03/IAM_INVENTORY.md` |
| S0–S4 US-017…025 / US-001…015 | **completed / Demo-verified / Partial per row** — `docs/iadm/iadm-03/IADM-03_FINAL_REPORT.md` |
| Service / port / schema | `iadm-03-identity-access-service` **:8101** `/api/v1/iadm/03` · schema `iadm03` (6 tables, `FORCE RLS`) |
| Migration on DEV | `20261127010000_iadm03_v2_keys_and_schema.sql` (+12 `iadm03.*` additive keys; 663/2223 existing unchanged) |
| Tests & typecheck | **45/45 JUnit PASS** (`Iadm03V2S0S1Test`, `Iadm03V2FailureAndIsolationTest`, +8 owner suites); `tsc --noEmit` **0 errors** |
| Next | Superseded by 28-11 restore verification — still **do not push** without owner |
| DB writes | DEV only (`azulbaxszsqxymqmlwfe`) |

## Owner decisions – IADM-08 Audit, Health & Operations Oversight (26-11-2026)

**Authorized by:** owner kickoff (IMPLEMENT, DEV only).  
**Spec:** working `docs/user-stories/IADM-08-user-stories.csv` (reconstructed — owner path missing at preflight) + Blueprint V1.2.

| Item | Status |
|---|---|
| US-001 preflight | **completed** — `docs/iadm/iadm-08/US001_PREFLIGHT_REPORT.md` |
| S0–S4 US-016…023 / US-002…015 | **Demo-verified / API-ready per row** — report `docs/iadm/IADM-08_S4_Report.md` |
| Headed film US-023 | **10/10 PASS** — `docs/iadm/iadm-08/evidence/us023/` |
| Service / port | `iadm-08-audit-health-ops-service` **:8106** `/api/v1/iadm/08` |
| Persistence | **None** (no IADM-08 schema/tables) |
| Migration on DEV | `iadm08_foundation_keys` (keys only) |
| Limits | DEMO ONLY **31 days** / **50 rows** |
| Next | **STOP** — await `APPROVED IADM-08` / `APPROVED IADM-08 COMMIT`; **do not push** |
| DB writes | DEV only (`azulbaxszsqxymqmlwfe`) |

## Owner decisions – IADM-07 Security & Compliance Governance (28-11-2026 proof)

**Authorized by:** owner **PROVE THE FIXES** (DEV only, same IADM-07 boundaries).  
**Spec:** `docs/user-stories/IADM-07-user-stories.csv` + blueprint V1.1.

| Item | Status |
|---|---|
| RLS migration on DEV | **applied** — `iadm07_rls_write_tenant_guard` + rollback kept; evidence `RLS_WRITE_TENANT_GUARD.md` |
| Fixes a–h | **proven** — `API_PROOF.md` **24/24** + unit **31/31** + `tsc` 0 |
| Headed film US-032 | **25/25 PASS** — tabs + 5 faults + all personas — `docs/iadm/iadm-07/evidence/us032/` |
| Report / CSV | `docs/iadm/IADM-07_S4_Report.md`; CSV 30 `completed` · 2 `partially completed` (US-009, US-013) |
| Service / port | `iadm-07-security-compliance-service` **:8105** `/api/v1/iadm/07` |
| Commit / push | **`3e92222`** pushed to `origin/feature/java-backend-integration` (owner `APPROVED IADM-07 COMMIT & push`, 2026-11-28) |
| Next | IADM-07 proof close-out complete; await next-module authorization |
| DB writes | DEV only (`azulbaxszsqxymqmlwfe`) |
| Honest partial | US-009 no live enforcing-service contract; US-013 ownership verification documented |

## Owner decisions – IADM-06 Platform Analytics & Usage Insights (25-11-2026)

**Authorized by:** owner kickoff + finish/verify prompt (IMPLEMENT, DEV only).  
**Spec:** `docs/user-stories/IADM-06-user-stories.csv` + blueprint V1.2 at `D:\CampXSync\Documentation\Platform_InstituteAdmin\MicroServices\`.

| Item | Status |
|---|---|
| US-016 preflight | **completed** — `docs/iadm/iadm-06/US016_PREFLIGHT_REPORT.md` |
| S0–S4 US-017…028 / US-001…015 | **Demo-verified / API-ready per row** — report `docs/iadm/IADM-06_S4_Report.md` |
| Headed film US-028 | **20/20 PASS** — `docs/iadm/iadm-06/evidence/us028/DEMO.md` |
| Failure suite US-027 | **18/18 unit PASS** + headed faults — `docs/iadm/iadm-06/evidence/us027/` |
| DEMO policy lifecycle | **DEMO-ANALYTICS-HANDLING v2** via IADM-05 (R02≠R01); EXPORT gate uses RETENTION+ANALYTICS (F-02) |
| Additive IADM-01/04 | Confirmed aggregates-only; owner suites still PASS |
| Service / port | `iadm-06-platform-analytics-service` **:8104** `/api/v1/iadm/06` |
| Next | **STOP** — await `APPROVED IADM-06` / `APPROVED IADM-06 COMMIT`; **do not push** |
| DB writes | DEV only (`azulbaxszsqxymqmlwfe`) |
| Honest partial | US-021 view outcome via shared audit only (no IADM-05 request_id) — F-01 |

## Owner decisions – IADM-05 Data Governance & Privacy (25-11-2026)

**Authorized by:** owner kickoff (IMPLEMENT, DEV only).  
**Spec:** `docs/user-stories/IADM-05-user-stories.csv` + blueprint V1.2 at `D:\CampXSync\Documentation\Platform_InstituteAdmin\MicroServices\`.

| Item | Status |
|---|---|
| US-021 preflight | **completed** — `docs/iadm/iadm-05/US021_PREFLIGHT_REPORT.md` |
| S0 US-022…025 | **committed** `d3c2e74` — service `:8103`, `iadm05.*` keys, `gov` FORCE RLS, shared audit |
| S1 US-026/001–004/018/013/030 | **committed** `854d8f1` — lifecycle + DEMO seed + desks |
| S2–S3 US-027…029/005/006/017/014/007/008/020/009/016/019/015 | **committed** `2b566df` — queues, simulator, privacy gate, seeds |
| S4 US-010…012 / US-031 / US-032 | **`APPROVED S4 COMMIT`** `6d31085` — headed **21/21 PASS**; smoke 10/10; report `docs/iadm/IADM-05_S4_Report.md`; evidence `docs/iadm/iadm-05/evidence/us032/` |
| Service / port | `iadm-05-data-governance-service` **:8103** `/api/v1/iadm/05` |
| Migrations on DEV | `iadm05_foundation_keys`, `iadm05_gov_schema`, `iadm05_s1_demo_seed`, `iadm05_s2_demo_requests`, `iadm05_s3_erasure_sharing_seed` |
| Next | Module close / owner push authorization; **do not push** unless owner says |
| DB writes | DEV only (`azulbaxszsqxymqmlwfe`) |

## Owner decisions – IADM-04 Subscription, Billing & Entitlements (25-11-2026)

**Authorized by:** Niranjan V.G. (S0 accepted; Pre-step P; S1 with additions A–D; DEV only).  
**Spec:** `docs/user-stories/IADM-04_User_Stories.csv` + blueprint V1.3.

| Item | Status |
|---|---|
| S0 US-001…004 inspection | **completed** — `docs/iadm/IADM-04_S0_Inspection_Report.md` |
| Pre-step P (IADM-03 US-033 + US-018) | **committed** `b4c7798` |
| S1 US-005…016 | **`APPROVED S1 COMMIT`** `74ef789` — `IADM-04_S1_Report.md` |
| S2 US-017…025 | **`APPROVED S2 COMMIT`** `6b9ae23` — `IADM-04_S2_Report.md`; headed PASS |
| S3 US-026…030 | **`APPROVED S3 COMMIT`** `e86e925` — `IADM-04_S3_Report.md`; headed PASS |
| S4 US-031…040 | **`APPROVED S4 COMMIT`** `81c0715` — `IADM-04_S4_Report.md`; headed PASS |
| S5 close-out | **`APPROVED S5 COMMIT` (local)** — `IADM-04_S5_Report.md`; US-038/040 completed; headed 27/27 PASS |
| Evidence 4a | **Closed** — R03 DEMO persona + headed PENDING/NONE/TRIAL film **12/12 PASS**; local commit separate; **not pushed** |
| Service / port | `iadm-04-billing-entitlements-service` **:8102** `/api/v1/iadm/04` |
| Migrations on DEV | … + `iadm04_s5_force_rls_notices` + `iadm04_s5_r03_demo_persona` |
| Headed evidence S5 | `docs/iadm/iadm-04/evidence/s5/` — PASS (outage a/b/c + cutover + 4a gate film) |
| Monolith billing | **410 cutover executed** (`IADM04_CUTOVER_GONE`); `plat.*` kept |
| Next | **Stop** — await owner push authorization; do not push |
| DB writes | DEV only (`azulbaxszsqxymqmlwfe`) |

## Owner decisions – IADM-03 Platform Identity & Access Governance (24-11-2026)

**Authorized by:** Niranjan V.G. (S0–S4 **APPROVED … COMMIT**; US-040 **APPROVED US040 COMMIT** 2026-11-24; DEV).  
**Spec:** `docs/user-stories/CampXSync_IADM-03_User_Stories.csv` + blueprint `CampXSync_IADM-03_Detailed_Blueprint_V1_4.md`.

| Item | Status |
|---|---|
| S0 US-001 read-only verification | **completed** — `docs/iadm/iadm-03/S0_VERIFICATION_REPORT.md` |
| S0 Decision Pack | **Owner APPROVED** — `S0_DECISION_PACK.md` |
| S0 build US-002…007 | **completed** |
| S1 US-008…014 | **`APPROVED S1 COMMIT`** — `S1_BUILD_REPORT.md`; headed R01+R03 PASS |
| S2 US-015…022 grants | **`APPROVED S2 COMMIT`** `475480c` — `S2_BUILD_REPORT.md`; headed PASS |
| S3 US-023…029 | **`APPROVED S3 COMMIT`** `a95f224` — `S3_BUILD_REPORT.md` |
| S3b US-030/031 | **`APPROVED S3b COMMIT`** `453495f` — `S3B_BUILD_REPORT.md` |
| S4 US-032/034/035 | **`APPROVED S4 COMMIT`** `c1ead52` — `S4_BUILD_REPORT.md` |
| US-040 close-out | **`APPROVED US040 COMMIT`** — `US040_CLOSEOUT_REPORT.md`; hard checks PASS; RBAC badge **NOT CLAIMED**; CSV **partially completed** |
| Migrations on DEV | … + `20261124130000` + `20261124140000` |
| 56-cell matrix | **PASS** (IADM-02 cfg + IADM-03 iam sample) |
| Open hardening | Owner-approved platform RLS on `iam.user_profiles` (interim pool-role documented); US-033 D3 |
| After US-040 | Owner decides module close vs clear blocked/parked items |
| DB writes | DEV only (`azulbaxszsqxymqmlwfe`) |

## Owner decisions – IADM-02 Platform Configuration & Policy (23-11-2026)

**Authorized by:** Niranjan V.G. (S0–S4 approved; cutover authorized; close-out authorized 2026-11-24; DEV).  
**Spec:** `docs/user-stories/CampXSync_IADM-02_User_Stories.csv` (**closed**) + blueprint `D:\CampXSync\Documentation\Platform_InstituteAdmin\MicroServices\CampXSync_IADM-02_Detailed_Blueprint_V2.1.md` (document says V1.0).

| Item | Status |
|---|---|
| S0 US-001 read-only verification | **Demo-verified** — `docs/iadm/iadm-02/S0_VERIFICATION_REPORT.md` |
| S0 Decision Pack (D1, D3, D6, D7, D9, D10) | **Owner APPROVED** |
| S0 build US-002…007 | **API-ready / Demo-verified** (per story) |
| S1 US-008…015 | **`APPROVED S1 COMMIT`** |
| S2 US-016…020 | **`APPROVED S2`** |
| S3 US-021…026 | **`APPROVED S3 COMMIT`** (`a66eed2`) |
| Cutover | **executed** — `docs/iadm/iadm-02/CUTOVER_PLAN.md` |
| S4 US-027…032 | **`APPROVED S4`** + **close-out** — US-024/028/032 now **Demo-verified** |
| Close-out | **done** — `docs/iadm/iadm-02/CLOSEOUT_REPORT.md` |
| After close-out | **Stop** — no IADM-03…08 / CADM without new authorization |
| Gate holds | US-031 PARKED; `FINDING-IADM02-WRITE-01` mitigated for platform path |
| Consumer → IADM-03 | `iam.delegation.max_validity_days` = **90** (exposed) |
| DB writes this step | DEV only (`azulbaxszsqxymqmlwfe`) |

## Owner decisions – IADM-01 rework start (22-11-2026)

**Authorized by:** Niranjan V.G. (approval recorded 2026-11-22 for IADM-01 slices S0–S4 DEV only; nothing beyond).  
**Spec:** `docs/user-stories/IADM-01_User_Stories.csv` + Phase 0 report `docs/iadm/IADM01_PHASE0_REPORT.md`.

| Item | Status |
|---|---|
| Phase 0 (TECH-001) | **completed** |
| Migrations | **applied on DEV** — `20261122010000`…`20261122010800` (+ rollbacks in repo) |
| IADM-01 module `:8099` | **running** — R03 + R04 onboarding, colleges, INTERIM handover |
| Unit tests | `TenantLifecycleRbacTest` **PASS**; `tsc --noEmit` **0** |
| S1 journey | **APPROVED S1** — register → invite fail → retry → ACTIVE |
| S2 journey | **completed** — college create → R04 fail+retry → handover ACTIVE; see `docs/iadm/SLICE_S2_REPORT.md` |
| S3 journey | **completed** — request/decide/suspend/reactivate/archive/export deferred; see `docs/iadm/SLICE_S3_REPORT.md` |
| S4 journey | **`APPROVED S4`** (2026-11-22) — history trail + mutation deny; see `docs/iadm/SLICE_S4_REPORT.md` |
| Demo evidence | `docs/iadm/SLICE_S1_DEMO_REPORT.md` … `SLICE_S4_REPORT.md` |
| After S4 | **Stop** — no IADM-02…08 / CADM without new authorization; local post-S4 invite/conflict fixes uncommitted |

## Owner decisions – IADM full rollback (22-11-2026)

**Authorized by:** Niranjan V.G. (approval recorded 2026-11-21 for this rollback only).  
**Evidence:** `docs/iadm/ROLLBACK_REPORT.md`, `docs/iadm/rollback/`.

| Item | Status |
|---|---|
| Code rollback | **completed** — commit `fac65de` (path-by-path restore to `0353f6e` = RBAC Phase 4); IADM commits remain on `backup-iadm-before-rollback` |
| Security keep K2 | **completed** — commit `ec6057c` (context-leak fixes) |
| Keep K1 / K5 / K6 | **completed** — `assign_institution_admin` auth.uid(); jwt-verifier base64; analytics DISTINCT count |
| DEV DB rollback | **completed** — reverse rollbacks `000200`…`120000`; **skipped** `000100` (K1) |
| Docs | **retained** — `docs/iadm/`, user-stories rework DRAFT, audits, RBAC matrix |
| Next IADM attempt | Follow `IADM_Rework_Desks_Journeys_and_Stories_v2_DRAFT.md` when re-authorized; **do not start IADM/CADM now** |
| CADM | **parked** |

Prior IADM Wave A–F / UI-1 / Slice 1 owner-decision tables are historical only; implementation was removed 2026-11-22.

## Owner decisions – Admin RBAC / IADM-CADM (20-11-2026 / 21-11-2026)

**Approved by:** Niranjan V.G. (product owner, 2026-11-20/21). Baseline: `CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md`.
**Implementation Status:**
- **Phase 0 (Verify):** Key family mapping (`adm01`–`adm09`), RLS vs Java controller boundaries, Gateway identity normalization analysis, permission recount (Report: `docs/audits/rbac-implementation/PHASE0_REPORT.md`).
- **Phase 1 (Database Foundation):** Swapped catalogue IDs fixed (R32/R33); role templates R34–R39 created across all 49 tenants; Auditor stripped of write keys (36 read-only retained); Tenant Admin collapsed into R03; wildcard `*` permissions removed (Report: `docs/audits/rbac-implementation/PHASE1_REPORT.md`).
- **Phase 2 (Narrow R04 and R03):** "Add before remove" coverage completed for R05, R07, R31, R15, R17; R04 narrowed from 180 to 135 permissions (domain write/manage and D-RBAC-M12 sensitive finance/HR keys removed); R03 narrowed from 184 to 54 permissions (domain service keys removed); direct student/parent grant rules deleted per STM-07; Principal and Dean DEV personas seeded (Report: `docs/audits/rbac-implementation/PHASE2_REPORT.md`).
- **Phase 3 (Code Alignment):** Controllers updated for permission keys (`adm01.manage` in IADM-01, `adm04.manage`/`acd07.approve` in CADM); `TENANT_ADMIN` removed from API Gateway and Frontend; `plat.assign_institution_admin(...)` deployed; `iam.api_clients` 90-day expiry enforced in DB constraint and Java repository; all 4 test suites pass (Report: `docs/audits/rbac-implementation/PHASE3_REPORT.md`).
- **Phase 4 (Verify & Patch):** Student/parent role assignment verified and R03/R38 grant rules restored via migration `20261120000400_rbac_phase4_verification_and_patch.sql`; privilege escalation live tested and confirmed blocked; IADM-04 billing endpoints secured with `adm01.manage` and `BillingRbacSecurityHttpTest` added; controller allow-lists updated for Principal, Dean, HOD in batch, attendance, calendar, course, and resource services; dev admin users de-conflated and 56-cell persona matrix 100% verified; all test suites clean (Report: `docs/audits/rbac-implementation/PHASE4_REPORT.md`).

| ID | Decision |
|---|---|
| **IADM-D7** | Tenant Admin narrowed to Institution Admin (R03); no `*` wildcard escape hatch. Applied to DEV. |
| **IADM-D2 / D3** | Institute Super Admin = R03; narrow R03 to IADM boundary. Applied to DEV. |
| **CADM-D3** | Narrow College Admin (R04) to CADM boundary. Applied to DEV. |
| **CADM-D1** | Timetable = CADM-09 existing `:8087` service; rebuild PostgreSQL persistence; no duplicate service. |

**Docs:** `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v2.md`, `CampXSync_Admin_RBAC_Redesign_Draft_v1.md`. Coverage map + seed changes still Pending (matrix §18).

## Owner decisions – STM-07 / STM-10 closing run (18-11-2026)

**Approved by:** Niranjan (product owner). Final; do not re-ask.

| ID | Decision |
|---|---|
| **D13** | The delegated Registrar (R31) reaches the staff screen for link status and eligibility through a Java service path that first checks the delegation (key STM-07.ACCOUNT.A) and then returns only the minimum data for the one student (link status, eligibility result), with no change to any database access rule and no general student read. |
| **D11** | Student portal reads only through existing APIs and existing database rules. No rule is relaxed for any role. |

## Owner decisions – STM-10 batch 5 (17-11-2026)

**Approved by:** Niranjan (product owner). Final; do not re-ask.

| ID | Decision |
|---|---|
| **D1** | IAM operator = Super Admin (R01), System Admin (R02), Institution Admin (R03). |
| **D7** | Portal preferences tables approved: create them in the existing student-service schema, following the same pattern as the login-link tables from Save portal preferences / login-link enabler (STM-07-EN-001) (college column, FORCE RLS on every table, a student can read and write only their own row), in Supabase project `azulbaxszsqxymqmlwfe` only, with a DDL script and evidence under `docs/reports/`. No other tables. |
| **D9** | Platform Admin (R01) cannot use the staff screens (they are for roles tied to one college: Institution Admin R03 and the delegated Registrar R31). No college selector is to be built. |
| **D10** | Student portal announcements (Configure portal settings and publish announcements, STM-10-US-023): publishers per the matrix are College Admin and Communication Manager (not the Registrar). It is **BLOCKED** because the communication service does not exist; it joins Academic history (STM-08) and Student service requests (STM-09) as a new-service item awaiting owner approval. Build nothing for it. |

## Owner decisions – STM-07 batch 2 (16-11-2026)

**Approved by:** Niranjan (product owner). Final; do not re-ask.

| ID | Decision |
|---|---|
| **STM-07-B2-D1** | "IAM operator" for STM-07 = roles **R01, R02, R03**. Update student-service role check to include **R01**. |
| **STM-07-B2-D2** | Provisioning mapping: student role **R25** applies while the student is linked and **ACTIVE**. Access is revoked on **SUSPENDED**, **DETAINED** and **WITHDRAWN**. **GRADUATED** and **ALUMNI** are **NOT** revoked automatically. Closes matrix item "student-status-to-IAM-role mapping and suspension/deprovisioning triggers". |
| **STM-07-B2-D3** | US-008/009 **UNBLOCKED**. Add a role assign/revoke endpoint inside the **existing IAM service** (institute-admin-service owns `iam.*`; identity-service remains scaffold-only), limited to role **R25**, tenant-scoped, audited, no self-assignment, only for a student linked and **ACTIVE**. student-service calls via port/adapter; **never** writes `iam` schema directly (Path B banned). Explicit exception to same-service selection: US-008/009 may span IAM + student-service. STOP if no IAM code under `services/` or if a new table/schema beyond existing role-assignment tables is required. |

## Owner decisions – STM-07 batch 3 (17-11-2026)

**Approved by:** Niranjan (product owner). Final; do not re-ask.

| ID | Decision |
|---|---|
| **STM-07-B3-D3** | Role assign/revoke endpoint hosted in **institute-admin**: **approved**. |
| **STM-07-B3-D4** | Linking requires the student's identity to be **VERIFIED**. |
| **STM-07-B3-D5** | Staff view of link status (STM-07-US-003) and See past login requests (STM-07-US-006): minimal read-only staff screen in existing frontend patterns; visible to **R01–R03** and to a **Registrar (R31)** delegated through **STM-07.ACCOUNT.A**. |
| **STM-07-B3-D6** | Audit who changed accounts and roles (STM-07-US-012): read-only, tenant-scoped list of account link/unlink and R25 assign/revoke events from **existing** audit logs, for **R01–R03**; **no new audit store**. |

## Scoreboard (session)

| Lane | Status |
|---|---|
| R31-SoD (1e) | **tested** (`dfc6788`) |
| STM-CROSS-EN-010 | **completed** — Gateway Bearer E2E harness 32/32 pass |
| Cross-tenant pen | **completed** — 34/34 pass |
| Final Playwright demos | **completed** — 7/7 pass (`FINAL_DEMO_RUN_REPORT.json`) |
| RBAC FLAG-004/005 | **completed** (D8/D9); FLAG-002/003/007 open |
| STM-07-EN-001 | **completed** — `stu.student_iam_links` + provisioning requests |
| STM-07-US-001 | **completed** — `VERIFICATION_NOT_VERIFIED` gate (`912a6f9`) |
| STM-07-US-002 | **completed** — provisioning eligibility API |
| STM-07-US-003 | **completed** — staff link-status desk + B3-D5 auth (R01–R03 / R31+ACCOUNT.A) |
| STM-07-US-004 | **completed** — eligibility-gated provisioning request |
| STM-07-US-005 | **completed** — retry FAILED provisioning (desk + Path C / IAM operator) |
| STM-07-US-006 | **completed** — past login / provisioning request history (B3-D5) |
| STM-07-US-012 | **completed** — account/role audit list from existing logs (B3-D6, R01–R03) |
| STM-07-US-010 | **completed** — lifecycle revoke of IAM link |
| STM-07-US-013 | **completed** — student link-status portal strip |
| STM-07-US-008 | **completed** — assign R25 via IAM (`2675dea`) |
| STM-07-US-009 | **completed** — revoke R25 via IAM (`2675dea`) |
| STM-07-EN-002 | **completed** — existing IAM integration guards (`57dc0ff`) |
| STM-07-EN-004 | **completed** — idempotent provisioning + FAILED retry (`bf8cf6d`) |
| STM-07-EN-005 | **partially completed** — student/portal/lifecycle notify wired; admission auto-provision + event bus uncovered |
| STM-07-EN-006 | **completed** — go-live readiness checklist + security readiness tests (gaps listed, not claimed done) |
| STM-08 / STM-09 | **BLOCKED** — new service gate (design notes created) |
| IAM live delegation adapter | **partially completed** — Path C smoke **17/17 PASS**; frontend 1c Registrar mapping DONE |
| STM-06-EN-002 | **completed** — live Storage + orphan cleanup (12/12) |
| STM-06-EN-003 | **partially completed** — controlled scanner DONE; live commercial AV gated |
| STM-CROSS-EN-007 | **yet to pickup** (Kafka hold) |
| STM-10-EN-001 | **completed** — `stu.student_portal_preferences` FORCE RLS (Dev); portal-preferences API |
| STM-10-US-012 | **completed** — durable widgets via portal BFF + StudentWidgetGate (`0d4e6a8`) |
| STM-10-US-013 | **completed** — shortcuts via portal prefs + StudentShortcutsStrip (`f8a7a22`) |
| STM-10-US-014 | **completed** — language/display via portal prefs + StudentDisplayEffects |
| STM-10-EN-002 | **completed** — BFF portal-dashboard aggregation (timeouts, cache, partial failure) (`414105f`) |
| STM-10-US-018 | **completed** — partial portal UX on one-service outage + plain retry (eff9749) |
| STM-10-US-004 | **completed** — student-owned `/my` timetable (membership from batch_students); demo may be empty in Dev (`93e9fba`) |
| Registrar student-row visibility (autonomy C) | **BLOCKED** — matrix silent on Registrar `V`; STM-07 staff actions require delegation; no RLS change (`c71cc71`) |
| STM-10-US-015 | **completed** — recent portal activities via aggregator (profile + lifecycle history) (`dfd628b`) |
| STM-10-US-021 | **completed** — guardian permitted linked views (service + BFF); demo no guardian test account (`58eeb5e`) |
| STM-10-EN-003 | **completed** — IAM/Gateway/tenant Channel-A + D9 portal access gates (`e987165`) |
| STM-07-EN-005 | **partially completed** — post-handover provisioning notify wired; Kafka fan-out still hard-stop |
| STM-10-US-020 | **completed** — secure logout (multi-tab, clear portal storage, replace) |
| STM-10-US-023 | **BLOCKED** — D10 communication service missing (with STM-08/09 new-service gate) |

## Evidence highlights

- US-012: `docs/demos/STM-06-US-012/`
- US-013: `docs/demos/STM-06-US-013/`
- EN-003: `docs/demos/STM-06-EN-003/` — HMAC signed URL + ControlledMalwareScanAdapter
- Traceability: `docs/reports/STM_IMPLEMENTATION_TRACEABILITY.csv`

## Caveats

- No Kafka invent (CROSS-EN-007 held).
- Malware: controlled content/heuristic scanner + fail-closed states DONE; live commercial AV deferred (new tool).
- Scan outcomes via `doc.document_links`. US-015 notification DDL applied on Dev only.
- Cross-tenant penetration suite **run** — `CROSS_TENANT_PEN_2026-11-16.json` **34/34 PASS**, 0 vulns.
- Master owner auth (2026-11-16): continue non-infra work without routine re-approval; no push unless separately authorized.
- RBAC reconcile: FLAG-004/005 **completed** (D8/D9); FLAG-002/003/007 still open.

## Canonical files

| Role | Path |
|---|---|
| Backlog | `docs/user-stories/CampXSync_STM-03_to_STM-10_Implementation_Backlog_RBAC_Validated.csv` |
| Next task | `docs/prompts/NEXT_TASK.md` |

## Owner decisions – RBAC roles (STM-RBAC-FLAG-001)

**Date:** 15-11-2026  
**Approved by:** Niranjan (product owner)

D1. Registrar: APPROVED as a NEW canonical catalogue role (option A). Catalogue code **R31** (D10). Department staff act on Registrar functions by delegation from the HOD (R08). Labels that map to Registrar: "Registrar / Department Staff", "Registrar / delegated approver", "Authorized Registrar / verifier", and "Assigned verifier / Registrar" (limited to assigned documents). Status: DECIDED; **Phase A service recognition implemented/tested**; IAM seed apply = Phase B (D12c).

D2. "Assigned reviewer / approver": not a role. Resolved by assignment to existing roles (R08, R10, Registrar).

D3. "Consent/access policy owner": R03 Institution Admin, scoped to consent decisions, for the pilot.

D4. "External Verification Agency": a new restricted external role, to be approved later. Until then no access (fail-closed). Not R27 API Client and not R14. STM-06-US-017 is deferred.

D5. "Faculty / Department Staff": Faculty = R10; department staff by HOD delegation.

D6. "Provisioning service / IAM operator": the human operator = R02 System Admin (or R03 within one institution). The provisioning service is a service identity, not a role.

D7. Named in the flag text: Academic Dean -> R07 Dean; Faculty / Advisor -> R10 Faculty; Exam Cell / Controller -> R13 and R12.

D8 (STM-RBAC-FLAG-004, decided 15-11-2026, Niranjan): The STM matrix stands. Faculty/Advisor is view-only on STM-03. Enrolment exception approvals are by the Registrar when delegated. If an institution needs a different approval authority, it is handled later through change control with policy owner, scope, effective date and audit trail. No code or matrix change now.

D9 (STM-RBAC-FLAG-005, decided 15-11-2026, Niranjan): A Registrar may correct document metadata (audited, never on an already-verified document). No delete right (archive only). No widening of retention writes. STM-06-US-006 is unblocked by this decision; R31 Phase A recognition is in place — **US-006 implemented/tested** (`24473ff`).

D11 (STM-06-EN-002 Phase A resume, decided 15-11-2026, Niranjan): Config key names approved for document-service: CAMPX_SUPABASE_URL, CAMPX_SUPABASE_SERVICE_ROLE_KEY, CAMPX_STORAGE_BUCKET (default "student-documents"). The service-role key is server-side only in the document-service environment; never in frontend or public env, Git, logs, errors, or reports. JDK built-in HTTP only (HttpURLConnection on the JDK in use); no new dependency. Add optional contentBase64 to the existing JSON upload. Bytes are REQUIRED whenever storage is configured; metadata-only upload is allowed only for the in-memory/test profile. Validate: decoded size == sizeBytes; SHA-256 == checksumSha256; type on allowlist with a signature check against the declared mimeType; reuse existing limits (10 MB; application/pdf, image/jpeg, image/png, image/webp). Download streams through the service on the existing route after the signed-token check; do not issue Supabase signed URLs to clients. Bytes never in a relational table; no direct client-to-Supabase path. Malware scanning stays OUT OF SCOPE (needs a scanner = new tool); record it as an open gap. Phase A uses a fake storage client in tests; no Supabase connection or write.

D10 (decided 15-11-2026, Niranjan): Registrar is canonical role R31, scoped to the assigned campus, separate from Academic Admin (inherits no Academic Admin/ACD/LMS rights), approvals by delegation only, no delete, same actor cannot verify and approve in one workflow. No permission outside the STM action-level table is granted; everything else fails closed.

D12a (decided 15-11-2026, Niranjan): Delegation: wire STM approve/reject to the existing IAM delegations through a small port; fake in unit tests; fail-closed when no active delegation. If reading delegations needs a cross-schema read, a new service contract or new infrastructure: STOP and give a design note; do not build it.

D12a-follow-on (decided 15-11-2026, Niranjan): **M1** mapping + **Path C** central IAM contract + **no cache** + authoritative check on every A/R + **fail closed**.

D12a-Phase2 (decided 15-11-2026, Niranjan): implement institute-admin active-check API, gateway route, STM `HttpIamDelegationPort` (M1, no cache, fail closed). **Implemented** — `GET /api/v1/admin/internal/delegations/active-check`; role lookup via `iam.roles` inside institute-admin; STM factory uses `CAMPX_IAM_DELEGATION_BASE_URL`. Path B / M2 / M3 not authorized. R31 seed apply still separate.

D12b (decided 15-11-2026, Niranjan): Campus: carry the assigned campus (IAM college_id) on the STM actor from gateway claims and enforce it for Registrar actions.

D12c (decided 15-11-2026, Niranjan): IAM seed: prepare, do not apply, docs/runbooks/R31_REGISTRAR_STAGING_SETUP.md (role template, seed, rollback).

D12d (decided 15-11-2026, Niranjan): College Admin and Institution Admin stop being treated as Registrar in STM-02..STM-06, except where the matrix grants College Admin explicitly (STM-01 scoped V/U, STM-07 delegated trigger, STM-10 portal settings). Temporary staging-only deviation: flag CAMPX_STM_LEGACY_REGISTRAR_STANDIN, default OFF in code, set ON only in the staging environment, documented as TEMPORARY with expiry to be set by the owner (tie to first real college onboarding).

D12e (decided 15-11-2026, Niranjan): From now on every task runs the FULL test suite of each module touched and reports every failure, including pre-existing ones.

### EN-002 / EN-003 partial reason

- STM-06-EN-002 and STM-06-EN-003 marked **partially completed** because before Phase A there was no byte store and no content validation against real bytes; EN-003 delivered HMAC signed URL + heuristic malware adapter (`liveEndpoint=false`) without Storage-backed bytes. Phase A adds the Storage abstraction and content validation with fake-backed tests; live Staging apply is Phase B.

### RBAC policy flags — reconcile pass (16-11-2026)

| Flag | Owner decision | CSV status |
|---|---|---|
| STM-RBAC-FLAG-004 | **D8** (15-11-2026) | `completed` — matrix stands; R10 V-only STM-03; R31 delegated exception approvals |
| STM-RBAC-FLAG-005 | **D9** (15-11-2026) | `completed` — R31 metadata U (not verified); no delete; no retention widening |
| STM-RBAC-FLAG-003 | **D3 partial** (consent owner R03 pilot only) | `yet to pickup` — guardian defaults / revocation suspension still open |
| STM-RBAC-FLAG-002 | *(none)* | `yet to pickup` — CFG configure role per service unassigned |
| STM-RBAC-FLAG-007 | D6/D12a related only (not full close) | `yet to pickup` — matrix policy-items table still open |

Backlog cells updated in `CampXSync_STM-03_to_STM-10_Implementation_Backlog_RBAC_Validated.csv`; no Java RBAC code changes (consistent with D8 “no code change”).

### Open (not decided)

- "Registrar / Admissions" in STM-01 and STM-02 is outside the decision table above; owner to confirm it also maps to Registrar.
- Pickup order for remaining open stories: awaiting owner.
- Policy items listed in the "Policy items requiring confirmation" table of `docs/architecture/Security/RBAC_Combined.docx`: awaiting owner (**STM-RBAC-FLAG-007**).
- **STM-RBAC-FLAG-002** — configure (CFG) role assignees per STM-04/06/07/09/10.
- **STM-RBAC-FLAG-003** — guardian consent defaults and immediate suspension on revocation.
- Live malware AV scanner for STM-06 (new tool) — open gap per D11.
