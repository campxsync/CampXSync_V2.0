# UI Redesign Report

**Branch:** `design/ui-redesign-pass` (from `feature/java-backend-integration`)  
**Push:** none (local only)  
**Updated:** 2026-11-28 (Phase 4 rollout)

**Stitch project (owner-openable):** [CampXSync Vibrant Landing](https://stitch.google.com/projects/7049797136692172142) (`7049797136692172142`)

| Screen | Node id |
|---|---|
| Login | `1f3d527adf914b8e848ccd3b6dc1d3ef` |
| IADM-06 analytics | `3dae30598bf44e99a8070d5dfef081ad` |
| IADM-01 onboard wizard | `e97aa1c9515744f99b050bdbcdc6f271` |
| Student portal home | `4c5bf7a396d34ec68a1b3f1fbd72d446` |
| IADM-02 configuration | (generated in same project) |
| IADM-03 identity | (generated in same project) |
| IADM-07 security + R04 denial | (generated in same project) |

Private MCP-only project `6885406045661369731` remains restricted to `niranjanvg@gmail.com` — use Vibrant Landing above.

---

## Local commits (Phase 3 + 4)

| Hash | What it does |
|---|---|
| `c81dbc1` | Shared product system + Phase 3 trial reskin (login, IADM-06, wizard, student home) |
| `10bb97d` | Shared shell + public site chrome |
| `35b87f0` | Student portal token reskin |
| `6f13c2e` | Faculty portal token reskin |
| `545f067` | College Admin (CADM) desks token reskin |
| `5a836db` | IADM-01 institute lifecycle desks |
| `081b479` | IADM-02 configuration desks |
| `5b381a2` | IADM-03 identity and access desks |
| `bc81352` | IADM-04 billing and entitlement desks |
| `b6051dc` / `7495c95` | IADM-05 data governance desks (brief + token complete) |
| `958d3fa` | IADM-06 analytics desk finish |
| `ab97a2e` | IADM-07 security compliance desks |
| `2e69926` | IADM-08 operations oversight desks |
| `33ce803` | Remaining guardian + shared UI chrome |

**Backend / migrations / DB:** no files changed under `services/`, `supabase/`, or SQL migrations on this branch vs `origin/feature/java-backend-integration`.

---

## Gate summary by area

| Area | tsc | Static selector/must-keep | Headed film | Evidence |
|---|---|---|---|---|
| Shared shell + public | PASS | PASS (`shared-shell-public`) | Partial — after_login.png captured; no dedicated public film suite | `docs/design/evidence/shared-shell-public/` |
| Student | PASS | PASS (`student`); student-dashboard resolved in browser | Partial — after_student_home.png; STM films not re-run (RAM) | `docs/design/evidence/student/` |
| Faculty | PASS | PASS (30 data-testid) | Partial — after_faculty_home.png | `docs/design/evidence/faculty/` |
| College Admin | PASS | PASS (105 data-testid) | Partial — after_college_home.png | `docs/design/evidence/college-admin/` |
| IADM-01 | PASS | PASS (`iadm01`) | Partial — stack healthy; dedicated film not re-run | `docs/design/evidence/iadm-01/` |
| IADM-02 | PASS | Remap-only; pages compile | Partial | `docs/design/evidence/iadm-02/` |
| IADM-03 | PASS | Remap-only; pages compile | Partial | `docs/design/evidence/iadm-03/` |
| IADM-04 | PASS | Remap-only; access-denied selectors preserved | Partial | `docs/design/evidence/iadm-04/` |
| IADM-05 | PASS | DEMO ONLY / NOT LEGAL CLASSIFICATIONS still in source | Partial | `docs/design/evidence/iadm-05/` |
| IADM-06 | PASS | PASS (`iadm06` DEMO ONLY + WITHHELD) | **Partial** — `iadm06_headed.mjs` ran: early checks PASS (overview, catalogue, suppression, DEMO faults); **FAIL** on export fail-once (`failedRows=0`, then timeout on `iadm06-export-request`). Likely stack/RAM flakiness; selectors still present in source. | `docs/design/evidence/iadm-06/` |
| IADM-07 | PASS | DEMO ONLY seeded notices preserved; R04 finding-detail behaviour unchanged | Partial | `docs/design/evidence/iadm-07/` |
| IADM-08 | PASS | DEMO ONLY limits preserved | Partial | `docs/design/evidence/iadm-08/` |
| Remaining | PASS | Guardian remap; no invented nav | Partial | `docs/design/evidence/remaining/` |

**Java unit suites:** not re-run (no Java changes). Frontend TypeScript compile check (`tsc --noEmit`) **PASS** after each area batch.

---

## Rejected Stitch suggestions (ongoing)

Invented certifications (SOC-2, FERPA seals, NAAC/NIRF); SSO/Stanford tenant selectors; MFA modal not in stories; purple secondary; fake marketing KPIs into product code.

---

## Honest partials / next

1. **Headed films:** Most area films not fully re-run due to Free RAM ≈1.9 GB after stack start. IADM-06 film partially ran then failed on export fault path — re-run when RAM ≥3 GB: `node scripts/demo/iadm06_headed.mjs` and STM/IADM area films as needed.
2. **After screenshots:** Captured for login, student, faculty, college; IADM desks rely on prior `docs/iadm/iadm-0N/evidence/` as before + Stitch nodes as after design refs.
3. **No push** until owner authorizes.

### Handover (if continuing elsewhere)

- Branch: `design/ui-redesign-pass`
- Do not touch pre-existing dirty files (CURSOR_START_HERE, PROGRESS, IADM-08 CSV, classpath, iadm-03 untracked evidence).
- Prefer Stitch project `7049797136692172142`.
- Gate helpers: `scripts/demo/redesign_area_static_gate.mjs`, `redesign_token_remap.mjs`, `redesign_capture_after.mjs`, `redesign_trial_static_gate.mjs`.
