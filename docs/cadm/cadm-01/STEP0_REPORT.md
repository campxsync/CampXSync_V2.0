# CADM-01 Step 0 Preflight Report (CADM-01-US-001)

**Story:** Step 0 preflight report (read-only inventory) — **CADM-01-US-001**  
**Slice:** S0 (service foundation slice)  
**Date:** 2026-11-29  
**DB:** Development Supabase project CampXSync-Architecture-Dev (`azulbaxszsqxymqmlwfe`) only  
**Sources consulted (paths verified present):**
- `docs/user-stories/CampXSync_CADM-01_User_Stories.csv` (35 rows)
- `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CampXSync_CADM-01_Detailed_Blueprint_V1.2.md`
- `D:\CampXSync\Documentation\CollegeAdminModule\CADM_Architecture_Design.md` (file states Version 2.0; blueprint cites V1.1 baseline)
- `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md`
- `docs/iadm/TENANT_PARAMETER_SWEEP.md`
- `docs/engineering/SERVICE_TEMPLATE.md`, `docs/engineering/LOGGING_AND_ERROR_HANDLING_STANDARD.md` (ENG-STD-001), `docs/iadm/ENGINEERING_STANDARDS.md`
- `docs/user-stories/ADM-02_college_admin_user_stories.csv`

**Rule for this story:** Read-only. No code, database, or Git change in US-001 itself. Every finding has evidence or the words **NOT FOUND**.

---

## Plain-language glossary (first use)

| Term / abbreviation | Meaning |
|---|---|
| CADM-01 | College Administration Module, service 01: College Profile & Configuration |
| IADM | Institute / platform Administration Module (IADM-01…08) |
| R04 College Admin | Primary college operator for CADM |
| R03 Institution Admin | Institute-scoped IADM operator; View only in CADM-01 |
| R05 Principal | College principal; View only in CADM-01 |
| R31 Registrar | Registrar; View only in CADM-01 |
| RLS | Row-level security: database rule that limits which rows a session can see or change |
| HMAC | Hash-based message authentication used by the API Gateway to sign calls to Java services |
| Effective configuration | The resolved setting value with its source, scope and version |
| Delegation (settings) | IADM grant of college-level authority to change a setting — **not** the same as IAM user-to-user role delegation |
| Shared audit | Platform store `audit.events` written via `audit.log_event` |
| DEV | Development Supabase project only; never staging or production |

---

## Gate 1 — CADM-01 handover from IADM-01 and when R04 becomes operational

**Finding:** First College Admin (R04) handover is recorded by **IADM-01 (Institute and Tenant Lifecycle)** in table `plat.college_cadm_handovers`. R04 becomes operational when IADM-01 completes first-admin onboarding and marks the handover `COMPLETED` (today with **interim** CADM acknowledgements because CADM services were not yet built).

**Evidence:**
1. **Table:** DEV query — `plat.college_cadm_handovers` exists; **1** row; sample: `status=COMPLETED`, `cadm01_interim=true`, `cadm02_interim=true`, `cadm01_acked=true`, `has_r04=true`.
2. **Write path:** `services/administration-services/iadm-01-tenant-lifecycle-service/.../TenantLifecycleService.java` (~1064–1091) updates handover to `COMPLETED`, sets `cadm01_ack_at` / `cadm01_interim=true` (and CADM-02 mirrors), audit action `IADM01_CADM_HANDOVER`, comment: *"CADM not built: record INTERIM acknowledgements"*.
3. **Operational gate helpers:** same file `isHandoverCompleted` / checks `status = 'COMPLETED'` (~1116, ~1631).
4. **Read path (IADM-03):** `HandoverStatusService.java` reads `plat.college_cadm_handovers` read-only (US-014).
5. **TENANT_PARAMETER_SWEEP.md** line 22/68: interim `cadm01`/`cadm02` ack columns remain; not a separate CADM API.

**When R04 is operational (plain language):** After IADM-01 provisions the first College Admin user and completes the CADM handover row (`COMPLETED`). CADM-01 / CADM-02 acknowledgements are currently **interim flags**, not a live CADM-01 accept API.

---

## Gate 2 — College profile fields today and module ownership

**Finding:** Authoritative college identity lives in **`core.colleges`** (created/owned in lifecycle by IADM-01; currently also updated by legacy college-admin-service). Accreditations in **`core.college_accreditations`**. Settings live in shared **`cfg.setting_values`** / catalogue **`cfg.setting_definitions`** (IADM-02 owns platform catalogue; college-admin writes college-scoped values for non-catalogue keys).

### `core.colleges` columns (DEV `information_schema`)

| Column | Observed owner / writer today | CADM-01 relevance |
|---|---|---|
| `id`, `tenant_id`, `code`, `name`, `legal_name`, `status`, `provisioning_status` | IADM-01 create-college; college-admin profile GET/PUT maps `code`/`name`/`legal_name`/`status` | In scope for profile display; edit only if delegated (DEFAULT fail closed) |
| `affiliating_university`, `established_year`, `address_id`, `email`, `phone`, `website`, `profile` (jsonb) | Columns exist in DEV schema | **NOT FOUND** as written by current `PostgresCollegeProfileRepository` (only code/name/legal_name/status/row_version) |
| `row_version`, `updated_at`, soft-delete | Used by college-admin profile update | Version check candidate for CADM-01-US-009 |

### Legacy Java field mapping (evidence)

`PostgresCollegeProfileRepository.java` SELECT/UPDATE uses: `code`, `name`, `legal_name`, `status`, `row_version`, `updated_at` + accreditations from `core.college_accreditations` (`body`, `reference_no`).

### Settings / configuration tables

| Store | Role |
|---|---|
| `cfg.setting_definitions` | IADM-02 platform catalogue (12 defs in DEV) |
| `cfg.setting_values` | Scoped values including `scope='COLLEGE'`; college-admin `PostgresCollegeSettingRepository` writes here; **0** live college setting_values rows in DEV today |
| Feature overrides / local policies | Legacy college-admin repositories (see Gate 6) — tables used by those repos; **not** an IADM college-settings delegation catalogue |

**OWNER-OPEN (Blueprint Panel 16):** Exact CADM-01 profile field catalogue and whether profile fields use the same IADM delegation as settings — DEFAULT treat as delegated / fail closed.

---

## Gate 3 — IADM college-level delegation catalogue and effective-configuration contract

**Finding (critical):** IADM does **not** expose a college-level **settings/profile delegation catalogue** that CADM-01 can call. What exists is adjacent but different.

| Candidate | What it actually is | Usable as CADM-01 settings delegation? |
|---|---|---|
| IADM-02 `GET …/consumer/effective-config` | API-client consumer read of **published platform** config (`cfg.consumer.read`, `iam.api_clients` grants). Never returns drafts. **No `college_id`**, no delegated/inherited/locked states. | **No** — not a human College Admin desk contract; not college-field delegation |
| IADM-03 `/delegations`, `/v2/delegations`, `iam.delegations`, `iadm03.delegations` | **User-to-user** time-bound action/role delegation (`from_user_id` / `to_user_id` / `role_id` on `iam.delegations`) | **No** — not a settings catalogue |
| `wf.delegations` | Workflow delegations table present | **No** evidence of CADM settings contract |
| College-admin `cfg.setting_values` college writes | Local college overrides with a hard block if key is in `cfg.setting_definitions` (platform frozen) | Partial effective-value storage; **not** an IADM-issued delegation catalogue |
| Wave A design (`cfg.setting_delegations`, `cfg.resolve_effective_setting`) | Exists only under `docs/iadm/rollback/migrations/` (e.g. `20261121000200_iadm_wave_a_lifecycle_and_config.sql`) | **NOT FOUND** in `database/migrations/`; IADM-02 S0 report: **NOT on DEV** |
| Planned Wave F routes (`/settings/{key}/delegate`, `/effective`, college-value) | Documented in `docs/iadm/WAVE_F_PLAN.md` | **NOT FOUND** on live `Iadm02Controller.java` |

**Evidence quotes:**
- `ConfigDomainService.consumerEffectiveConfig` javadoc: *"IADM-02-US-021…024 — consumer effective-config read. Identity from authenticated user → iam.api_clients"*.
- `iam.delegations` columns (DEV): `from_user_id`, `to_user_id`, `role_id`, validity, `status` — user delegation shape.
- DEV counts: `setting_defs=12`, `setting_values=0`, `iam_delegations=3`, `iadm03_delegations=8`.
- `docs/iadm/iadm-02/S0_VERIFICATION_REPORT.md` §5.4 / §11.2: `cfg.setting_delegations` NOT FOUND on DEV; CADM delegation metadata design intent only.
- Blueprint A2 / Panel 16 Gate 3: must obtain explicit IADM delegation catalogue — **NOT FOUND** as an implemented CADM-facing API.

### Real-blocker implication (per owner rule)

**S0 and S1 may continue** with fail-closed behaviour (no edit until delegation confirmed).  
**Stop before S2** (edit journeys US-018+) and report options — **do not invent** a delegation mechanism inside CADM-01. Do not revive rollback-only Wave A SQL without owner approval.

**Options for owner (listed only; not chosen):**
1. Add an IADM-owned college-level delegation / authority contract (preferred owner of policy) that CADM-01 consumes — may revive or redesign Wave A `cfg.setting_delegations` + HTTP under IADM-02.
2. Explicitly authorize a temporary DEMO-only read of a named IADM table/API if one is designated.
3. Park S2+ until the contract exists; keep CADM-01 read-only desks.

---

## Gate 4 — RBAC Matrix v3.0 §4 definition of M, CADM-01 row, R04 keys

### Verbatim — Standard permission vocabulary (RBAC Matrix v3.0 §4)

From `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` §4 table row for **M**:

> **M** | Manage | Composite administer / configure within service (ownership tables)

### Verbatim — CADM service matrix row for CADM-01

From same document §9-style CADM service matrix:

> | CADM-01 College Profile & Configuration | M (delegated only) | V | — | V | V | Fail closed if delegation missing |

(Columns: Service | R04 | R05 Principal | R08 HOD | R31 Registrar | R03 | Notes)

### Current R04 College Admin permission keys that touch college profile/configuration

**Catalogue keys present in `iam.permissions` with `adm02.*`:**  
`adm02.manage`, `adm02.review`, `adm02.view`, `adm02.view.all`, `adm02.view.own`, `adm02.write`, `adm02.write.own`.

**On COLLEGE_ADMIN role template (`iam.role_template_permissions`, DEV query filter adm02/cfg/cadm/profile/setting):**  
`adm02.manage`, `adm02.review`, `adm02.view`, `adm02.view.all`, `adm02.write`, `cfg.view`.

**`cadm01.*` permission keys:** **NOT FOUND** in `iam.permissions` (query returned only `adm02.*` family for cadm/adm02 filter).

**Note:** Historical docs disagree on `adm02` meaning (campus/rooms vs college admin). Live inventory treats `adm02.*` as the legacy college-admin family still held by R04; **no CADM-01 field-level key mapping exists** (Blueprint TBC / Gate 4). Do not invent field mapping.

---

## Gate 5 — Shared audit write/read contracts and change↔audit linkage

**Write contract (reuse):**
- Function: `audit.log_event(...)` → table `audit.events` (definition in `database/migrations/Scripts_V3.0/40_functions.sql`).
- Grant: `database/migrations/20261122010300_iadm01_grant_audit_log_event.sql`.
- Pattern in IADM services: same-transaction per-service `DurableAuditWriter` / `appendDurableAudit`; if audit fails, mutation fails closed (IADM-01…08 helpers; fail codes such as `IADM03_AUDIT_UNAVAILABLE`).
- **NOT FOUND:** a single shared Java `AuditClient` / `SharedAudit` jar — helpers are duplicated per service (copy/reuse pattern, not a second store).
- College-admin today: departments/programs use `com.campx.platform.audit.PostgresAuditRepository`; profile/settings path audit linkage is **partial / mixed** — CADM-01 must use the **shared** `audit.log_event` pattern, not a second store.

**Read contract:**
- Service-facing search: IADM-08 `GET /api/v1/iadm/08/audit/search` (+ detail/timeline) in `OpsDomainService` over `audit.events` with `iadm08.audit.platform.view` / `iadm08.audit.institute.view`.
- Direct `SELECT` from `audit.events` with safe fields + institute/college filter (IADM-01 / IADM-07 style) also exists.
- CADM-01 history (S05) should return **item, actor, time, outcome, audit reference** only (errata E8) until owner allows before/after values. **NOT FOUND:** a dedicated CADM-01 change-history API yet.

**How a data change ties to an audit record:** Same database transaction: domain UPDATE/INSERT then `audit.log_event`; success response only after both succeed. Correlation via `correlation_id` / resource id / action code prefix (propose `CADM01_*` actions — additive; not registered until US-005/008).

---

## Gate 6 — Existing college-admin-service inventory (errata E5)

**Service:** `services/administration-services/college-admin-service`  
**Port:** **8082**  
**Gateway prefix:** `/api/v1/college-admin` → `http://localhost:8082/api/v1/college-admin` (`GatewayConfig.java` ~84). Legacy aliases also map `/v1/college-profile`, `/v1/college-configs`, etc. to the same service.

### Profile / configuration surface (keep until owner approves retire/redirect)

| Area | Code | Tables / notes | ADM-02 trace |
|---|---|---|---|
| Profile GET/PUT | `CollegeAdminController` `/profile`; `PostgresCollegeProfileRepository`; `CollegeAdminDomainService` | `core.colleges`, `core.college_accreditations` | `ADM02_college_profiles` in `ADM-02_college_admin_user_stories.csv`; also `docs/audit/ADM_IMPLEMENTATION_TRACEABILITY.csv` stories 01–07 |
| Settings GET/PUT | `/settings`; `PostgresCollegeSettingRepository` | `cfg.setting_values` (blocks platform catalogue keys); college via `CollegeResolver` | `ADM02_college_settings` |
| Feature overrides | `/feature-overrides`; `PostgresFeatureOverrideRepository` | `cfg.feature_overrides` + `cfg.feature_flags` | `ADM02_feature_overrides` |
| Local policies | `PostgresLocalPolicyRepository` | Reads `cfg.policies`; **writes retired** (“use IADM-02”) | `ADM02_local_policies` |
| Departments / programs | out of CADM-01 scope (academic structures) | Body `collegeId` still parsed; BFF no longer injects it on department POST | ADM-02 master stories; **do not** pull into CADM-01 |
| Users / roles / bindings | out of scope (CADM-02 / CADM-03) | — | — |

### Permission / UI notes from inventory

- **NOT FOUND** inside college-admin-service Java: string checks for `adm02.*` / `college.*` keys — auth is gateway HMAC + role context; RLS may still use `adm02.*` / related keys.
- Frontend path `college/settings/page.tsx` cited in old ADM traceability: **NOT FOUND** (no dedicated college profile/settings desk before CADM-01 scaffold).
- Dual ownership risk: IADM-01 helpers and ADM-02 profile repo both can update `core.colleges`.

### Client-supplied college ID (do not copy)

`docs/iadm/TENANT_PARAMETER_SWEEP.md` A1#5–#7: college-admin historically accepted body `collegeId` for departments/programs. Profile/settings paths use tenant + `CollegeResolver` (not body college id). CADM-01 must derive college **only** from verified identity (errata E3). Do not reintroduce the anti-pattern.

### Reuse policy for CADM-01

- **Safe to reuse as patterns:** Gateway HMAC verifier, `UserSecurityContext` / `executeInTransaction` + `SET LOCAL ROLE authenticated`, HikariCP pool style, `DurableAuditWriter` / `audit.log_event`, IADM service folder layout.
- **Reuse data stores (no parallel store):** `core.colleges` / accreditations for profile fields; `cfg.*` for configuration values **only under IADM authority**.
- **Do not silently retire** any college-admin route without owner approval (CADM-01-US-034).
- **Do not** embed CADM-01 inside `college-admin-service` (owner ground rule + CADM-D2).

---

## Proposed CADM-01 service placement (for US-002)

| Item | Proposal | Clash check |
|---|---|---|
| Folder | `services/administration-services/cadm-01-college-profile-service` | Scaffold started after Step 0; was **NOT FOUND** at preflight |
| Port | **8107** | IADM-01…08 use 8099–8106; college-admin 8082; 8107 free at preflight |
| Gateway prefix | `/api/v1/cadm/01` | Wired after Step 0; was **NOT FOUND** at preflight |
| Health | `GET /api/v1/cadm/01/health` | Follow IADM health style |
| Permission key prefix (proposal only until US-005) | Additive `cadm01.*` keys — **no** change to existing grants until hashed before/after proof |

---

## Shared entry check (institute activation / entitlement)

**Finding:** IADM-04 exposes `accessGateProbe` for subscription/entitlement probing (`BillingDomainService.accessGateProbe`). Several IADM desks gate on subscription/activation patterns.

**For CADM-01:** **Follow existing pattern if the college desk already requires an active institute/subscription** — exact mandatory call from CADM-01 is **TBC / NOT FOUND** as a hard universal interceptor on college-admin today. Prefer fail-closed on missing institute context from verified claims; do not invent a new entitlement engine. Record whether CADM-01 must call IADM-04 access-gate in S0 build notes after inspecting college desk BFF auth.

---

## Seeded test personas (no new accounts)

| Role | Status | Evidence (emails only; no passwords) |
|---|---|---|
| R04 College Admin | **Present** | `.env.audit` `COLLEGE_ADMIN_EMAIL`; DEV role assignment `campxsync@gmail.com` |
| R03 Institution Admin | **Present** (dedicated DEMO) | DEV: `institution.iadm04.demo@campx.local` (+ other institute admins). Seed script `scripts/dev/iadm04_seed_r03_demo.mjs` |
| R31 Registrar | **Present** | `.env.audit` `REGISTRAR_PILOT_EMAIL` = `registrar.pilot.campx@gmail.com`; DEV role `REGISTRAR` |
| R05 Principal | **Present in DEV DB; NOT in `.env.audit`** | DEV: `principal.demo@campxsync.test` with role `PRINCIPAL`. Credentials location outside `.env.audit` — will use existing seed store if present; **will not invent** a new account. Report if headed login cannot be completed. |

---

## Stitch / UI design

`docs/design/stitch/` contains college desks (`cadm_dashboard`, `cadm_governance`, …) but **NOT FOUND** a dedicated CADM-01 profile/configuration stitch folder named for S01–S06. UI will follow existing CampXSync design system + IADM desk conventions; will not re-run Stitch tool.

---

## Step 0 gates checklist

| Gate | Result |
|---|---|
| 1 Handover / R04 operational | **Found** — `plat.college_cadm_handovers` via IADM-01; interim CADM acks |
| 2 Profile fields / ownership | **Found** — `core.colleges` + accreditations; extra columns unused by legacy repo; settings in `cfg.*` |
| 3 IADM college delegation + effective-config contract | **NOT FOUND** (settings delegation). Wave A SQL only in rollback docs; consumer effective-config and user-delegation are not the CADM-01 contract → **blocker before S2** |
| 4 RBAC M + CADM-01 row + R04 keys | **Quoted verbatim**; R04 holds `adm02.*` + `cfg.view`; no `cadm01.*` yet |
| 5 Shared audit | **Found** — `audit.log_event` / `audit.events`; fail-closed pattern |
| 6 Legacy college-admin inventory | **Found** — port 8082, routes, ADM-02 CSV trace; reuse only if safe |

---

## US-001 acceptance mapping

| Criterion | Met? |
|---|---|
| Report at `docs/cadm/cadm-01/STEP0_REPORT.md` | Yes |
| Each Panel 16 Step 0 gate + errata gate 6 with evidence or NOT FOUND | Yes |
| Proposed folder/port/prefix | Yes (8107, `/api/v1/cadm/01`) |
| No code / DB / Git change in this story | Yes for investigation; report file is the only artifact of US-001 |

---

## Next action after this report

Proceed **S0** (US-002…) and **S1** read-only desks with **fail-closed** edits.  
**STOP before S2** pending owner decision on Gate 3 options.
