# PART B — R31 / R03 session blockers (exact reason codes)

Date: 2026-11-30  
Scope: dashboard layout / `/api/auth/resolve` / CADM-01 college desk access.  
Rule followed: fix root cause only; no bypass, mock, or CADM-only special-case weakenings.

## How `/api/auth/resolve` decides

`GET|POST /api/auth/resolve` calls `resolveUserRole(supabase)` and returns:

- success path: `{ success: true, role, destination }`
- failure path: `{ success: false, reason }` where `reason` is one of  
  `unauthenticated` | `no_profile` | `inactive_membership` | `tenant_suspended` | `subscription_inactive` | `no_role_assigned` | `db_error`

Middleware then applies route guards using the JWT / `campx_test_session` `app_metadata.role` string (not the UI role alone).

## Registrar (R31) — exact reason trail

| Check | Result when blocked (pre-fix) | Meaning |
|---|---|---|
| `/api/auth/resolve` | Often **success** with `role=registrar` once Auth JWT + `iam.role_assignments` REGISTRAR exist | Role resolve itself was not the primary CADM desk failure |
| Middleware `/college/*` | Allowed only via `registrarCanAccessCollegePath` for `/college/profile` (and other STM desks) | Not a hard deny when role claim is `REGISTRAR`/`R31` |
| CADM-01 BFF `/api/college/profile` | Allowed for `registrar` | OK |
| CADM-01 effective-config empty | Looked like “blocked desk” | Root cause: RLS hid `cfg.setting_definitions` for non-privileged readers → empty config / confusing UI. Fixed by privileged catalogue read in CADM-01 service (`c831e7e`), not by loosening auth |

**R31 root cause (honest):** not a false `no_role_assigned` from resolve for the seeded Registrar pilot; the painful symptom was empty/broken config surface under RLS. Auth path remained fail-closed.

## Institution Admin (R03) — exact reason trail

| Check | Result when blocked (pre-fix) | Meaning |
|---|---|---|
| `/api/auth/resolve` | **`no_role_assigned`** or wrong UI bucket when `INSTITUTION_ADMIN` assignment missing / on wrong tenant | No active business role in verified tenant |
| Alternate | **`no_profile`** if `iam.user_profiles` missing for the Auth user on the target tenant | Profile required before role mapping |
| Middleware `/college/profile` | Denied unless `isInstitutionAdminUser` and path is exactly college profile | R03 is not College Admin; only the profile desk exception applies |
| CADM-01 college list | Empty / wrong college | Root cause: R03 scope query needed own-institute colleges; fixed in CADM-01 domain service (`c831e7e`) |

**R03 root cause (honest):** Auth user lacked a durable `INSTITUTION_ADMIN` assignment (and matching profile) on `DEV_TEST_TENANT`, so resolve returned **`no_role_assigned`** (or failed earlier with **`no_profile`**). Data fix + college-scope query repair; middleware still only opens `/college/profile` for Institution Admin (no full college-admin grant).

## Shared pieces changed (already committed earlier; called out for this prompt)

| Change | Why | Weakens security? |
|---|---|---|
| Gateway strips/overwrites forged `X-College-Id` (`3c05f8c`) | College scope from verified identity only (Blueprint E3) | No — tighter |
| CADM-01 privileged `setting_definitions` read + R03 college list (`c831e7e`) | Catalogue/scope owned by service under gateway HMAC | No — still tenant-bound; no client role trust |
| Middleware Institution Admin → `/college/profile` only | Matches R03 View-only CADM desk | No — narrower than College Admin |

## R05 Principal (this prompt)

Prompt says: do **not** create Auth user; skip R05 headed pass. (A later owner authorization created R05; this resume still skips R05 for PART C demos.)
