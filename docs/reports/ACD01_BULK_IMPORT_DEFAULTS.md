# ACD-01 Bulk Import Contract — Defaults

**Date:** 2026-12-07  
**Service:** ACD-01 Course Management (`course-management-service`, port **8083**)  
**Label:** All values below are **agent default, pending owner confirmation** unless marked measured.

## Chosen defaults

| Setting | Value | Why / evidence |
|---|---|---|
| Validate path | `POST /api/v1/courses/bulk/validate` | R1 contract requirement |
| Commit path | `POST /api/v1/courses/bulk/import` | Existing path formalised as commit (R2) |
| Permission key | `acd03.write` | Same as course write / `courses_insert` RLS and satellite write gates — nothing broader |
| Initial course state | `DRAFT` | Same as single `createDraftCourse` |
| `rowIndex` basis | **0-based** | Documented in OpenAPI and envelope |
| Commit behaviour | Partial success | Owner-recommended for catalogue rows; documented in OpenAPI |
| Idempotency scope | `tenantId` + operation (`IMPORT_COURSES` / `VALIDATE_COURSES`) + `Idempotency-Key` | R4 |
| Idempotency on commit | **Mandatory** | Missing → `400 ACD_IDEMPOTENCY_KEY_REQUIRED` |
| Idempotency on validate | Optional | R4 |
| Max rows (`campx.acd01.bulk.maxRows` / `CAMPX_ACD01_BULK_MAX_ROWS`) | **25** | Measured validate latency at 25 rows ≈ **6408 ms** under Gateway course-route **10 000 ms** budget; conservatively below timeout. Agent default, pending owner confirmation. |
| Max body bytes (`campx.acd01.bulk.maxBodyBytes` / `CAMPX_ACD01_BULK_MAX_BODY_BYTES`) | **65536** (64 KiB) | Fits 25 compact catalogue rows with headroom; over-limit rejected whole-request. Agent default, pending owner confirmation. |
| Gateway rate-limit group name | `acd01-bulk` | **Reserved only** — limiter not implemented (carry-over) |
| Shared audit action | `COURSE_BULK_IMPORT` | One summary event per commit via `PostgresAuditRepository` / `audit.events` |
| OpenAPI file | `services/academic-services/course-management-service/openapi.yaml` | Published for the two bulk paths only |

## Measured timing (DEV, PostgreSQL mode, direct :8083 HMAC, Principal R05)

Evidence: `docs/reports/acd01-bulk-import/evidence/LIVE_PROOF.json`

| Rows | Validate latency (ms) | vs Gateway 10 000 ms |
|---|---|---|
| 1 | 365 | OK |
| 5 | 1349 | OK |
| 10 | 2589 | OK |
| 25 | 6408 | OK (default max) |

## Role holders of `acd03.write` (DEV templates)

Allowed writers observed: Principal (**R05**), HOD (**R08**), Dean (**R07**), Program Coordinator (**R09**), Academic Admin.  
Denied without key: College Admin (**R04**), Registrar (**R31**), Faculty (**R10**).
