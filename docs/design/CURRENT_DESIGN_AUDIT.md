# Current Design Language Audit

**Branch:** `design/ui-redesign-pass`  
**Generated:** 2026-11-28 (Step 0)  
**Purpose:** Baseline before extending (not blank-slate replacing) the product visual system.

---

## 1. What ships in code today

### 1.1 CSS variables (`frontend/src/app/globals.css`)

Cool navy/blue institutional palette (owner disliked cream/navy *marketing* treatment; admin desks still use this navy shell):

| Token | Value | Role |
|---|---|---|
| `--navy-950` / `--navy-900` / `--navy-700` | `#081629` / `#0B1F3A` / `#12315C` | Sidebar, formal headers |
| `--blue-600` / `--blue-500` / `--blue-100` | `#1F6FEB` / `#3B82F6` / `#E8F0FE` | Primary actions, focus |
| `--ink` / `--muted` / `--line` / `--surface` / `--bg` | `#1B2433` / `#6B7688` / `#E3E8EF` / `#FFFFFF` / `#F6F8FB` | Text & canvas |
| `--success` / `--warn` / `--danger` / `--info` | green / amber / red / blue | Semantic feedback |
| Role cues | platform navy, college blue, faculty teal, student slate | Subtle role chrome |

Dark-mode class variants exist; product desks are predominantly light.

### 1.2 Tailwind (`frontend/tailwind.config.ts`)

- Maps the CSS variables into `navy`, `blue`, `ink`, `muted`, `line`, `surface`, `bg`, semantic colours.
- Font stack: **Inter** + system fallbacks only.
- Radii: `input` 8px, `card` 12px.
- Icon family in shell/UI: **lucide-react** (consistent today).

### 1.3 Shared components (`frontend/src/components/`)

| Folder | Contents |
|---|---|
| `ui/` | `button`, `input`, `card`, `badge`, `stat-card`, `empty-state`, `error-state` — hard-coded hex often duplicates tokens |
| `shell/` | Navy sidebar (`#0B1F3A`), topbar, breadcrumbs — dense admin chrome |
| `landing/` | `campx-story-landing.tsx` — **separate** marketing language (Space Grotesk / Sora display, bright colourful story layout, DEMO placeholders for metrics) |
| `portal/`, `preferences/`, `auth/` | Student aggregate + preference chrome |

**Gap:** Marketing landing and signed-in desks do not yet share one token package. Redesign must unify under one product system while keeping desks denser/calmer than marketing.

### 1.4 Owner landing decisions already in product

From `campx-story-landing.tsx` and branch `feature/landing-page-redesign`:

- Bright, colourful marketing palette; text name **CampXSync** as logo placeholder.
- Module/external system icons (no empty boxes).
- Fake metrics replaced by clearly marked demonstration placeholders.
- No stock campus photo; subtle illustration direction preferred.
- Avoid large vertical gaps / decorative background lines / boxy marketing cards.

---

## 2. Prior Stitch / design-system assets

### 2.1 Stitch Canvas projects (this session)

| Project title | Stitch project id | Notes |
|---|---|---|
| CampXSync Vibrant Landing | `7049797136692172142` | Light; Outfit + Inter + Plus Jakarta Sans; primary `#2563eb`, secondary violet, tertiary pink — **bright marketing** |
| CampXSync Landing Story | `7817694790683403950` | Dark Space Grotesk story variant (superseded by bright preference) |
| CampXSync Student Portal | `11886203668946748260` | Academic Enterprise Portal alignment; Inter; cool `#F6F8FB` canvas |
| School Management Portal | `15460457334126087688` | Older experimental |

### 2.2 Academic Enterprise Portal (student work)

Documented in `docs/student-dashboard/evidence/PHASE_2_DESIGN_REPORT.md`:

- Design system asset id: `assets/b29f81f5ffb9427d951d68efa103a469` ("Academic Enterprise Portal").
- Tokens match current `globals.css` navy/blue/Inter system.
- Exported HTML/PNG for documents, corrections, address, dashboard under `docs/student-dashboard/evidence/design-specs/`.

### 2.3 Other design notes (non-Stitch)

- `docs/design/STM-08_ACADEMIC_HISTORY_DESIGN_NOTE.md`
- `docs/design/STM-09_SERVICE_REQUESTS_DESIGN_NOTE.md`
- `docs/design/IAM_DELEGATION_ADAPTER_DESIGN_NOTE.md`  
  (behaviour/architecture notes — **not** visual system sources for Stitch prompts.)

### 2.4 Trial / login redesign screenshots

`docs/trial/screenshots/login_redesign/` — desktop/mobile login + role dashboards after an earlier visual pass.

---

## 3. Tension to resolve in Phase 1

| Source | Direction | Status |
|---|---|---|
| Landing (owner) | Bright, colourful, minimal animation, named placeholders | Keep for public shell |
| Academic Enterprise Portal / desks | Cool navy canvas, Inter, dense tables | Keep density for admin/portal |
| Stitch Vibrant Landing theme | Outfit / Plus Jakarta / violet-pink accents | Marketing-friendly; desks should calm the same brand (same family, lower chroma) |

**Supersede rule for redesign:** One CampXSync design system with **three shell variants** (public, signed-in portal, admin desks) sharing colour/type/radius/icon rules. Academic Enterprise Portal remains the desk density baseline; Vibrant Landing remains the public energy baseline. Neither is discarded; both are folded into `docs/design/DESIGN_SYSTEM.md`.

---

## 4. Accessibility & responsive baseline already present

- Focus rings on buttons/sidebar (`focus-visible:ring-2`).
- 44px min tap targets called out in student design report and some sidebar mobile links.
- `prefers-reduced-motion` kill-switch in `globals.css`.
- `tabular-nums` utility for figures.
- `data-testid` contracts widely used (must survive redesign).

---

## 5. Evidence pointers for “current look”

| Area | Reference |
|---|---|
| Public landing | Live `/` + Vibrant Landing Stitch project |
| Login | `docs/trial/screenshots/login_redesign/01_*.png`, `02_*.png` |
| Student | `docs/student-dashboard/evidence/design-specs/*.png` + `docs/demos/STM-*` |
| IADM desks | `docs/iadm/iadm-0N/evidence/**/*.png` |
| Faculty / college | Trial screenshots + STM demos |
