# HRM-02 Leave Management Service — Build Defaults & Configuration Register

**Date:** 2026-12-09  
**Branch:** `feature/java-backend-integration`  
**Service:** `services/hrm-services/hrm-02-leave-management-service` (Port `8116`)

| Setting / Parameter | Code / Production Default | Non-Prod DEV (`start_stack.ps1`) | Owner Decision / Reference |
|---|---|---|---|
| **HTTP Port** | `8116` (`Hrm02Server.DEFAULT_PORT`) | `8116` | `HRM02-OPEN-11` |
| **Gateway Route Prefix** | `/api/v1/hrm/02` → `http://localhost:8116/api/v1/hrm/02` | Same | `HRM02-OPEN-10` / `GatewayConfig.java` |
| **Gateway Rate-Limit Group** | `hrm02-bulk` (`10 req/min`, burst `3`, fail-closed data-movement) | Same | `GatewayRateLimiter.java` |
| **Middleware Allowlist (`CAMPX_HRM02_ALLOWLIST`)** | `""` (empty → **deny all** in `frontend/src/middleware.ts`) | `R17,R18,R05,R08,R04,R10,R28,HR_MANAGER,HR_OFFICER,PRINCIPAL,HOD,COLLEGE_ADMIN,FACULTY,AUDITOR` | `start_stack.ps1` / `US-010` |
| **Internal HMAC Auth** | `campx.internal.auth.enabled=true` | `true` | `GatewayHmacVerifier` / `US-019` |
| **`HRM-01` Policy Allowlist** | 11 attributes only (`employeeId`, `employeeNo`, `status`, `employmentType`, `designationId`, `departmentId`, `collegeId`, `campusId`, `dateOfJoining`, `probationEndDate`, `gender`) | Same | `HRM02-OPEN-03`, `HRM02-OPEN-16` |
| **Lifecycle States (11)** | `DRAFT`, `SUBMITTED`, `PENDING_APPROVAL`, `RETURNED`, `REJECTED`, `APPROVED`, `SCHEDULED`, `AVAILED`, `COMPLETED`, `CANCELLED`, `WITHDRAWN` | Same | Blueprint V1.1 `§6`, `US-052` |
| **Balance Concurrency** | Pessimistic `SELECT ... FOR UPDATE` on `hrm.employee_leave_balances` + `row_version` | Same | `HRM02-OPEN-12` / `US-035` |
| **Bulk / Batch Limit** | Max `100` items per request (`MAX_BATCH_SIZE`) | Same | `US-030`, `US-062` |
| **Idempotency TTL** | `24 hours` (`hrm.leave_idempotency_keys.expires_at`) | Same | `US-030`, `US-040`, `US-046` |
| **Approver Routing & SoD** | Staff→`R08`; HOD→`R05`; Principal/HR/unassigned→`R05`/`R17` fallback; never self; `R17` not routine line approver | Same | `HRM02-OPEN-05` / `CA-03`, `CA-04` |
| **`R04` & `R28` Posture** | `R04` (`COLLEGE_ADMIN`) view-only (strips `reason` & `documentRefId`); `R28` (`AUDITOR`) read-only; `R02` excluded | Same | `CA-02`, `CA-11` / `US-016`, `US-017` |
| **Parked / Deferred (`HELD`)** | Kafka (`US-068`), Retention/erasure (`US-069`), Encashment payout (`US-070`), SLA timers (`US-071`), Automated `HRM-03` comp-off (`US-072`) | Same | Gate G1 / Blueprint V1.1 `§23` |
