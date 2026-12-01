# CADM-02-US-006 — Frontend shell routes

**Date:** 2026-12-01

## Chosen routes (CADM-01 pattern under `/college/...`)

| Screen | Route |
|---|---|
| S01 Overview | `/college/users` |
| S02 User list | `/college/users/list` |
| S03 Account details | `/college/users/[id]` |
| S04 Invite | `/college/users/invite` |
| S05 Account action | `/college/users/[id]/action` |
| S06 Role assignment (unavailable) | `/college/users/roles` |
| S08 History (R04) | `/college/users/history` |
| S07 Action result | Inline result panel (wired with mutations in S4) |

**BFF:** `GET /api/college/users?view=overview|list|detail|history` → gateway `/api/v1/cadm/02/...`  
**Nav:** `college_admin` → User Administration  
**R03:** No CADM-02 desk entry for Institution Admin  
**Mock data:** None — empty / unavailable until S2 service exists
