# CADM-02 Wave C — HOD UI / BFF Readiness (C2)

**Date:** 2026-12-02  
**Decision:** Prepare distinct HOD limited-view bucket (D-04 precondition).  
**R08 seed / headed dept-scope:** **NOT executed** (D-02 Option A unmet).

---

## Changes delivered

| Area | Change |
|---|---|
| UI role | New `UserRole` value `hod` — no longer folds `HOD`/`R08` into `faculty` |
| BFF | `CADM02_VIEW_ROLES` includes `hod`; manage/history remain college_admin only |
| Middleware | `isHodUser`; `/college/users*` allowed; `/faculty*` denied for HOD |
| Nav | `hod` nav = User Administration only |
| Shell | Badge “HOD (R08)”; sidebar label “Head of Department” |
| Home | `/` → `/college/users` for `hod` |
| Role policy | `defaultDashboardForRole`, `isReturnToAuthorizedForRole`, `gatewayActorRoleHint` |
| Test session | Persona `hod` accepted; JWT requires `HOD_EMAIL`/`HOD_PW` (not seeded yet) |

**Backend remains authoritative:** Java `iam.has_permission` + limited-view filter. BFF is coarse gate only.

---

## Explicit non-inheritance

HOD does **not** receive:

- Faculty attendance / sessions / timetable / advisees / roster desks
- College Admin manage (invite / deactivate / history)
- Principal college-profile desk (unless later owner-approved)

---

## Remaining blockers for live R08 verification

1. D-02 Academic Modules contract  
2. D-04 synthetic HOD identity + department mapping via that contract  
3. `.env.audit` `HOD_EMAIL` / `HOD_PW` after seed  
4. Retarget CADM-02 `loadActorDepartmentId` from interim IAM to Academic Modules feed  
5. Headed limited-view / out-of-dept films  

---

## Files touched

- `frontend/src/lib/auth/resolve-role.ts`
- `frontend/src/lib/auth/role-policy.ts`
- `frontend/src/lib/auth/audit-credentials.ts`
- `frontend/src/app/api/college/users/route.ts`
- `frontend/src/app/api/auth/test-session/route.ts`
- `frontend/src/middleware.ts`
- `frontend/src/lib/nav-config.ts`
- `frontend/src/components/shell/sidebar.tsx`
- `frontend/src/components/shell/topbar.tsx`
- `frontend/src/app/page.tsx`
