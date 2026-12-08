---
name: CampXSync IADM-06 Dense Calm Admin
colors:
  surface: '#f8f9ff'
  surface-dim: '#cbdbf5'
  surface-bright: '#f8f9ff'
  surface-container-lowest: '#ffffff'
  surface-container-low: '#eff4ff'
  surface-container: '#e5eeff'
  surface-container-high: '#dce9ff'
  surface-container-highest: '#d3e4fe'
  on-surface: '#0b1c30'
  on-surface-variant: '#424754'
  inverse-surface: '#213145'
  inverse-on-surface: '#eaf1ff'
  outline: '#727786'
  outline-variant: '#c2c6d6'
  surface-tint: '#0059c8'
  primary: '#0057c3'
  on-primary: '#ffffff'
  primary-container: '#1f6feb'
  on-primary-container: '#fffcff'
  inverse-primary: '#afc6ff'
  secondary: '#006a61'
  on-secondary: '#ffffff'
  secondary-container: '#86f2e4'
  on-secondary-container: '#006f66'
  tertiary: '#835200'
  on-tertiary: '#ffffff'
  tertiary-container: '#a46800'
  on-tertiary-container: '#fffdff'
  error: '#ba1a1a'
  on-error: '#ffffff'
  error-container: '#ffdad6'
  on-error-container: '#93000a'
  primary-fixed: '#d9e2ff'
  primary-fixed-dim: '#afc6ff'
  on-primary-fixed: '#001944'
  on-primary-fixed-variant: '#004299'
  secondary-fixed: '#89f5e7'
  secondary-fixed-dim: '#6bd8cb'
  on-secondary-fixed: '#00201d'
  on-secondary-fixed-variant: '#005049'
  tertiary-fixed: '#ffddb8'
  tertiary-fixed-dim: '#ffb95f'
  on-tertiary-fixed: '#2a1700'
  on-tertiary-fixed-variant: '#653e00'
  background: '#f8f9ff'
  on-background: '#0b1c30'
  surface-variant: '#d3e4fe'
typography:
  display:
    fontFamily: Outfit
    fontSize: 32px
    fontWeight: '600'
    lineHeight: 40px
    letterSpacing: -0.02em
  headline-lg:
    fontFamily: Outfit
    fontSize: 24px
    fontWeight: '600'
    lineHeight: 32px
    letterSpacing: -0.015em
  headline-lg-mobile:
    fontFamily: Outfit
    fontSize: 20px
    fontWeight: '600'
    lineHeight: 28px
    letterSpacing: -0.01em
  headline-md:
    fontFamily: Outfit
    fontSize: 18px
    fontWeight: '500'
    lineHeight: 24px
    letterSpacing: -0.01em
  headline-sm:
    fontFamily: Outfit
    fontSize: 15px
    fontWeight: '500'
    lineHeight: 20px
    letterSpacing: 0em
  body-lg:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 20px
  body-md:
    fontFamily: Inter
    fontSize: 13px
    fontWeight: '400'
    lineHeight: 18px
  body-sm:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
  label-md:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '500'
    lineHeight: 16px
    letterSpacing: 0.01em
  label-sm:
    fontFamily: Inter
    fontSize: 11px
    fontWeight: '500'
    lineHeight: 14px
    letterSpacing: 0.02em
  code-inline:
    fontFamily: JetBrains Mono
    fontSize: 11px
    fontWeight: '400'
    lineHeight: 14px
rounded:
  sm: 0.125rem
  DEFAULT: 0.25rem
  md: 0.375rem
  lg: 0.5rem
  xl: 0.75rem
  full: 9999px
spacing:
  gutter: 0.75rem
  gutter-desktop: 1rem
  margin: 1rem
  margin-desktop: 1.5rem
  space-xs: 0.25rem
  space-sm: 0.375rem
  space-md: 0.75rem
  space-lg: 1rem
  space-xl: 1.5rem
---

## Brand & Style

This design system delivers an institutional-grade, privacy-first identity access and suppression management console (IADM-06). Built for technical compliance officers, data platform engineers, and institutional system administrators, the interface balances high-density data ingestion with visual serenity.

### Design Movement: Tactical Minimalist & Dense Calm
The visual approach synthesizes structured enterprise functionalism with a calm, utilitarian layout:
- **Dense Calm Hierarchy:** High information density achieved via compact horizontal footprints, crisp baseline alignment, and strict data hierarchies rather than visual clutter.
- **Strict Anti-Palette Rules:** Deliberate suppression of decorative tones, ambient glow artifacts, and extraneous gradients. Zero purple, violet, or magenta tones are permitted across any state or layer.
- **Architectural Utility:** Administrative control states, tokenized redaction, and differential privacy badges are treated as first-class mechanical components with distinct, unmistakable statuses.

## Colors

The palette is engineered specifically for protracted administrative shifts, high-volume audit logs, and clear identification of access rules and suppression masks.

- **Primary (`#1F6FEB` - Direct Cobalt):** Dedicated to verified identity actions, active filter controls, systemic confirmations, and primary administrative commitments.
- **Secondary (`#0D9488` - Deep Muted Teal):** Indicates valid suppression states, compliant telemetry, cryptographic matches, and shielded endpoints.
- **Tertiary (`#F59E0B` - DEMO Amber):** Explicitly reserved for sandbox environments, staged dry-runs, synthetic demo datasets, and pending authorization gates. Never use for standard system warnings.
- **Canvas & Neutral Surfaces:** The foundation is locked to `#F4F7FB` (Calm Canvas). Slate neutrals (`#0F172A` text, `#64748B` secondary text, `#E2E8F0` structural boundaries) form calm, low-glare surface cards. System alerts use `#DC2626` (Redaction/Revocation) and `#16A34A` (Audit Clear).

## Typography

Typography balances rapid scanning with crisp typographic clarity across data tables and multi-column record streams.

- **Display & Section Titles (Outfit):** Provides a precise, modern structural boundary. Used exclusively for console headers, view titles, and top-level workspace dividers.
- **Operational Data & Narrative (Inter):** High legibility at compact sizes (`11px` to `13px`). Tabular figures (`tnum`) must be enforced across all quantitative metrics, hash sums, timestamps, and privacy thresholds.
- **Code & Identifiers (JetBrains Mono):** Reserved for raw GUIDs, SHA-256 suppression digests, regex masking sequences, and IADM policy tags.

## Layout & Spacing

The layout model is optimized for persistent dashboard panels and data-rich operational desks.

- **Grid Strategy:** A fluid 12-column grid anchored by a fixed 240px contextual system tree/navigation column on viewport widths `>= 1280px`.
- **Gutter & Rhythm:** Tight horizontal rhythm (`0.75rem` to `1rem`) minimizes eye travel across nested row items.
- **Responsive Constraints:**
  - **Desktop (>= 1280px):** Simultaneous display of data grids, query filters, and detail suppression side-drawers.
  - **Tablet (768px - 1279px):** Navigation transitions to an off-canvas drawer; suppression graphs reflow into stacked single-pane cards.
  - **Mobile (< 768px):** Critical audit triggers and active alert streams retain priority; dense grids reflow into vertically stacked attribute cards with touch-compliant minimum target areas.

## Elevation & Depth

Visual hierarchy uses subdued structural layering and restrained surface contrast rather than pronounced elevation:

- **Surface Container Tiers:**
  - **Canvas Base:** `#F4F7FB` (Background context).
  - **Card Layer (Level 1):** `#FFFFFF` with a crisp `1px` border of `#E2E8F0` and an ultra-soft ambient resting shadow: `0 1px 3px rgba(15, 23, 42, 0.04), 0 1px 2px rgba(15, 23, 42, 0.02)`.
  - **Overlay / Popover Layer (Level 2):** `#FFFFFF` bordered in `#CBD5E1` with a focused shadow: `0 4px 12px -2px rgba(15, 23, 42, 0.08), 0 2px 6px -1px rgba(15, 23, 42, 0.04)`.
  - **Modal / Critical Gate Layer (Level 3):** `#FFFFFF` paired with an administrative scrim (`#0F172A` at 30% opacity) and shadow: `0 12px 24px -4px rgba(15, 23, 42, 0.12)`.
- **Zero Glassmorphism:** No backdrop blurs, ungrounded float states, or neon drop-shadows. Boundaries must remain crisp, calm, and readable against bright monitors.

## Shapes

The interface embraces a compact, semi-sharp footprint (Option 1: Soft). 

- Standard inputs, buttons, table cell wrappers, and suppression badges adhere to `0.25rem` (4px) corner radii.
- Surface cards, drawer containers, and modal boundaries utilize `0.5rem` (8px).
- Pill shapes are prohibited except for binary status indicators (e.g., green dot pulse) and single-letter identity avatars. This geometry maximizes printable screen real estate and preserves grid alignment in multi-tier administrative matrices.

## Components

### Buttons & Administrative Actions
- **Primary:** Background `#1F6FEB`, label `#FFFFFF`, height `32px`, font `label-md`. Hover state transitions to `#1A5BC4`. Focus ring: `2px` offset with `#1F6FEB` at 40% alpha.
- **Secondary / Action Ghost:** Border `1px solid #CBD5E1`, background `#FFFFFF`, text `#334155`. Hover state: `#F8FAFC`.
- **DEMO Staged Action:** Background `#FFFBEB`, border `1px solid #FCD34D`, text `#B45309`. Restricted to simulated runs and validation sandboxes.

### Data Chips & Privacy Status Badges
- **Suppression Active:** `#F0FDFA` background, `#0D9488` text, `1px solid #99F6E4`. Monospaced suppression rule token prefix (e.g., `SUP::HASH_MASK`).
- **Demo Record Badge:** `#FFFBEB` background, `#B45309` text, `1px solid #FDE68A`.
- **Redacted / Restricted:** `#FEF2F2` background, `#DC2626` text, `1px solid #FECACA`.

### Administrative Data Tables & List Views
- **Header:** Height `32px`, background `#F8FAFC`, uppercase `label-sm` in `#64748B`, border bottom `1px solid #E2E8F0`.
- **Rows:** Height `36px` (compact density), alternate zebra striping prohibited; use clean `#FFFFFF` with hover background `#F1F5F9`. Cell padding: `0 12px`.
- **Inline Masking Elements:** Dynamic toggleable masks (`••••••••`) rendered in JetBrains Mono with instant copy-suppressed security tooltips.

### Form Inputs & Query Builders
- **Text Inputs:** Height `32px`, font `body-md`, background `#FFFFFF`, border `1px solid #CBD5E1`. Active focus state changes border to `#1F6FEB` with zero blur spread.
- **Checkboxes & Radios:** `14px x 14px`, corner radius `2px`. Checked fill: `#1F6FEB` for permissions, `#0D9488` for verified privacy consents.

### Privacy & Suppression Visualizations
- **Differential Privacy Gauges:** Compact 4px continuous progress rails with `#0D9488` fill, `#E2E8F0` track, displaying epsilon ($\varepsilon$) and delta ($\delta$) budget metrics in monospace labels adjacent to the bar.
- **Suppression Stream Timeline:** Visual node connectors using `1.5px` vertical lines in `#CBD5E1`, with teal anchor nodes indicating active cryptographic suppression interventions.