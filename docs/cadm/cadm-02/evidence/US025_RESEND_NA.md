# CADM-02-US-025 — Resend an invitation (S05)

**Date:** 2026-12-01  
**Done level:** Not applicable (verified Auth contract does not support resend)

## Evidence

| Check | Result |
|---|---|
| Step 0 / US-014 adapter `resendInvitation` | **NOT_SUPPORTED** (`Cadm02SupabaseAuthAdapter.capabilities()`) |
| UI control for resend | **None** — invite / action desks do not expose a resend button |
| Invented invitation states | **None** |

## Source

- `Cadm02SupabaseAuthAdapter.capabilities()` → `resendInvitation=NOT_SUPPORTED`
- `docs/cadm/cadm-02/STEP0_REPORT.md` Auth table (resend NOT SUPPORTED in verified adapters)

Per story instruction: mark **Not applicable**, not Partial, when the contract does not support resend.
