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
| IADM-02-US-036 | Delegation lookup contract for CADM-01 | Platform | **API-ready** | `GET …/consumer/delegation-lookup`; `DELEGATION_CONTRACT.md` six examples |
| IADM-02-US-037 | Effective configuration for a college | Platform | **API-ready** | `GET …/consumer/effective-college-config` four states |
| IADM-02-US-038 | Apply a delegated change | Platform | **DEFERRED** | No delegable setting in first catalogue; profile writes stay CADM-01 |
| IADM-02-US-039 | Grant a delegation to a college | R03 Institution Admin; R01 Super Admin | **Demo-verified** | Headed `evidence/delegation/DEMO.md` (7/7); R01 desk + R03 desk |
| IADM-02-US-040 | Revoke a delegation immediately | R03; R01 | **Demo-verified** | Headed revoke step + API |
| IADM-02-US-041 | See delegations and what is about to expire | R03; R01 | **Demo-verified** | List UI + `expiringSoon` (14 days) |
| IADM-02-US-042 | Renew an expiring delegation | R03; R01 | **API-ready** | `POST …/delegations/{id}/renew` implemented; headed renew control present — **Partial**: renew not separately filmed in US-047 run (revoke path filmed) |
| IADM-02-US-043 | Guard rails | Platform | **API-ready** | Matrix + `denyCollegeAdminAndOthers`; R04 headed unauthorized |
| IADM-02-US-044 | Audit evidence | Platform | **API-ready** | Durable `audit.log_event` on grant/revoke/renew; lookups not audited |
| IADM-02-US-045 | Permission keys for delegation | Platform | **API-ready** | `DELEGATION_KEYS_HASH.json` — existing cfg hashes identical |
| IADM-02-US-046 | DEMO delegations for CADM-01 demo | Implementing agent | **API-ready** | `iadm02_delegation_demo_seed.mjs` / cleanup; `US046_DEMO_SEED.json` |
| IADM-02-US-047 | Headed demo run for delegation | Implementing agent | **Demo-verified (Partial CADM)** | `evidence/delegation/` 7/7 IADM steps. **CADM editable-after-grant not filmed** — CADM still uses `UnavailableDelegationLookup` until hand-off |
| IADM-02-US-048 | Close-out and hand-off to CADM-01 | Implementing agent | **Report delivered** | This file + `DELEGATION_CONTRACT.md` |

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

- Maven `iadm-02-platform-config-service` unit suite: **PASS** (incl. `CollegeDelegationRulesTest`, updated matrix).
- `npx tsc --noEmit` (frontend): **0 errors**.
- Headed US-047: **7/7 PASS** — `docs/iadm/iadm-02/evidence/delegation/DEMO.md`.

---

*End of close-out. Await owner `APPROVED IADM-02-DELEGATION` / `APPROVED IADM-02-DELEGATION COMMIT` as needed; push not authorized by this prompt beyond local commits already allowed.*
