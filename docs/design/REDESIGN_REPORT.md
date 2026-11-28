# UI Redesign Report

**Branch:** `design/ui-redesign-pass` (from `feature/java-backend-integration` @ `d642d9c` — close-out report for tenant and CADM security pass)  
**Push:** none (local only)  
**Updated:** 2026-11-28

---

## Step 0 — Preflight

| Check | Result |
|---|---|
| Current branch (before) | `feature/java-backend-integration`, clean vs origin (0 unpushed) |
| Working tree | **Dirty with pre-existing uncommitted files** (handover docs, IADM-03 evidence, classpath.txt, verify reports) — **left untouched** |
| Design branch | Created `design/ui-redesign-pass` |
| Stitch MCP | Connected (`user-stitch`, authenticated). Tools: `mcp_auth`, `stitch_create`, `stitch_delete`, `stitch_edit`, `stitch_find`, `stitch_generate`, `stitch_get`, `stitch_url` |
| Inventory | `docs/design/UI_INVENTORY.md` (92 pages) |
| Design audit | `docs/design/CURRENT_DESIGN_AUDIT.md` |

---

## Phase 1 — Shared design system

| Artifact | Detail |
|---|---|
| Stitch project | `6885406045661369731` — CampXSync Product Design System 2026 |
| Stitch design-system | `1074580723131611436` — CampXSync Product System |
| Spec doc | `docs/design/DESIGN_SYSTEM.md` |
| Code tokens | `frontend/src/app/globals.css` (`--cx-*`), `tailwind.config.ts`, fonts in `layout.tsx` (Outfit / Inter / Plus Jakarta Sans via `next/font`) |
| Shared banner | `frontend/src/components/ui/notice-banner.tsx` |
| Button / empty-state | Token-mapped colours |
| Reference screens | Component Spec Board `46e14ddb…`, Public shell `e20cd6d8…`, Student portal `b59a6b3f…` |

**Rejected Stitch inventions:** SOC-2/FERPA/NAAC badges; invented marketing claims; purple secondary; fake student KPIs into product code (listed in DESIGN_SYSTEM §10).

**Stitch project access note (2026-11-28):** Project `6885406045661369731` is **PRIVATE / RESTRICTED**, owner `niranjanvg@gmail.com` only. Opening the URL while signed into a different Google account shows “not available”. Prefer the existing working project **CampXSync Vibrant Landing** `7049797136692172142` (login + IADM-06 screens added there for owner review).

**Stitch PNG download:** 401 without session cookies — use Canvas URLs for visual review.

---

## Phase 2 — Briefs

All area briefs under `docs/design/briefs/` (index `00_INDEX.md`). Guardian + unbuilt modules marked deferred.

---

## Phase 3 — Trial reskin (OWNER CHECKPOINT)

### What changed (visual only)

| Trial screen | Change |
|---|---|
| Login `/login` | CampXSync wordmark, Outfit title, primary blue CTA (not cream/navy marketing), DEMO/DEV banner on quick test links; **selectors preserved** |
| IADM-06 `/platform/analytics` (+ institution desk) | DEMO / withheld / access-denied prominence via tokens; display headings; export button primary; **all `iadm06-*` testids preserved** |
| IADM-01 wizard | Display title, tighter spacing, deferred notice uses DEMO amber tokens; **wizard testids preserved** |
| Student `/student` | Display heading, cx surface on account-link panel; **student-* testids preserved** |

### Regression gate

| Gate | Result |
|---|---|
| `npx tsc --noEmit` (frontend TypeScript compile check) | **PASS** (0 errors) |
| Unit tests | **Not re-run this pass** — no Java/backend files touched; frontend-only visual |
| Headed films (`iadm06_headed.mjs`, etc.) | **NOT RUN** — local stack **not listening** on :3000/:8080/:8104 at gate time (`check_stack.ps1` all down; Free RAM ≈ 3.4 GB). **Honest partial.** |
| New must-keep / must-not / selector checks | **Source-level contract documented in briefs**; automated film add deferred until stack available |
| Before/after screenshots in `docs/design/evidence/<area>/` | **Partial** — before refs point at existing IADM/STM/trial folders; after shots need headed run |
| Backend / migration / DB diff | **None intended** — confirm at commit with `git diff --stat` excluding pre-existing dirt |

### Stitch budget (trial)

| Call | Count |
|---|---|
| `stitch_create` project | 1 |
| `stitch_create` design-system | 1 |
| `stitch_generate` screen | 3 (admin components, public shell, student portal) |
| `stitch_find` / `stitch_get` | several read-only |

Owner: use this to judge Phase 4 rollout cost (≈1 design-system + ~N screens per area if generating anew; prefer surgical code reskin with few regenerations).

---

## Phase 4 — Rollout (APPROVED UI-REDESIGN-TRIAL)

**Stitch project for rollout (owner-openable):** `7049797136692172142` (CampXSync Vibrant Landing)  
Additional screens: Login `1f3d527adf914b8e848ccd3b6dc1d3ef`, IADM-06 `3dae30598bf44e99a8070d5dfef081ad`, IADM-01 wizard `e97aa1c9515744f99b050bdbcdc6f271`, Student home `4c5bf7a396d34ec68a1b3f1fbd72d446`.

### Area: shared shell + public site

| Item | Status |
|---|---|
| Brief | `docs/design/briefs/01_public_and_login.md` |
| Code | Shell sidebar/topbar/breadcrumbs; ui card/input/button/empty/error/notice; access-denied; login (prior); landing faculty band purple→teal |
| tsc | PASS |
| Static gate | `redesign_area_static_gate.mjs shared-shell-public` PASS |
| Headed film | **Partial** — stack starting at commit time; before refs in `docs/design/evidence/shared-shell-public/` |
| Backend diff | none |
| Commit | (see git log after this section) |
