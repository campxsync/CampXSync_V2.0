---
name: Academic Operations Calm Admin
colors:
  surface: '#f7fafe'
  surface-dim: '#d7dade'
  surface-bright: '#f7fafe'
  surface-container-lowest: '#ffffff'
  surface-container-low: '#f1f4f8'
  surface-container: '#ebeef2'
  surface-container-high: '#e5e8ec'
  surface-container-highest: '#e0e3e7'
  on-surface: '#181c1f'
  on-surface-variant: '#424754'
  inverse-surface: '#2d3134'
  inverse-on-surface: '#eef1f5'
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
  tertiary: '#4f5d72'
  on-tertiary: '#ffffff'
  tertiary-container: '#68768b'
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
  tertiary-fixed: '#d5e3fc'
  tertiary-fixed-dim: '#b9c7df'
  on-tertiary-fixed: '#0d1c2e'
  on-tertiary-fixed-variant: '#3a485b'
  background: '#f7fafe'
  on-background: '#181c1f'
  surface-variant: '#e0e3e7'
typography:
  headline-lg:
    fontFamily: Outfit
    fontSize: 2rem
    fontWeight: '600'
    lineHeight: 2.5rem
    letterSpacing: -0.02em
  headline-lg-mobile:
    fontFamily: Outfit
    fontSize: 1.5rem
    fontWeight: '600'
    lineHeight: 2rem
    letterSpacing: -0.015em
  headline-md:
    fontFamily: Outfit
    fontSize: 1.375rem
    fontWeight: '600'
    lineHeight: 1.75rem
    letterSpacing: -0.01em
  headline-sm:
    fontFamily: Outfit
    fontSize: 1.125rem
    fontWeight: '600'
    lineHeight: 1.5rem
  title-md:
    fontFamily: Outfit
    fontSize: 0.9375rem
    fontWeight: '600'
    lineHeight: 1.375rem
  body-lg:
    fontFamily: Inter
    fontSize: 0.9375rem
    fontWeight: '400'
    lineHeight: 1.375rem
  body-md:
    fontFamily: Inter
    fontSize: 0.8125rem
    fontWeight: '400'
    lineHeight: 1.25rem
  body-sm:
    fontFamily: Inter
    fontSize: 0.75rem
    fontWeight: '400'
    lineHeight: 1.125rem
  label-md:
    fontFamily: Inter
    fontSize: 0.8125rem
    fontWeight: '500'
    lineHeight: 1rem
  label-sm:
    fontFamily: Inter
    fontSize: 0.6875rem
    fontWeight: '600'
    lineHeight: 0.875rem
    letterSpacing: 0.04em
  data-mono:
    fontFamily: Inter
    fontSize: 0.75rem
    fontWeight: '500'
    lineHeight: 1rem
rounded:
  sm: 0.125rem
  DEFAULT: 0.25rem
  md: 0.375rem
  lg: 0.5rem
  xl: 0.75rem
  full: 9999px
spacing:
  gutter: 1rem
  gutter-desktop: 1.5rem
  margin: 1rem
  margin-desktop: 1.5rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 0.75rem
  space-lg: 1rem
  space-xl: 1.5rem
---

## Brand & Style
This design system establishes a high-density, analytical workspace for collegiate administration, registrar telemetry, and student lifecycle management. It balances intense information density with an unhurried, calm institutional atmosphere. 

The aesthetic is grounded in modern corporate precision with quiet academic authority. Visual friction is minimized through measured cool-gray tones, crisp delineation, and zero extraneous ornament. Key attributes:
- **Calm Authority**: The interface acts as an invisible, dependable instrument for critical administrative workflows.
- **Compact Legibility**: Data-dense tables, tight status matrices, and structured key-value pairings prioritize scan speed without visual noise.
- **Operational Clarity**: High-clarity micro-indicators, muted badge indicators, and purposeful contrast replace decorative visual effects.

## Colors
The palette leverages a cool-tinted institutional hierarchy designed to eliminate eye fatigue over prolonged operational sessions:
- **Primary Blue (`#1F6FEB`)**: Used exclusively for authoritative actions, focused inputs, active navigation links, and primary telemetry states.
- **Accent Teal (`#0D9488`)**: Dedicated to verified student states, positive validation, progress statuses, and metric indicators.
- **Surface Hierarchy**:
  - Global Canvas: `#F4F7FB` (cool-gray tint that sets apart stacked containers).
  - Primary Surface Containers: `#FFFFFF` (crisp white for interactive panels, modals, and data grids).
  - Secondary/Inset Containers: `#EEF2F6` (light blue-gray for filter toolbars, table headers, and nested panels).
- **Dividers & Structural Borders**: Strict application of `#E2E8F0` across all cards, table rows, and segment dividers.
- **Functional Semantics**: Slate text scales from `#0F172A` (primary text) to `#475569` (labels/secondary metadata) and `#94A3B8` (placeholders and inactive states). Purple accents and vibrant gradients are strictly omitted.

## Typography
Typography creates a compact, legible rhythm tailored for dense administrative portals:
- **Headlines (Outfit)**: Clean geometric shapes with tight kerning. Used deliberately for portal headers, section groupings, and administrative metric callouts.
- **Body & Controls (Inter)**: The operational workhorse. Optimized for high-density tables, multi-column forms, metadata streams, and audit logging.
- **Micro-Scale Legibility**: Label scales (`label-sm`) default to uppercase tracking (`0.04em`) at 11px to ensure absolute legibility for student identification statuses, semester tags, and institutional compliance codes without consuming unnecessary vertical real estate.

## Layout & Spacing
The layout follows a fluid-grid structure designed for desktop-first operational productivity, with rigorous content collapse rules for mobile review:
- **Grid Structure**: 12-column layout on desktop (`>= 1024px`) with `1.5rem` gutters and margins. Collapses to 6 columns on tablet (`>= 768px`) and 4 columns on mobile (`< 768px`) with `1rem` gutters.
- **Density Parameters**: Vertical rhythm uses a tight 4px baseline. Form inputs, table cells, and list items have standardized compact row heights (32px for compact mode, 36px for default).
- **Reflow Logic**:
  - Multi-column telemetry dashboards reflow to vertical stacked card lists on mobile viewports.
  - Data grids switch to horizontally scrolling containers with sticky identity columns (e.g., Student ID & Name fixed to the left boundary).

## Elevation & Depth
Elevation is maintained primarily through tonal separation and crisp `#E2E8F0` hairline borders rather than heavy atmospheric shadows.

- **Level 0 (Canvas)**: Background surface `#F4F7FB`, flat, no shadows.
- **Level 1 (Cards & Data Tables)**: `#FFFFFF` surface bordered by a 1px solid stroke of `#E2E8F0`. Shadow: `0 1px 2px 0 rgba(15, 23, 42, 0.04)`.
- **Level 2 (Dropdowns, Popovers & Context Menus)**: `#FFFFFF` surface with `#E2E8F0` border. Shadow: `0 4px 6px -1px rgba(15, 23, 42, 0.07), 0 2px 4px -2px rgba(15, 23, 42, 0.05)`.
- **Level 3 (Modal Dialogs & Slide-out Panels)**: `#FFFFFF` surface with `#CBD5E1` border. Shadow: `0 10px 15px -3px rgba(15, 23, 42, 0.08), 0 4px 6px -4px rgba(15, 23, 42, 0.03)`. Backdropped with `#0F172A` at 30% opacity.

## Shapes
A tight, soft rounded geometry (0.25rem / 4px base radius) is used across all interactive and structural components. 

- Base components (buttons, input fields, badges, table rows): `0.25rem` (4px).
- Secondary containers (cards, data tables, modals): `0.5rem` (8px).
- Large view wrappers and drawer containers: `0.75rem` (12px).
- Pill shapes are strictly limited to status indicator dots and counter pills. All interactive actionable elements retain structured, predictable box geometry to maintain spatial economy in dense screen configurations.

## Components

### Buttons
- **Primary**: Background `#1F6FEB`, text `#FFFFFF`, border none, 4px border radius. Height 32px (compact) or 36px (default). Padding: `0 12px`. Hover: `#1A5AC6`. Focus: 2px ring `#1F6FEB` with 2px offset.
- **Secondary / Outline**: Background `#FFFFFF`, text `#0F172A`, border `1px solid #E2E8F0`. Hover: `#EEF2F6`.
- **Quiet / Ghost**: Background transparent, text `#475569`. Hover: `#EEF2F6`, text `#0F172A`.

### Input Fields & Controls
- **Text Inputs**: Height 32px, background `#FFFFFF`, border `1px solid #E2E8F0`, 4px radius, text `0.8125rem`. Inactive text `#94A3B8`. Focus: border `#1F6FEB`, box-shadow `0 0 0 1px #1F6FEB`.
- **Checkboxes & Radios**: 16px square/circle, border `1px solid #CBD5E1`. Checked state: background `#1F6FEB`, checkmark `#FFFFFF`. Focus: 2px ring `#1F6FEB` with 1px offset.

### Chips & Status Badges
- **General Badge**: Height 20px, font-size `0.6875rem`, font-weight `600`, padding `0 6px`, radius 4px.
- **Teal Verified Badge**: Background `#F0FDFA`, text `#0D9488`, border `1px solid #CCFBF1`.
- **Neutral Audit Badge**: Background `#EEF2F6`, text `#475569`, border `1px solid #E2E8F0`.
- **Alert / Hold Badge**: Background `#FEF2F2`, text `#DC2626`, border `1px solid #FEE2E2`.

### Cards & Panels
- **Structure**: Background `#FFFFFF`, border `1px solid #E2E8F0`, radius 8px, padding `1rem`.
- **Header Bar**: Background `#EEF2F6` (when sectioned), border-bottom `1px solid #E2E8F0`, padding `0.5rem 1rem`.

### Data Grids & Tables
- **Header Row**: Height 32px, background `#EEF2F6`, text `#475569`, typography `label-sm`, border-bottom `1px solid #E2E8F0`.
- **Body Row**: Height 36px, background `#FFFFFF`, alternating zebra tint (optional: `#F8FAFC`), hover background `#F1F5F9`, border-bottom `1px solid #E2E8F0`. Typography `body-sm`.

### Telemetry Metric Cards
- Compact data blocks featuring small Outfit display numbers (`1.375rem`), muted label metadata above, and inline Teal (`#0D9488`) micro-sparkline or percentage shift pills.