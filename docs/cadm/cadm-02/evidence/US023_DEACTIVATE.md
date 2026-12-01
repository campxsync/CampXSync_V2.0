# CADM-02-US-023 — Deactivate an account (S05)

**Date:** 2026-12-01
**Done level:** partially completed (headed PASS; Auth NOT_SUPPORTED; Stitch deferred)

## Delivery

| Clause | Status |
|---|---|
| Reversible / blocks sign-in only where Auth supports | Honest NOT_SUPPORTED — no fake deactivate |
| Real timing; never claims immediate | Yes — capability banner |
| US-026 guard rails applied | Yes — AccountActionGuardrails before Auth |
| Audited reference + result panel | Yes — idempotencyRef as auditReference |

- Headed: `docs/cadm/cadm-02/evidence/us023/DEMO.md`
