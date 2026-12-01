# CADM-02-US-007 — Own service behind API Gateway

**Date:** 2026-12-01  
**Service folder:** `services/administration-services/cadm-02-user-management-service`  
**Port:** **8108**  
**Gateway prefix:** `/api/v1/cadm/02` → `http://localhost:8108/api/v1/cadm/02`

## Acceptance

| Criterion | Evidence |
|---|---|
| Own Java service folder (not module inside college-admin) | `cadm-02-user-management-service` |
| Health endpoint | `GET /api/v1/cadm/02/health` (+ `/health`) |
| HMAC required for non-health | Unit test `Cadm02HealthAndHmacTest.overviewWithoutGatewaySignatureIsRefused` |
| Gateway registration | `GatewayConfig` route `/api/v1/cadm/02` |
| No port clash | 8108 free; stop/check/start/restart scripts updated |
| Legacy `/api/v1/college-admin/users` not retired | Still present on college-admin (in-memory); Step 0: rewrite into CADM-02 (durable work US-010+) |
| Tests | `mvn test -Dtest=Cadm02HealthAndHmacTest` — PASS |

## Notes

- No new Docker/VM/broker.
- Stack launch requires `classpath.txt` (produced by Maven `dependency:build-classpath`).
