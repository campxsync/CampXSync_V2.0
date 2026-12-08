# CADM-02 Wave B — US-032 Live Permission-Revocation Runbook

**Date:** 2026-12-02  
**Mode:** RUNBOOK ONLY (live revoke **not executed**)  
**Baseline:** Wave A stop — `docs/cadm/cadm-02/evidence/US032_LIVE_REVOKE_WAVE_A.md`  
**DEV:** `azulbaxszsqxymqmlwfe`

---

## Runbook conclusion

# LIVE TEST UNEXECUTED — NO SAFE PER-USER REVOKE CONTRACT

Existing DEV proof remains the **`fault=revoked`** headed film (`docs/cadm/cadm-02/evidence/us032/DEMO.md`).  
Mutating shared `iam.role_permissions` for `cadm02.users.manage` would affect **all** College Admins sharing that role materialization.  
CADM-03 / IADM per-user permission administration for this key is **NOT FOUND** / Held (US-040–042).

---

## 1. Permission under test

| Item | Value |
|---|---|
| Key | `cadm02.users.manage` |
| Required for | Invite / edit / deactivate / reactivate mutations |
| View key (not revoked here) | `cadm02.users.view` |
| Enforcement | Java `iam.has_permission` / `requireManagePermission` on every mutation (US-032 AC1) |

---

## 2. How a synthetic identity receives it today

| Path | Notes |
|---|---|
| Role grant `COLLEGE_ADMIN` / `R04` → `iam.role_permissions` | Shared role→permission materialization |
| Seeded DEV College Admin | e.g. `campxsync@gmail.com` profile on college `a0000000-0000-0000-0000-000000000002` |
| Per-user override table for CADM-02 manage | **NOT FOUND** |

---

## 3. Existing revoke mechanisms

| Mechanism | Scope | Safe for US-032 live film? |
|---|---|---|
| DEV `fault=revoked` | Request-scoped simulation | Yes — already filmed; **not** live key revoke |
| `DELETE`/`UPDATE` `iam.role_permissions` for manage key on COLLEGE_ADMIN | **Shared** — all R04 with that role | **No** without owner + multi-user impact plan |
| Soft-delete / end `iam.role_assignments` for one user | Per-user **role** removal | Possible but changes identity posture (not “permission key revoke” alone); may be IADM/CADM-03 owned |
| IADM-03 grant revoke / catalogue change | Institute IAM governance | Legacy grant revoke routes exist; **not** approved CADM-02 US-032 path; catalogue changes can mutate shared `role_permissions` |
| CADM-03 role/permission admin | Held | **NOT FOUND** |

---

## 4. Per-user vs per-role vs shared

- **Permission key binding:** per-**role** via `iam.role_permissions` (shared).  
- **Role binding:** per-**user** via `iam.role_assignments`.  
- **True per-user permission grant revoke for `cadm02.users.manage`:** **NOT FOUND**.

---

## 5. Cross-user / cross-tenant impact

| Action | Impact |
|---|---|
| Remove `cadm02.users.manage` from COLLEGE_ADMIN role_permissions | All tenants/users depending on that role row lose manage (tenant-scoped rows may limit blast radius — still shared across users of that role in-tenant) |
| End one user’s COLLEGE_ADMIN assignment | That user only; may be legitimate IAM ops but outside CADM-02 ownership and not the Wave A “key revoke” test |
| fault=revoked | None beyond the request |

---

## 6. Propagation to active requests/sessions

US-032 implementation revalidates permission on **each mutation**. There is no long-lived “manage capability” cached across requests in CADM-02 beyond normal session identity.

After a real revoke:
- In-flight screen can still **render** controls until refresh.
- Next mutation must fail with authority-revoked / permission denied (already proven via fault).

JWT session itself is **not** killed by permission revoke (separate from US-023 Auth ban).

---

## 7. Before / after verification (when owner authorizes a safe path)

Only execute if owner picks a path that cannot harm unrelated users.

### Safe preferred path (if authorized): temporary per-user role assignment end on a **synthetic** R04 clone

1. Create/reuse synthetic DEV profile + COLLEGE_ADMIN assignment on disposable college (no shared production personas).  
2. Verify manage mutation **ALLOWED** (invite or deactivate non-guarded faculty target).  
3. Soft-end **only that user’s** `iam.role_assignments` row (or valid_to=now) — do **not** touch `role_permissions`.  
4. Without new login if possible, attempt mutation → expect block + UI refresh reason.  
5. Restore assignment.  
6. Confirm unrelated College Admins still manage.

### Forbidden without separate approval

- Delete `cadm02.users.manage` from shared `iam.role_permissions`.  
- Catalogue governance apply that rewrites role permission sets for live COLLEGE_ADMIN.  
- Any change on non-synthetic accounts.

---

## 8. Restoration

| If used | Restore |
|---|---|
| fault=revoked | N/A |
| Soft-ended assignment | Clear `deleted_at` / restore `valid_to`; verify manage again |
| Shared role_permissions (if ever approved) | Re-insert exact permission row; hash before/after; verify multiple admins |

---

## Owner decision required

1. Accept DEV `fault=revoked` as sufficient for Release-1 US-032, **or**  
2. Authorize **per-user role-assignment end** on a synthetic actor (runbook §7), **or**  
3. Wait for CADM-03 / IADM per-user permission revoke contract.

**Wave B:** live revoke remains **STOPPED**. US-032 stays **PARTIAL**.
