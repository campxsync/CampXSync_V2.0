# API Gateway Rate Limiter — Data-Movement Groups (Prompt 6)

**Date:** 2026-12-07  
**Environment:** DEV (`azulbaxszsqxymqmlwfe`)  
**Component:** API Gateway (port **8080**)  
**Registry before:** `2b857d9c` — Gateway data-movement rate limiter work in progress  
**Feature commit:** `9f510776` — data-movement rate limiter groups  
**Registry after:** `36ae9ad9` — Gateway data-movement rate limiter verified  

---

## Step B — Read-only reconfirmation

### 1. Authentication and limiter placement
- Client presents Supabase JWT to the Gateway.
- Gateway validates JWT, optionally resolves authoritative identity (tenant, role, college) from PostgreSQL.
- Trusted identity is forwarded to services as `X-Tenant-Id`, `X-User-Id`, `X-User-Role`, `X-College-Id` plus HMAC (`X-Gateway-Timestamp`, `X-Gateway-Signature`).
- Limiter runs in `ReverseProxyHandler` **after** authentication / identity resolution and **before** the downstream proxy call (`api-gateway/src/main/java/com/campx/gateway/router/ReverseProxyHandler.java`).

### 2. Route registration and `acd01-bulk`
- Routes live in `GatewayConfig` route table.
- ACD-01 bulk paths are explicit entries; reserved group name **`acd01-bulk`** was documented in Prompt 5 and is now enforced by `GatewayRateLimiter.resolveRouteGroup`.

### 3. CADM-08 endpoints (from controller / OpenAPI skeleton)
| Kind | Method + path |
|---|---|
| Import (fixture) | `POST /api/v1/cadm/08/fixture/import` |
| Import (intake validate) | `POST /api/v1/cadm/08/intake/validate` |
| Export | `POST /api/v1/cadm/08/export`, `GET /api/v1/cadm/08/export/status` |
| Connection-test | `POST /api/v1/cadm/08/connector/test` |

Source: `services/administration-services/cadm-08-integration-service/.../Cadm08Controller.java`.

### 4. What CADM-08 reads to keep real flows off
- Runtime switch: `campx.cadm08.realFlows` / **`CAMPX_CADM08_REAL_FLOWS`** (default **false**) via `Cadm08FeatureFlags.isRealFlowsEnabled()`.
- Message text mentions Gateway rate limiting must cover CADM-08, but **there is no code that probes Gateway groups**.
- **What CADM-08 still has to do (without doing it here):** leave `CAMPX_CADM08_REAL_FLOWS` off until owner enables it; optionally add an explicit “Gateway groups verified” check. This prompt does **not** flip the switch.

### 5. Downstream throttling (do not confuse)
- Student module: in-service `RateLimiter` on roster search / export (`StudentAuditAndRateLimitTest`) — process-local, not Gateway.
- CADM-08: in-service `Cadm08RateLimiter` on fixture import — defence-in-depth, separate from Gateway.

---

## Design (Step C)

| Topic | Implementation |
|---|---|
| Mechanism | In-process **token bucket** keyed by verified **tenant + user + route group** |
| Memory | Idle TTL eviction + max-key cap |
| Config | Group name, rate/minute, burst, data-movement flag via system properties / env |
| New groups | `acd01-bulk`, `cadm08-import`, `cadm08-export`, `cadm08-connection-test` |
| Legacy | Existing `cadm01`…`cadm08` desk prefixes retained (not newly added by this prompt; behaviour preserved) |
| Unlimited | Student routes, non-bulk ACD courses, health, anything with `resolveRouteGroup == null` |
| 429 | HTTP **429** (too-many-requests), `Retry-After`, body: `GATEWAY_RATE_LIMITED` + message + `correlationId` only |
| Fail-closed | Data-movement groups on missing/invalid config or evaluation error |
| Fail-open | Non-data-movement groups on evaluation error |
| Observability | WARN log: `group=… collegeRef=… correlation=…` only; startup INFO lists active group **names** via `describeActiveGroups()` |

---

## Evidence

| Artifact | Path |
|---|---|
| Defaults | `docs/reports/GATEWAY_RATE_LIMITER_DEFAULTS.md` |
| Live DEV proof | `docs/reports/gateway-rate-limiter/evidence/LIVE_PROOF.json` |
| Proof script | `scripts/dev/gateway_rate_limiter_live_proof.mjs` |
| Unit + integration tests | `GatewayRateLimiterTest`, `GatewayRateLimitIntegrationTest` |

### Live DEV results (8/8 PASS)
- `acd01-bulk`: statuses `[200,200,429]`, `Retry-After=8`, `GATEWAY_RATE_LIMITED`, correlation present.
- Second user (College Admin **R04**): **403** from ACD permission gate — **not** Gateway 429 from Principal (**R05**) bucket.
- Unlimited `/actuator/health`: **200**.
- `cadm08-import`: fourth request **429**; after wait, not 429 (fixture may still return 403 from CADM-08 rules — limiter released).
- Marker / JWT shape absent from 429 body.

### Tests
| Suite | Result |
|---|---|
| `GatewayRateLimiterTest` + `GatewayRateLimitIntegrationTest` | **18** run, **0** fail |
| Full `api-gateway` Maven suite | **201** run, **2** fail (pre-existing: `GatewayInstituteAdminIntegrationTest.testNonPlatformRoleRejectedForOnboarding`, `GatewaySubjectIntegrationTest.testRouteSubjectVersionDiffViaGateway` — reproduced with limiter code stashed) |

### Permission hash (no IAM DDL this pass)
| Check | Count | MD5 |
|---|---|---|
| `iam.permissions` (codes only) | 730 | `67ffc8ac98d4e3db9c0c155985260dca` |
| `iam.role_template_permissions` (active) | 2371 | `7ea05f305eff9a372f01943c9dfa0840` |

Matches Prompt 5 non-mutating baseline.

---

## Findings / limitations / carry-over

1. **Per-instance only** — counters are not shared across Gateway JVMs (documented limitation; not a blocker).
2. **CADM-08 real flows** still gated by `CAMPX_CADM08_REAL_FLOWS`; adapter + switch remain next (owner).
3. **Owner confirmation** of rate/burst defaults.
4. **Pre-existing** Gateway suite failures (institute onboard message text; subject version create 422) — out of Prompt 6 scope.
5. Legacy CADM desk groups (`cadm01`…`cadm08`) remain limited as before; Prompt 6 did not add new limits to CADM-05/CADM-06 beyond what already existed.

---

## Blockers

**None.**
