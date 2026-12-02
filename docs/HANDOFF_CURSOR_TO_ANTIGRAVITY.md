# Handoff — Cursor to Antigravity

**Date:** 2026-12-02  
**Authoring rule:** facts from `git` and file reads only. Where something was not found: **NOT FOUND**.  
**No passwords or secrets are written in this document.**

### Plain-language glossary (abbreviations)

| Code / term | Plain-language label |
|---|---|
| CADM-01 | College Profile & Configuration (college settings desk) |
| CADM-02 | College User Management (invite / deactivate / roster) |
| CADM-03 | College Roles & Access Administration (role requests / assign / revoke / Registrar delegation) |
| IADM-01…08 | Institute / platform administration modules 01 through 08 |
| IADM-02 | Platform Configuration & Policy (includes college-setting **delegation**) |
| IADM-03 | Identity & Access Governance |
| IADM-08 | Audit, Health & Operations Oversight |
| ACD-01 | Academic Course Management Service (hosts Head-of-Department department-scope contract) |
| R04 | College Admin |
| R05 | Principal |
| R31 | Registrar |
| R08 | Head of Department (HOD) |
| R03 | Institution Admin |
| R28 | Auditor |
| R01 | Super Admin / Platform Admin (where used) |
| B1 | Owner decision: who issues Registrar role-assignment delegation (Option A = College Admin issues it) |
| B3 | First-release assignable-role allowlist |
| FORCE RLS | PostgreSQL forced row-level security |
| `plat.cadm03_*` | Shared IAM assign/revoke functions used only by CADM-03 |
| V1.4 | Older IADM-03 grant HTTP routes (`/grants/assign` etc.) — CADM must not call them |
| Demo-verified | Headed (visible-browser) proof with named evidence files |
| Screen-ready | UI wired; headed film thin or incomplete |
| API-ready | Service/API + automated tests; not claiming full headed film |
| Partial | Built with named gaps |
| Held / HOLD | Explicitly held for a later release or owner decision |
| DEV | Development Supabase project `azulbaxszsqxymqmlwfe` only |

---

## 1. REPO STATE

| Fact | Value |
|---|---|
| Current branch | `feature/java-backend-integration` |
| Ahead of `origin/feature/java-backend-integration` | **8** commits (before this handoff commit) |
| Working tree clean? | **No** — modified tracked files + many untracked evidence/design/classpath artifacts |
| `stash@{0}` | Present: `On design/ui-redesign-pass: pre-merge: set aside doc noise (not redesign)` |

### Unpushed commits (every hash), grouped by module

**CADM-03 — College Roles & Access**

| Hash | Plain-language label |
|---|---|
| `63cd2f5` | CHANGES S4: B1 Registrar delegation follow-through, `plat.cadm03_*` EXECUTE lockdown, negatives pack, CSV strict status words |
| `a64f5b0` | B1 Registrar delegation stories US-034…038 (issue / assign-inside / revoke / view) |
| `ccedd67` | Live apply→revoke proof and `cadm03` schema grants for `authenticated` |
| `2382bd6` | S4 close-out US-039…042 and partial closures |
| `d0aca5a` | Shared IAM assign/revoke + S2/S3 request/approval/apply workflow |
| `a75767e` | S1 read desks UI, BFF, headed persona proof |
| `1fb904b` | S0 foundation service, schema, keys, Stitch pack |

**CADM-02 / ACD-01 (Head of Department department scope)**

| Hash | Plain-language label |
|---|---|
| `3de3b8c` | HOD department-scope contract Option 1 with fail-closed limited view (CADM-02 + ACD-01) |

**CADM-01 — College Profile**  
Unpushed commits in the current 8-commit ahead window: **NOT FOUND** (none of the eight tip commits are CADM-01-labelled). Older CADM-01 work may already be on origin; tip history beyond the ahead window was not fully inventoried here.

**IADM-02 college-setting delegation**  
Unpushed commits in the current 8-commit ahead window: **NOT FOUND**. Owner phrase `APPROVED IADM-02-DELEGATION` is already recorded in `PROGRESS.md` (2026-11-30); that work’s tip commits are not among these eight.

**Anything else in the eight**  
Only the CADM-03 seven + the one CADM-02/ACD-01 commit above.

### `stash@{0}` holds (file names only)

`docs/handover/CURSOR_START_HERE.md`, several `docs/iadm/iadm-06/evidence/us028/R01_*.png`, `docs/project-control/PROGRESS.md`, `docs/user-stories/IADM-08-user-stories.csv` (13 files, docs noise set aside before a redesign merge).

### Working tree (dirty) — high level

Tracked modifications include CADM-02 gap/evidence/CSV docs and some `classpath.txt` files. Large untracked trees include Stitch exports, CADM-01/02/IADM evidence dumps, and service `classpath.txt` files. **Do not treat untracked dumps as committed truth.**

---

## 2. APPROVALS STILL PENDING

Nothing is pushed until the owner says so.

| Approval phrase | What it covers |
|---|---|
| `APPROVED CADM-03-S4` (or `CHANGES CADM-03-S4: …`) | Accept or rework the CADM-03 Checkpoint-1 → S4 + CHANGES pass (B1 Option A, security lockdown, negatives, CSV). Source: `docs/prompts/NEXT_TASK.md`, `docs/handover/CURSOR_START_HERE.md`. |
| `APPROVED CADM-01` / `APPROVED CADM-01 COMMIT` | CADM-01 S2 / CHANGES close-out still listed as awaiting these phrases in `PROGRESS.md` (section “CADM-01 S2 save pack” / “CHANGES CADM-01”). Push still not authorized there. |
| CADM-02 Final Seven / close-out owner review | `PROGRESS.md` and Final Seven report ask for owner review; **exact phrase like `APPROVED CADM-02-FINAL-SEVEN` — NOT FOUND** in `NEXT_TASK.md`. Treat as “owner review / approval before push.” |
| Push authorization | Explicit owner instruction required for any `git push`. |

Already recorded (not pending): `APPROVED IADM-02-DELEGATION` (2026-11-30); CADM-03 Checkpoint 1 B3 allowlist + NEW shared-IAM function (owner reply in session).

---

## 3. RUNNING THE STACK

**Start:** `powershell -ExecutionPolicy Bypass -File scripts/dev/start_stack.ps1`  
**Health check:** `scripts/dev/check_stack.ps1`  
**Stop (supervisor first):** `scripts/dev/stop_stack.ps1`  
**Fast single-service restart:** `scripts/dev/restart_service.ps1 <name>` — includes `cadm-03` → port **8109**.

### Ports as built in `start_stack.ps1` (IADM / CADM)

| Service | Port |
|---|---:|
| Next.js UI | 3000 |
| API Gateway | 8080 |
| Institute Admin (IAM Path C / ADM-01) | 8081 |
| IADM-01 Tenant Lifecycle | 8099 |
| IADM-02 Platform Configuration | 8100 |
| IADM-03 Identity Access | 8101 |
| IADM-04 Billing Entitlements | 8102 |
| IADM-05 Data Governance | 8103 |
| IADM-06 Platform Analytics | 8104 |
| IADM-07 Security Compliance | 8105 |
| IADM-08 Audit Health Ops | 8106 |
| CADM-01 College Profile | 8107 |
| CADM-02 User Management | 8108 |
| CADM-03 Roles & Access | **8109** |

Also launched by the same script (non-exhaustive): STM-06 Documents **8098**, STM-01/07 Student Domain **8093**, STM-04 Lifecycle **8096**, ACD-03 Subject **8085**, ACD-06 Attendance **8088**, ACD-10 Analytics **8092**.

### What failed last time (session facts)

- `start_stack.ps1` was **aborted / terminated by user** after a successful ready check; supervisor then stopped.
- After abort, `check_stack` showed most listeners **down**; **CADM-03 :8109** remained healthy from a **manual** relaunch.
- Earlier agent restarts that piped through `Select-Object -Last N` appeared hung (PowerShell buffering). Manual relaunch pattern used: stop listener on **8109**, `mvn compile`, start `Cadm03Application` with `-Dcampx.cadm03.allowlist=…`.

### Services missing from `start_stack.ps1` (examples)

| Service | Note |
|---|---|
| Admissions (STM-02) **8094** | **NOT FOUND** in `start_stack.ps1` |
| Enrollment (STM-03) **8095** | **NOT FOUND** in `start_stack.ps1` |
| Guardian (STM-05) **8097** | **NOT FOUND** in `start_stack.ps1` |
| ACD-01 course-management | **NOT FOUND** in `start_stack.ps1`; CADM-02 Final Seven carry-over says launch separately on **8083** with Postgres persistence for S2S |

---

## 4. PERSONAS AND SECRETS

Credentials live only in repo-root **`.env.audit`** (file **FOUND**). **Do not print or commit passwords.**

| Role code | Plain-language label | Test-session role key | Env var names (no values) |
|---|---|---|---|
| R04 | College Admin | `college_admin` | `COLLEGE_ADMIN_EMAIL` / `COLLEGE_ADMIN_PW` |
| R05 | Principal | `principal` | `PRINCIPAL_EMAIL` / `PRINCIPAL_PW` |
| R31 | Registrar | `registrar` | `REGISTRAR_PILOT_EMAIL` / `REGISTRAR_PILOT_PW` |
| R08 | Head of Department | `hod` | `HOD_EMAIL` / `HOD_PW` |
| R03 | Institution Admin | `institution_admin` | `INSTITUTION_ADMIN_EMAIL` / `INSTITUTION_ADMIN_PW` |
| R28 | Auditor | `auditor` | `AUDITOR_EMAIL` / `AUDITOR_PW` |

Also commonly used in stack docs: Platform Admin (`platformadmin…` / `PLATFORM_ADMIN_*` — exact var names: see `.env.audit`; not re-listed here), Faculty, Student. CADM-03 matrix: `docs/cadm/cadm-03/PERSONA_MATRIX.md`.

---

## 5. PER-MODULE STATUS AND CARRY-OVER

### CADM-03 — College Roles & Access

| Item | Path / value |
|---|---|
| Strict CSV Status counts | **Demo-verified 30** / **Partial 9** / **Screen-ready 1** / **API-ready 2** / **HOLD 0** (`CampXSync_CADM-03_User_Stories.csv` column Status) |
| Report | `docs/cadm/cadm-03/evidence/CHANGES_S4_REPORT.md` |
| Evidence root | `docs/cadm/cadm-03/evidence/` (s1, s2, s4, live, b1, negatives, SECURITY_*) |
| User-story CSV | `docs/user-stories/CampXSync_CADM-03_User_Stories.csv` |
| Carry-over register | `docs/cadm/cadm-03/evidence/CARRY_OVER_REGISTER.md` |

### CADM-02 — College User Management

| Item | Path / value |
|---|---|
| Counts (Final Seven report reconciliation) | **COMPLETE 38** / **PARTIAL 0** / **N/A 1** / **HELD 3** (US-040…042) — `docs/cadm/cadm-02/CADM-02_FINAL_SEVEN_STORY_CLOSURE_REPORT.md` §F. Note: CSV cells still use mixed words (`completed` / `partially completed` / `HOLD`); working tree has **uncommitted** CSV edits. |
| Reports | `CADM-02_FINAL_SEVEN_STORY_CLOSURE_REPORT.md`, `CLOSE_OUT_REPORT.md`, wave A/B/C reports under `docs/cadm/cadm-02/` |
| Evidence | `docs/cadm/cadm-02/evidence/`, `final_seven/evidence/`, wave folders |
| User-story CSV | `docs/user-stories/CampXSync_CADM-02_User_Stories.csv` |
| Carry-over | Final Seven §G (no separate `CARRY_OVER_REGISTER.md` — **NOT FOUND** as a named file) |

### CADM-01 — College Profile

| Item | Path / value |
|---|---|
| CSV Status counts | **Demo-verified 25** / **API-ready 4** / **Partial 1** / **Screen-ready 1** / **Report delivered 3** / **DEFERRED 1** |
| Report | `docs/cadm/cadm-01/CLOSE_OUT_REPORT.md` |
| Evidence | `docs/cadm/cadm-01/evidence/` |
| User-story CSV | `docs/user-stories/CampXSync_CADM-01_User_Stories.csv` |
| Carry-over highlights | US-007 Partial (effective college view); FORCE RLS on `core.colleges` still false (`FORCE_RLS_CORE_COLLEGES_REPORT.md`) |

### IADM-02 college-setting delegation (addendum US-033…048)

| Item | Path / value |
|---|---|
| CSV Status counts (addendum file) | **Demo-verified 3** / **API-ready 8** / **Report delivered 2** / **partially completed 2** / **DEFERRED 1** |
| Close-out | `docs/iadm/iadm-02/DELEGATION_CLOSE_OUT.md` |
| Evidence | `docs/iadm/iadm-02/evidence/delegation/` |
| User-story CSV | `docs/user-stories/CampXSync_IADM-02_College_Delegation_Addendum_Stories.csv` |
| Carry-over | US-042 renew Partial; Stitch pack for delegation **not delivered** (named in close-out) |

---

## 6. CADM-03 PROOF PASS (next job — not done)

Personas / credentials: `.env.audit` + `docs/cadm/cadm-03/PERSONA_MATRIX.md`.  
Test/demo scripts already present: `scripts/demo/cadm03_*.mjs`, evidence under `docs/cadm/cadm-03/evidence/`.  
Allowlist / shared IAM: `BUILD_DEFAULTS.md`, `US027_SHARED_IAM.md`, `SECURITY_PLAT_EXECUTE.md`.

| Story | Plain-language gap |
|---|---|
| US-023 | Inactive-account headed path not filmed |
| US-028 | Unconfirmed with a **stopped IAM / dependency** fault demo not run |
| US-029 | Live concurrent assign/revoke race not filmed |
| US-030 | Access only after confirmation **including token refresh end-to-end in a browser** not proven |
| US-025 | Principal approve queue — **headed** Principal approve proof thin (`Screen-ready`) |
| US-026 | Principal reject with reason — **API-ready**; headed reject thin |
| US-037 | Registrar revokes **only** own-delegation assignments — **API-ready**; headed film thin |
| US-013 | Assignment history display thin |

**CADM-02 US-042** (“access only after role confirmed”) stays held / Partial until **CADM-03 US-030** is Demo-verified (`CARRY_OVER_REGISTER.md`).

Also still Partial (not in the owner’s “exact list” but in CSV): US-008 IADM-08 desk, US-009 Stitch sign-off, US-033 validity window, US-041 close-out residual.

---

## 7. OTHER OPEN ITEMS

| Item | Notes |
|---|---|
| IADM-08 audit desk `persistence=none` | IADM-08 task — shared `CADM03_*` rows exist; platform audit UI does not list them |
| CADM-03 Stitch side-by-side sign-off | Owner owed (US-009 Partial) |
| CADM-01 | Await `APPROVED CADM-01` / COMMIT; US-007 Partial; FORCE RLS on `core.colleges` open |
| IADM-02 delegation | Renew US-042 Partial; Stitch pack not delivered |
| CADM-02 | Owner review of Final Seven; ACD-01 not in `start_stack.ps1`; HELD US-040…042 (role request / ceiling / access-after-confirm — linked to CADM-03) |
| Dirty working tree / stash | Large untracked evidence; `stash@{0}` still holds redesign-noise docs |
| Older PROGRESS stops | Historical “await APPROVED IADM-06 / IADM-08” sections may be stale relative to later commits — verify before acting |

---

## 8. WORKING RULES TO KEEP

1. Strict status words only: **Demo-verified / Screen-ready / API-ready / Partial / Held** (plus Report delivered / DEFERRED where already used).
2. Headed (visible-browser) proof with **named** evidence files under the module `evidence/` folder.
3. No new infrastructure or tools without owner approval.
4. Local commits only; **no push** without explicit owner authorization.
5. No repeated fix rounds — finish, record carry-over, move on.
6. Additive permission keys only; hash proof that existing (non-module) keys/grants are unchanged.
7. CADM never calls older IADM-03 **V1.4** assign/revoke HTTP routes.
8. New shared-IAM functions `plat.cadm03_assign_role` / `plat.cadm03_revoke_role` are callable only by **`service_role`** (CADM-03 switches to that role for those calls); `authenticated` must not EXECUTE them.
9. DEV database only: Supabase ref `azulbaxszsqxymqmlwfe`. Never production.
10. Stop stack via `stop_stack.ps1` (kill supervisor first).

---

## 9. WHERE THINGS LIVE

| Artifact | Path |
|---|---|
| Agreement | `docs/AGREEMENT_V2.1.md` (`docs/AGREEMENT.md` — **NOT FOUND**) |
| Progress ledger | `docs/project-control/PROGRESS.md` |
| Start here / handover | `docs/handover/CURSOR_START_HERE.md` |
| Next task | `docs/prompts/NEXT_TASK.md` |
| This handoff | `docs/HANDOFF_CURSOR_TO_ANTIGRAVITY.md` |
| CADM-01 blueprint | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CampXSync_CADM-01_Detailed_Blueprint_V1.2.md` |
| CADM-02 blueprint | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CampXSync_CADM-02_Detailed_Blueprint_V1.1.md` |
| CADM-03 blueprint | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-03_Detailed_Blueprint_V1.2.md` |
| CADM-01 CSV | `docs/user-stories/CampXSync_CADM-01_User_Stories.csv` |
| CADM-02 CSV | `docs/user-stories/CampXSync_CADM-02_User_Stories.csv` |
| CADM-03 CSV | `docs/user-stories/CampXSync_CADM-03_User_Stories.csv` |
| IADM-02 delegation CSV | `docs/user-stories/CampXSync_IADM-02_College_Delegation_Addendum_Stories.csv` |
| RBAC matrix (referenced) | `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` |
| Agents / toolchain notes | `AGENTS.md` |
| Local secrets (do not commit) | `.env.audit` |

---

*End of handoff. Antigravity: start at §2 approvals and §6 CADM-03 proof pass; do not push without the owner.*
