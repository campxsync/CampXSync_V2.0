# ACD Wave B — Stitch Design Pack

**Stitch project:** `5404825188994489287` (ACD Wave B Curriculum & Assessment Desks)  
**Date:** 2026-12-05  
**Functional authority:** ACD Build Plan Wave B + Owner Decisions V1.1 + user-story CSVs  
**Tokens:** CampXSync institutional ERP (primary `#0057c3`, surface `#f7fafe`, Outfit/Inter, ROUND_FOUR)

| Screen | Stitch ID | Canvas | Implemented route |
|---|---|---|---|
| College Curricula Desk | `17d7906bb5ea412a8c5d05dd2b32351f` | [open](https://stitch.google.com/projects/5404825188994489287?node-id=17d7906bb5ea412a8c5d05dd2b32351f) | `/college/curricula` |
| College Assessment Mapping Desk | `792a0fa80e7b43aea55866f5cb3ec04f` | [open](https://stitch.google.com/projects/5404825188994489287?node-id=792a0fa80e7b43aea55866f5cb3ec04f) | `/college/assessments` |

**Roles:** College Admin desk (temporary R04 write deviation until G-R04-01). Gateway → Curriculum (:8084) / Assessment Mapping (:8091).

**States required:** empty, loading, success list, validation error, authorization denied, service unavailable.
