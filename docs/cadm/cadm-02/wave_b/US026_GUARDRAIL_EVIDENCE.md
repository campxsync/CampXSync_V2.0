# CADM-02 Wave B — US-026 Guardrail Evidence

**Date:** 2026-12-02  
**Headed runner:** `node scripts/demo/cadm02_wave_b_us026_guardrails_headed.mjs`  
**Evidence:** `docs/cadm/cadm-02/evidence/wave_b/us026/`  
**Unit:** `AccountActionGuardrailsTest` — **6/6 PASS** (Wave B Maven slice)

---

## Acceptance criteria map

| # | Criterion | Unit | Prior headed | Wave B headed |
|---|---|---|---|---|
| 1 | Cannot act on self | PASS | `us026/01_self_guard_blocked.png` | `wave_b/us026/05_self_guard_blocked.png` **PASS** |
| 2 | Last remaining College Admin | PASS (`refusesLastCollegeAdmin`) | thin | **SKIPPED_STRUCTURAL** (see below) |
| 3 | Ceiling roles R01/R02/R03 | PASS (`R03` unit); R01/R02 set-covered | Wave A R03 **desk** film | `04_r03_ceiling_refused.png` **PASS** (R03 desk). **Still thin:** R04 → in-scope ceiling **target** Panel 6 film |
| 4 | Other college | PASS (`refusesOtherCollege`) | thin | `03_other_college_blocked.png` **PASS** (runtime code `CADM02_GUARD_TARGET_NOT_FOUND` — college-scoped load; copy: “not in your college scope”) |
| 5 | DEFAULT no peer College Admin | PASS | thin | `01_peer_admin_blocked.png` **PASS** (`CADM02_GUARD_PEER_ADMIN`) |
| 6 | Refusal explains why | PASS | yes | yes (S07 blocked panel + code) |

---

## Wave B headed result

**PASS (5/5 actionable)** — see `evidence/wave_b/us026/DEMO.md`

| Step | Result | Detail |
|---|---|---|
| Peer College Admin refused | PASS | Target `ba77b8f7-…` (`dev.admin@campxsync.test`); code `CADM02_GUARD_PEER_ADMIN` |
| Peer target unchanged | PASS | Detail still shows ACTIVE; no success |
| Other-college refused | PASS | Target `c33a407e-…0002` (other college); blocked without mutation |
| R03 ceiling/desk refused | PASS | `/access-denied?reason=forbidden` |
| Self-guard regression | PASS | `CADM02_GUARD_SELF` |
| Last-admin headed | SKIPPED_STRUCTURAL | See §Last-admin |

Screenshots: `01_peer_admin_blocked.png`, `02_peer_admin_unchanged.png`, `03_other_college_blocked.png`, `04_r03_ceiling_refused.png`, `05_self_guard_blocked.png` + `video/`.

---

## Other-college runtime nuance

`AccountActionGuardrails.OTHER_COLLEGE` is unit-proven when a loaded profile has a mismatched `collegeId`.

Live lifecycle path loads the target with **actor college scope** (`profiles.findById(tenant, college, id)`). Cross-college IDs therefore surface as **`CADM02_GUARD_TARGET_NOT_FOUND`** (“That account is not in your college scope.”) before OTHER_COLLEGE can fire. Both refuse the action and do not mutate — AC (4) met on screen.

---

## Last-admin headed blocker (structural)

`LAST_ADMIN` fires when target is a College Admin, `activeCollegeAdminCount <= 1`, and actor ≠ target.

Under Release-1 matrix, only R04/`COLLEGE_ADMIN` holds `cadm02.users.manage`. That actor is counted in `countActiveCollegeAdmins`. On a college with exactly one admin, the only manageable admin target is **self** → `SELF` wins first.

Therefore a same-college last-admin headed film for a **different** target requires a manage-capable actor **not** counted as College Admin — which would invent permissions. Wave B refuses that.

**Proof retained:** `AccountActionGuardrailsTest.refusesLastCollegeAdmin`.

---

## Classification impact

US-026 remains **PARTIAL** until owner accepts unit-only last-admin **or** authorizes a synthetic manage-without-COLLEGE_ADMIN fixture for headed film.

Peer / other-college / ceiling / self are now screen-proven in Wave B.
