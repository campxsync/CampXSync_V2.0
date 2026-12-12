# HRM-06 Recruitment & Onboarding Service — Build Defaults & Operational Notes

**Date:** 2026-12-12  
**Service:** `hrm-06-recruitment-onboarding-service` (`:8120`, `/api/v1/hrm/06/*`)  
**Target Environment:** DEV Supabase PostgreSQL **`azulbaxszsqxymqmlwfe`** (`CampXSync-Architecture-Dev`)

---

## 1. Locked V1.1 & Gate G1 Operational Defaults
| Parameter | Default Value | Override Env / Property |
|---|---|---|
| HTTP Port | `8120` | `HRM06_PORT` / CLI arg |
| Gateway Public Rate Limit (`hrm06-public`) | `30 req/min`, burst `10` (fail-closed) | `CAMPX_GATEWAY_RATE_LIMIT_HRM06_PUBLIC` / `..._BURST` |
| Gateway Internal Rate Limit (`hrm06-internal`) | `60 req/min`, burst `20` (fail-closed) | `CAMPX_GATEWAY_RATE_LIMIT_HRM06_INTERNAL` / `..._BURST` |
| Frontend Middleware Allowlist | `""` (empty = deny-all in code) | `CAMPX_HRM06_ALLOWLIST` (DEV override in `start_stack.ps1`) |
| Offer Validity Window (`OD-02`) | `7 days` | Request payload `validityDays` |
| Offer Expiry Scheduler (`US-025`) | `ScheduledExecutorService` every `300s` (DB advisory lock `pg_try_advisory_xact_lock`) | In-process plain JDK |
| Resume Upload Limit (`OD-08`) | `PDF` / `DOCX`, `<= 5 MB` | Enforced in HRM-06 & STM-06 `/hrm06/upload` |
| R4 Bank Encryption (`US-026`, `US-040`) | AES-256-GCM (`kv1:v1:`), fail-closed outside DEV | `CAMPX_HRM06_R4_ENCRYPTION_KEY` |
| Candidate Role Template (`P0.1` Option A) | `CANDIDATE` (`catalogue_id = R40`); accepts `CANDIDATE`, `R40` only | Legacy `R30` (`GUEST`) preserved untouched and hard-denied from HRM-06 |
| Public Tenant Slug Resolution (`G1-4`) | `LOWER(core.tenants.code)` or `LOWER(core.tenants.profile->>'careers_slug')` | Gateway & BFF `x-tenant-slug` |
| HRM-01 Employment Type Map (`G1-5`) | `REGULAR` → `PERMANENT`; `CONTRACT`/`PROBATION`/`GUEST`/`VISITING` pass-through | `Hrm06DownstreamClient.mapEmploymentTypeForHrm01` |

## 2. Explicit HELD & Permanently Excluded Scope
- **Architecture-Constraint (`US-041` — Permanent Exclusion):** Zero `STM-02` student admissions logic, zero direct SQL writes to `HRM-01`/`HRM-05` tables, zero direct IAM employee credential provisioning.
- **HELD (`US-042`):** Kafka event publishing (uses `sys.outbox_events` + `R27` polling relay).
- **HELD (`US-043`):** Automated DPDP non-hire retention purge/erasure (`HRM06-OD-05` legal gate; consent version + withdrawal flag recorded in MVP).
- **HELD (`US-044`):** Redis distributed caching/rate-limiting (uses PostgreSQL + per-instance Gateway token bucket).
- **HELD (`US-045`):** AI/OCR resume parsing and native Android/iOS mobile apps (MVP delivers OpenAPI 3.0 REST contracts & Web UI).
