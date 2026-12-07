# CADM-08 Integration & Data Sync — STEP 0 Report (read-only)

**Date:** 2026-12-07  
**Branch:** `feature/java-backend-integration`  
**Mode:** Prompt 1 of 2 — read-only inspection (no code/DB/config/git changes except this report)  
**DEV target proof:** `.env.audit` and `.env.local` contain Supabase project ref `azulbaxszsqxymqmlwfe` (no production ref `ekspahbsbwdpraaqfqui` in those files)

---

## Short summary (≤10 lines)

1. Blueprint **FOUND** outside the repo `docs/` tree: `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-08_Integration_Data_Sync_Blueprint_V1.1.md` (design proposal only).  
2. **No CADM-08 service, Gateway route, UI, BFF, schema, or `cadm08.*` permission keys** exist in the repository (`docs/MODULE_STATUS_REGISTRY.csv` still “Not started”).  
3. Pattern to copy is **CADM-05 / CADM-06 / CADM-07**: folder under `services/administration-services/`, next free port **8114** (not claimed), next free Gateway prefix **`/api/v1/cadm/08`** (not claimed), empty-default allowlist + middleware guard, additive keys, FORCE RLS metadata schema, BFF + `/college/...` UI, reports under `docs/cadm/cadm-08/`.  
4. Legacy College Admin Service (ADM-02, port **8082**) has **in-memory simulated** import jobs — not reusable as a production destination contract.  
5. **CADM-02** and **CADM-04** have **no** published bulk-import contracts for CADM-08 (CADM-04 actively denies `/import` and `/bulk`).  
6. Academic (ACD) has some bulk endpoints (courses/subjects); Student (STU) has **no** verified CADM-08 intake contract.  
7. Export remains **blocked** (IADM-05 has request workflow keys, not a verified EXPORT policy propose/publish path for CADM consumers; CADM-06 CO-09 / CO-22–25 still open).  
8. Smallest buildable V1: empty real catalogue + isolated test fixture + guards (same CADM-06 style).  
9. Kafka / queue / worker / scheduler: **not ready**; Kafka stays deferred.  
10. Owner blockers below are infrastructure/policy/contract decisions only; small gaps go to carry-over.

---

## Plain-language labels used below

| Code | Plain language |
|---|---|
| CADM-08 | College Administration — Integration & Data Sync |
| CADM-05 / CADM-06 / CADM-07 | Campus Resources (:8111) / Reporting (:8112) / Audit & Compliance (:8113) |
| ADM-02 | Legacy college-admin-service on port 8082 |
| R04 / R05 / R08 / R31 | College Admin / Principal / Head of Department / Registrar |
| R27 | API Client (machine identity) |
| R02 / R07 / R24 / R28 / R34 / R35 / R38 / R39 | System Admin / Dean / Facility Manager / Auditor / Department Staff / Academic Records Officer / Provisioning & IAM Operator / Faculty Advisor |
| RLS | Row-level security (PostgreSQL) |
| HMAC | Gateway request signing headers |
| IADM-05 | Data Governance & Privacy service (:8103) |
| STM-06 | Student Documents / document-service (:8098) |
| ACD / STU | Academic modules / Student modules |

---

## Tasks A–M

| Task | Finding | Evidence (path / command) | Classification |
|---|---|---|---|
| **A. Environment** | Target is DEV: `.env.audit` and `.env.local` contain project ref `azulbaxszsqxymqmlwfe`; production ref `ekspahbsbwdpraaqfqui` not present in those files. Live SQL against DEV was **not** re-run in this pass (stack stopped). | `Select-String` on `.env.audit`, `.env.local`; prior platform rule in `AGENTS.md` | **EXISTS (verified)** for env file refs; live JDBC session **TBC** this pass |
| **B. Existing CADM-08 / legacy import** | No `cadm-08-*` service directory; no Gateway `/api/v1/cadm/08`; no UI `/college/integration*`; registry “Not started”. Stories CSV exists only. Legacy ADM-02 `:8082` exposes `POST/GET /api/v1/college-admin/imports` but persists jobs in an in-memory `ConcurrentHashMap` and **simulates** 100-row processing — owner is college-admin-service; **not reusable** as CADM-08 destination. Legacy `adm08.*` keys gate `iam.user_profiles` / groups (mis-labelled toward CADM-08 in Part-B audit) — **not** CADM-08 Integration keys. No `cadm08.*` keys found. | `Test-Path` service dirs False; `GatewayConfig.java` routes through CADM-07 only; `docs/MODULE_STATUS_REGISTRY.csv` line CADM-08; `CollegeAdminDomainService.java:30,1049-1087`; `database/migrations/Scripts_V3.0/60_rls.sql` adm08 policies; `docs/iadm/iadm-03/IAM_INVENTORY.md:95` | Service: **NOT FOUND**; Legacy import: **EXISTS (verified)** but **NOT CLAIMED** for reuse; `cadm08.*`: **NOT FOUND** |
| **C. CADM-05/06 pattern + next free port/route** | Pattern: `services/administration-services/cadm-0N-*-service`; ports 8111/8112/8113; Gateway `/api/v1/cadm/05|06|07`; allowlist env `CAMPX_CADM0N_ALLOWLIST` empty-default + `frontend/src/middleware.ts` path guards; additive `cadm0N.*` migrations with FORCE RLS metadata (CADM-06); BFF `frontend/src/app/api/college/...` + UI `/college/resources`, `/college/reports`, `/college/audit-compliance`; tests under `src/test/java/...`; reports `docs/cadm/cadm-0N/`. **Next free service port (not claimed):** `8114`. **Next free Gateway prefix (not claimed):** `/api/v1/cadm/08`. | `scripts/dev/start_stack.ps1:70,381-456`; `GatewayConfig.java:78-83`; `middleware.ts:437-523`; `database/migrations/20261204200000_cadm06_foundation_keys_and_schema.sql`; `docs/cadm/cadm-05/STEP0_REPORT.md` §2; `docs/cadm/cadm-06/BUILD_REPORT.md` | Pattern **EXISTS (verified)**; 8114 / `/api/v1/cadm/08` **NEW (proposed)** — **not claimed** |
| **D. Destination / source contracts** | **CADM-02:** overview/users/invite/lifecycle APIs; **no** `/import` or bulk-import contract in main Java (`rg` no matches). **CADM-04:** explicitly returns 403 `CADM04_BULK_DISABLED` / `CADM04_EXPORT_DISABLED` for `/import`, `/bulk`, `/export`. **CADM-01:** profile/config APIs; no CADM-08 bulk contract found. **ACD:** `POST /api/v1/courses/bulk/import`, `POST /api/v1/subjects/import`, timetable bulk entries exist — destination owns persistence locally; **no** published CADM-08 orchestration contract (fields/limits/versioning/error semantics for CADM-08) documented. **STU:** no student-service Controller bulk/import hits in this scan. | `Cadm04Controller.java:80-89`; CADM-02 `rg` no import; `CourseController.java:205-210`; `SubjectController.java:241-253`; student-service `rg` empty | CADM-02/04 bulk import for CADM-08: **NOT FOUND**; ACD bulk endpoints **EXISTS (verified)** as ACD APIs, CADM-08 contract **NOT FOUND**; STU bulk **NOT FOUND** |
| **E. Parked modules** | HRMS / Finance service trees **NOT FOUND** under `services/`. Examination and notification services are **`.gitkeep` placeholders** only (1 file each). Faculty-service likewise `.gitkeep` only. LMS has substantial ACD learning-resource code under `services/lms-services` but is **not** an approved CADM-08 integration contract. Communication folder exists without a CADM-08 usable contract. | `Get-ChildItem` faculty/notification/examination `.gitkeep`; no `hrms-services`/`finance-services`; `services/lms-services` fileCount=144 | Placeholders **EXISTS (verified)** empty; HRMS/Finance **NOT FOUND**; LMS code **EXISTS** but usable CADM-08 contract **NOT FOUND** → treat flows **Parked** |
| **F. Export blockers** | IADM-05 has `iadm05.export.request` / `iadm05.export.decide` and `POST .../exports` **request** workflow — **not** a CADM-facing EXPORT policy propose/publish decision path (per CADM-06 Step 0/Build). CADM-06 still open: **CO-09**, **CO-22..CO-25** (formats, delivery, expiry, size) and single-export-owner **OWNER-OPEN**. Document/object storage owner: **STM-06 document-service** (`:8098`, Supabase bucket via `CAMPX_STORAGE_BUCKET`) for student/evidence docs — not a CADM-08 export delivery owner. | `GovernanceRequestService.java:35`; `docs/cadm/cadm-06/BUILD_REPORT.md:134,156`; `docs/cadm/cadm-06/STEP0_REPORT.md:145-146`; `DocumentApplication` / storage logs prior | IADM-05 EXPORT **policy path for CADM**: **NOT FOUND** / **BLOCKED**; request keys **EXISTS (verified)**; STM-06 storage **EXISTS (verified)** |
| **G. Roles & permissions** | Matrix §9: CADM-08 = College Admin (**R04**) **M college**; Principal (**R05**) **V**; Registrar (**R31**) **V/I where assigned**; HOD (**R08**) **—**. R27 API Client + `adm03` family **dormant** (IADM-D5). Live catalogue: `adm08.*` and `iadm08.*` exist; **`cadm08.*` NOT FOUND**. DEV persona emails for R02/R07/R24/R28/R34/R35/R38/R39 **keys present** in `.env.audit` (SYSTEM_ADMIN, DEAN, FACILITY_MANAGER, AUDITOR, DEPARTMENT_STAFF, ACADEMIC_RECORDS_OFFICER, IAM_OPERATOR, FACULTY_ADVISOR); headed denial harness wiring for all eight remains **TBC**. API Client email **NOT** in `.env.audit`. | `CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md:237,43,78,429`; `Part-B_permission-map.md:40,80-82`; `IAM_INVENTORY.md:95`; `.env.audit` key presence scan | Matrix row **EXISTS (verified)**; `cadm08.*` **NOT FOUND**; `adm03` **DORMANT** **EXISTS (verified)**; personas **PARTIAL / TBC** |
| **H. Gateway** | Rate limiter **EXISTS** and is **enforced** in `ReverseProxyHandler` for CADM-01…CADM-07 groups (`GATEWAY_RATE_LIMITED` 429); default enabled via env/props; CADM-08 group **not** registered yet. Trusted college context: JWT → identity resolver → `X-Tenant-Id`, `X-User-Id`, `X-User-Role`, `X-College-Id` + HMAC. **Department id is resolved** in identity but **not forwarded** as a header in the proxy path inspected (no `X-Department-Id` set alongside college headers). | `GatewayRateLimiter.java:32-34,100-116`; `ReverseProxyHandler.java:321-334,490-507` | Rate limit **EXISTS (verified)** for 01–07; dept forward **NOT FOUND**; college context **EXISTS (verified)** |
| **I. Shared services** | Shared audit: `DurableAuditWriter` → `audit.log_event` with college attribution (CADM-06/07 pattern). Secret management: plaintext secret rejection / `vault:` / `secret://` references in institute-admin — **no** dedicated CADM secret store service. Malware: `ControlledMalwareScanAdapter` in STM-06 (controlled/liveEndpoint often false). Object storage: STM-06 Supabase storage client. Logging: `CampXLogger` / `LogContext` / `X-Trace-Id` correlation. | CADM-06 `DurableAuditWriter` usage; `InstituteAdminDomainService.java:683-685`; STM-06 malware/storage classes; `CorrelationFilter` in gateway | Audit/logging/storage/malware adapters **EXISTS (verified)**; full secret-management facility for connectors **NOT FOUND** / **TBC** |
| **J. Sync controls** | CADM-02 in-process `IdempotencyStore` for invites/edits. CADM-06 `cadm06.report_run_history` metadata pattern. ADM-02 import idempotency is in-memory only. No CADM-08 reconciliation/retry/history tables. | CADM-02 `IdempotencyStore`; `20261204200000_cadm06_...sql` tables; ADM-02 `importJobs` map | Pattern **EXISTS (verified)** elsewhere; CADM-08 reuse **NOT CLAIMED** |
| **K. Async runtime** | Kafka deferred in architecture + blueprint + RBAC notes. No CADM queue/worker/scheduler ready. No Kafka dependency claimed for CADM-05/06 services in this scan. | `docs/architecture/JavaBackendIntegration.md:19,28`; Blueprint §; matrix “Kafka deferred”; CADM08 US-047 | **EXISTS (verified)** as deferred / absent runtime |
| **L. Security scan (describe only)** | Direct DB between services: architectural rule forbids UI/BFF direct DB; some historical Next.js deviations documented elsewhere — not CADM-08 code. Client-held credentials: BFF must not accept client college/tenant as authority (CADM services use gateway identity). Untrusted tenant headers: gateway overwrites from verified JWT. Cross-tenant: RLS FORCE on CADM-06 tables; college scope guards in CADM services. Secrets in logs: risk if payloads logged — CADM-06 CO-27 requires metadata-only logging. | `AGENTS.md` path rules; `CollegeScopeGuard` pattern; CADM-06 FORCE RLS migration; Blueprint threat notes | Risks **EXISTS (verified)** as platform concerns; no CADM-08 surface yet |
| **M. Platform Architecture Baseline checklist** | No document named “Platform Architecture Baseline” conformance checklist found under `docs/`. Related architecture docs exist (`JavaBackendIntegration.md`, MVP master prompt “ARCHITECTURE BASELINE” section) but **not** a CADM-08 checklist row store. Blueprint requires adding CADM-08 to such a checklist (**NEW**). | `rg` Platform Architecture Baseline → no dedicated file; `docs/reference/CampXSync_MVP_Master_Prompt_v4.md` §3; Blueprint V1.1 conformance note | Checklist artifact for CADM-08: **NOT FOUND** |

---

## Flow classification table

| Candidate flow | Classification | Exact missing dependency |
|---|---|---|
| ACD bulk import via CADM-08 | **Parked** (Possible only after contract STEP) | Published CADM-08↔ACD import contract (fields, limits, versioning, error semantics, allowlist of endpoints); ACD bulk APIs exist but are not that contract |
| STU bulk import via CADM-08 | **Parked** | Student-module bulk import API / contract **NOT FOUND** |
| CADM-02 user bulk import via CADM-08 | **Blocked** / HELD | CADM-02 published import contract **NOT FOUND** |
| CADM-04 directory bulk import via CADM-08 | **Blocked** / HELD | CADM-04 V1 explicitly disables `/import` & `/bulk` (`CADM04_BULK_DISABLED`) |
| CADM-01 profile bulk | **Parked** | No CADM-08 destination contract on CADM-01 |
| Export orchestration (CADM-08 or via CADM-06) | **Blocked** | IADM-05 EXPORT **policy** path for consumers; CADM-06 CO-09, CO-22–CO-25; single export owner decision; delivery owner |
| External connectors / secrets / connection test | **Parked** | Approved secret-management facility; endpoint allowlist; provider contract; SSRF policy owner values |
| Unattended sync / Kafka / workers | **Parked** | Async runtime (**Kafka deferred**); scheduler/worker **NOT FOUND** |
| Operation history durable metadata | **Possible** (switch-off / OWNER-OPEN) | Owner approval of CADM-08 CO-17-style metadata tables (CADM-06 pattern); not required for empty-catalogue fixture V1 |
| Empty real catalogue + isolated fixture | **Possible** | None beyond standard CADM service scaffold (port/route/keys/allowlist) |

---

## Recommended smallest V1 slice (buildable now)

Match CADM-06 constrained framework:

1. New service scaffold on **port 8114** (proposed, unclaimed) behind Gateway **`/api/v1/cadm/08`** (proposed, unclaimed).  
2. Empty-default role allowlist (`CAMPX_CADM08_ALLOWLIST`) + middleware UI guard + RBAC matrix levels for College Admin (**R04**), Principal (**R05**), Registrar (**R31**).  
3. **Empty real integration catalogue** with approved empty message; **isolated synthetic fixture** (`CADM08_TEST_SYNTHETIC_*`) only under opt-in non-production test profile — never in real catalogue.  
4. Guards only: cross-college deny, department-scoped deny (college-only V1), append-only/safe errors, OpenAPI stubs for health/overview, export screen **disabled with reason**, no Kafka/queue claims.  
5. Optional: spreadsheet formula-neutralisation unit helper; SSRF allowlist validator unit tests — without activating real connectors.

**Genuinely blocked for real data movement:** CADM-02/04 import contracts; STU/ACD CADM-08 contracts; IADM-05 EXPORT policy path + CADM-06 export owner decisions; connector secret facility; async runtime.

---

## Owner decisions (real blockers only)

| # | Decision needed | Why it blocks more than a carry-over |
|---|---|---|
| 1 | Approve constrained V1 = empty catalogue + fixture (vs wait for first destination contract) | Determines Prompt 2 scope |
| 2 | IADM-05 EXPORT **policy** propose/publish contract for college exports | Blocks all real export flows |
| 3 | Single CADM export owner (recommend CADM-06) vs CADM-08 transport role | Avoids duplicate export implementations |
| 4 | First destination import contract owner (CADM-02 vs ACD vs other) publishing fields/limits/errors | Without it, only fixture V1 is honest |
| 5 | Secret-management facility for connector credential references | Blocks real connector activation |

Everything else (OpenAPI checklist document location, persona harness wiring for R02/R07/…, Gateway CADM-08 rate-limit group registration, CO-17 history switch, archive size limits numeric values) → **carry-over list**, not blocking empty-catalogue V1.

---

## Carry-over list (non-blocking for fixture V1)

- Register CADM-08 in `GatewayRateLimiter` CADM groups when route exists.  
- Create `docs/cadm/cadm-08/` reports folder + update `MODULE_STATUS_REGISTRY.csv` when build starts.  
- Add Platform Architecture Baseline checklist row when that document is created/located.  
- Wire headed denial personas for R02, R07, R24, R28, R34, R35, R38, R39 (emails exist; harness mapping TBC).  
- Do not reuse ADM-02 in-memory imports or legacy `adm08.*` as Integration keys — introduce additive `cadm08.*`.  
- Department-id Gateway forwarding remains absent → keep college-only V1.  
- Blueprint change-log sibling file: only Blueprint + 16-panel PNG found beside it (no separate `CADM-08_v1.1_Change_log_*.md` in that folder).

---

## Blueprint location note

Approved design Markdown is **not** under `docs/` in this repository. It lives at:

`D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-08_Integration_Data_Sync_Blueprint_V1.1.md`  
(plus `CADM-08_Integration_Data_Sync_Blueprint_V1.1_16-Panel.png`)

User stories for implementation planning: `docs/user-stories/CADM08_USER_STORIES.csv`.

---

*End of STEP 0 — one pass. Ready for Prompt 2 only after owner disposition of the five blockers (or explicit “build empty-catalogue V1 now”).*
