# CADM-01 Stitch Design Map

Dedicated CADM-01 designs generated 2026-11-30 into Stitch project `6612063462076726814` (CADM-01 Design Pack) using Blueprint V1.2 Part C, then exported under `docs/design/stitch/cadm-01/`. Shared Product Design System tokens reused; no second design system invented. S2 save flows remain on hold.

| Screen | CADM-01 meaning | Stitch design source | Notes |
|---|---|---|---|
| S01 | College Profile Overview | `docs/design/stitch/cadm-01/s01_overview/` | Generated screen `b22cc6bd…`; live page rebuilt to header + dual posture banners + 3-column identity/delegation/nav. |
| S02 | View / Edit College Profile | `docs/design/stitch/cadm-01/s02_profile/` | Generated screen `8e15ddf3…`; read-only field cards retained. |
| S03 | Effective Configuration | `docs/design/stitch/cadm-01/s03_effective_config/` | Generated screen `ad912ce6…`; four states with text labels retained. |
| S04 | Delegated Settings Editor | `docs/design/stitch/cadm-01/s04_delegated_editor/` | Generated screen `250e9451…`; live editable editor **HOLD** (contract pending) — design asset only. |
| S05 | Configuration Change History | `docs/design/stitch/cadm-01/s05_history/` | Generated screen `a466d4d6…`; shared audit list retained. |
| S06 | Change Result panel | **NO DESIGN FOUND** | Stitch generate returned `CLARIFICATION_REQUIRED` / timeout again; not invented. |

## Shared design-system references

- `docs/design/stitch/shared_app_shell`
- `docs/design/DESIGN_SYSTEM.md`
- `docs/design/CURRENT_DESIGN_AUDIT.md`

## Token comparison outcome

The app-wide CampXSync tokens in `frontend/src/app/globals.css` already align with the shared Stitch design system for:

- primary, secondary, tertiary, canvas, surface, ink, muted, line colours
- Outfit, Inter, and Plus Jakarta Sans typography families
- 8px and 12px radius usage
- soft shadow style for desk cards

One shared-token gap was corrected during this pass:

- `frontend/src/components/ui/badge.tsx` now uses CampXSync semantic token variables for badge states instead of hard-coded hex-only colours.

## Side-by-side evidence

- `S01_overview_side_by_side.png`
- `S02_profile_side_by_side.png`
- `S03_effective_config_side_by_side.png`
- `S05_history_side_by_side.png`

## Deliberate differences

- Live product keeps the existing CampXSync admin shell/nav (not the invented Stitch side-nav items such as “Catalog Sync” / “Scheduling Rosters” / fake FERPA claims — blueprint forbids inventing capabilities).
- CADM-01 remains one read-side route (`/college/profile`) with in-page sections matching S01–S03/S05; not separate routes per Stitch screen.
- Stitch screens use placeholder college names (e.g. North Valley); live page uses real DEV college data.
- S04 design exists; live editable editor remains HOLD until the IADM college-delegation contract exists.
- S06 still **NO DESIGN FOUND** (Stitch refused/timed out); no invented result-panel chrome beyond current refuse-save messages.
- DEV fault switch remains on the live page for demo states (not in Stitch).
