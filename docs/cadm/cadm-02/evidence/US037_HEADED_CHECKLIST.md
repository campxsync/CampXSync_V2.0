# CADM-02-US-037 — Headed demo run for the full checklist

**Date:** 2026-12-01  
**Done level:** partially completed

## Panel 15 coverage via story demos (already filmed)

| Behaviour | Evidence |
|---|---|
| R04 overview / list / detail / invite / edit / deactivate / reactivate / history | us015–us030 |
| R31 read-only + history refused | us015, us016, us018, us030 |
| R03 denial | us015, us018, us035 |
| R28 denial | us018, us035 |
| Duplicate email neutral | us021 |
| Revoked authority | us032 |
| Partial failure / unknown outcome | us028 |
| Audit / Auth unavailable (fault) | us031, us033 |
| Stale version | us029 |
| Guard rails (self) | us026 |
| Deactivation timing honesty | us023 |
| Role assignment unavailable | us034 |
| Persona smoke pack | us035 |
| R05 Principal | **NOT VERIFIED** — no UI role bucket |
| R08 HOD | **NOT VERIFIED** — no seed |

## Runner

Individual: `node scripts/demo/cadm02_us0XX_headed.mjs`  
Index: this file. A single mega-recording was **not** re-filmed end-to-end in this slice to avoid RAM pressure; per-story `.webm` files remain under `docs/cadm/cadm-02/evidence/us0XX/`.

## Failures

None newly open beyond documented NOT VERIFIED personas.
