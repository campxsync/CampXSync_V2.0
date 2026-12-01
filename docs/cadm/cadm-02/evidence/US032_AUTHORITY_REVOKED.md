# CADM-02-US-032 — Authority revoked while a screen is open

**Date:** 2026-12-01
**Done level:** partially completed (headed PASS; Stitch side-by-side deferred)

## Delivery

| Clause | Status |
|---|---|
| Revalidate identity / scope / permission / version on mutation | Yes — controller scope + requireManagePermission + version on edit |
| Revoked after load → blocked + safe copy + screen refresh | Yes — CADM02_AUTHORITY_REVOKED + Panel 8 banner |
| Test: load, revoke (DEV fault), act, blocked | Yes — headed invite path |
| Stitch side-by-side | Deferred |

- Headed: docs/cadm/cadm-02/evidence/us032/DEMO.md
