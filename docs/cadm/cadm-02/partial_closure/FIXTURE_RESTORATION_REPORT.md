# DEV fixture restoration report — PARTIAL consolidated closure

**Date:** 2026-12-02  
**Project:** `azulbaxszsqxymqmlwfe`

| Fixture / change | Applied? | Restored? | Verification |
|---|---|---|---|
| US-026 self-guard headed (no DB mutate) | N/A UI only | N/A | Action refused; no profile status change intended |
| US-026 ceiling / last-admin Wave C fixtures | Prior wave | Restored in Wave C | Prior evidence |
| US-032 assignment soft-end | Prior wave | Restored (`valid_to=2027-10-21`) | Wave C final |
| R08 seed | **Not applied** (D-04) | N/A | Contract unavailable |
| Shared `iam.role_permissions` | Untouched | N/A | No edits |
| US-036 cleanup execute | Dry-run only | N/A | `cadm02_cleanup_demo_invites.mjs` list-only |
| Live Auth ban on synthetic | Not enabled this pass | N/A | Capture mode |

**Leftover destructive state:** none introduced by this closure pass.
