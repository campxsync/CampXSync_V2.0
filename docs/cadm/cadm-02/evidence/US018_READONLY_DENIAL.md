# CADM-02-US-018 — Read-only roles and Institution Admin denial

**Date:** 2026-12-01
**Done level:** partially completed (headed PASS; R05/R08 NOT VERIFIED; Stitch side-by-side deferred)

## Delivery

| Clause | Status |
|---|---|
| R31/R05 no edit/create/deactivate/assign controls | Yes for R31 UI; R05 NOT VERIFIED |
| Direct write refused 403 + blocked record | Yes — BFF 403; Java `requireManagePermission` + `CADM02_ACTION_BLOCKED` |
| R03 no desk/link/selector | Yes — middleware + scope refuse |
| No R28 Auditor CADM-02 desk | Yes — nav absent; route denied |

- Headed: `docs/cadm/cadm-02/evidence/us018/DEMO.md`
