# CADM-02 Wave B — US-028 Reconciliation Owner Decision

**Date:** 2026-12-02  
**Mode:** INVESTIGATE (no reconciliation workflow invented)  
**Baseline:** Wave A filmed both Auth/profile partial paths (`docs/cadm/cadm-02/evidence/us028/DEMO_WAVE_A.md`)

---

## Decision status

# OWNER-OPEN

No approved recovery/reconciliation mechanism exists beyond:
- Honest non-success UI (`reconciliationRequired=true`)
- Idempotency resume of a **completed** operation record
- Durable audit intent/outcome with `PARTIAL` / `FAILED`

Wave B does **not** choose which system wins.

---

## Scenario A — Auth succeeds, profile fails

**Trigger (DEV):** `fault=auth-ok-profile-fail`  
**Code:** `Cadm02DomainService.lifecycleMutation`  
**Observed response fields:**

| Field | Value |
|---|---|
| `success` | false |
| `partialFailure` | `AUTH_OK_PROFILE_FAIL` |
| `authCalled` | true |
| `profileWritten` | false |
| `reconciliationRequired` | true |
| `errorCode` | `CADM02_PROFILE_WRITE_FAILED` |
| Audit outcome | `PARTIAL` (when writable) |

**Remaining state (live path):** Auth user may be banned/unbanned while `iam.user_profiles.status` unchanged.  
**Capture path:** Auth call captured (no live ban); profile not written.

**Authoritative for sign-in:** Supabase Auth ban state.  
**Authoritative for CADM-02 desk status:** `iam.user_profiles.status`.  
**Inconsistency:** Auth and profile can diverge.

---

## Scenario B — Profile succeeds, Auth fails

**Trigger (DEV):** `fault=profile-ok-auth-fail` (or real Auth failure after profile write)  
**Observed:**

| Field | Value |
|---|---|
| `success` | false |
| `partialFailure` | `PROFILE_OK_AUTH_FAIL` |
| `profileWritten` | true |
| `profileStatus` | `INACTIVE` / `ACTIVE` (desired) |
| `reconciliationRequired` | true |
| `errorCode` | `CADM02_AUTH_LIFECYCLE_FAILED` (or Auth adapter code) |

**Remaining state:** Profile status flipped; Auth may still allow sign-in (if Auth failed) or remain inconsistent.

Wave A restorative note: after filming, DEV restored a faculty DEMO profile status that fault left `INACTIVE` (`CADM-02_CLOSURE_WAVE_A_REPORT.md` §5).

---

## Idempotent retry behaviour

- Results remembered via `idempotencyStore.findCompleted` / `rememberCompleted`.
- **Critical (Wave B deep dive):** `rememberCompleted` runs for **all** terminal lifecycle maps, including `success=false` and `reconciliationRequired=true` (`Cadm02DomainService.lifecycleMutation`).
- Replaying the **same** idempotency key returns the prior map with `resumed=true` — **frozen partial; no healing** of Auth↔profile divergence.
- A **new** idempotency key can attempt lifecycle again; without a defined reconcile step this may:
  - Re-apply profile status (often idempotent if already desired)
  - Re-call Auth ban/unban (live mode: duplicate Auth side-effect risk)
  - Still lack a single “reconcile” operation that detects and repairs drift

**Owner decision addendum:** Should partial lifecycle outcomes be **excluded** from `rememberCompleted` until a reconcile procedure exists?

---

## Inconsistency detection

| Mechanism | Present? |
|---|---|
| Response flag `reconciliationRequired` | Yes |
| Audit outcome `PARTIAL` | Yes |
| Automated Auth↔profile drift detector | **NOT FOUND** |
| Operator reconcile UI / API | **NOT FOUND** |
| Background healer | **NOT FOUND** |

---

## Audit traceability

Sufficient for **investigation**, not for automated heal:

- Intent: `DurableAuditWriter.ACTION_LIFECYCLE_INTENT`
- Outcome: `ACTION_LIFECYCLE_OUTCOME` with SUCCESS / PARTIAL / FAILED
- Idempotency reference on responses
- No personal values in audit (field names / references)

---

## Recovery options supported by **existing** architecture (for owner choice)

| Option | Description | Risk |
|---|---|---|
| **O1. Manual Auth-first heal** | Operator uses Auth Admin (or future CADM-02 lifecycle retry) to match Auth to desired ban state, then ensure profile status matches | Requires live Auth credential; human error |
| **O2. Manual profile-first heal** | Operator sets `iam.user_profiles.status` to match Auth, then optional Auth retry | Direct DB/profile write outside normal UI if no manage path |
| **O3. Idempotent lifecycle retry (new key)** | Re-run deactivate/reactivate after fixing the failing side | May duplicate Auth side-effects (usually safe for ban); must not invent new audit schema |
| **O4. Declare N/A automated reconcile for Release 1** | Document that PARTIAL + audit + manual ops is the recovery; CSV clause (4) closed as owner-accepted procedure | Leaves desk status potentially stale until ops acts |
| **O5. Future CADM-02 reconcile endpoint** | New approved design (detect drift, single heal path) | **Out of Wave B** — needs design authorization |

---

## Exact decision required from owner

1. Which recovery option (O1–O5) is the **Release-1 reconciliation mechanism** for US-028 clause (4)?  
2. Which system is **authoritative** when Auth and profile disagree: Auth ban, profile status, or “both must match before success”?  
3. May ops use live Auth Admin on DEV/prod for heal, or must heal stay inside CADM-02 lifecycle only?  
4. Is automated drift detection required before marking US-028 COMPLETE?

**Until decided:** US-028 remains **PARTIAL**. Do not change audit event structure without authorization.
