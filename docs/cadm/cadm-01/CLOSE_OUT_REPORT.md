# CADM-01 interim close-out — CADM-01-US-035

**Story:** Close-out report with row-by-row status — **CADM-01-US-035**  
**Date:** 2026-11-30  
**Nature:** **Interim** — IADM college-delegation contract not ready; S2 saves HOLD

## Plain-language glossary

| Term | Meaning |
|---|---|
| CADM-01 | College Administration Module service 01 — College Profile & Configuration |
| IADM-02 | Platform Configuration & Policy (will own college-delegation contract) |
| IADM-08 | Audit / Health / Ops search path used for history reads |
| R04 / R05 / R31 / R03 | College Admin / Principal / Registrar / Institution Admin |
| Partial | Built as far as allowed; blocker named |
| HOLD | Owner directed not to start until contract exists |
| Demo-verified | Built and covered by named headed recording evidence |

## Stack used for this verification

| Process | Port | Status |
|---|---|---|
| Frontend (Next.js) | 3000 | Started |
| API Gateway | 8080 | Started |
| CADM-01 College Profile | 8107 | Started |
| IADM-08 Audit Health Ops | 8106 | Started |

## Row-by-row status (honest)

| ID | Name | Status | Evidence |
|---|---|---|---|
| US-001 | Step 0 preflight | Report delivered | `STEP0_REPORT.md` |
| US-002 | Service scaffold | API-ready | `cadm-01-college-profile-service`, port 8107 |
| US-003 | Gateway + HMAC | API-ready | Gateway route `/api/v1/cadm/01`; forged `X-College-Id` proof in `evidence/GATEWAY_HEADER_PROOF.md` |
| US-004 | RLS / least privilege | API-ready | `S0_RLS_PROOF.md` (FORCE RLS on `core.colleges` still open — needs DDL approval) |
| US-005 | Permission keys | API-ready | `S0_KEYS_AND_HASH.md` |
| US-006 | Delegation lookup | **Partial** | `S0_DELEGATION_LOOKUP.md` — fail-closed only; contract pending |
| US-007 | Effective config resolve | API-ready | Read list from definitions; all states Unavailable until contract |
| US-008 | Shared audit | **Partial** | Write path + labelled test event; history read via shared `audit.events` / IADM-08 search path |
| US-009 | Version check | API-ready | Service-level version check tests |
| US-010 | Active college context | **Demo-verified** | `evidence/DEMO.md` R04/R31/R03/R05 |
| US-011 | R03 college selector | **Demo-verified** | R03 selector limited to own institute colleges |
| US-012 | Overview S01 | **Demo-verified** | `/college/profile` overview |
| US-013 | Profile read S02 | **Demo-verified** | profile section + read-only reason |
| US-014 | Effective config S03 | **Demo-verified** | table + four setting states |
| US-015 | Inspect inherited/locked | **Demo-verified** | setting detail pane |
| US-016 | Why no edit | **Demo-verified** | reason text; no edit control |
| US-017 | Read-only roles | **Demo-verified** | R05/R31/R03 View only; writes refused 403 and audited |
| US-018 | Edit delegated profile | **HOLD** | Owner: contract pending |
| US-020 | Change delegated setting | **HOLD** | Owner |
| US-021 | Save-time re-check | **HOLD** | Owner |
| US-022 | Direct edit refuse | Partial | Save path refuses; full live-delegation journey HOLD |
| US-025 | History read | **Demo-verified** (read side) | R04 sees history from shared audit; blocked attempts appear |
| US-027 | History not for others | **Demo-verified** | Hidden for R05, R31 and R03 |
| US-028 | Loading/empty/failure states | **Demo-verified** | DEV fault switch + no-delegation |
| US-030 | Safe errors | **Demo-verified** | Safe operator messages; no stack/SQL leak |
| US-031 | Security persona pack | Partial | `S4_PERSONA_MATRIX.md` + headed read pack (R05 now included) |
| US-032 | DEMO data via owning authority | **HOLD** | Owner |
| US-033 | Full Panel 15 headed film | Partial | R05 Auth + read pack done; full S2 save film still HOLD |
| US-034 | Legacy reconciliation | Report delivered | `S4_LEGACY_RECONCILIATION.md` |
| US-035 | Close-out | This interim report | — |

## Design match

Dedicated CADM-01 Stitch pack generated into project `6612063462076726814` and exported under `docs/design/stitch/cadm-01/`. Inventory: `evidence/design-match/STITCH_INVENTORY.md`.

| Screen | Stitch source | Evidence |
|---|---|---|
| S01 Overview | `docs/design/stitch/cadm-01/s01_overview/` | `evidence/design-match/S01_overview_side_by_side.png` |
| S02 Profile | `docs/design/stitch/cadm-01/s02_profile/` | `evidence/design-match/S02_profile_side_by_side.png` |
| S03 Effective configuration | `docs/design/stitch/cadm-01/s03_effective_config/` | `evidence/design-match/S03_effective_config_side_by_side.png` |
| S04 Delegated settings editor | `docs/design/stitch/cadm-01/s04_delegated_editor/` | design asset only; live save HOLD |
| S05 History | `docs/design/stitch/cadm-01/s05_history/` | `evidence/design-match/S05_history_side_by_side.png` |
| S06 Change result panel | **NO DESIGN FOUND** | Stitch generate `CLARIFICATION_REQUIRED` / timeout; not invented |

Map + deliberate differences: `evidence/design-match/SCREEN_DESIGN_MAP.md`  
Session blockers (R31/R03): `evidence/SESSION_BLOCKERS_R31_R03.md`

## R03 Institution Admin data setup (this session)

- Did **not** create a new Auth user.
- Existing Auth user received:
  - `iam.user_profiles` on `DEV_TEST_TENANT`
  - `INSTITUTION_ADMIN` role assignment
  - `app_metadata.role` / `tenant_id` update
- College ownership: **7 colleges** already exist on that institute, so **no DEMO college was registered**.

## History / audit confirmation

- History read is from shared `audit.events` (CADM-01 `/history`), not a CADM-only history table.
- Blocked write attempts appear as `CADM01_ACTION_BLOCKED` / `DENIED` in the R04 history panel (`evidence/DEMO.md`).

## Gateway verification

Evidence: `evidence/GATEWAY_HEADER_PROOF.md`

1. Direct CADM call without gateway signature rejects forged college header (`401`).
2. Gateway overview ignores forged browser `X-College-Id` and returns the verified college.
3. Test-session fallback is fail-closed outside DEV.

Full `api-gateway` Maven suite still reports unrelated bind/port conflicts and one pre-existing Institute Admin assertion failure when run against a busy local machine; the college-header proof above is the CADM-01-specific evidence for this batch.

## R05 Principal Auth (this session)

- Created DEV Auth user `principal.campx@gmail.com` with id `c05a0000-0000-4000-8000-000000000005`.
- Linked to existing `iam.user_profiles` + PRINCIPAL assignment on `DEV_TEST_TENANT` / `DEV_TEST_COLLEGE`.
- Credentials stored as `PRINCIPAL_EMAIL` / `PRINCIPAL_PW` in `.env.audit` (never printed).
- Seed helper: `scripts/dev/cadm01_seed_r05_principal.mjs`.
- Middleware allows Principal on `/college/profile` only; CADM returns `Principal — View only`.
- Headed pack: `CADM01_PERSONA=R05 node scripts/demo/cadm01_s1_headed.mjs` — **16/16 PASS** in `evidence/DEMO.md`.

## Open items

1. IADM-02 college-delegation contract (blocks S2 US-018/020/021/032 and save demos).
2. `core.colleges` FORCE RLS = false — DDL approval needed.
3. S06 Stitch asset still missing (`NO DESIGN FOUND`).
4. Full Panel 15 film still needs S2 live-delegation saves (HOLD).

## Commits

Owner phrase **`APPROVED CADM-01 COMMIT`** (2026-11-30). Tip: **`f4b8b86`** (`feat(cadm-01): add R05 Principal Auth and headed read pack`). Local only; **nothing pushed**. Gateway/shared files committed separately from CADM-01 files.
