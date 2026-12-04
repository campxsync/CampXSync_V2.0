# CADM-04 Proof Pass Close-Out Report

**Date:** 2026-12-04  
**Branch:** `feature/java-backend-integration` (local commits only, never pushed)  
**Agreement checked:** `docs/AGREEMENT_V2.1.md` (Version: V2.1 – FINAL Agreement)  
**Target DB:** Development Supabase `azulbaxszsqxymqmlwfe` only

## Reconciled Story Counts (53 Total)
- **Demo-verified:** 26
- **Screen-ready:** 5
- **API-ready:** 7
- **Partial:** 10
- **HELD:** 5

## Measured Numbers
- `cadm-04-directory-service`: **21/21** passed (`Cadm04AuditAndPrivacyTest`: 3, `Cadm04QualityAndLinksTest`: 5, `Cadm04ReadDesksTest`: 4, `CollegeScopeGuardTest`: 4, `FieldTierFilterTest`: 2, `SourceAdapterFailClosedTest`: 3).
- `api-gateway` pre-existing check: `GatewayInstituteAdminIntegrationTest.testNonPlatformRoleRejectedForOnboarding` failed identically on `9d5eacf` (before CADM-04); `GatewaySubjectIntegrationTest.testRouteSubjectVersionDiffViaGateway` passed standalone on both `9d5eacf` and `HEAD`.
- Search speed (`CADM-04-US-030`, 25 results via live headed browser): **`coldMs=1136ms`**, **`warmMs=885ms`** (both ≤ 2,000ms target).
- Rate limiting (`CADM-04-US-009`, 65 burst requests via browser): **`7` of `65` returned `429`** at CADM-04 service ingress (`api-gateway` has no built-in rate limiter).
- Live `audit.events` proof (`US-007`, `US-029`): `CADM04_DETAIL_VIEW` row `04110dd8-b7d0-4e71-9da2-4577843cea3c` written via `audit.log_event` and read back; `cadm04` has 0 audit tables.
- Live `FORCE RLS` isolation proof (`US-027`): `tenantB` `SELECT` returned `0`, `UPDATE` affected `0` rows.
