# CADM-02-US-002 — Stitch design-system inventory

**Story:** CADM-02-US-002 — Reuse the Stitch design system and the CADM-01 / IADM look  
**Date:** 2026-12-01  
**Rule:** Do not create a new design language. CADM-02 must look like another CampXSync college desk.

---

## 1. Authoritative design-system sources

| Source | Path | Use for CADM-02 |
|---|---|---|
| Academic Operations Calm Admin (tokens) | `docs/design/stitch/academic_operations_calm_admin/DESIGN.md` | **Primary token sheet** (colours, type, spacing, radius) |
| IADM-06 dense calm admin | `docs/design/stitch/campxsync_iadm_06_dense_calm_admin/DESIGN.md` | Same calm-admin family (platform density sibling) |
| CADM-01 dedicated pack | `docs/design/stitch/cadm-01/` (S01–S06) | **Nearest college-admin sibling** for shell, overview, history, result panels |
| Shared app shell | `docs/design/stitch/shared_app_shell/` | Navigation / chrome conventions |
| Live CADM-01 desk | `frontend/src/app/(dashboard)/college/profile/page.tsx` + `college-desk-chrome.tsx` | Implemented shell, banners, skeletons, testids |

**Do not use as primary:** `lumina_nexus` (different product vibe / higher chroma) as the lead system for CADM-02 screens.

---

## 2. Token summary (from Academic Operations Calm Admin)

### Colour palette

| Role | Token / value |
|---|---|
| Canvas / background | `#f7fafe` / documented operational canvas `#F4F7FB` |
| Surface (panels) | `#ffffff` (`surface-container-lowest`) |
| Inset / toolbar | `#EEF2F6` / `surface-container-low` `#f1f4f8` |
| Primary action | `#0057c3` / container `#1f6feb` |
| Success / verified accent | teal secondary `#006a61` / `#0D9488` family |
| Text | `#181c1f` / slate scale `#0F172A` → `#475569` → `#94A3B8` |
| Borders | outline `#727786` / structural `#E2E8F0` / outline-variant `#c2c6d6` |
| Error | `#ba1a1a` + container `#ffdad6` |
| Forbidden accents | Purple gradients, glow, decorative neon — **omit** |

### Typography

| Role | Font | Notes |
|---|---|---|
| Headlines | **Outfit** 600 | Portal headers, section titles |
| Body / controls / tables | **Inter** 400–600 | Dense ops text |
| Micro labels | Inter `label-sm` ~11px, tracking `0.04em`, often uppercase | Status chips, codes |

CADM-01 HTML also loads Plus Jakarta Sans in places; prefer **Outfit + Inter** for CADM-02 consistency with the calm-admin DESIGN.md.

### Spacing

| Token | Value |
|---|---|
| space-xs … space-xl | 0.25 / 0.5 / 0.75 / 1 / 1.5 rem |
| gutter / margin desktop | 1.5 rem |
| Table/header density | ~32–36px row height |

### Border radius

| Token | Value (calm admin) | CADM-01 Stitch HTML note |
|---|---|---|
| sm / DEFAULT | 0.125–0.25 rem | CADM-01 Tailwind map uses tighter DEFAULT `0.125rem`, lg `0.25rem`, xl `0.5rem` |
| Controls | ~0.75 rem documented for standard buttons/forms in some packs | Match CADM-01 live desk (`rounded-2xl` sections, `rounded-lg` banners) already shipping |

**Decision for CADM-02:** Follow **live CADM-01 desk + CADM-01 Stitch HTML** for radius of sections/banners so sibling screens match in product, not only in DESIGN.md abstract.

---

## 3. Shared UI patterns inventory

| Pattern | Where found | CADM-02 reuse |
|---|---|---|
| Shared navigation / college desk chrome | `college-desk-chrome.tsx`, `shared_app_shell`, CADM-01 S01 | Same College desk shell; add Users nav item only for authorized roles |
| Header / branding | `DeskPageHeader`, CADM-01 S01 overview | College name + active college context always visible |
| Tables | CADM desks (`cadm_students`, `cadm_faculty_directory`), IADM lists | S02 user list |
| Forms | CADM-01 S04 editor; IADM invite forms | S04 create/invite (no password field) |
| Buttons | Primary blue / secondary quiet | Actions only when permission keys allow |
| Badges | Status chips in CADM-01 / IADM | Account status, posture (read-only / limited) |
| Banners | Amber unsaved / rose error / teal success in CADM-01 live | Handover absent, blocked, Auth unavailable |
| Skeleton / loading | CADM-01 `cadm01-loading` | All screens Panel 8 loading |
| Empty states | CADM-01 config empty; list empties across CADM desks | Valid empty; no authorized categories; no search results |
| Error / conflict / failure | CADM-01 S06 result pack | S07 Action Result sibling |
| History list | CADM-01 S05 | S08 history (R04 only) |
| Result panel (no pending) | CADM-01 S06_INDEX (saved/blocked/validation/conflict/failure) | S07 + unknown outcome text required by CADM-02 |

---

## 4. CADM-01 screens (sibling set)

| CADM-01 | Folder | Sibling role for CADM-02 |
|---|---|---|
| S01 Overview | `cadm-01/s01_overview/` | CADM-02 S01 User Administration Overview |
| S02 Profile | `cadm-01/s02_profile/` | CADM-02 S03 details (read/edit fields) |
| S03 Effective config | `cadm-01/s03_effective_config/` | Dense read panels / limited scope |
| S04 Delegated editor | `cadm-01/s04_delegated_editor/` | S04 invite form + S05 actions (gated controls) |
| S05 History | `cadm-01/s05_history/` | S08 User Administration History |
| S06 Results | `cadm-01/s06_*` | S07 Action Result (add **outcome unknown**) |

---

## 5. IADM desks (sibling set)

| Desk family | Examples under `docs/design/stitch/` | CADM-02 borrow |
|---|---|---|
| IADM-01 | `iadm_01_*`, `campxsync_onboard_institute_iadm_01` | Handover language, college context chips |
| IADM-02 | `iadm_02_*`, `campxsync_platform_configuration_iadm_02` | Config density, diagnostics banners |
| IADM-03 | `iadm_03_*`, `campxsync_identity_and_access_iadm_03` | Profile list, invite form patterns (**do not** copy role-grant UI into CADM-02) |
| IADM-08 | `iadm_08_*` | Audit/history presentation without personal values |

---

## 6. Screen-to-sibling mapping (CADM-02 S01–S08)

| CADM-02 screen | Nearest sibling pattern | Primary references |
|---|---|---|
| **S01** User Administration Overview | Overview + posture + nav cards | CADM-01 S01; live `/college/profile` overview |
| **S02** College User List | Dense table + filters + empty/search-empty | `cadm_faculty_directory`, `cadm_students`, IADM-03 profiles list |
| **S03** User Account Details | Key-value profile sections; no secrets | CADM-01 S02 profile; IADM-03 profile detail |
| **S04** Create / Invite User | Minimal invite form (name, email, category) | IADM-03 invite form; CADM-01 S04 editor chrome |
| **S05** Account Action | Gated action panel / confirm-in-place | CADM-01 S04 controls; omit unsupported actions |
| **S06** Role Assignment Request | Unavailable state banner (Release 2 shell only) | IADM deferred-notification / unavailable banners; exact copy: **Role assignment is not available yet** |
| **S07** Action Result | Post-action outcome panel | CADM-01 S06 pack + new **unknown** outcome: **The result could not be confirmed** |
| **S08** User Administration History | Audit metadata table | CADM-01 S05 history; IADM-08 audit |

**R03:** No CADM-02 desk or navigation link (matrix `— after handover`).

---

## 7. Explicit non-goals for visual work

- No new design system or alternate brand palette.
- No password fields, delete/archive/retention/bulk-import controls.
- No R03 CADM-02 desk.
- No invented pending status styling.
- No compliance/certification badges.

---

## 8. US-002 acceptance

| Criterion | Met? |
|---|---|
| Read stitch design system, CADM-01, IADM desks | Yes |
| List tokens (colour, type, spacing, radius) | Yes |
| Map each CADM-02 screen to sibling pattern | Yes |
| Write this inventory under `docs/cadm/cadm-02/evidence/design/STITCH_INVENTORY.md` | Yes |
| No new design system | Yes |

**Next:** CADM-02-US-003 — generate Stitch screens S01–S05 (+ states) under `docs/design/stitch/cadm-02/`.
