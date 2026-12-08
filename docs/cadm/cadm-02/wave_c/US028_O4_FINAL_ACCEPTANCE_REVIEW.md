# CADM-02 Wave C Final — US-028 O4 Acceptance Review

**Date:** 2026-12-02  
**Owner decision:** **O4** — manual operational recovery (no automated reconcile endpoint)  
**Sources:** `CampXSync_CADM-02_User_Stories.csv` US-028; `wave_c/US028_O4_MANUAL_RECOVERY.md`; Wave A fault films; lifecycle / `rememberCompleted` behaviour

---

## Acceptance criterion traceability

| AC | Exact criterion (CSV) | Satisfied by | Evidence | Result | Remaining gap |
|---|---|---|---|---|---|
| (1) | Auth succeeded but profile write failed: no success; reconcile or retry idempotently | Capture/live fault path returns non-success; O4 recovery uses **new** idempotency key after diagnosis | Wave A US-028 headed; O4 §1–3 | **PASS** | None for Release 1 under O4 |
| (2) | Profile written but Auth failed: no success; no orphan/duplicate on retry | Partial flags `PROFILE_OK_AUTH_FAIL`; retry with new key; same key resumes frozen partial (documented) | Wave A films; O4 §3 | **PASS** | Operator must use new key (documented) |
| (3) | Response or audit lost: “The result could not be confirmed”; retry or reconcile | Exact copy + outcome-unconfirmed fault | Wave A / DEV fault switch | **PASS** | None |
| (4) | Reconciliation mechanism documented (Step 0 TBC) | **O4 manual procedure** — identify idempotency ref; inspect profile vs Auth; choose intended state; recover via authorised ops / new key; verify; preserve audit; avoid duplicate side effects | `US028_O4_MANUAL_RECOVERY.md` (this wave) | **PASS** under O4 | No automated endpoint (by design) |
| (5) | Each case triggered in DEV via fault switch and filmed | Wave A partial-failure headed films | `evidence/us028/` | **PASS** | Mega-film optional |
| Stitch | Screen matches Stitch | Prior / deferred Stitch index | Design index | **NOT APPLICABLE / deferred** same as other Release-1 stories unless owner reopens | Optional residual |

---

## AC(4) detail — why O4 satisfies

O4 establishes all required operator steps from the Wave C brief:

| Required | Where documented |
|---|---|
| Identify operation + idempotency reference | O4 §1 |
| Inspect profile and Auth independently | O4 §1 steps 2–3 |
| Detect divergence | O4 “How divergence appears” table |
| Determine intended account state | O4 §2 |
| Recover through authorised operations | O4 §3 (CADM-02 lifecycle new key; optional approved SQL/Auth Admin) |
| Independently verify final state | O4 §4 |
| Preserve audit history | O4 §4.4 — do not delete PARTIAL rows |
| Avoid/detect duplicate side effects | O4 §5 + `rememberCompleted` freeze note |

**Critical honesty:** Replaying the **same** idempotency key does not heal a remembered partial. That is documented as intentional current behaviour, not a silent heal. Recovery uses a **new** key after aligning stores.

---

## Implementation unchanged (Wave C)

- No automated reconciliation endpoint.
- No modification to `rememberCompleted`, audit semantics, or lifecycle authority in this wave.

---

## Status recommendation

| Option | When |
|---|---|
| **COMPLETE** | Owner accepts O4 procedure as AC(4) documentation + Wave A films as AC(1)(2)(3)(5) |
| **PARTIAL** | Owner requires a filmed end-to-end **manual recovery drill** on a synthetic identity beyond the written procedure |

**Wave C recommendation:** **COMPLETE** — AC(4) is procedural under approved O4; other ACs already filmed. Stitch not treated as blocking (consistent with completed peers unless owner reopens).
