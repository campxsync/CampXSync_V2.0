# IADM-02 College Setting Delegation — Close-out (US-048)

**Module:** IADM-02 — Platform Configuration & Policy (extension)  
**Date:** 2026-11-30  
**DEV only:** `azulbaxszsqxymqmlwfe`  
**Service:** port **8100**, gateway **`/api/v1/iadm/02`**  
**Push:** not authorized / not performed  

### Plain-language glossary

| Term | Meaning |
|---|---|
| API-ready | Service/API + automated tests; not claiming headed film |
| Demo-verified | Headed recorded run with named evidence |
| Report delivered | Required markdown report written |
| DEFERRED | Explicitly skipped for this release (US-038) |
| Partial | Built with honest gaps named below |

---

## Addendum CSV status (copy)

Source file: `docs/user-stories/CampXSync_IADM-02_College_Delegation_Addendum_Stories.csv`  
(Do **not** modify the original 32-row IADM-02 backlog.)

| Story ID | Story name | Role / actor | Status | Evidence |
|---|---|---|---|---|
| IADM-02-US-033 | Step 0 inventory of IADM-02 for college delegation | Implementing agent | **Report delivered** | `docs/iadm/iadm-02/DELEGATION_STEP0.md` |
| IADM-02-US-034 | Delegation records (one college, one item, no wildcards) | Platform | **API-ready** | Migration `20261130120000_iadm02_college_delegation.sql` + rollback; `US034_RLS_CROSS_INSTITUTE.json`; unit `CollegeDelegationRulesTest` |
| IADM-02-US-035 | Delegable catalogue | Platform | **API-ready** | OWNER-APPROVED catalogue website/email/phone; lock column `locked_against_college_change`; seeded locks on security/IAM/billing |
| IADM-02-US-036 | Delegation lookup contract for CADM-01 | Platform | **API-ready** (+ elevate documented) | `GET …/consumer/delegation-lookup`; `DELEGATION_CONTRACT.md`; elevate Java change + policy hash `evidence/ELEVATE_LOOKUP_POLICY_HASH.json` |
| IADM-02-US-037 | Effective configuration for a college | Platform | **API-ready** | `GET …/consumer/effective-college-config` four states; R04 view via additive `cfg.effective.college.view` (`EFFECTIVE_COLLEGE_VIEW_KEYS_HASH.json`) |
| IADM-02-US-038 | Apply a delegated change | Platform | **DEFERRED** | No delegable setting in first catalogue; profile writes stay CADM-01 |
| IADM-02-US-039 | Grant a delegation to a college | R03 Institution Admin; R01 Super Admin | **Demo-verified** | Headed `evidence/delegation/DEMO.md` (7/7); R01 desk + R03 desk |
| IADM-02-US-040 | Revoke a delegation immediately | R03; R01 | **Demo-verified** | Headed revoke step + API |
| IADM-02-US-041 | See delegations and what is about to expire | R03; R01 | **Demo-verified** | List UI + `expiringSoon` (14 days) |
| IADM-02-US-042 | Renew an expiring delegation | R03; R01 | **partially completed** | Renew API + desk control filmed (`05a_r01_renew.png`, msg “Renewed until …”). **Partial by owner request** — not elevated to Demo-verified; CSV remains `partially completed` |
| IADM-02-US-043 | Guard rails | Platform | **API-ready** | Matrix + `denyCollegeAdminAndOthers`; R04 headed unauthorized |
| IADM-02-US-044 | Audit evidence | Platform | **API-ready** | Durable `audit.log_event` on grant/revoke/renew; lookups not audited |
| IADM-02-US-045 | Permission keys for delegation | Platform | **API-ready** | `DELEGATION_KEYS_HASH.json` — existing cfg hashes identical |
| IADM-02-US-046 | DEMO delegations for CADM-01 demo | Implementing agent | **API-ready** | `iadm02_delegation_demo_seed.mjs` / cleanup; `US046_DEMO_SEED.json` |
| IADM-02-US-047 | Headed demo run for delegation | Implementing agent | **Demo-verified (Partial CADM)** | `evidence/delegation/` **8/8** IADM steps (includes US-042 renew). **CADM editable after grant** now demonstrated via live CADM-01 adapter — see `docs/cadm/cadm-01/evidence/DEMO_S2.md` (**15/15**) and `R04_us018_saved.png`. **Renew delegation not filmed** remains open (US-042 partially completed). **Delegation Stitch pack not delivered** remains open. |
| IADM-02-US-048 | Close-out and hand-off to CADM-01 | Implementing agent | **Report delivered** | This file + `DELEGATION_CONTRACT.md` + `evidence/REVIEW_PROOF.md` |

---

## Pre-approval review proofs (owner gate)

Evidence: `docs/iadm/iadm-02/evidence/REVIEW_PROOF.json` (**13/13 PASS**).

| Gate | Result |
|---|---|
| (1) US-042 renew marked partial + filmed | CSV/`DELEGATION_CLOSE_OUT` = **partially completed**; film `05a_r01_renew.png` |
| (2) College/institute from verified token, not body | Gateway strips client `X-Tenant-Id`/`X-College-Id`; spoof query/headers → `LOOKUP_UNAVAILABLE` / effective-config 503. Cross-institute: R03 grant/revoke denied; R03 list leakedCount=0; R03 effective-config no DEMO leak |
| (3) Locked keys refused at API | `security.session_timeout_min`, `iam.delegation.max_validity_days`, `billing.timezone`, `billing.grace.days` → **403** `IADM02_DELEGATION_LOCKED` |
| (4) CADM stub denies by default | Historical gate at approval time; **superseded** — CADM-01 now uses live `HttpIadm02DelegationLookup` (see CADM `DEMO_S2.md`) |
| (5) Counts | IADM-02 unit suite green after CHANGES; headed film **8/8**; review proof **13/13** |

### CHANGES CADM-01 follow-up (2026-12-01)

1. **Elevate on lookup (Java only):** `CollegeDelegationService.lookup` always `RESET ROLE` after verified headers. **No RLS policy DDL.** Policy hash before=after `6cf720ce6e5dcfc7dfaf2685243adc14` — `evidence/ELEVATE_LOOKUP_POLICY_HASH.json`. Live R04 proof: `evidence/CADM_CHANGES_PROOF.json`.
2. **Effective config for R04:** additive `cfg.effective.college.view` (COLLEGE_ADMIN / PRINCIPAL / REGISTRAR). Existing cfg hashes unchanged — `evidence/EFFECTIVE_COLLEGE_VIEW_KEYS_HASH.json`. CADM-01 removed local compose fallback.
3. **Open (unchanged):** Renew delegation not filmed (US-042 partial); delegation Stitch pack not delivered.

Stitch pack: **not delivered** (open). Push: **not performed** for this CHANGES pack.

---

## Lock marker choice (US-035 / Step 0)

**Chosen:** additive boolean `cfg.setting_definitions.locked_against_college_change NOT NULL DEFAULT false`.  
Wave A `platform_locked` was **NOT FOUND** on DEV. Additive-only — not a blocker.

---

## R03 screen placement (US-039 DEFAULT)

**Chosen:** `/institution/configuration/delegations` on the Institution Admin desk (existing institution chrome).  
R01: `/platform/configuration/delegations` on Platform Configuration desk.

---

## Design-match

Existing Platform Configuration / Institution desk tokens reused. Stitch pack under `docs/design/stitch/iadm-02-delegation` was **not completed in this session** (generation agent did not return files). Screens follow the shared desk system already used by IADM-02. **Partial** for dedicated Stitch side-by-side packs.

---

## Hand-off — exactly what CADM-01 must change

1. Replace `UnavailableDelegationLookup` with a gateway-signed HTTP adapter to  
   `GET /api/v1/iadm/02/consumer/delegation-lookup?itemKey=…`  
   forwarding verified `X-Tenant-Id` and `X-College-Id` (never body authority).
2. Consume `GET /api/v1/iadm/02/consumer/effective-college-config` for desk states  
   (College-managed / Inherited from IADM / Locked by IADM policy / Unavailable).
3. After `DELEGATED_VALID`, CADM-01 writes its own profile fields on `core.colleges`  
   (website / email / phone). Do **not** call an IADM apply API — US-038 is deferred.
4. Keep fail-closed for every non-`DELEGATED_VALID` outcome, including LOOKUP_UNAVAILABLE.
5. Re-run CADM headed save film after the adapter is live.

---

## Migrations listed (with rollback)

| Forward | Rollback |
|---|---|
| `database/migrations/20261130120000_iadm02_college_delegation.sql` | `database/migrations/20261130120000_rollback__iadm02_college_delegation.sql` |

Applied on DEV via Supabase migration `iadm02_college_delegation`.

---

## Tests

- Maven `iadm-02-platform-config-service` unit suite: **20/20 PASS** (`CollegeDelegationRulesTest` 6, `ConfigPermissionMatrixTest` 7, `ConfigValidationTest` 4, `PlatformConfigScaffoldTest` 3).
- CADM-01 `DelegationLookupTest`: **2/2 PASS** (stub deny-by-default).
- Headed US-047 (+ US-042 renew): **8/8 PASS** — `docs/iadm/iadm-02/evidence/delegation/DEMO.md`.
- Review proof script: **13/13 PASS** — `docs/iadm/iadm-02/evidence/REVIEW_PROOF.md`.

---

*Owner `APPROVED IADM-02-DELEGATION` (2026-11-30). CADM-01 S2 save pack Demo-verified (`docs/cadm/cadm-01/evidence/DEMO_S2.md`). CHANGES CADM-01 (2026-12-01) recorded above. Local commits only for CHANGES; push not authorized unless owner says so. Open: renew film; delegation Stitch pack.*
