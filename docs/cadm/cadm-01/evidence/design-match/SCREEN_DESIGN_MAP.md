# CADM-01 Stitch Design Map

This map records the Stitch design source currently used for each CADM-01 screen while S2 save flows remain on hold.

| Screen | CADM-01 meaning | Stitch design source | Notes |
|---|---|---|---|
| S01 | College Profile Overview | `docs/design/stitch/cadm_dashboard` | Shell, hero header, context ribbon, summary-card density. |
| S02 | View / Edit College Profile | `docs/design/stitch/iadm_01_college_detail` | Detail-page layout, metadata cards, section framing. |
| S03 | Effective Configuration | `docs/design/stitch/cadm_governance` | Dense admin table/list treatment, status framing, inspector rhythm. |
| S04 | Delegated Settings Editor | `docs/design/stitch/iadm_03_institution_delegations` | Delegation-focused table + inspector reference only; live save/edit remains on hold pending contract. |
| S05 | Configuration Change History | `docs/design/stitch/iadm_08_platform_audit` | Audit/event list treatment, row density, status chips, reference IDs. |
| S06 | Change Result panel | `NO DESIGN FOUND` | Attempted Stitch generation for an explicit CADM-01 S06 asset timed out in MCP on 2026-11-29; no local exported CADM-01 Stitch asset exists yet. |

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

- CADM-01 remains a single read-side page today, so the side-by-side captures compare one live page against the closest approved Stitch sibling for each section rather than a one-screen-per-route implementation.
- S04 is intentionally not implemented as a live editable screen because the college-delegation contract does not exist yet.
- S06 has no exported local Stitch asset yet; MCP screen generation timed out, so it remains unmapped rather than invented.
