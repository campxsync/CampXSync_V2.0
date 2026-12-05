# ACD Wave C — Stitch Design Pack

**Stitch project:** `13444990894092674507` (ACD Wave C Calendar & Learning Resources)  
**Date:** 2026-12-05  
**Functional authority:** ACD Build Plan Wave C + Owner Decisions V1.1 + ACD-07 / ACD-08 story CSVs  
**Tokens:** CampXSync institutional ERP (primary `#0057c3`, surface `#f7fafe`, Outfit/Inter, ROUND_FOUR)

| Screen | Stitch ID | Canvas | Implemented route |
|---|---|---|---|
| College Academic Calendar Desk | `272bd6c0732e4f5ab25ad15db9b2cb4c` | [open](https://stitch.google.com/projects/13444990894092674507?node-id=272bd6c0732e4f5ab25ad15db9b2cb4c) | `/college/academic-calendar` |
| College Learning Resources Desk | `e959240fd8a44809b7c6b1713f6fa24f` | [open](https://stitch.google.com/projects/13444990894092674507?node-id=e959240fd8a44809b7c6b1713f6fa24f) | `/college/learning-resources` |

**Roles:** College Admin desk (temporary R04 write deviation until G-R04-01). Gateway → Academic Calendar (:8089) / Learning Resources (:8090).

**Permission notes:** Calendar roots/events/working-days use `acd01.*`; term planning uses `acd09.*`. Learning Resources use `lms07.*` only (not CADM-05 `/college/resources`).

**States required:** empty, loading, success list, validation error, authorization denied, service unavailable.
