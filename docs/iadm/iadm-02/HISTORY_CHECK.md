# IADM-02 history check (read-only)

**Module:** IADM-02 — Platform Configuration & Policy  
**Date of check:** 2026-11-30  
**DEV database:** Supabase project `azulbaxszsqxymqmlwfe` (CampXSync-Architecture-Dev)  
**Branch checked:** `feature/java-backend-integration`  
**Rule:** Evidence-only. **NOT FOUND** where missing. No code, database, or Git changes except this file.

### Plain-language glossary

| Term | Meaning |
|---|---|
| IADM-02 | Institute Admin Module 02 — Platform Configuration & Policy |
| cfg | PostgreSQL schema that holds configuration catalogue, drafts, versions, policies |
| Gateway | API Gateway on port **8080** — single public ingress |
| HMAC | Shared-secret request signature between gateway and microservices |
| RLS / FORCE RLS | PostgreSQL Row Level Security; FORCE means even table owners obey policies |
| R01 / R02 / R03 / R04 / R28 | Platform Operator / System Admin / Institution Admin / College Admin / Auditor |
| Cutover | Retirement of old monolith configuration routes in favour of IADM-02 |
| 410 Gone | HTTP status meaning the old route is permanently retired |
| Demo-verified | Story status in the CSV meaning built and covered by named demo evidence |
| API-ready | Story status meaning service/API ready without a headed film claim |
| PARKED | Story deliberately not executed pending an owner decision |
| S0–S4 | Implementation slices (foundation → UI/demo → publish → consumers → corrective/close) |

---

## 1. What exists in the repository

### 1.1 Java service / module

| Item | Evidence |
|---|---|
| Service directory | **FOUND** — `services/administration-services/iadm-02-platform-config-service/` |
| Port (stack scripts) | **FOUND** — IADM-02 on **8100** (`scripts/dev/check_stack.ps1`, `start_stack.ps1`, `restart_service.ps1`) |
| Entry / controller | **FOUND** — `Iadm02Application.java`, `Iadm02Server.java`, `Iadm02Controller.java` under `/api/v1/iadm/02` |
| Domain logic | **FOUND** — `ConfigDomainService.java` |
| Permission matrix | **FOUND** — `ConfigPermissionMatrix.java` (offline role × `cfg.*` keys) |
| Unit tests | **FOUND** — `ConfigPermissionMatrixTest.java`, `ConfigValidationTest.java`, `PlatformConfigScaffoldTest.java` |
| Separate `iadm02` schema | **NOT FOUND** in live code or DEV (service uses schema **`cfg`**) |

### 1.2 Gateway routes

| Route | Meaning | Evidence |
|---|---|---|
| `/api/v1/iadm/02` → `http://localhost:8100/api/v1/iadm/02` | Live IADM-02 ingress | `GatewayConfig.java` |
| `/api/v1/admin/configuration` → `gone://iadm02-cutover-configuration` | Old monolith config retired (**410**) | `GatewayConfig.java` |
| `/api/v1/admin/policies` → `gone://iadm02-cutover-policies` | Old monolith policies retired (**410**) | `GatewayConfig.java` |
| `/v1/platform-configs` → `gone://iadm02-cutover-configuration` | Alias retired (**410**) | `GatewayConfig.java` |

### 1.3 Frontend / BFF

| Area | Evidence |
|---|---|
| Platform UI desks | **FOUND** — `frontend/src/app/(dashboard)/platform/configuration/` (catalogue, drafts, policies, versions, diagnostics, key detail) |
| BFF routes | **FOUND** — `frontend/src/app/api/platform/configuration/**` (drafts, decide, publish, submit, validate, consumer diagnostics, policy-drafts, versions, corrective-publish) |
| Access helper | **FOUND** — `frontend/src/lib/auth/iadm02-access.ts` |

### 1.4 Consumer clients (other services calling IADM-02)

| Client | Meaning | Evidence |
|---|---|---|
| `Iadm02PlatformDefaultsClient` | IADM-01 reads platform defaults | `iadm-01-tenant-lifecycle-service` |
| `Iadm02DelegationDefaultsClient` | IADM-03 reads delegation max days | `iadm-03-identity-access-service` |

### 1.5 Migrations (in repo)

| Migration | Meaning |
|---|---|
| `20261123010000_iadm02_foundation.sql` (+ rollback) | Permission keys + drafts/versions tables + tighten `setting_definitions` |
| `20261123010100_iadm02_demo_seed.sql` (+ rollback) | DEV seed drafts/versions/policies |
| `20261123010200_iadm02_consumer_scope_iam.sql` (+ rollback) | Consumer read scope / `cfg.consumer.read` wiring |
| `20261123010300_iadm02_cutover_force_policies.sql` (+ rollback) | FORCE RLS on `cfg.policies` at cutover |

### 1.6 Docs / user stories / demos

| Item | Evidence |
|---|---|
| User stories CSV | **FOUND** — `docs/user-stories/CampXSync_IADM-02_User_Stories.csv` (32 stories) |
| Close-out | **FOUND** — `docs/iadm/iadm-02/CLOSEOUT_REPORT.md` (2026-11-24) |
| Slice reports | **FOUND** — `SLICE_S1_DEMO_REPORT.md` … `SLICE_S4_DEMO_REPORT.md`, `CUTOVER_PLAN.md`, `S0_*` |
| Evidence folder | **FOUND** — `docs/iadm/iadm-02/evidence/` (headed JSON, screenshots, persona matrix) |
| Demo / seed scripts | **FOUND** — `scripts/demo/iadm02_*.mjs`, `scripts/dev/iadm02_*.mjs` |
| Design stitch desks | **FOUND** — `docs/design/stitch/iadm_02_*`, `campxsync_platform_configuration_iadm_02` |
| Design brief | **FOUND** — `docs/design/briefs/06_iadm02.md` |
| Progress ledger | **FOUND** — `docs/project-control/PROGRESS.md` section “IADM-02 Platform Configuration & Policy (23-11-2026)” — marked **closed** |

---

## 2. Git history (IADM-02 mentions)

Checked with `git log --all --grep=IADM-02|iadm-02|iadm02` (case-insensitive) and `git merge-base --is-ancestor <hash> origin/feature/java-backend-integration`.

**Push baseline:** `origin/feature/java-backend-integration` tip at check time was `75c3fb0`. Local branch was **ahead by 10** with CADM-01 commits that do not change this IADM-02 inventory.

| Commit | Date | Plain-language label | On origin? |
|---|---|---|---|
| `9bfef65` | 2026-11-24 | Close out US-024 / US-028 / US-032 demos and finalize CSV statuses | **Pushed** |
| `81077f2` | 2026-11-23 | Cutover: retire monolith config routes; S4 corrective republish | **Pushed** |
| `a66eed2` | 2026-11-23 | S3 consumer effective-config, diagnostics, IADM-01 defaults | **Pushed** |
| `480f847` | 2026-11-23 | Platform config S0–S2 drafts, approve, and publish | **Pushed** |
| `a95f224` | 2026-11-24 | IADM-03 S3 delegations using IADM-02 max-days default (consumer of IADM-02) | **Pushed** |
| `081b479` | 2026-11-28 | Design reskin of IADM-02 configuration desks | **Pushed** |
| `818f2ad` | 2026-11-29 | Port IADM-01 and IADM-02 Stitch desks into the product UI | **Pushed** |
| `43421fe` | 2026-11-29 | Remove remaining Stitch DEMO labels from IADM-02 / identity desks | **Pushed** |
| `24ec0b1` | 2026-11-21 | Step 0 preflight and Wave A (IADM-01/02) in DEV — **pre-rollback wave** | **Pushed** (historical; see §5) |
| `0eb5883` | 2026-11-21 | Wave F close PARTIAL stories before CADM — mentions IADM-02 in message | **Pushed** (historical; see §5) |

**NOT FOUND:** commits whose subject is only a literal rollback of the **post-23-Nov IADM-02 rebuild**. Rollback of the **earlier** Wave A–F IADM attempt is documented separately (see §5).

---

## 3. DEV database (read-only)

### 3.1 Schema

| Object | Result |
|---|---|
| Schema `cfg` | **FOUND** |
| Schema `iadm02` | **NOT FOUND** |

### 3.2 Configuration / policy / draft / version tables in `cfg`

| Table | Meaning | On DEV | RLS | FORCE RLS | Non-deleted row count (check day) |
|---|---|---|---|---|---|
| `cfg.setting_definitions` | Catalogue of platform setting keys | **FOUND** | yes | yes | 12 |
| `cfg.config_drafts` | Unpublished configuration drafts | **FOUND** | yes | yes | 10 |
| `cfg.config_versions` | Published configuration versions | **FOUND** | yes | yes | 7 |
| `cfg.policies` | Platform policy definitions | **FOUND** | yes | yes | 1 |
| `cfg.setting_values` | Stored setting values (shared with other modules) | **FOUND** | yes | no | 0 |
| `cfg.feature_flags` / `feature_flag_rules` / `feature_overrides` | Feature-flag tables (pre-existing cfg) | **FOUND** | yes | no | NOT COUNTED (out of IADM-02 core draft/version scope) |
| `cfg.data_classifications` / `data_retention_policies` | Data-governance-related cfg tables | **FOUND** | yes | no | NOT COUNTED |
| `cfg.setting_delegations` | Older proposed draft/delegation store | **NOT FOUND** (`to_regclass` null) |
| `cfg.setting_value_versions` | Older proposed version store | **NOT FOUND** (`to_regclass` null) |

### 3.3 Permission keys starting with `iadm02`

| Query | Result |
|---|---|
| `iam.permissions` where `code ilike 'iadm02%'` | **0 rows — NOT FOUND** |

IADM-02 does **not** use an `iadm02.*` key prefix on DEV. Owner decision (documented in service matrix comments) uses **`cfg.*`** keys instead.

### 3.4 Active `cfg.*` permission keys on DEV (IADM-02 related)

| Key | Plain meaning (from `description` or matrix) |
|---|---|
| `cfg.catalog.view` | View platform configuration catalogue (IADM-02) |
| `cfg.draft` | Create / update / validate configuration drafts |
| `cfg.approve` | Approve or reject configuration drafts |
| `cfg.publish` | Publish configuration versions |
| `cfg.policy.draft` | Propose policy-definition drafts |
| `cfg.consumer.read` | Service-identity effective-configuration read |
| `cfg.view` | Present on DEV; description empty in catalogue |
| `cfg.view.own` | Present on DEV; description empty in catalogue |

---

## 4. Was an IADM-02 backlog executed?

**Yes — the CampXSync IADM-02 CSV backlog was executed and closed** (PROGRESS ledger + `CLOSEOUT_REPORT.md`, 2026-11-24).

Source of story statuses: `docs/user-stories/CampXSync_IADM-02_User_Stories.csv` Status column.

| Status (CSV) | Count | Meaning |
|---|---|---|
| Demo-verified | 26 | Built and covered by named demo evidence |
| API-ready | 5 | API/service ready; not claiming headed film |
| PARKED | 1 | Explicitly not started pending owner decision |

### 4.1 Story-by-story Status

| Story ID | Slice | Short story meaning | Status |
|---|---|---|---|
| IADM-02-US-001 | S0 | Read-only verification of what already exists | Demo-verified |
| IADM-02-US-002 | S0 | Own service + gateway path | API-ready |
| IADM-02-US-003 | S0 | Map capabilities to exact permission keys | Demo-verified |
| IADM-02-US-004 | S0 | Durable audit or no success | API-ready |
| IADM-02-US-005 | S0 | Reuse storage; isolate drafts/versions | API-ready |
| IADM-02-US-006 | S0 | Safe create / decide / publish / rollback | API-ready |
| IADM-02-US-007 | S0 | DEV demo data | Demo-verified |
| IADM-02-US-008 | S1 | View/search catalogue | Demo-verified |
| IADM-02-US-009 | S1 | Inspect a key | Demo-verified |
| IADM-02-US-010 | S1 | Dashboard of active version / drafts | Demo-verified |
| IADM-02-US-011 | S1 | Create draft with reason | Demo-verified |
| IADM-02-US-012 | S1 | Edit unpublished draft | Demo-verified |
| IADM-02-US-013 | S1 | Validate draft | Demo-verified |
| IADM-02-US-014 | S1 | Policy catalogue + propose policy draft | Demo-verified |
| IADM-02-US-015 | S1 | R02 ceiling (cannot approve/publish) | Demo-verified |
| IADM-02-US-016 | S2 | Submit draft for decision | Demo-verified |
| IADM-02-US-017 | S2 | Approve / reject with reason | Demo-verified |
| IADM-02-US-018 | S2 | Publish approved version | Demo-verified |
| IADM-02-US-019 | S2 | Version history / compare | Demo-verified |
| IADM-02-US-020 | S2 | Safe retry of failed steps | Demo-verified |
| IADM-02-US-021 | S3 | Consumer service authentication | API-ready |
| IADM-02-US-022 | S3 | Consumer reads authorized effective config | Demo-verified |
| IADM-02-US-023 | S3 | Consumer denied outside domain | Demo-verified |
| IADM-02-US-024 | S3 | Freshness / unavailable states | Demo-verified |
| IADM-02-US-025 | S3 | Diagnostics of consumer fetches | Demo-verified |
| IADM-02-US-026 | S3 | IADM-01 reads platform defaults | Demo-verified |
| IADM-02-US-027 | S4 | Corrective republish | Demo-verified |
| IADM-02-US-028 | S4 | Auditor (R28) read-only history | Demo-verified |
| IADM-02-US-029 | S4 | R03/R04 cannot change platform defaults | Demo-verified |
| IADM-02-US-030 | S4 | Non-blocking COM notification status | Demo-verified |
| IADM-02-US-031 | S4 | Institute override of a platform default | **PARKED** (not started) |
| IADM-02-US-032 | S4 | Full working demo + evidence | Demo-verified |

**Not started (explicit):** US-031 only (PARKED).  
**Partial in CSV sense:** none labelled “partially completed”; five stories remain **API-ready** rather than Demo-verified.

---

## 5. Leftovers from rolled-back work that still affect IADM-02

### 5.1 November 2026 full IADM rollback (pre-rebuild)

| Fact | Evidence |
|---|---|
| Owner authorized full IADM rollback ~2026-11-21/22 | `PROGRESS.md` “IADM full rollback”; `docs/iadm/ROLLBACK_REPORT.md`; `docs/iadm/rollback/` |
| Earlier Wave A–F IADM implementation removed from the live branch | Progress note: implementation removed 2026-11-22; commits kept on `backup-iadm-before-rollback` (**NOT RE-VERIFIED** in this check beyond the progress note) |
| Rollback archive still lists deleting an older `iadm-02-platform-config-service` tree | `docs/iadm/rollback/files_to_delete.txt` |
| Pre-rebuild draft tables (`cfg.setting_delegations`, `cfg.setting_value_versions`) | Documented as existing only in rolled-back archive docs (`S0_DECISION_PACK.md` / `S0_VERIFICATION_REPORT.md`); **NOT FOUND** on DEV today |

**Effect today:** the **current** IADM-02 service is a **rebuild after** that rollback (foundation migrations dated **2026-11-23**). The rollback archive itself is historical evidence, not the live service tree.

### 5.2 Cutover leftovers that **do** still affect runtime

| Leftover | Effect |
|---|---|
| Gateway `gone://iadm02-cutover-*` routes | Old `/api/v1/admin/configuration`, `/api/v1/admin/policies`, `/v1/platform-configs` return **410** |
| FORCE RLS on `cfg.policies` | Still **FORCE** on DEV |
| Java writers “retired” for monolith policy paths | Close-out / cutover reports assert institute/college policy JDBC writers throw retired (re-verify in those modules if changing policy writes) |
| Shared `cfg.setting_values` not FORCE’d | Still available to other modules; row count 0 on check day |
| US-031 PARKED | Institute override journey still not implemented |

### 5.3 Naming leftover (documentation vs keys)

Permission keys for this module are **`cfg.*`**, not `iadm02.*`. Any search that only looks for `iadm02` key prefixes will wrongly conclude “no keys” even though IADM-02 keys exist under `cfg`.

---

## 6. Bottom line

IADM-02 **already exists end-to-end** on the current branch and DEV: service **:8100**, gateway **`/api/v1/iadm/02`**, UI/BFF under `/platform/configuration`, `cfg` drafts/versions/policies tables, `cfg.*` permission keys, cutover **410** on legacy routes, CSV backlog **closed** (26 Demo-verified / 5 API-ready / 1 PARKED).  

**NOT FOUND:** keys literally named `iadm02*`; schema `iadm02`; live tables `cfg.setting_delegations` / `cfg.setting_value_versions`; execution of PARKED **US-031**.

---

*End of report. Stop.*
