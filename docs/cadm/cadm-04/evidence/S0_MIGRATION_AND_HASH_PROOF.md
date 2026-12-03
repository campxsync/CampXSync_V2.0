# CADM-04 Slice S0 — Foundation, Migration & Hash Proof

**Target DB:** Development Supabase `azulbaxszsqxymqmlwfe` (never staging or production)  
**Migration:** `database/migrations/20261203180000_cadm04_foundation_keys_and_schema.sql`  
**Rollback:** `database/migrations/20261203180000_rollback__cadm04_foundation_keys_and_schema.sql`

## Non-CADM-04 Permission Hash Proof (Before vs After)

| Check | Before Count | Before MD5 | After Count | After MD5 | Match |
|---|---|---|---|---|---|
| `iam.permissions` (non-`cadm04.%`) | 694 | `86f89c12e1a0344612426a17be09e266` | 694 | `86f89c12e1a0344612426a17be09e266` | **YES** |
| `iam.role_template_permissions` (non-`cadm04.%`) | 2277 | `b49b6373d90f978044b2ff4244d40868` | 2277 | `b49b6373d90f978044b2ff4244d40868` | **YES** |
| `iam.role_permissions` (non-`cadm04.%`) | 289053 | `2579ecdbd0ce3daa8a97d701fab4ceda` | 289053 | `2579ecdbd0ce3daa8a97d701fab4ceda` | **YES** |

## Additive `cadm04.*` Counts
- `cadm04.*` permissions: **5** (`cadm04.directory.view`, `cadm04.detail.view`, `cadm04.quality.manage`, `cadm04.link.request`, `cadm04.link.review`)
- `cadm04.*` role template grants: **13** (`R04` 5, `R05` 2, `R08` 3, `R31` 2, `R10` 1)

## `cadm04` Schema FORCE RLS Verification

| Table | RLS Enabled | FORCE RLS |
|---|---|---|
| `cadm04.account_link_requests` | `true` | `true` |
| `cadm04.correction_referrals` | `true` | `true` |
| `cadm04.directory_findings` | `true` | `true` |
| `cadm04.finding_history` | `true` | `true` |

## S0 Unit Tests
- `mvn test -pl services/administration-services/cadm-04-directory-service`: **9 tests run, 0 failures, 0 errors, 0 skipped** (`CollegeScopeGuardTest`: 4, `FieldTierFilterTest`: 2, `SourceAdapterFailClosedTest`: 3).
