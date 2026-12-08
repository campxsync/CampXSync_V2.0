# CADM-02-US-036 — Synthetic DEV data and removal script

**Date:** 2026-12-02 (PARTIAL consolidated closure)  
**Done level:** completed — inventory + dry-run removal checklist verified

## Panel 15 inventory (DEV `azulbaxszsqxymqmlwfe`)

| Requirement | Status |
|---|---|
| Institute with two colleges | Reuse existing CampX Architecture Dev Test Institute seed |
| Staff/faculty on reserved test domain | Yes — `@demo.campxsync.test` |
| Completed + not-completed handover | Completed handover for demo college; `fault=handover-absent` |
| Duplicate-email / last-College-Admin / self / ceiling | US-021 / US-026 headed |
| Version-conflict pair | US-029 headed |
| Auth users only through CADM-02 feature | Capture Auth adapter; no ad-hoc Auth Admin inserts |
| Labelled DEMO + removable | Dry-run cleanup lists demo-domain rows |

## Removal script (verified 2026-12-02)

`node scripts/dev/cadm02_cleanup_demo_invites.mjs`

```
List status=200; total=8; demoDomain=3
- …@demo.campxsync.test …
Dry-run only. Set CAMPX_CADM02_CLEANUP_EXECUTE=true after owner approval …
```

Hard Auth deletes remain **owner-gated** and not auto-executed (safety). Inventory + reversible checklist satisfy removable DEMO requirement for Release 1.
