# CADM-04 Audit Proof (`CADM-04-US-007` & `CADM-04-US-029`)

**Date:** 2026-12-04  
**Target DB:** Development Supabase `azulbaxszsqxymqmlwfe`

## 1. No Second Audit Store (`CADM-04-US-007`)
- `DurableAuditWriter.java` (`append(...)`) calls `SELECT audit.log_event(?, ?, ?, ?, ?, ?, 'INFO', NULL, ?::jsonb, NULL)` only.
- Live `information_schema.tables` query on `cadm04` returned **4** tables only (`account_link_requests`, `correction_referrals`, `directory_findings`, `finding_history`) and **zero** audit tables.

## 2. Shared `audit.events` Schema & Live Detail-View Row (`CADM-04-US-029`)
- `audit.events` columns: `id, tenant_id, college_id, event_time, action, principal_id, principal_type, resource_type, resource_id, status, severity, ip, user_agent, correlation_id, detail, created_at, created_by`.
- Live `CADM04_DETAIL_VIEW` write via `DurableAuditWriter.append(...)` returned UUID `04110dd8-b7d0-4e71-9da2-4577843cea3c` and read back from `audit.events`:
  `id=04110dd8-b7d0-4e71-9da2-4577843cea3c action=CADM04_DETAIL_VIEW resource_type=CADM04_DIRECTORY status=SUCCESS tenant_id=a0000000-0000-0000-0000-000000000001`.
- Fail-closed behavior when `audit.log_event` is unavailable is proven in `Cadm04AuditAndPrivacyTest.detailViewBlocksFailClosedWhenAuditUnavailable`.
