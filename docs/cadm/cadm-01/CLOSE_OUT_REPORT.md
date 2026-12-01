# CADM-01 close-out — CADM-01-US-035

**Story:** Close-out report with row-by-row status — **CADM-01-US-035**  
**Date:** 2026-11-30  
**Nature:** Save pack + IADM-02 live adapter (profile fields website / email / phone)  
**DEV only:** `azulbaxszsqxymqmlwfe`  
**Push:** not authorized / not performed

## Plain-language glossary

| Term | Meaning |
|---|---|
| CADM-01 | College Administration Module service 01 — College Profile & Configuration |
| IADM-02 | Platform Configuration & Policy (owns college-setting delegation) |
| DELEGATED_VALID | IADM says this college may edit that one item right now |
| S06 | Change Result panel after save (not a review/approval step) |
| DEFAULT | Rule used because no owner-approved stricter rule exists yet |
| API-ready | Service/API + automated tests |
| Screen-ready | UI wired with design-match evidence |
| Demo-verified | Headed recorded run with named evidence |
| DEFERRED | Explicitly skipped — CADM-01-US-020 |
| FORCE RLS | PostgreSQL “force row-level security even for table owner” |

## Part 2 gate note

IADM-02 close-out marks **US-036 (delegation lookup contract)** as **API-ready**, not Demo-verified. Owner `APPROVED IADM-02-DELEGATION` with an explicit CADM hand-off; grant/revoke desks are Demo-verified (US-039/040/047). This session proceeded with Parts 2–3 on that basis.

**Contract fix applied in IADM-02:** consumer `delegation-lookup` now elevates (`RESET ROLE`) after verified institute+college headers so catalogue and delegation rows are visible. Without that, College Admin lookups always returned NOT_DELEGATED under RLS.

## Stack used

| Process | Port | Status |
|---|---|---|
| Frontend (Next.js) | 3000 | Started |
| API Gateway | 8080 | Started |
| IADM-02 Platform Config | 8100 | Started (lookup elevate) |
| CADM-01 College Profile | 8107 | Started (`HttpIadm02DelegationLookup`) |
| IADM-08 Audit Health Ops | 8106 | Started |

## Row-by-row status (CSV reconciled)

| ID | Name | Role / actor | Status | Evidence |
|---|---|---|---|---|
| US-001 | Step 0 preflight report | Implementing agent | Report delivered | `STEP0_REPORT.md` |
| US-002 | Separate CADM-01 service | Platform | API-ready | port 8107, gateway `/api/v1/cadm/01` |
| US-003 | College scope from verified identity | Platform | API-ready | `evidence/GATEWAY_HEADER_PROOF.md` |
| US-004 | Least-privilege / RLS | Platform | API-ready | `S0_RLS_PROOF.md`; FORCE RLS still **false** (open DDL) |
| US-005 | Permission keys | Platform | API-ready | `S0_KEYS_AND_HASH.md` |
| US-006 | Delegation lookup fails closed | Platform | Demo-verified | Live `HttpIadm02DelegationLookup`; unit `HttpIadm02DelegationLookupTest` + headed save pack |
| US-007 | Effective-configuration lookup | Platform | **Partial** | Local compose removed; R04 uses IADM `cfg.effective.college.view`; re-verify headed S03 after CHANGES — see `EFFECTIVE_COLLEGE_VIEW_KEYS_HASH.json` |
| US-008 | Shared audit evidence | Platform | Demo-verified | `audit.log_event` on save/block; headed history |
| US-009 | Version check on every save | Platform | Demo-verified | Unit + headed US-023 conflict |
| US-010 | Active college context | R04/R05/R31/R03 | Demo-verified | Prior read pack + S2 |
| US-011 | R03 college selector | R03 Institution Admin | Demo-verified | Prior read pack |
| US-012 | Overview S01 | R04 | Demo-verified | Side-by-side + headed |
| US-013 | Profile S02 read | R04 | Demo-verified | Side-by-side + headed |
| US-014 | Effective config S03 | R04 | Demo-verified | Locked/Inherited states; no delegated settings → banner |
| US-015 | Inspect inherited/locked | R04 | Demo-verified | Setting detail pane |
| US-016 | Why no edit | R04 | Demo-verified | Reason text; no override |
| US-017 | Read-only R05/R31/R03 | R05/R31/R03 | Demo-verified | S2: View only labels; no edit inputs |
| US-018 | Edit delegated profile field | R04 College Admin | Demo-verified | `R04_us018_saved.png`; website only when DELEGATED_VALID |
| US-019 | Validation + unsaved warning | R04 | Screen-ready | DEFAULT validators; `cadm01-unsaved-warning`; unit `ProfileFieldValidationTest` |
| US-020 | Change a delegated setting | R04 | **DEFERRED** | First catalogue has no setting; US-038 deferred |
| US-021 | Save-time re-check | R04 | Demo-verified | `R04_us021_revoked_before_save.png` |
| US-022 | Refuse IADM-controlled values | R04 | Demo-verified | Email undelegated stays read-only (`R04_us022_email_blocked.png`); settings POST refused |
| US-023 | Version conflict | R04 | Demo-verified | DEV fault `stale-version` → `R04_us023_conflict.png` |
| US-024 | Result panel S06 | R04 | Demo-verified | Stitch 5 outcomes + live S06; `R04_us018_saved.png` etc. |
| US-025 | Change history S05 | R04 | Demo-verified | `R04_us025_history_after_save.png` |
| US-026 | History values hidden by default | R04 | Demo-verified | before/after = `hidden` until reveal checkbox |
| US-027 | History not for others | R05/R31/R03 | Demo-verified | Prior read pack + S2 no history for those roles |
| US-028 | Loading/empty/failure states | R04 | Demo-verified | Prior + fault switch |
| US-029 | Audit unavailable = no success | R04 | Demo-verified | `R04_us029_audit_unavailable.png` |
| US-030 | Safe error messages | All | Demo-verified | Unit + live safe messages |
| US-031 | Security persona pack | R04/R05/R31/R03 | Demo-verified | S2 personas |
| US-032 | DEMO data via owning authority | Platform | Demo-verified | IADM-02 grant path only (`DEMO_S2.md`) |
| US-033 | Headed demo Panel 15 + E7 | Platform | Demo-verified | `evidence/DEMO_S2.md` **15/15 PASS** |
| US-034 | Legacy reconciliation | Implementing agent | Report delivered | `S4_LEGACY_RECONCILIATION.md` |
| US-035 | Close-out | Implementing agent | Report delivered | This file |

## Design match — S06

Stitch project `6612063462076726814`. Five outcomes generated and exported:

| Outcome | Folder | Screen id |
|---|---|---|
| Saved | `docs/design/stitch/cadm-01/s06_saved/` | `35e55d6414544a38ae1354149fa25654` |
| Blocked | `docs/design/stitch/cadm-01/s06_blocked/` | `5515f2f1814143c8bdf7b63866aafede` |
| Validation | `docs/design/stitch/cadm-01/s06_validation/` | `6018f6496e2b473bb183d3e4378cfb27` |
| Conflict | `docs/design/stitch/cadm-01/s06_conflict/` | `9d34d85930d441caa6d57a14073d142a` |
| Technical | `docs/design/stitch/cadm-01/s06_failure/` | `66b2efb86aa446648a028b817a8949a8` |

Index: `docs/design/stitch/cadm-01/S06_INDEX.md`. Live panel: `frontend/src/components/cadm/ChangeResultPanel.tsx` (no review/approval step).

## FORCE RLS on `core.colleges` (before profile writes)

| Finding | Value |
|---|---|
| RLS enabled | **true** |
| FORCE RLS | **false** (unchanged — no DDL applied) |
| Prior decision | Open hardening item; needs owner DDL approval (`S0_RLS_PROOF.md`) |
| Cross-college / cross-tenant write | Application refuses forged college (`CADM01_SCOPE_DENIED`); DB proof from S0: cross-tenant UPDATE as `authenticated` → **0 rows** |

CADM did **not** change `core.colleges` row-level security.

## Validation rules (US-019)

Legacy college-admin reusable validators for website/email/phone: **NOT FOUND**.  
**DEFAULT** minimal checks in `ProfileFieldValidation` (http(s) URL; email local@domain; phone 7–20 digits).

## Effective config (US-007) — CHANGES 2026-12-01

**Former fallback (removed):** when IADM returned unavailable/403, CADM `composeFromDefinitions` read `cfg.setting_definitions` (elevated) and called per-key `delegation-lookup` to invent Locked / Inherited / College-managed / Unavailable — CADM computed precedence itself.

**Replacement:** additive IADM key `cfg.effective.college.view` for COLLEGE_ADMIN / PRINCIPAL / REGISTRAR (`EFFECTIVE_COLLEGE_VIEW_KEYS_HASH.json`). CADM maps IADM rows only; if IADM unavailable → `serviceFailure`, **no local compose**. Status kept **Partial** until headed S03 evidence reconfirmed.

## Tests

- CADM-01 Maven suite: **PASS** (exit 0)
- IADM-02 Maven suite after elevate: **PASS** (exit 0)
- Frontend `tsc --noEmit`: **0 errors**
- Headed S2: **15/15 PASS** — `docs/cadm/cadm-01/evidence/DEMO_S2.md`

## Open items

1. **FORCE RLS** on `core.colleges` — still false; read-only impact report: `FORCE_RLS_CORE_COLLEGES_REPORT.md` (recommendation: do not FORCE yet).
2. **CADM-01-US-007** remains **Partial** — compose removed + `cfg.effective.college.view` live; elevate headed S03 design-match optional follow-up.
3. **CADM-01-US-020** remains **DEFERRED** (no setting in first catalogue).
4. US-019 validation rules remain **DEFAULT** until owner approves a stricter catalogue.
5. IADM-02: renew film + delegation Stitch pack still open.
6. Push not authorized for this CHANGES pack.

## Commits (local only — nothing pushed)

| Hash | Message | Plain-language label |
|---|---|---|
| `74fd364` | `fix(iadm-02): elevate consumer delegation lookup after verified headers` | IADM lets College Admin lookups see grant rows under RLS |
| `f78d0cb` | `feat(cadm-01): bind live IADM lookup and delegated profile saves with S06 results` | Live adapter + save path + Change Result panel + headed demo script |
| `b0458d6` | `docs(cadm-01): record S2 demo evidence, Stitch S06 designs, close-out and CSV statuses` | Screenshots, video report, designs, CSV Status column |
