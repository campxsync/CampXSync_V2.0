# CADM-02 Wave C — US-032 Assignment-End Feasibility (C5)

**Date:** 2026-12-02  
**Owner decision:** Investigation only — **no live execution** before runbook review  
**Prior:** `wave_b/US032_LIVE_REVOCATION_RUNBOOK.md`, `evidence/US032_LIVE_REVOKE_WAVE_A.md`

---

## Feasibility verdict

| Path | Feasible? | Live this wave? |
|---|---|---|
| Shared `iam.role_permissions` delete for `cadm02.users.manage` | Technically yes | **FORBIDDEN** (blast radius) |
| New per-user permission revoke architecture | N/A | **Not authorized** |
| Soft-end **one** synthetic user’s `iam.role_assignments` COLLEGE_ADMIN row | **YES** — existing model | **Not executed** — awaiting owner review of this runbook |
| DEV `fault=revoked` | Already filmed | Retained partial proof |

---

## Safe candidate mechanism (existing model)

**Operation:** Set `valid_to = CURRENT_DATE` or `deleted_at = now()` on a **single** synthetic `iam.role_assignments` row that grants `COLLEGE_ADMIN` / R04 to a disposable DEV profile.

| Attribute | Assessment |
|---|---|
| Scope | Per-assignment / per-user (that row only) |
| Shared role_permissions | Untouched |
| Other College Admins | Unaffected if they have their own assignments |
| Cross-tenant | Row is tenant-scoped; still verify `tenant_id` in WHERE |
| Propagation | Next mutation → `iam.has_permission('cadm02.users.manage')` false for that user |
| Session JWT | Unchanged (not Auth revoke) |
| Restoration | Clear `deleted_at` / restore `valid_to`; re-check permission |

---

## Required preconditions before live film

1. Synthetic actor distinct from production personas (`campxsync@gmail.com` etc.).  
2. Snapshot of the assignment row (id, tenant_id, role_id, valid_to, deleted_at).  
3. Before: manage mutation ALLOW on invite or non-guarded target.  
4. Soft-end assignment.  
5. After: same mutation BLOCKED (`CADM02_AUTHORITY_REVOKED` or permission deny).  
6. Restore assignment; confirm manage restored.  
7. Confirm peer College Admins still manage.

---

## Impact analysis summary

| Risk | Mitigation |
|---|---|
| Wrong row / wrong user | Explicit UUID filters; dry-run SELECT first |
| Leaving actor without restore | Mandatory restore step + verification query |
| Confusing with Auth session kill | Document: assignment-end ≠ session revoke |
| IADM/CADM-03 ownership of grants | Ops must treat as DEV IAM maintenance, not CADM-02 product UI |

---

## Wave C action

**Live assignment-end test: STOPPED** pending owner review of this feasibility finding.

DEV fault headed evidence remains: `docs/cadm/cadm-02/evidence/us032/DEMO.md`.

**US-032:** stays **PARTIAL**.
