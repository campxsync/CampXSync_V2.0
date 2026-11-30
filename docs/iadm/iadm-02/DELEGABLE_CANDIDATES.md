# IADM-02 — Delegable candidates (read-only)

**Module:** IADM-02 — Platform Configuration & Policy  
**Date of this update:** 2026-11-30  
**DEV database:** Supabase project `azulbaxszsqxymqmlwfe` (CampXSync-Architecture-Dev)  
**Service:** IADM-02 on port **8100**, gateway prefix **`/api/v1/iadm/02`**  
**Rule:** Evidence-only. **NOT FOUND** where missing. No code, database, or Git changes except this file.

### Prior report status

| Item | Result |
|---|---|
| Existing `docs/iadm/iadm-02/DELEGABLE_CANDIDATES.md` before this update | **NOT FOUND** (file did not exist on disk or in git) |
| Prior “recommended first catalogue” to revise in place | **NOT FOUND** — cannot quote or revise an earlier list; the catalogue below is a **new** evidence-based draft for owner approval |
| Related decision file `docs/iadm/iadm-02/DELEGABLE_CATALOGUE_DECISION.md` (named in IADM-02-US-035) | **NOT FOUND** |
| Related Step 0 file `docs/iadm/iadm-02/DELEGATION_STEP0.md` (named in IADM-02-US-033) | **NOT FOUND** |

### Plain-language glossary

| Term | Meaning |
|---|---|
| IADM-02 | Institute Admin Module 02 — Platform Configuration & Policy |
| cfg | PostgreSQL schema holding the configuration catalogue, drafts, versions, and policies |
| setting key | Named configuration item in `cfg.setting_definitions` (for example `attendance.min_pct`) |
| allowed_scopes | Catalogue hint of where an override *might* one day apply (`PLATFORM`, `INSTITUTE`, `COLLEGE`); **not** proof that a live value exists at that level |
| config version / VER-00n | Published platform payload in `cfg.config_versions` (active today = **VER-007**, status `PUBLISHED`) |
| policy | Named rule set in `cfg.policies` (today: one baseline policy) |
| ENFORCE | Policy enforcement mode meaning the rule is applied (here: a numeric **ceiling**, not a separate “locked” flag) |
| R01 / R02 / R03 / R04 | Super Admin / System Admin / Institution Admin / College Admin |
| CADM-01 | College Admin Module 01 — College Profile & Configuration (consumes future IADM delegation) |
| IADM-01 / IADM-03 / IADM-04 | Tenant lifecycle / Identity & access / Billing & entitlements services |
| US-031 | Parked IADM-02 story for institute override of a platform default |
| Locked by IADM policy | Intended CADM state when platform policy forbids college change; **no per-key lock column found** on DEV today |
| Inherited from IADM | Intended CADM state when the college sees the platform/institute value and may not change it |

---

## Plain answer: is any cfg item college-level today?

**No.**  

Evidence:

1. `cfg.setting_values` has **0** rows at every scope (`PLATFORM` / `INSTITUTE` / `COLLEGE`).
2. Live published values for the operational set live only in the **platform** payload `cfg.config_versions` (**VER-007**).
3. Legacy college-admin refuses college writes for **any** key present in `cfg.setting_definitions` (“platform catalogue key … is frozen”; institute overrides parked as US-031).
4. IADM-02 consumer effective-config has **no `college_id`** and returns only the published platform version.

`allowed_scopes` may *list* `COLLEGE` on some definitions; that does **not** make those keys college-level **today**.

---

## Already in IADM-02 (cfg)

### Service and permission keys (context)

| Item | Evidence |
|---|---|
| Service | `services/administration-services/iadm-02-platform-config-service/` on **:8100** |
| Gateway | `/api/v1/iadm/02` → `http://localhost:8100/api/v1/iadm/02` |
| UI / BFF | `/platform/configuration/**` and `/api/platform/configuration/**` |
| Permission keys on DEV (`iam.permissions`, prefix `cfg.*`) | `cfg.catalog.view`, `cfg.draft`, `cfg.approve`, `cfg.publish`, `cfg.policy.draft`, `cfg.consumer.read`, `cfg.view`, `cfg.view.own` |
| Keys starting with `iadm02` | **0 — NOT FOUND** |

### Storage objects used by IADM-02 today

| Object | Meaning | DEV note (check day) |
|---|---|---|
| `cfg.setting_definitions` | Catalogue of setting keys | **12** non-deleted rows |
| `cfg.config_versions` | Published / superseded platform payloads | **7** rows; active **VER-007** `PUBLISHED` |
| `cfg.config_drafts` | Unpublished drafts (settings or policy) | **10** non-deleted rows |
| `cfg.policies` | Platform policy definitions | **1** row |
| `cfg.setting_values` | Scoped value store (shared) | **0** rows |
| College / institute override tables for IADM-02 | — | **NOT FOUND** as live IADM-02 writers; US-031 **PARKED** |

### Active published payload (VER-007)

Keys present in the active platform version payload:

`attendance.min_pct` = 75 · `exam.grace_marks_max` = 5 · `fees.late_fee_grace_days` = 9 · `security.session_timeout_min` = 54 · `iam.delegation.max_validity_days` = 90  

Billing keys exist in the **definitions** catalogue but are **not** in the VER-007 payload; IADM-04 reads their **definition defaults** directly from `cfg.setting_definitions`.

### Policy held today

| Policy code | Plain meaning | Category | Enforcement | Rules (as stored) | Level today | Locked / inherited | Services that read it | Sensible to delegate to College Admin (R04)? |
|---|---|---|---|---|---|---|---|---|
| `IADM02_POL_PLATFORM_BASELINE` | Platform baseline policy (DEV) | `PLATFORM` | `ENFORCE` | Caps `security.session_timeout_min` at **max 1440** (minutes) | **Platform only** — row in `cfg.policies`; category `PLATFORM` | **Ceiling on one key**, not a general lock catalogue. No separate “locked” column. Colleges do not inherit a college copy; they are denied platform mutation (US-029). | IADM-02 lists/drafts policies (`ConfigDomainService.listPolicies` / policy drafts). **NOT FOUND:** other services reading this policy_code by name | **No** — platform security baseline; R04 must not grant or widen platform policy |

One draft row references this `policy_code` in `cfg.config_drafts`.

### Every configuration key held today

**How “level today” is decided:** operational storage of the effective published value (if any) + whether any institute/college row exists. `allowed_scopes` is reported as a catalogue hint only.

**How “locked / inherited” is decided:**  

- **Locked:** explicit lock flag or policy that forbids college change — **lock flag NOT FOUND**; only the session-timeout **max** rule exists.  
- **Inherited:** no college/institute value → consumers use platform published value or definition default.  
- College-admin additionally **freezes** every catalogue key from college `setting_values` writes.

| Setting key | Plain meaning | Catalogue `allowed_scopes` | Level **today** (where stored) | Locked or inherited by platform policy? | Services that read it (evidence) | Sensible to delegate to R04? |
|---|---|---|---|---|---|---|
| `attendance.min_pct` | Minimum attendance % for exam eligibility | `{INSTITUTE,COLLEGE}` | **Platform only** — in VER-007 payload; **0** `setting_values` | Not locked by a named policy rule. Effectively **inherited from platform** (published 75). College writes frozen by catalogue membership. | IADM-02 (catalogue / versions / consumer). CADM-01 **lists** catalogue keys for desk display (not a mutating consumer). **NOT FOUND:** other Java services reading this key by name | **Yes (candidate)** — academic college rule; scopes already hint COLLEGE; low platform blast radius |
| `exam.grace_marks_max` | Maximum grace marks per result | `{INSTITUTE,COLLEGE}` | **Platform only** — VER-007; **0** scoped values | Not locked by policy rule. Inherited from platform (published 5). Catalogue-frozen at college write path | IADM-02 only (by name). CADM-01 lists catalogue. **NOT FOUND:** other named readers | **Yes (candidate)** — college academic operations; not used by IADM-01/03/04 |
| `fees.late_fee_grace_days` | Grace days before late fee | `{INSTITUTE,COLLEGE}` | **Platform only** — VER-007 (value **9**); **0** scoped values | Not locked by policy rule. Inherited from platform. Catalogue-frozen at college write path | IADM-02 only (by name). CADM-01 lists catalogue. **NOT FOUND:** other named readers | **Yes (candidate)** — college fee operations; scopes hint COLLEGE |
| `security.session_timeout_min` | Idle session timeout (minutes) | `{INSTITUTE,COLLEGE}` | **Platform only** — VER-007 (value **54**); **0** scoped values | Policy **ENFORCE** ceiling **max 1440** on this key (`IADM02_POL_PLATFORM_BASELINE`). Not a full lock-out flag. Inherited from platform. R02 may draft only this key in current matrix logic | **IADM-01** (`Iadm02PlatformDefaultsClient` / `requireKey`). IADM-02. CADM-01 lists catalogue | **No** — security control consumed by institute onboarding; already under platform policy ceiling |
| `iam.delegation.max_validity_days` | Maximum IAM (identity) user-delegation validity in days | `{INSTITUTE}` | **Platform only** — VER-007 (value **90**); **0** scoped values | Not locked by the baseline policy rule set. Inherited from platform. Catalogue-frozen at college write path | **IADM-03** (`Iadm02DelegationDefaultsClient`, `V2DelegationService`, `DelegationGovernanceService`). **IADM-01** consumer defaults when granted. IADM-02 | **No** — platform IAM ceiling; R04 must not raise their own authority window |
| `billing.timezone` | Billing day-boundary timezone (IADM-04 DEMO) | `{PLATFORM}` | **Platform only** — definition default `"Asia/Kolkata"`; **not** in VER-007 payload; **0** scoped values | No lock flag. Definition default used as platform source | **IADM-04** `BillingDomainService` / `BillingLifecycleService` (fail closed if missing) | **No** — platform billing boundary; `PLATFORM` scope only |
| `billing.trial.eligibility` | Who may get a free trial (IADM-04 DEMO) | `{PLATFORM}` | **Platform only** — definition default; not in VER-007 | No lock flag. Definition default | **IADM-04** trial policy list | **No** — commercial platform rule |
| `billing.trial.duration_days` | Free trial length in days (IADM-04 DEMO) | `{PLATFORM}` | **Platform only** — definition default `30`; not in VER-007 | No lock flag. Definition default | **IADM-04** (+ onboarding UI reads trial policy via BFF) | **No** — commercial platform rule |
| `billing.trial.conversion_mode` | When trial conversion invoice is raised (IADM-04 DEMO) | `{PLATFORM}` | **Platform only** — definition default; not in VER-007 | No lock flag. Definition default | **IADM-04** trial policy list | **No** — commercial platform rule |
| `billing.grace.days` | Subscription grace days after missed renewal (IADM-04 DEMO) | `{PLATFORM}` | **Platform only** — definition default `7`; not in VER-007 | No lock flag. Definition default | **IADM-04** lifecycle jobs (fail closed if missing) | **No** — platform billing enforcement |
| `billing.renewal.reminder_days` | Renewal reminder lead time in days (IADM-04 DEMO) | `{PLATFORM}` | **Platform only** — definition default `14`; not in VER-007 | No lock flag. Definition default | **IADM-04** lifecycle / trial policy | **No** — platform billing operations |
| `billing.renewal.auto_invoice` | Whether renewal auto-raises an invoice (IADM-04 DEMO) | `{PLATFORM}` | **Platform only** — definition default `true`; not in VER-007 | No lock flag. Definition default | **IADM-04** trial policy list | **No** — platform billing operations |

### Profile fields (not in cfg — needed for catalogue mix)

IADM-02 **cfg** does **not** store college profile fields. CADM-01 reads them from **`core.colleges`** (and shows them as read-only until delegation exists). Listed here only because the owner first catalogue must include **at least one profile field** (addendum US-035 / US-046).

| Profile field (CADM-01 name) | Plain meaning | Stored where | Level today | Locked / inherited | Sensible to delegate to R04? |
|---|---|---|---|---|---|
| `website` | College public website URL | `core.colleges.website` | College **row** exists; edit path fail-closed (contract pending) | Not an IADM-02 policy lock; CADM shows Unavailable / delegation not confirmed | **Yes (candidate)** — low-risk public contact |
| `email` | College contact email | `core.colleges.email` | College row field; edit fail-closed | Same | **Yes (candidate)** — contact detail |
| `phone` | College contact phone | `core.colleges.phone` | College row field; edit fail-closed | Same | **Yes (candidate)** — contact detail |
| `displayName` / `name` | College display name | `core.colleges.name` | College identity; edit fail-closed | Same | **Cautious** — identity field; higher misuse risk than website |
| `legalName` | Legal name | `core.colleges.legal_name` | College identity; edit fail-closed | Same | **Cautious / prefer no** for first catalogue — legal identity |
| `collegeCode` / `code` | Stable college code | `core.colleges.code` | College identity | Same | **No** for first catalogue — identifier |

---

## Recommended first catalogue (3–5 low-risk items)

**Status:** Draft for owner approval only. Not applied. Prior recommended list: **NOT FOUND** (see top). Final owner record, when approved, belongs in `DELEGABLE_CATALOGUE_DECISION.md` per IADM-02-US-035 (**that file also NOT FOUND** today).

**Did the cfg inspection change the recommendation?** There was no prior file to change. Relative to a naive “delegate everything with COLLEGE in `allowed_scopes`” reading, this inspection **narrows** the list: exclude security/IAM/billing; prefer one contact profile field plus 1–2 academic/fee settings that are catalogue-scoped to COLLEGE but still platform-only in storage today.

| # | Item key | Kind | Plain meaning | Why low-risk for a first catalogue |
|---|---|---|---|---|
| 1 | `website` | Profile field (CADM-01 / `core.colleges`) | College public website | Contact/public info; not security, billing, or IAM |
| 2 | `fees.late_fee_grace_days` | Setting (`cfg`) | Grace days before late fee | Catalogue already hints COLLEGE; no IADM-01/03/04 named reader found; operational college fee rule |
| 3 | `attendance.min_pct` | Setting (`cfg`) | Minimum attendance % | Catalogue hints COLLEGE; already shown on CADM-01 desks in demos; no platform billing/IAM consumer found |
| 4 | `email` | Profile field (CADM-01 / `core.colleges`) | College contact email | Optional contact; keeps catalogue ≥1 profile + ≥1 setting with spare capacity under the 5-item cap |
| 5 | `exam.grace_marks_max` | Setting (`cfg`) | Maximum grace marks | Optional fifth; same pattern as attendance — **omit** if owner wants a tighter 3–4 item start |

**Explicitly excluded from the first catalogue (with reason):**

| Item | Reason |
|---|---|
| `security.session_timeout_min` | Security; IADM-01 consumes; under ENFORCE policy ceiling |
| `iam.delegation.max_validity_days` | IAM authority ceiling; IADM-03 consumes |
| All `billing.*` keys | `PLATFORM` scope; IADM-04 commercial/ops controls |
| `collegeCode` / `legalName` | Identity / legal fields — not low-risk for first cut |
| The policy `IADM02_POL_PLATFORM_BASELINE` itself | Platform policy, not a college-delegable item |

**Reminder:** even if listed here, a setting that later becomes **Locked by IADM policy** must never be delegable (US-035). Today only a **max** ceiling exists on session timeout — not a lock flag on the recommended items.

---

## Bottom line

- IADM-02 already holds **12** setting definitions, **1** platform policy, drafts/versions, and `cfg.*` keys on **:8100** / `/api/v1/iadm/02`.  
- **No cfg item is college-level today** (zero `setting_values`; publish path is platform; college catalogue writes frozen).  
- Prior `DELEGABLE_CANDIDATES.md` was **NOT FOUND**; this file is the first evidence-based draft, with section **Already in IADM-02 (cfg)** and a **new** 3–5 item first-catalogue recommendation (profile + setting).  
- Owner still must approve the catalogue into `DELEGABLE_CATALOGUE_DECISION.md` before implementation (IADM-02-US-035).

---

*End of report. Stop.*
