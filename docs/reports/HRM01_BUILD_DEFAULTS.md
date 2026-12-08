# HRM-01 Employee Information Service — Build Defaults & Configuration Register

**Date:** 2026-12-08  
**Branch:** `feature/java-backend-integration`  
**Service:** `services/hrm-services/hrm-01-employee-info-service` (Port `8115`)  

| Setting / Parameter | Code / Production Default | Non-Prod DEV (`start_stack.ps1`) | Owner Decision / Reference |
|---|---|---|---|
| **HTTP Port** | `8115` (`Hrm01Server.DEFAULT_PORT`) | `8115` | Step 0 Task A |
| **Gateway Route Prefix** | `/api/v1/hrm/01` → `http://localhost:8115/api/v1/hrm/01` | Same | `GatewayConfig.java` |
| **Middleware Allowlist (`CAMPX_HRM01_ALLOWLIST`)** | `""` (empty → **deny all** in `frontend/src/middleware.ts`) | `R17,R18,R05,R08,R04,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,HOD,COLLEGE_ADMIN,AUDITOR` | `start_stack.ps1` / `US-009` |
| **Internal HMAC Auth** | `campx.internal.auth.enabled=true` | `true` | `GatewayHmacVerifier` / `US-017` |
| **R04 (`COLLEGE_ADMIN`) Scope** | Read-only T1/T2 directory (`hrm01.view`, `hrm01.view.all`, `hrm01.review`, `core.pii.read`; no `write`/`manage`) | Same | `HRM01-OD-01` / `US-015` |
| **Employee Number Format** | `EMP-{YYYY}-{NNNNNN}` via `core.number_sequences` (fallback count+1) | Same | `HRM01-OD-02` / `US-021` |
| **Lifecycle Statuses** | 11 states (`DRAFT`, `PENDING_VERIFICATION`, `ACTIVE`, `PROBATION`, `ON_LEAVE`, `SUSPENDED`, `NOTICE_PERIOD`, `EXITED`, `RETIRED`, `DECEASED`, `ARCHIVED`) | Same | `HRM01-OD-03` / `US-040` |
| **Search Page Limit** | Default `20`, Max `100` | Same | `Hrm01DomainService.MAX_PAGE_SIZE` / `US-026` |
| **Batch Context Limit** | Max `100` employee IDs per request | Same | `Hrm01DomainService.MAX_BATCH_SIZE` / `US-046` |
| **Idempotency TTL** | `24 hours` (`hrm.employee_idempotency_keys.expires_at`) | Same | `US-024` |
| **Dual-Control (SoD)** | `R18` core identity corrections & status transitions → `PENDING_APPROVAL`; `R17` approves (`approver_id != requester_id`) | Same | `HRM01-OD-06` / `US-019`, `US-033`, `US-041` |
| **Parked / Deferred** | Kafka (`US-056`), Retention/DPDP erasure (`US-057`), `R04` writes (`US-058`), Reporting tree (`US-059`) | Same | Blueprint §12, §18 |
