# API Gateway Rate Limiter — Defaults

**Date:** 2026-12-07  
**Component:** API Gateway (`api-gateway`, port **8080**)  
**Label:** All values below are **agent default, pending owner confirmation** unless marked measured.

## Chosen defaults

| Setting | Value | Why / evidence |
|---|---|---|
| Limiter enabled | `true` (`campx.gateway.rateLimit.enabled` / `CAMPX_GATEWAY_RATE_LIMIT_ENABLED`) | Existing Gateway default retained |
| Window (legacy CADM desk groups) | **60_000 ms** | Existing Gateway default |
| Legacy CADM desk default | **120** requests per window | Existing Gateway default for `cadm01`…`cadm08` desk traffic (unchanged by Prompt 6) |
| Idle bucket TTL | **300_000 ms** (5 min) | Bounds memory; idle keys evicted |
| Max live bucket keys | **10_000** | Hard cap with oldest-access eviction |
| Key shape | `tenantId \| userId \| routeGroup` | Gateway-verified identity only |
| Algorithm | Token bucket (rate + burst) | Prompt 6 mechanism |
| Fail-closed | **Data-movement groups only** | Missing/invalid config or evaluation error → refuse |
| Fail-open | Non-data-movement groups | Evaluation error → allow (desk screens stay up) |
| 429 body | `GATEWAY_RATE_LIMITED` + plain message + `correlationId` | No tenant/user/payload |
| `Retry-After` | Seconds until next token | HTTP 429 (too-many-requests) |

### Data-movement groups (Prompt 6)

| Group | Paths | ratePerMinute | burst | dataMovement |
|---|---|---|---|---|
| `acd01-bulk` | `POST /api/v1/courses/bulk/validate`, `POST /api/v1/courses/bulk/import` (+ academics aliases) | **6** | **2** | true |
| `cadm08-import` | `POST /api/v1/cadm/08/fixture/import`, `POST /api/v1/cadm/08/intake/validate` | **10** | **3** | true |
| `cadm08-export` | `POST /api/v1/cadm/08/export`, `GET /api/v1/cadm/08/export/status` | **10** | **3** | true |
| `cadm08-connection-test` | `POST /api/v1/cadm/08/connector/test` | **20** | **5** | true |

Config knobs (per group name `G`):  
`campx.gateway.rateLimit.G`, `campx.gateway.rateLimit.G.burst`, `campx.gateway.rateLimit.G.dataMovement`  
Env: `CAMPX_GATEWAY_RATE_LIMIT_<G_WITH_UNDERSCORES>` (+ `_BURST`, `_DATA_MOVEMENT`).

## Measured timings (DEV)

| Probe | Result | Source |
|---|---|---|
| ACD-01 bulk validate @25 rows (direct :8083, Prompt 5) | **6408 ms** | `docs/reports/acd01-bulk-import/evidence/LIVE_PROOF.json` |
| ACD-01 approx per-row validate | ~**256 ms**/row | Prompt 5 / owner brief |
| Gateway course-route timeout | **10_000 ms** | Existing Gateway course-route budget |
| Live Gateway 1-row validate (cold, Principal R05) | **4624 ms** | `docs/reports/gateway-rate-limiter/evidence/LIVE_PROOF.json` (`acd01_bulk_burst` first status 200) |

**Choice rationale for `acd01-bulk`:** a single user must not stack enough concurrent/serial 25-row validates to exceed the 10 s Gateway course timeout budget. At ~6.4 s per 25-row batch, **burst 2** and **6 requests/minute** keep one actor well below sustained overload. Agent default, pending owner confirmation.

**CADM-08 groups:** fixture/import and export/connection-test are lighter than ACD-01 catalogue validate; defaults are slightly higher but still data-movement-conservative. Agent default, pending owner confirmation.

## Limitation (not a blocker)

Limits are **per Gateway JVM instance** (in-memory only; no Redis). Multi-instance deployments do not share counters — carry-over for a shared store if multi-node Gateway is ever required.
