# HRM-03 Attendance Management Service — Build Defaults & Open Items (`HRM03-OPEN-01` to `HRM03-OPEN-21`)

**Date:** 2026-12-10  
**Branch:** `feature/java-backend-integration`  
**Target Environment:** Development Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`)

## 1. Open Items Status (`HRM03-OPEN-01` through `HRM03-OPEN-21`)

| ID | Topic | Status | Details |
|---|---|---|---|
| `HRM03-OPEN-01` | PostgreSQL physical schema & `FORCE RLS` | **Verified** | Altered 6 `Scripts_V3.0` `hrm.*` tables (`0` rows preserved), added 10 V1.1 tables, enabled `FORCE ROW LEVEL SECURITY` on all 16 tables, attached append-only triggers (`attendance_punches`, `attendance_adjustments`, `attendance_history`), and ran `SELECT sys.ensure_partitions(12)` (`p202610`–`p202712`). |
| `HRM03-OPEN-02` | Canonical `hrm03.*` permission keys | **Verified** | Uses existing 7 `hrm03.*` keys; `20261209151000_hrm03_iam_grants.sql` + `20261210110000_hrm03_r04_r28_write_own.sql` granted `hrm03.view.own` & `hrm03.write.own` to all 10 employee-linked roles and `hrm03.review` to `Principal (R05)`. |
| `HRM03-OPEN-03` | `HRM-01` employee & lifecycle contract | **Implemented default** | Calls `HRM-01` `:8115` `/employees/{id}/context`; inbound `POST /api/v1/hrm/03/integrations/hrm01/events` verified with simulated payloads (`EmployeeSeparated`, `EmployeeTransferred` re-routing). Live `HRM-01` webhook emission carried over. |
| `HRM03-OPEN-04` | `HRM-02` leave integration & `RECONCILIATION_DEFERRED` | **Implemented default** | Calls `HRM-02` `:8116` `/integrations/attendance/leave-outcomes` + handles `LeaveApplicationApproved/Cancelled/Withdrawn/Modified`; sets `RECONCILIATION_DEFERRED` when `HRM-02` is unavailable (`Hrm03LiveRlsAndWorkflowIntegrationTest`). |
| `HRM03-OPEN-05` | Biometric/RFID device service | **Not implemented** | `US-060` remains `HELD`; accepts authenticated Gateway/service punch requests only. |
| `HRM03-OPEN-06` | Holiday calendar single source | **Verified** | Reads `HRM-02` `/holidays` (temporary until `ACD-07` populated); zero duplicate holiday table in `HRM-03`. |
| `HRM03-OPEN-07` | Primary status & orthogonal condition flags | **Implemented default** | Primary status (`PRESENT`, `ABSENT`, `HALF_DAY`, `ON_LEAVE`, `HOLIDAY`, `WEEKLY_OFF`, `WORK_FROM_HOME`, `OFFICIAL_DUTY`, `MISSING_PUNCH`) + orthogonal flags (`LATE`, `EARLY_DEPARTURE`, `REGULARIZED`, `OVERTIME`). |
| `HRM03-OPEN-08` | Regularization approval chain & SoD | **Implemented default** | Staff/Faculty → `HOD (R08)`; `R08`/`R17`/`R18`/unassigned → `Principal (R05)`; vacant HOD → active `hrm.attendance_delegations` delegate else `R05`; `R05` own regularization → `EXTERNAL_RECORDED` by `HR Manager (R17)`; `R17` routine line approval blocked (`403`). |
| `HRM03-OPEN-09` | Non-Kafka transactional outbox dispatcher | **Verified** | `Hrm03OutboxDispatcher` polls `sys.outbox_events` via `PostgresOutboxRepository` + `OutboxRetryPolicy` with `sys.dead_letter_events` quarantine (`US-079`). Kafka (`US-058`) stays `HELD`. |
| `HRM03-OPEN-10` | Redis cache | **Not implemented** | `US-059` remains `HELD`; PostgreSQL is sole operational store. |
| `HRM03-OPEN-11` | API routes & RFC 7807 errors | **Verified** | Gateway `/api/v1/hrm/03/*` → `:8117`; `ProblemJson` emits `application/problem+json` (`400/422`, `401/403`, `404`, `409`, `503`). |
| `HRM03-OPEN-12` | Retention & archival | **Not implemented** | `US-061` remains `HELD`; zero destructive hard-delete endpoints. |
| `HRM03-OPEN-13` | Timezone, precedence & cross-midnight | **Implemented default** | `Asia/Kolkata` default timezone; 5-tier precedence (`Employee -> Dept+EmpType -> Dept -> College/Campus -> Institution`); cross-midnight shifts attributed to shift-start date. |
| `HRM03-OPEN-14` | Academic attendance boundary | **Verified** | Strictly separated from `ACD-06` (`:8088`); zero student attendance or teaching workload tables/endpoints (`Hrm03ConformanceAndContractTest`). |
| `HRM03-OPEN-15` | Port, health & key/credential rotation | **Implemented default** | Port **`8117`**, `GET /health` + `GET /metrics`; dual-secret HMAC rotation (`CAMPX_INTERNAL_SECRET_PREVIOUS`) verified in `GatewayHmacVerifier`. Database credential rotation without downtime is **not implemented, carried over**. |
| `HRM03-OPEN-16` | Official duty / WFH / field duty source | **Implemented default** | Authoritative via approved `HRM-03` regularizations (`OFFICIAL_DUTY`, `WORK_FROM_HOME`, `FIELD_DUTY`) and `HRM-02` leave outcomes (`US-077`); cross-module duty workflow confirmation carried over. |
| `HRM03-OPEN-17` | Regularization guard-rail limits & evidence per category | **Implemented default** | Configurable 7-day default back-date window (`backdate_window_days`), `documentRefId` required for `OFFICIAL_DUTY` and `FIELD_DUTY` (other 6 categories optional), 1 open request per employee/date, locked on `FINALIZED`/`PROCESSED`. Per-category owner matrix confirmation carried over. |
| `HRM03-OPEN-18` | Day finalization cut-off timing & post-finalization correction | **Implemented default** | Endpoint-driven `POST /api/v1/hrm/03/finalization/lock` (`CALCULATED -> FINALIZED`) and `POST /api/v1/hrm/03/integrations/payroll/acknowledge` (`-> PROCESSED`), plus `R17` post-finalization restatement. **Automated scheduled daily/period cut-off job is not implemented (endpoint-only), carried over.** |
| `HRM03-OPEN-19` | Read-only presence lookup contract (`HRM-03 -> HRM-02`) | **Implemented default** | `GET /api/v1/hrm/03/integrations/leave/presence` (`v1.1`) implemented and verified in `Hrm03ComprehensivePriority2Test`; **`HRM-02` consumer wiring (`ATTENDANCE_CONFLICT` / back-dated check) is not implemented, carried over.** |
| `HRM03-OPEN-20` | `Auditor (R28)` Shared-Audit-only model | **Implemented default** | `Auditor (R28)` blocked (`403`) from raw punch endpoints/tables and `/college/attendance-hr`; allowed own-record self-service on `/faculty/attendance-hr` only. |
| `HRM03-OPEN-21` | Non-functional load SLO targets | **Not implemented, carried over** | Owner SLO latency/throughput targets were not decided; only a 1,000-calculation in-memory unit test ran (`Hrm03UnitAndSecurityTest`). |

---

## 2. Defaults Awaiting Owner Approval
The following implemented defaults require explicit owner sign-off:
1. **`Asia/Kolkata` timezone** as the default institution timezone (`HRM03-OPEN-13`).
2. **Cross-midnight shifts attributed to shift-start date** with `12:00` default cutoff (`HRM03-OPEN-13`).
3. **7-day back-date window** for regularization submissions (`HRM03-OPEN-17`).
4. **Five-level precedence** (`Employee -> Department + Employee Type -> Department -> College/Campus -> Institution`) (`HRM03-OPEN-13`).
5. **Primary status plus orthogonal condition flags** (`LATE`, `EARLY_DEPARTURE`, `REGULARIZED`, `OVERTIME`) (`HRM03-OPEN-07`).
6. **Auditor (`R28`) Shared-Audit-only model** with zero direct raw-punch table/endpoint reads (`HRM03-OPEN-20`).
7. **Principal (`R05`) external approval recording** (`EXTERNAL_RECORDED` provenance by `HR Manager R17`) (`HRM03-OPEN-08`).
8. **Auditor (`R28`) own-record self-service access** on `/faculty/attendance-hr` only (`default pending owner approval`).
