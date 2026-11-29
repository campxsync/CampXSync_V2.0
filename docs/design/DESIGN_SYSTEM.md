# CampXSync Product Design System

**Status:** Phase 1 — source of truth for the product-wide redesign  
**Branch:** `design/ui-redesign-pass`  
**Stitch project:** `6885406045661369731` (CampXSync Product Design System 2026)  
**Stitch design-system id:** `1074580723131611436` (CampXSync Product System)  
**Supersedes for new visual work:** ad-hoc hex in components; cream/navy marketing experiments; purple-on-white Stitch defaults  
**Preserves:** Academic Enterprise Portal desk density; Vibrant Landing public energy (folded into shell variants); all `data-testid` / aria contracts

---

## 1. Brand

| Rule | Detail |
|---|---|
| Wordmark | Text **CampXSync** until a logo asset is chosen |
| Icons | **lucide-react** only (one family everywhere) |
| Tone | Same product across public / portal / admin; desks denser and calmer than marketing |
| Facts | No invented metrics, certifications, testimonials, or features |

---

## 2. Shell variants

| Variant | Use | Density | Chrome |
|---|---|---|---|
| **Public** | `/`, marketing sections on login | Airy | Bright colour accents, purposeful micro-motion, module icons (no empty boxes) |
| **Portal** | Student (R25), Faculty (R32/R10) | Medium | Same tokens; quieter surfaces; clear self-service hierarchy |
| **Admin desk** | Platform Operator (R01), System Admin (R02), Auditor (R28), Institution Admin (R03), College Admin (R04), Registrar (R31) | Dense | Compact tables, sticky filters, calm rail; brand blue/teal not cream/navy marketing |

---

## 3. Colour tokens (CSS)

Implement in `frontend/src/app/globals.css` and map in `tailwind.config.ts`.

| Token | Hex | Use |
|---|---|---|
| `--cx-primary` | `#1F6FEB` | Primary actions, focus rings, active nav |
| `--cx-primary-strong` | `#1557C0` | Hover primary |
| `--cx-secondary` | `#0D9488` | Academic accent, faculty cue |
| `--cx-tertiary` | `#F59E0B` | DEMO / caution accent |
| `--cx-canvas` | `#F4F7FB` | App background |
| `--cx-surface` | `#FFFFFF` | Panels |
| `--cx-ink` | `#0F172A` | Body text |
| `--cx-muted` | `#64748B` | Secondary text |
| `--cx-line` | `#E2E8F0` | Borders |
| `--cx-rail` | `#0B1F3A` | Admin rail (brand navy accent, not cream marketing) |
| `--cx-success` | `#059669` | Success |
| `--cx-warn` | `#D97706` | Warning |
| `--cx-danger` | `#DC2626` | Error / access denied |
| `--cx-info` | `#1F6FEB` | Info |
| `--cx-demo-bg` / `--cx-demo-fg` | `#FFFBEB` / `#92400E` | DEMO banners |
| `--cx-withheld-bg` / `--cx-withheld-fg` | `#F1F5F9` / `#334155` | Policy-withheld |

Legacy aliases (`--navy-*`, `--blue-*`, `--bg`, …) remain mapped to these values so existing classes keep working during surgical reskins.

---

## 4. Typography

| Role | Family | Notes |
|---|---|---|
| Display / page titles | **Outfit** | Public + desk page titles |
| Body | **Inter** | Default; `tabular-nums` for IDs, dates, metrics |
| Labels / chips | **Plus Jakarta Sans** | Status chips, section labels |

Load via `next/font` or existing Google font links — no new font CDN infrastructure.

---

## 5. Spacing, radius, elevation

| Token | Value |
|---|---|
| Space scale | 4 / 8 / 12 / 16 / 24 / 32 / 40 (prefer tight section gaps on desks) |
| Radius input / control | 8px |
| Radius panel | 12px |
| Radius pill chip | 999px only for status chips (not for layout cards) |
| Elevation | Soft: `0 1px 2px rgba(15,23,42,0.06)`, `0 4px 12px rgba(15,23,42,0.06)` |
| Avoid | Large empty vertical gaps; decorative background line art; heavy multi-layer shadows |

---

## 6. Component specs

### Buttons
`primary` | `secondary` | `outline` | `ghost` | `danger` + `isLoading` — keep `Button` API; restyle colours to `--cx-*`.

### Status chips
Use Plus Jakarta labels: Active, Pending, Denied, **DEMO ONLY**, **Withheld by policy** — colours from semantic tokens.

### Banners (must keep copy prominence)
| Kind | Required prominence |
|---|---|
| info | Blue strip |
| warning | Amber strip |
| DEMO | Amber DEMO strip — exact product strings (`DEMO ONLY`, `DEMO values`, etc.) |
| policy-withheld | Slate strip + suppression reason text unchanged |
| access-denied | Red strip |

### Tables
- **Dense:** 32–36px row height (admin)
- **Comfortable:** 44px row height (portal)
- Sticky header; filter bar above; pagination below

### Forms & wizards
Clear step indicator; inline validation; no invented helper claims.

### States
`empty` | `loading` (skeleton) | `stale` | `unavailable` | `error` — reuse/extend `empty-state` / `error-state`.

### Dialogs / tabs / filters / pagination
Keyboard focus visible; aria labels preserved; lucide icons for prev/next.

---

## 7. Responsive & accessibility

- Breakpoints: existing Tailwind defaults (`md` sidebar collapse already present).
- Focus: `ring-2` on `--cx-primary`.
- Contrast: ink on canvas/surface AA; DEMO amber text on DEMO bg.
- Motion: purposeful only; honour `prefers-reduced-motion`.
- Touch: ≥44px targets on mobile portal controls.

---

## 8. Implementation mapping (frontend)

| Spec | Code target |
|---|---|
| Tokens | `frontend/src/app/globals.css` |
| Tailwind map | `frontend/tailwind.config.ts` |
| Buttons/inputs/cards/badges | `frontend/src/components/ui/*` |
| Shells | `frontend/src/components/shell/*` |
| Landing (public variant) | `frontend/src/components/landing/*` — keep DEMO placeholder rules |

**Do not paste Stitch HTML into pages.** Stitch screens are visual reference only.

---

## 9. Stitch reference screens

| Screen | Stitch screen id | Canvas |
|---|---|---|
| Component Spec Board (admin shell + components) | `46e14ddb6c004217bc41f0a6bb4ca4bb` | https://stitch.google.com/projects/6885406045661369731?node-id=46e14ddb6c004217bc41f0a6bb4ca4bb |
| Public marketing shell | `e20cd6d813844c27bbd13583ac4d67ae` | https://stitch.google.com/projects/6885406045661369731?node-id=e20cd6d813844c27bbd13583ac4d67ae |
| Student portal shell (R25) | `b59a6b3f376e417ca54b0ca9dc6804e6` | https://stitch.google.com/projects/6885406045661369731?node-id=b59a6b3f376e417ca54b0ca9dc6804e6 |

Direct PNG download from Stitch file URLs returned **401 Unauthorized** without Stitch session cookies — use Canvas links above for visual review. Local before/after evidence will live under `docs/design/evidence/<area>/` from headed runs.

Apply system to screens:  
`stitch edit screen <screen-id> --project 6885406045661369731 --design-system 1074580723131611436`

---

## 10. Rejected Stitch suggestions (not in user stories / invent facts)

| Suggestion from Stitch | Why rejected |
|---|---|
| SOC-2 Type II / FERPA / NAAC / NIRF compliance badges on marketing | Invented certifications — must not appear in product UI |
| “Instant Multi-Campus Deployment” trust chips | Invented marketing claim |
| FERPA Section 9 wording on policy-withheld banner sample | Invented legal citation — real product uses story-defined suppression reasons only |
| Fake student “Alex Rivera”, invented fee/attendance KPIs on portal reference | Reference DEMO only — live student pages keep real API data / existing DEMO labels |
| Suggesting new modules (Statutory Audit Desk, LDAP sync product screens) | Outside story backlog; design deferred |
| Purple secondary from older Vibrant Landing project | Owner + product rules: avoid purple-on-white; use teal secondary |
