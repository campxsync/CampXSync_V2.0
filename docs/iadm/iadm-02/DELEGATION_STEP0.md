# IADM-02-US-033 — Step 0 inventory for college-setting delegation (read-only)

**Story:** IADM-02-US-033 — Step 0 inventory of IADM-02 for college delegation  
**Actor:** Implementing agent  
**Date:** 2026-11-30  
**DEV database:** Supabase `azulbaxszsqxymqmlwfe` (CampXSync-Architecture-Dev)  
**Rule:** Evidence-only. Every finding has evidence or the words **NOT FOUND**. No code, database, or Git change in this story’s acceptance (this report file is the deliverable).

### Plain-language glossary

| Term | Meaning |
|---|---|
| IADM-02 | Institute Admin Module 02 — Platform Configuration & Policy |
| CADM-01 | College Admin Module 01 — College Profile & Configuration |
| cfg | PostgreSQL schema owned by IADM-02 for catalogue, drafts, versions, policies |
| R01 / R02 / R03 / R04 / R28 | Super Admin / System Admin / Institution Admin / College Admin / Auditor (RBAC Matrix v3.0 names) |
| RLS / FORCE RLS | Row-level security; FORCE means table owners also obey policies |
| US-031 | Parked IADM-02 story for institute override of a platform default (separate capability) |
| Lookup outcomes | Exactly six: delegated and valid; not delegated; ambiguous; expired; revoked; lookup unavailable |

---

## 1. What built IADM-02 holds today

| Topic | Finding | Evidence |
|---|---|---|
| Service directory | **FOUND** — `services/administration-services/iadm-02-platform-config-service/` | Repo tree |
| Port | **8100** | `scripts/dev/check_stack.ps1`, `Iadm02Server.java`, HISTORY_CHECK.md |
| Gateway prefix | `/api/v1/iadm/02` → `http://localhost:8100/api/v1/iadm/02` | `api-gateway/.../GatewayConfig.java`, HISTORY_CHECK.md |
| Schema | **`cfg`** (not `iadm02`) | HISTORY_CHECK.md; DEV `to_regclass` |
| Screens | `/platform/configuration` (+ catalogue, drafts, policies, versions, diagnostics, key detail) | `frontend/src/app/(dashboard)/platform/configuration/**` |
| BFF | `/api/platform/configuration/**` → gateway `/api/v1/iadm/02/...` | `frontend/src/app/api/platform/configuration/**` |
| Close-out | Closed 2026-11-24; CSV 26 Demo-verified / 5 API-ready / 1 PARKED (US-031) | `CLOSEOUT_REPORT.md`, HISTORY_CHECK.md |

### 1.1 Storage in `cfg` (DEV)

| Object | Meaning | DEV (2026-11-30) | RLS | FORCE |
|---|---|---|---|---|
| `cfg.setting_definitions` | Setting catalogue | **12** non-deleted rows | yes | yes |
| `cfg.config_drafts` | Unpublished drafts | Present (foundation migration) | yes | yes |
| `cfg.config_versions` | Published snapshots | Active **VER-007** `PUBLISHED` (candidates report) | yes | yes |
| `cfg.policies` | Platform policies | 1 row (`IADM02_POL_PLATFORM_BASELINE`) | yes | yes |
| `cfg.setting_values` | Scoped value store | **0** rows | yes | no |
| `cfg.setting_delegations` | Older Wave A table | **NOT FOUND** | — | — |
| Lock column on definitions | Per-key “locked against college change” | **NOT FOUND** (columns today: key, type, default, secret, allowed_scopes, description, dates, audit cols — no lock flag) | — | — |

### 1.2 Value levels, precedence, lock handling

| Topic | Finding |
|---|---|
| Levels today | **Platform only** for operational values (published payload in `cfg.config_versions`). Institute/college scoped rows in `cfg.setting_values` = **0**. |
| `allowed_scopes` | Catalogue hint only (`PLATFORM` / `INSTITUTE` / `COLLEGE`); does **not** mean a live college value exists. |
| Precedence today | Consumer effective-config returns **published platform payload** only. No college_id. Institute override **US-031 PARKED**. |
| Lock handling today | **No** per-key lock marker on DEV. Policy `IADM02_POL_PLATFORM_BASELINE` ENFORCE ceiling max **1440** on `security.session_timeout_min` only. College writes of any catalogue key are frozen by college-admin (“platform catalogue key … is frozen”). |
| Lock source named in Blueprint V2.2 | Blueprint says locked settings cannot be delegated but names **no** lock source. US-035 DEFAULT: additive marker on setting definitions. |

### 1.3 Effective-resolution function / endpoint

| Item | Finding | Evidence |
|---|---|---|
| Live consumer read | `GET /api/v1/iadm/02/consumer/effective-config?domains=…` | `Iadm02Controller` + `ConfigDomainService.consumerEffectiveConfig` |
| Returns | Published keys for allowed consumer domains; **no college_id**, no delegation states | Code |
| Wave A `cfg.resolve_effective_setting` | Existed in rolled-back Wave A; **NOT FOUND** as live function dependency for current IADM-02 | rollback migration archive; S0 reports |
| College-aware effective config with four CADM states | **NOT FOUND** in live IADM-02 — must be added (US-037) | Code search |

### 1.4 Version fields

| Field (config_versions) | Meaning |
|---|---|
| `version_label` | Human label (e.g. VER-007) |
| `status` | `PUBLISHED` / `SUPERSEDED` |
| `effective_from` | When the snapshot became effective |
| `payload` | JSON map of setting keys → values |
| `checksum`, `supersedes_version_id`, `idempotency_key`, `correlation_id` | Integrity / lineage / retry |

### 1.5 Audit events (existing IADM-02)

Durable writes via `audit.log_event` in the same transaction as mutations (fail closed if no audit id). Examples: `IADM02_CONFIG_DRAFT_*`, `IADM02_CONFIG_VERSION_PUBLISHED`, `IADM02_CONSUMER_READ`, denials. Plain consumer reads **are** audited today for effective-config; **delegation lookups** must **not** be audited per V2.2 / US-044 DEFAULT.

### 1.6 Permission keys (cfg.*)

| Key | Plain meaning |
|---|---|
| `cfg.catalog.view` | View catalogue |
| `cfg.draft` | Create/update/validate drafts |
| `cfg.approve` | Approve/reject drafts |
| `cfg.publish` | Publish versions |
| `cfg.policy.draft` | Policy drafts |
| `cfg.consumer.read` | Service-identity effective-config read |
| `cfg.view` / `cfg.view.own` | Present on DEV; empty descriptions |
| Keys starting `iadm02` | **0 — NOT FOUND** |

No delegation grant/revoke/view/catalogue keys exist yet (US-045).

---

## 2. Older rolled-back Wave A / Wave F design (reference only — do not reuse as live code)

| Piece | What it was | Live status |
|---|---|---|
| `cfg.setting_definitions.platform_locked` | Boolean lock | **NOT FOUND** on DEV (rolled back) |
| `cfg.setting_definitions.delegable_to_college` | Boolean catalogue flag | **NOT FOUND** on DEV |
| `cfg.setting_delegations` | tenant/college/key/active delegation | **NOT FOUND** on DEV |
| `cfg.resolve_effective_setting` | SQL function platform > institute > college | Archive only |
| Wave A/F Java under pre-rollback IADM-02 | Delegate API, lock checks | Removed 2026-11-22; backup branch historical |

**Decision for rebuild:** design anew against Blueprint V2.2 + addendum CSV; reuse **schema `cfg`**, **port 8100**, **gateway `/api/v1/iadm/02`**, **`cfg.*` keys**, and **audit.log_event** pattern only. Do not revive Wave A table/column names as authority without mapping them to V2.2 concepts.

---

## 3. CADM-01 fail-closed stub and expected interface

| Piece | Path | Behaviour |
|---|---|---|
| Interface | `cadm-01-…/delegation/DelegationLookup.java` | `lookup(UUID tenantId, UUID collegeId, String itemKey)` |
| Outcomes enum | `DelegationOutcome` | `DELEGATED_VALID`, `NOT_DELEGATED`, `AMBIGUOUS`, `EXPIRED`, `REVOKED`, `LOOKUP_UNAVAILABLE` |
| Production wiring | `UnavailableDelegationLookup` | Always `LOOKUP_UNAVAILABLE`, `contractPending=true` |
| Result | `DelegationResult` | `permitsEdit()` only for `DELEGATED_VALID`; non-valid → label **Unavailable / delegation not confirmed** |
| Docs | `docs/cadm/cadm-01/S0_DELEGATION_LOOKUP.md` | Partial — contract pending |
| Adapter to IADM-02 | **NOT FOUND** | No HTTP client yet |

**Profile-field write ownership (US-038 DEFAULT / Blueprint D10):** CADM-01 writes `core.colleges` profile fields **after** a valid lookup. IADM-02 does **not** own those columns. US-038 apply-for-settings is **DEFERRED** (no delegable setting in first catalogue).

**DEMO college:** `COL-DEMO-001` / “IADM-01 Demo College” (`51c51e38-…`) on institute `c3b5362f-…` **FOUND**. Also `DEV_TEST_COLLEGE` for persona demos.

---

## 4. Catalogue decision gate

| File | Status |
|---|---|
| `docs/iadm/iadm-02/DELEGABLE_CATALOGUE_DECISION.md` | **OWNER-APPROVED 30th Nov 2026** |
| First catalogue | Profile fields only: `website`, `email`, `phone` |
| Settings in first catalogue | **None** (RBAC R04 view-only / no manage on fee, attendance, examination) |

---

## 5. Lock marker representation (US-035 DEFAULT — Step 0 confirmation)

| Option | Notes |
|---|---|
| Wave A `platform_locked` | Rolled back; **NOT FOUND** on DEV |
| New additive column | **CHOSEN** |

**Chosen representation:** additive boolean  
`cfg.setting_definitions.locked_against_college_change boolean NOT NULL DEFAULT false`  

**Meaning:** when `true`, effective college config returns **Locked by IADM policy**; item can never be delegated even if listed.  

**DEFAULT seed intent (explicit, not catalogue membership):** set `true` for security/IAM/billing keys (`security.session_timeout_min`, `iam.delegation.max_validity_days`, all `billing.*`). All other settings remain `false` and show as **Inherited from IADM** when not college-managed.  

This is additive only (no DROP, no FORCE change on `core.colleges`). If a non-additive change were required, that would be a real blocker — it is not.

---

## 6. Physical mapping proposal (for subsequent stories — not applied in US-033)

| Concept | Proposed object in existing `cfg` schema |
|---|---|
| Delegable catalogue | `cfg.delegable_catalogue` (item_key, label, kind, validation_rule, …) |
| Delegation record | `cfg.college_delegations` (one college + one item; valid_from/until; status ACTIVE/REVOKED; no wildcards) |
| Lock marker | `locked_against_college_change` on `cfg.setting_definitions` |
| New permission keys | `cfg.delegation.view`, `cfg.delegation.grant`, `cfg.delegation.revoke`, `cfg.delegation.catalogue` |

Institute/college from **verified identity only** for CADM lookups. R03 scoped to own institute; R01 platform-wide; R04/others no controls; R28 read-only (view only if granted — matrix: no delegation controls for R28 per V2.2 owner table; R28 gets no grant/revoke).

---

## 7. Bottom line for build

1. Extend existing IADM-02 on **:8100** / `/api/v1/iadm/02` — do not create a new service.  
2. Reuse `cfg` + `cfg.*` keys; prove existing keys/grants unchanged by before/after hash.  
3. Catalogue **OWNER-APPROVED** (website, email, phone).  
4. Lock marker = additive `locked_against_college_change` (confirmed additive-capable).  
5. CADM-01 already has the six-outcome stub; IADM-02 must expose the real lookup + college effective-config.  
6. Skip US-038 (apply delegated setting write). Profile writes stay with CADM-01 after valid lookup.  
7. US-031 remains **PARKED**.

*End of Step 0. Proceed to D0 (US-034+).*
