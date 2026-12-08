# CADM-02 Wave C Final — US-026 Ceiling-on-Target Evidence

**Date:** 2026-12-02  
**DEV:** `azulbaxszsqxymqmlwfe`

---

## Remaining criterion addressed

R04 College Admin attempts a lifecycle action against an **in-college target carrying a ceiling role** (R01/R02/R03 / INSTITUTION_ADMIN / PLATFORM_ADMIN) → refuse with `CADM02_GUARD_CEILING`; target unchanged.

Prior Wave B filmed R03 **desk** access-denied; this film is R04 → **ceiling target** on the action panel.

---

## Synthetic fixture

| Field | Value |
|---|---|
| Actor | College Admin test-session (`70a8ffae-…` / campxsync) |
| Target | `11111111-9e05-0000-0000-000000000001` (`faculty.a1@demo.campxsync.test`) |
| College | `a000…0002` |
| Temporary assignment | `cafebabe-0000-4000-8000-00000000c026` → `INSTITUTION_ADMIN` (`e7c07b05-…`) |
| Baseline role | `FACULTY` (`a000…0093`) retained |
| Restore | DELETE temporary assignment only |

---

## Results

| Check | Result | Evidence |
|---|---|---|
| Headed deactivate refused | **PASS** | Copy: “You cannot act on accounts at or above the college-admin authority ceiling.” |
| Error code | **PASS** | `CADM02_GUARD_CEILING` (screen Code: CAD…) |
| Target status unchanged | **PASS** | Still `ACTIVE` after refuse |
| Fixture restored | **PASS** | Temp assignment deleted; only `FACULTY` remains |
| Other College Admins | **PASS** | No peer assignment changes |

Demo: `docs/cadm/cadm-02/evidence/wave_c/us026_ceiling/DEMO.md`  
Screens: `01_ceiling_target_before.png`, `02_ceiling_target_blocked.png` + `video/`

---

## Companion rails (already evidenced)

| Rail | Evidence |
|---|---|
| Last-admin | `evidence/wave_c/us026/` + `wave_c/US026_LAST_ADMIN_EVIDENCE.md` |
| Peer / other-college / self | `evidence/wave_b/us026/` |
| Unit | `AccountActionGuardrailsTest` |

---

## Stitch

No new Stitch screen was fabricated. If CSV still requires a Stitch side-by-side for Panel 6, that residual remains documentation-only unless an existing Stitch reference is cited from the design index.

---

## Status recommendation

With last-admin + ceiling-on-target headed PASS and prior peer/self/other-college films: **propose COMPLETE** for US-026 Release-1 guardrails.  
If owner treats Stitch side-by-side as mandatory AC, keep **PARTIAL** for Stitch-only residual.
