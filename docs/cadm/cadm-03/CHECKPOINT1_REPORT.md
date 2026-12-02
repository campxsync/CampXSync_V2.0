# CADM-03 Checkpoint 1 — STOP for owner

**Date:** 2026-12-02  
**Branch:** `feature/java-backend-integration`  
**Scope authorized so far:** Step 0 + S0 + S1 (DEV only). **S2/S3 not started.** Delegation US-034–038 remain **HOLD B1**.

---

## Plain-language summary

CADM-03 (College Roles & Access Administration) foundation and read desks are built in DEV. Stitch designs for all eight screens exist for your review. Assignment **writes** wait on your Checkpoint 1 decisions (first-release role list B3, and reuse-or-new shared IAM function). Registrar delegation (B1) stays held.

---

## 1. Step 0 findings (US-001)

Full pack: `docs/cadm/cadm-03/STEP0_REPORT.md`

| Topic | Finding |
|---|---|
| IADM-03 V2.0 | **Record-only** — approvals end “recorded, not applied”; writes to `iadm03` schema |
| Legacy V1.4 on :8101 | Assign/revoke/catalogue apply routes still coexist — CADM-03 must never call them |
| Token claims | Gateway re-resolves roles from DB; IADM-03 **not** on per-request path (owner decision 2026-11-23) |
| college-admin :8082 | In-memory role bindings — **not** suitable for reuse |
| Shared IAM assign function for CADM | **NOT FOUND** — recommend **NEW** function |

`docs/AGREEMENT.md` was **NOT FOUND**; used `docs/AGREEMENT_V2.1.md`.

---

## 2. Decision B3 — recommended first-release role list

**Product default until you set values:** allowlist env `CAMPX_CADM03_ALLOWLIST` is **empty** → nothing assignable.

**RECOMMENDATION (not a decision):**

| Code | Role name |
|---|---|
| R08 | HOD (Head of Department) |
| R09 | Program Coordinator |
| R10 | Faculty |
| R11 | Section Coordinator |
| R33 | Admissions Officer |
| R34 | Department Staff |
| R35 | Academic Records Officer |
| R36 | Document Verifier |
| R39 | Faculty Advisor |

Hard excludes remain: R01–R07, R27, R28, R37, R38. Approval-required flags are **TBC** (not in IADM-03 ceiling data today).

**Owner action:** adopt / amend / replace this list; we will set `CAMPX_CADM03_ALLOWLIST` accordingly after your reply.

---

## 3. Reuse-or-new assignment function

| Option | Verdict |
|---|---|
| Reuse college-admin in-memory bindings | Reject |
| Call IADM-03 V1.4 `/grants/assign` | Reject |
| Reuse `plat.assign_college_admin` for all operators | Reject (R04 specialist only) |
| **NEW shared-IAM assignment function** (trusted context, ceiling/scope/tenant inside, CADM-03-only callable) | **RECOMMEND** |

**Owner action:** confirm NEW (recommended) or name an existing verified function to reuse.

---

## 4. Stitch designs for review (US-009)

**Project:** `1979142168471990840` — https://stitch.google.com/projects/1979142168471990840  
**Local pack:** `docs/design/stitch/cadm-03/` (+ `INDEX.md`)

| # | Screen | Folder |
|---|---|---|
| 1 | Access overview | `s01_access_overview/` |
| 2 | Role catalogue | `s02_role_catalogue/` |
| 3 | Assignments list + detail | `s03_assignments/` |
| 4 | New request | `s04_new_request/` |
| 5 | Approval queue | `s05_approval_queue/` |
| 6 | Delegations | `s06_delegations/` |
| 7 | Effective access | `s07_effective_access/` |
| 8 | Access review | `s08_access_review/` |

Each folder has `code.html` + `screen.png`. Required wording “Assigned — takes effect at next sign-in/refresh” is in the prompts/designs.

---

## 5. S0 / S1 status per story

| Story ID | Plain name | Status | Evidence |
|---|---|---|---|
| CADM-03-US-001 | Step 0 evidence pack | Evidence delivered | `STEP0_REPORT.md` |
| CADM-03-US-002 | Service scaffold / gateway / health | API-ready | port **8109**, `/api/v1/cadm/03`, Maven health/HMAC tests |
| CADM-03-US-003 | Additive `cadm03.*` keys | API-ready | `evidence/US003_HASH_PROOF.md` (non-cadm03 hashes MATCH) |
| CADM-03-US-004 | Trusted identity / college scope | API-ready | `CollegeScopeGuard` + tests |
| CADM-03-US-005 | Own schema FORCE RLS | API-ready | `evidence/US005_SCHEMA_RLS.md` |
| CADM-03-US-006 | Ceiling reader (no V1.4) | API-ready | `CeilingReader` + `LegacyV14IsolationScanTest` |
| CADM-03-US-007 | Allowlist mechanism (empty default) | API-ready | `FirstReleaseAllowlist` — values await B3 |
| CADM-03-US-008 | Audit write fail-closed | Partial | Writer scaffolded (`CADM03_*`); live IADM-08 search awaits mutations |
| CADM-03-US-009 | Stitch eight screens | Screen-ready (design) | `docs/design/stitch/cadm-03/` |
| CADM-03-US-010 | Personas | Partial | `PERSONA_MATRIX.md`; R04/R05/R31/R08/R03 in s1 |
| CADM-03-US-011 | Role catalogue desk | Demo-verified | `evidence/s1/DEMO.md` (14/14 headed) |
| CADM-03-US-012 | Assignments list | Demo-verified | `evidence/s1/DEMO.md` |
| CADM-03-US-013 | Assignment detail/history | Screen-ready | Detail route wired; empty history until requests exist |
| CADM-03-US-014 | Effective access | Demo-verified | `evidence/s1/DEMO.md` |
| CADM-03-US-015 | Access overview | Demo-verified | `evidence/s1/DEMO.md` |
| CADM-03-US-016 | R08/R03/R28 refused | Partial | R08+R03 headed PASS; R28 headed not filmed (API refuse covered) |
| CADM-03-US-017…033 | S2/S3 | **Not started** | Awaiting Checkpoint 1 reply |
| CADM-03-US-034…038 | Delegation | **Held** | HOLD B1 |

Build defaults: `docs/cadm/cadm-03/BUILD_DEFAULTS.md`

---

## 6. What we need from you to continue

1. **B3** — set / amend the first-release role allowlist.  
2. **Reuse-or-new** — confirm **NEW** shared-IAM assignment function (recommended) or specify reuse target.  
3. Optional: Stitch design feedback (blocking only if you require design changes before S2 screens that mutate).  
4. **B1** — Registrar delegation issuer (only when ready; keeps US-034–038 held until then).

Reply with decisions; S2/S3 will start only after that. No push performed.
