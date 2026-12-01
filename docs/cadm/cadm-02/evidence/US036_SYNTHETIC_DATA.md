# CADM-02-US-036 — Synthetic DEV data and removal script

**Date:** 2026-12-01  
**Done level:** partially completed

## Panel 15 inventory (DEV `azulbaxszsqxymqmlwfe`)

| Requirement | Status |
|---|---|
| Institute with two colleges | Reuse existing CampX Architecture Dev Test Institute seed (Step 0) — **not recreated** |
| Staff/faculty on reserved test domain | Yes — invites use `@demo.campxsync.test` via CADM-02 invite in DEV capture mode |
| Completed + not-completed handover | Completed handover exists for demo college; handover-absent covered by DEV `fault=handover-absent` |
| Duplicate-email / last-College-Admin / self-action / ceiling | Exercised in US-021 / US-026 headed demos (not a separate seed pack) |
| Version-conflict pair | US-029 headed demo |
| Auth users only through CADM-02 feature | Yes — capture Auth adapter; no ad-hoc Auth Admin inserts in this story |
| Labelled DEMO + removable | Removal: `node scripts/dev/cadm02_cleanup_demo_invites.mjs` (documents SELECT-only plan; **destructive Auth deletes require owner approval**) |

## Removal script

`scripts/dev/cadm02_cleanup_demo_invites.mjs` lists DEMO invite emails matching `%@demo.campxsync.test` via gateway/list where available and prints a removal checklist. It does **not** hard-delete Auth users without explicit `CAMPX_CADM02_CLEANUP_EXECUTE=true` owner flag (default dry-run).

## Gaps

- Dedicated two-college synthetic fixture pack not newly provisioned this slice (reuse existing DEV seed).
- Hard Auth purge left dry-run unless owner sets execute flag.
