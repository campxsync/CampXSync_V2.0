# CADM-01 Stitch inventory (PART A.1) — 2026-11-30

## Shared design system (reuse; do not recreate)

| Asset | Path / id | Role |
|---|---|---|
| Product design system doc | `docs/design/DESIGN_SYSTEM.md` | Tokens, fonts, shell variants |
| Shared app shell | `docs/design/stitch/shared_app_shell/` (`code.html`, `screen.png`) | Admin rail, top bar, density |
| Stitch project | `6885406045661369731` — CampXSync Product Design System 2026 | Authoritative product system |
| Stitch design-system id | `1074580723131611436` | Bound theme for product work |
| CADM-01 Design Pack project | `6612063462076726814` | Target pack for S01–S06 generation (screens were empty at inventory time) |

## College-level / CADM sibling desks (related, not CADM-01 S01–S06)

| Folder | Use for CADM-01 |
|---|---|
| `cadm_dashboard` | College portal dashboard — **not** S01 Profile Overview |
| `cadm_governance` | Governance / settings-style dense table — sibling reference only |
| `cadm_security`, `cadm_audit`, `cadm_documents`, `cadm_lifecycle`, `cadm_enrollment`, `cadm_guardians`, `cadm_students`, `cadm_departments`, `cadm_batches`, `cadm_faculty_directory`, `cadm_timetable`, `cadm_attendance`, admissions desks | Other college desks; not CADM-01 profile/config screens |
| `cadm_account_provisioning` | Staff account-link desk; out of CADM-01 S01–S06 scope |

## IADM desks useful as visual siblings (not CADM-01 designs)

| Folder | Relevance |
|---|---|
| `iadm_01_college_detail` | College detail framing for profile-like sections |
| `iadm_03_institution_delegations` | Delegation table + inspector rhythm (S04 reference) |
| `iadm_08_platform_audit` | Audit/history list treatment (S05 reference) |
| `iadm_01_institution_profile`, `iadm_02_*`, other `iadm_*` | Institute/platform desks; visual consistency only |

## CADM-01 screen → design mapping (after generation)

| Screen | Meaning | Stitch design | Verdict |
|---|---|---|---|
| S01 | College Profile Overview | `docs/design/stitch/cadm-01/s01_overview/` (project `6612063462076726814`, screen `b22cc6bd…`) | **Design found + exported** |
| S02 | View / Edit College Profile | `docs/design/stitch/cadm-01/s02_profile/` (screen `8e15ddf3…`) | **Design found + exported** |
| S03 | Effective Configuration | `docs/design/stitch/cadm-01/s03_effective_config/` (screen `ad912ce6…`) | **Design found + exported** |
| S04 | Delegated Settings Editor | `docs/design/stitch/cadm-01/s04_delegated_editor/` (screen `250e9451…`) | **Design found + exported** (live save HOLD) |
| S05 | Configuration Change History | `docs/design/stitch/cadm-01/s05_history/` (screen `a466d4d6…`) | **Design found + exported** |
| S06 | Change Result panel (5 outcomes) | `docs/design/stitch/cadm-01/s06_{saved,blocked,validation,conflict,failure}/` + `S06_INDEX.md` | **Design found + exported** (Stitch MCP/CLI 2026-11-30) |

Side-by-sides: `S01_overview_side_by_side.png`, `S02_profile_side_by_side.png`, `S03_effective_config_side_by_side.png`, `S05_history_side_by_side.png`.
