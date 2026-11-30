# IADM-02 — First delegable catalogue (decision record)

**Status: OWNER-APPROVED 30th Nov 2026
**Used by:** IADM-02-US-035 (Delegable catalogue), CADM-01 (College Profile & Configuration)
**Evidence:** docs/iadm/iadm-02/DELEGABLE_CANDIDATES.md and docs/iadm/iadm-02/RBAC_R04_FEE_ATTENDANCE_EXAM.md (30 Nov 2026)

## Rules that apply to every item
- Only items listed here can ever be delegated to a college; anything else is "not delegated".
- Nothing is delegated until R03 Institution Admin (own institute) or R01 Super Admin grants it.
- A setting that is Locked by IADM policy can never be delegated, even if listed.
- A delegation names one college and one item, lasts a fixed 90 days, and can be revoked at any time.
- R04 College Admin can never grant, widen or extend their own delegation.

## Proposed first catalogue (profile fields only)

| # | Item key | Kind | Plain meaning | Stored where today |
|---|---|---|---|---|
| 1 | `website` | Profile field | College public website | `core.colleges` |
| 2 | `email` | Profile field | College contact email | `core.colleges` |
| 3 | `phone` | Profile field | College contact phone | `core.colleges` |

No setting qualifies for the first catalogue (see below). The first release therefore delegates profile fields only.

## Excluded items, with evidence

| Item | Reason |
|---|---|
| `fees.late_fee_grace_days` | RBAC Matrix v3.0 section 11.4: R04 College Admin is **view only** on FIN-01 Fee Structure and FIN-02 Fee Collection; section 10 / CADM-D3 removes Finance manage from R04 |
| `attendance.min_pct` | Section 11.1 ACD-08: R04 is **view only**; CADM-01 blueprint A3 and Panel 13 leave academic configuration with the Academic Modules |
| `exam.grace_marks_max` | Section 11.3 has no R04 column; section 10 / CADM-D3 removes examination manage from R04; CADM-01 blueprint Panel 13 allows no examination configuration controls |
| `security.session_timeout_min` | Security control read by IADM-01; under a platform policy ceiling |
| `iam.delegation.max_validity_days` | Identity and access ceiling read by IADM-03 |
| All `billing.*` keys | Platform-scope commercial controls read by IADM-04 |
| `name`, `legalName`, `code` | Identity fields; higher misuse risk, not for a first catalogue |
| Policy `IADM02_POL_PLATFORM_BASELINE` | Platform policy, not a college-delegable item |

## Notes
- No cfg setting is college-level today (scoped value store has 0 rows) and none is owned by R04 under the matrix. Settings stay visible to R04 as "Inherited from IADM" or "Locked by IADM policy", read-only.
- Profile fields stay delegated and fail closed until the owner decides otherwise.
- If the owner later wants a delegable setting, it must be a genuinely college-owned, non-academic, non-finance, non-security setting, added as a new catalogue entry with an owner decision. If a college should tune attendance or examination rules, the actor would be the domain role (for example Principal or Dean) through the academic domain, which is a separate decision outside CADM-01.
- If institute-level overrides (parked story US-031) are ever enabled, a precedence rule between an institute override and a delegated college value must be decided first.
