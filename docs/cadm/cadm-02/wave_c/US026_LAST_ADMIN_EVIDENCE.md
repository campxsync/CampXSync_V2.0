# CADM-02 Wave C — US-026 Last-Administrator Evidence (C4)

**Date:** 2026-12-02  
**Owner decision:** Synthetic DEV fixture authorized  
**Headed:** `node scripts/demo/cadm02_wave_c_us026_last_admin_headed.mjs` → **PASS**

---

## Fixture

| Item | Value |
|---|---|
| College | `a0000000-0000-0000-0000-000000000002` |
| Actor (ACTIVE College Admin) | `70a8ffae-…` (`campxsync@gmail.com`) |
| Peer synthetic target | `ba77b8f7-…` (`dev.admin@campxsync.test`) |
| Fixture | Peer status temporarily `INACTIVE` (still holds `COLLEGE_ADMIN` role) → `countActiveCollegeAdmins = 1` |
| Restore | Peer status restored to `ACTIVE` (`active_admins = 2`) |

---

## Results

| Check | Result |
|---|---|
| Backend refusal | `CADM02_GUARD_LAST_ADMIN` |
| Browser | `02_last_admin_blocked.png` — “You cannot act on the last remaining active College Admin.” |
| Action not successful | PASS |
| Guardrail not weakened | PASS |
| Fixture restored | PASS |

Demo: `docs/cadm/cadm-02/evidence/wave_c/us026/DEMO.md`

---

## US-026 rail status after Wave C

| Rail | Screen evidence |
|---|---|
| Self | Wave A / Wave B |
| Last admin | **Wave C** |
| Peer admin | Wave B |
| Other college | Wave B |
| Ceiling R03 desk | Wave A/B |
| Ceiling R04→target | Still thin |
| Stitch side-by-side | Deferred |

**Classification:** US-026 remains **PARTIAL** (ceiling-on-target + Stitch).
