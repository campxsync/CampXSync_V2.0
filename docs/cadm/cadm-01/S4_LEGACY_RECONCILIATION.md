# CADM-01-US-034 — Legacy college-admin-service reconciliation (proposal only)

**Story:** Legacy college-admin-service reconciliation — **CADM-01-US-034**  
**Status:** **Report delivered** (proposal only — no route removed, no 410, no migration executed)

## Plain language

Before retiring anything in the old college-admin-service, list what it still does for college profile and configuration, and propose keep / redirect to CADM-01 / retire — each with a reason. Owner approval is required before any change.

## Inventory (proposal)

| Legacy surface | Location | Proposal | Reason | ADM-02 / notes |
|---|---|---|---|---|
| `GET/PUT /api/v1/college-admin/profile` | `CollegeAdminController` ~122, 646–671 | **Keep** until S2 delegation live; then **redirect** UI to CADM-01 | Still the only write path for profile today; CADM-01 reads `core.colleges` but refuses saves (contract pending) | ADM-02 profile stories |
| Gateway aliases `/v1/college-profile`, `/v1/college-configs` | `GatewayConfig.java` | **Keep** | Point at college-admin; do not break existing clients | — |
| `GET/PUT /api/v1/college-admin/settings` | Controller ~417–424, 1320–1357 | **Keep** interim; CADM-01 shows effective catalogue read-only | College setting writes still in legacy; CADM-01 has no delegated save | ADM-02 settings |
| College desk pages under legacy chrome | frontend college routes | **Keep** operational desks; profile nav now points `/college/profile` (CADM-01) | Nav already added for CADM-01 read desk | — |
| Logic copied into CADM-01 | Profile field list from `core.colleges` | Noted as **moved (read)** not duplicated write | Write remains in legacy until IADM delegation | — |

## Explicit non-actions in this story

- No route answered with HTTP 410
- No route removed from gateway
- No cutover of writes to CADM-01

## Owner decision needed

1. When IADM-02 college-delegation contract ships, approve cutover of profile/setting writes from college-admin to CADM-01.
2. Approve retirement schedule for legacy `/college-admin/profile` and `/settings` after cutover evidence.
