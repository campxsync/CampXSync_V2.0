# CADM-02 Wave C — US-028 O4 Manual Recovery Procedure

**Date:** 2026-12-02  
**Owner decision:** **O4** — Release 1 manual operational recovery (no automated reconcile endpoint)  
**Constraint:** No change to `rememberCompleted`, audit structure, or lifecycle authority in this wave.

---

## Accepted Release-1 behaviour (O4)

- Partial lifecycle outcomes remain visible (`success=false`, Panel 6 technical / blocked).
- `reconciliationRequired=true` retained on Auth/profile divergence.
- Durable audit intent/outcome (`PARTIAL` / `FAILED`) remain available.
- Partial results must **never** be presented as successful.
- Desk status may stay stale until an operator recovers.
- **No** automated reconciliation endpoint or background healer.

---

## How divergence appears

| Scenario | Profile (`iam.user_profiles.status`) | Auth ban | API flags |
|---|---|---|---|
| A. Auth OK / profile fail | Unchanged | May be banned (live) or capture-only | `AUTH_OK_PROFILE_FAIL`, `reconciliationRequired` |
| B. Profile OK / Auth fail | Updated to desired | Unchanged / fail | `PROFILE_OK_AUTH_FAIL`, `reconciliationRequired` |
| C. Audit outcome unconfirmed | Depends | Depends | Exact copy: “The result could not be confirmed” |

**Detection:** S07/Panel 6 non-success + history reference + optional audit outcome `PARTIAL`.

---

## Operator recovery procedure (DEV / ops)

### 1. Identify the partial

1. Note `idempotencyRef`, `targetUserId`, `operation` (deactivate/reactivate), `partialFailure`, `history reference` / audit IDs from the UI or API response.  
2. Read `iam.user_profiles.status` for the target (DEV: project `azulbaxszsqxymqmlwfe` only).  
3. If live Auth was enabled, inspect Auth Admin user ban state via approved Admin tooling (service-role server-side only — never from browser).

### 2. Choose authority for the intended end state

| Intended outcome | Profile | Auth |
|---|---|---|
| Account off | `INACTIVE` | Banned (`ban_duration`) |
| Account on | `ACTIVE` | Unbanned (`none`) |

O4 does **not** invent an automatic winner. Operator decides the intended business end state, then aligns both stores.

### 3. Recover (manual, existing paths only)

**Preferred:** CADM-02 lifecycle with a **new** idempotency reference and **no** DEV fault, after fixing the failing side (e.g. Auth credentials, DB writeability).

- Same `idempotencyRef` will **resume the frozen partial** (`rememberCompleted` includes failures) — do **not** expect heal on replay.  
- New key re-runs guardrails + profile + Auth on the success path.

**Alternate (DEV restore precedent):** Owner-approved SQL restore of `iam.user_profiles.status` (Wave A used this after fault demos), then lifecycle if Auth still mismatched.

**Auth-only Admin adjust:** Only with authorized service-role ops; then confirm profile matches.

### 4. Verify

1. Profile status matches intended.  
2. Auth sign-in / ban state matches intended (live) or capture honesty (DEV).  
3. UI list/detail shows correct status.  
4. Audit trail retains original PARTIAL + any successful recovery outcome — do not delete audit rows.

### 5. Avoid duplicate side effects

- Prefer one recovery attempt with a new idempotency key after diagnosis.  
- Do not loop capture fault switches on production-like identities.  
- Ban/unban is generally idempotent at Auth Admin; still treat live Auth as high-risk.

---

## Unresolved items (return to owner — no silent change)

| Question | Status |
|---|---|
| Exclude partials from `rememberCompleted`? | **Open** — Wave C did **not** change code |
| Exact production ops runbook / who may use Auth Admin | Owner / ops policy |
| Evidence bar to mark US-028 COMPLETE under O4 | Owner — Wave A films + this procedure may suffice if accepted |

**US-028 classification:** remains **PARTIAL** until owner accepts this procedure as AC (4) evidence.
