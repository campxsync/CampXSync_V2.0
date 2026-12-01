# CADM-02-US-038 — Legacy college-admin-service reconciliation (proposal only)

**Date:** 2026-12-01  
**Done level:** Report delivered  
**Constraint:** No route removed, 410'd, or migrated in this story.

## Proposal table (from Step 0 inventory)

| Legacy surface | Proposal | Reason |
|---|---|---|
| College-admin user list pages | Redirect → `/college/users/list` | CADM-02 S02 owns college-scoped list |
| Invite / create user forms | Redirect → `/college/users/invite` | CADM-02 S04 + Auth adapter |
| Account edit / deactivate | Redirect → `/college/users/[id]` + `/action` | CADM-02 S03/S05 |
| Role assignment UI in legacy | Keep shell; point to `/college/users/roles` unavailable copy | CADM-03 Held (US-040+) |
| Direct Supabase Auth admin calls in legacy | Retire-proposal after CADM-02 Auth adapter proven | Avoid duplicate Auth paths |
| Legacy permission keys without `cadm02.` prefix | Keep until owner migration; CADM-02 keys are additive | US-009 hashes unchanged |

## Traceability

Step 0 report: `docs/cadm/cadm-02/STEP0_REPORT.md`  
No code deletions in this story.

## Owner decision required

Approve redirects / retirement wave before any 410 or route removal.
