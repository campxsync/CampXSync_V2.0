# CADM-02-US-037 — Headed demo run for the full checklist

**Date:** 2026-12-02 (PARTIAL consolidated closure refresh)  
**Done level:** partially completed — R08 BLOCKED (D-02/D-04); single mega-film deferred (per-story films cover Panel 15)

## Panel 15 coverage via story demos

| Behaviour | Evidence |
|---|---|
| R04 overview / list / detail / invite / edit / deactivate / reactivate / history | us015–us030 + wave_a/stitch |
| R31 read-only + history refused | us015, us016, us018, us030 |
| R03 denial | us015, us018, us035 |
| R28 denial | us018, us035 |
| Duplicate email neutral | us021 |
| Revoked authority | us032 + wave_c/us032 |
| Partial failure / unknown outcome | us028 |
| Audit / Auth unavailable (fault) | us031, us033 |
| Stale version | us029 |
| Guard rails (self/peer/other/ceiling/last-admin) | us026 wave_b + wave_c |
| Deactivation timing honesty | us023 + `partial_closure/stitch/s05_action_browser.png` |
| Role assignment unavailable | us034 |
| Persona smoke pack | us035 |
| R05 Principal | **PASS** — `evidence/wave_a/r05/` + `partial_closure/stitch/r05_*` |
| R08 HOD | **BLOCKED** — Academic Modules contract + D-04 seed |

## Runner

Individual: `node scripts/demo/cadm02_us0XX_headed.mjs`  
Stitch/persona refresh: `node scripts/demo/cadm02_partial_closure_stitch_headed.mjs`  
A single mega-recording remains deferred to avoid RAM pressure; per-story `.webm` files remain under `docs/cadm/cadm-02/evidence/`.
