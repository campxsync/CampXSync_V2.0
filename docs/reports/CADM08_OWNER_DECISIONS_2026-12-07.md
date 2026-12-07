# CADM-08 owner decisions applied — 2026-12-07

**DEV only** (Supabase `azulbaxszsqxymqmlwfe`). Local commits only. No CADM-05/06 code changes. No IADM-05 export-policy build.

Registry before commit: `39049bba` — *mark owner decisions 1, 2 and 4 as in progress*.  
Registry after commit: `3975eb60` — *mark Integration owner decisions 1, 2 and 4 complete*.

---

## Decision 1 — Operation-history saving approved for non-production only

**Plain words:** In DEV, CADM-08 may save **metadata-only** operation history. Production stays off until retention is owner-verified.

| What | Where |
|---|---|
| Switch | `CAMPX_CADM08_HISTORY_SAVE` / `-Dcampx.cadm08.historySave` (`Cadm08FeatureFlags`) |
| DEV enable | `scripts/dev/start_stack.ps1` sets `true` when unset |
| Production / default | Code default **false** when env unset (`Cadm08FeatureFlags.isHistorySaveEnabled`) |
| Staging | **No staging CADM-08 config exists** in this repository (`staging/`, `deploy/`, workflows absent) — nothing to turn on |
| Table | Existing `cadm08.operation_history` only (migration already applied; no new objects) |

**Evidence**
- Live health: `historySaveEnabled:true` on `:8114/api/v1/cadm/08/health`
- FORCE RLS: `docs/cadm/cadm-08/evidence/owner-decisions-2026-12-07/HISTORY_RLS_PROOF.json` (`rls=true`, `force_rls=true`)
- US-041 Saved history (metadata only): unit `Cadm08OwnerDecisionsTest.us041_*`; headed history row `IMPORT · COMPLETED · cadm08-…`
- US-043 History isolated per college: unit isolation + live SQL with `SET LOCAL ROLE authenticated` — college A cannot see college B
- Secret marker `SECRET_MARKER_CADM08_PROOF_NEVER_PERSIST` never appears in persisted fields (unit) or headed screen

**Carry-over:** Retention period not set; follows the owner-verified policy of Data Governance & Privacy (**IADM-05**) or the storage owner; **production stays off until then**.

---

## Decision 2 — College Reporting & Analytics (CADM-06) is the single export owner

**Plain words (record only — no build):** CADM-06 owns and orchestrates college exports. CADM-08 may later supply a transport adapter if approved. The IADM-05 export **policy** path is **not** being built now.

| Item | Status |
|---|---|
| CADM-06 code | **Untouched** |
| IADM-05 export policy path | **Not built** |
| US-032 Authorised export through the source API | **HELD** |
| US-034 Export delivery, expiry and storage | **HELD** |
| Export screen | Stays disabled with IADM-05 reason (headed proof) |

**Honest dependency:** CADM-06’s own open export decisions (formats, delivery, expiry, size, CO-09 / CO-22–25) remain pending and are **not** closed by this decision.

---

## Decision 4 — Allowlist College Admin (R04) and Principal (R05) in non-production only

**Plain words:** Non-prod allowlist is **R04,R05**. Registrar (**R31**) waits for a real import contract. Empty allowlist (service default / production) denies everyone.

| What | Where |
|---|---|
| Switch | `CAMPX_CADM08_ALLOWLIST` / `-Dcampx.cadm08.allowlist` |
| DEV | `start_stack.ps1` → `R04,R05` when unset; middleware reads same env |
| Production / default | Empty → denies all (`FirstReleaseAllowlist`) |
| Staging | None in repo |

**Permission keys finding:** Existing `cadm08.*` keys **already** separate view from manage — **no new keys invented**.
- College Admin (**R04**): view, import, export, manage, history all/own, connector.manage
- Principal (**R05**): view + history.view.own only (import/manage denied)

**Evidence**
- Unit: empty allowlist denies R04/R05/R31; R31 not on `R04,R05` allowlist; R05 import denied
- Headed 1440×900: `docs/cadm/cadm-08/evidence/owner-decisions-2026-12-07/headed/RESULTS.json` — R04 empty catalogue + history; R05 view OK / manage denied; R31 denied; R08/R10 denied
- Fixture absent from real catalogue (headed + unit)
- Missing personas **Partial** (not created): R02, R07, R24, R28, R34, R35, R38, R39

---

## Permission hash (non-`cadm08.*` unchanged)

| When | Count | MD5 |
|---|---|---|
| Before | 723 | `da3135531ba3363f784fa73fc057acfe` |
| After | 723 | `da3135531ba3363f784fa73fc057acfe` |

Match **YES** — no non-CADM-08 permission data changed.

---

## Tests

| Suite | Result |
|---|---|
| Maven CADM-08 unit | **34/34** |
| `npx tsc --noEmit` (frontend) | **0 errors** (prior clean run; UI tweak is type-safe) |
| Headed actionable | **11/11** (+ 8 Partial missing personas) |

---

## Remaining owner blockers

1. First destination import contract publisher  
2. Secret-management facility for connectors  
3. IADM-05 EXPORT policy path (needed before any real export, even under CADM-06 ownership)  
4. History retention policy (production history save stays off)
