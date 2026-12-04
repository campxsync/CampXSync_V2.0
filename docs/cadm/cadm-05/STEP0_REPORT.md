# CADM-05 Step 0 Evidence Report (CADM-05-US-001)

**Story:** `CADM-05-US-001` — Read-only evidence report before any build  
**Slice:** S0  
**Date:** 2026-12-04  
**Mode:** STEP 0 — READ-ONLY (zero writes, zero migrations, zero seeds, zero grants, zero Git operations)  
**Target Database:** Hosted Supabase DEV project `azulbaxszsqxymqmlwfe` only (production never accessed)  
**Agreement checked:** `docs/AGREEMENT_V2.1.md` (`Version: V2.1 – FINAL Agreement`)

---

## Plain-Language Glossary

| Code / Abbreviation | Plain-Language Meaning |
|---|---|
| `CADM-05` | Campus Resources & Operations (College Administration Module service 05) |
| `CADM-01` / `CADM-02` / `CADM-03` / `CADM-04` | College Profile & Configuration (`:8107`) / College User Management (`:8108`) / College Roles & Access (`:8109`) / Student & Faculty Administrative Directory (`:8110`) |
| `CADM-09` / `ACD-05` | Timetable Management (`timetable-management-service`, `:8087`) |
| `IADM-01` | Institute & Tenant Lifecycle (`iadm-01-tenant-lifecycle-service`, `:8099`) |
| `ADM-01` / `ADM-02` | Legacy `institute-admin-service` (`:8081`) / Legacy `college-admin-service` (`:8082`) |
| `R03` / `R04` / `R05` / `R08` / `R31` | Institution Admin / College Admin / Principal / Head of Department (HOD) / Registrar |
| `R07` / `R10` / `R24` / `R28` / `R34` / `R35` / `R38` / `R39` | Dean / Faculty / Facility Manager / Auditor / Department Staff / Academic Records Officer / Provisioning & IAM Operator / Faculty Advisor |
| `RLS` / `FORCE RLS` | Row-Level Security / table rule forcing even table owners through RLS policies |
| `HMAC` | Hash-based Message Authentication Code (`X-Gateway-Timestamp`, `X-Gateway-Signature`) |
| `tsc` | TypeScript compiler check (`npx tsc --noEmit`) |

---

## Sources Inspected

| Input | Path | Status |
|---|---|---|
| Agreement V2.1 | `docs/AGREEMENT_V2.1.md` | **FOUND** (V2.1 – FINAL Agreement) |
| CADM-05 Blueprint V1.1 | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-05_Campus_Resources_Operations_Blueprint_V1.1.md` | **FOUND** (651 lines) |
| CADM-05 16-Panel Visual | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-05_Campus_Resources_Operations_Blueprint_V1.1_16-Panel.png` | **FOUND** |
| CADM-05 Change Log & Carry-Over | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-05_v1.1_Change_log_and_Carry_Over.md` | **FOUND** (97 lines; `CO-01`..`CO-14`) |
| CADM-05 User Stories CSV | `docs/user-stories/CADM-05_Campus_Resources_User_Stories.csv` | **FOUND** (36 story rows, header + lines 2–37) |
| CADM Architecture Design V2.0 | `D:\CampXSync\Documentation\CollegeAdminModule\CADM_Architecture_Design.md` | **FOUND** (Version 2.0, 516 lines) |
| Enterprise RBAC Matrix V3.0 | `D:\CampXSync\Documentation\OverAllArchitecture\CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` | **FOUND** (lines 75, 234 checked) |
| CADM-01 Blueprint V1.2 | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CampXSync_CADM-01_Detailed_Blueprint_V1.2.md` | **FOUND** (452 lines) |
| IADM-01 Blueprint V2.1 | `D:\CampXSync\Documentation\Platform_InstituteAdmin\MicroServices\CampXSync_IADM-01_Detailed_Blueprint_V2.1.md` | **FOUND** (496 lines) |
| CADM-04 Blueprint V1.1 & Close-Out | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-04_Student_Faculty_Administrative_Directory_Blueprint_V1.1.md`, `docs/cadm/cadm-04/CLOSE_OUT_REPORT.md`, `docs/cadm/cadm-04/STEP0_REPORT.md` | **FOUND** |
| Service Inventory | `docs/architecture/SERVICE_INVENTORY.md` (also `SERVICE_INVENTORY.md`) | **FOUND** |
| Module Status Registry | `docs/MODULE_STATUS_REGISTRY.csv` | **FOUND** (46 rows; line 14 = `CADM-05`) |

---

## 1. Git State (Live Source of Truth)

- **Branch:** `feature/java-backend-integration`
- **Ahead/Behind:** Ahead of `origin/feature/java-backend-integration` by **10 commits** (`git status -sb`).
- **Latest 5 commits:**
  - `f8243c6` — `fix(cadm-04,middleware): allow CAMPX_CADM04_ALLOWLIST roles on /college/directory with negative proofs`
  - `6b42963` — `docs(cadm-04): proof pass evidence, live audit/RLS proofs, headed demo, and reconciled registry`
  - `bb7a9c4` — `docs(cadm-04): S4 close-out report, Stitch match report, CSV statuses, and registry update`
  - `878462c` — `feat(cadm-04): S3 quality queue, correction referrals, account-link SoD, and person history`
  - `a700ac5` — `feat(cadm-04): S2 privacy guards, log scrubbing, audit fail-closed, and rate limiter`
- **Uncommitted files (`git status --porcelain`: 238 lines total):**
  - 6 modified tracked files: `docs/cadm/cadm-02/CADM-02_COMPLETION_GAP_ANALYSIS.md`, `docs/cadm/cadm-02/evidence/US035_PERSONA_SECURITY.md`, `docs/cadm/cadm-02/evidence/US036_SYNTHETIC_DATA.md`, `docs/cadm/cadm-02/evidence/US037_HEADED_CHECKLIST.md`, `logger/classpath.txt`, `services/administration-services/iadm-02-platform-config-service/classpath.txt`.
  - 232 untracked entries (evidence artifacts, `classpath.txt` files, Stitch design folders, demo scripts, `docs/user-stories/CADM-05_Campus_Resources_User_Stories.csv`).
- **Stashes:** 1 stash (`stash@{0}: On design/ui-redesign-pass: pre-merge: set aside doc noise (not redesign)`).

---

## 2. Pattern to Copy (CADM-02, CADM-03, CADM-04)

| Attribute | CADM-02 (`cadm-02-user-management-service`) | CADM-03 (`cadm-03-roles-access-service`) | CADM-04 (`cadm-04-directory-service`) |
|---|---|---|---|
| **Port** | `8108` (`scripts/dev/start_stack.ps1:275-288`) | `8109` (`scripts/dev/start_stack.ps1:296-314`) | `8110` (`Cadm04Server.java:11`, `start_stack.ps1:322-342`) |
| **Gateway Prefix** | `/api/v1/cadm/02` (`GatewayConfig.java:73`) | `/api/v1/cadm/03` (`GatewayConfig.java:75`) | `/api/v1/cadm/04` (`GatewayConfig.java:77`) |
| **Permission Keys** | `cadm02.users.view`, `cadm02.users.manage`, `cadm02.history.view` (`Cadm02PermissionMatrix.java:18-20`) | `cadm03.access.view`, `cadm03.request.submit`, `cadm03.request.approve`, `cadm03.assign.apply`, `cadm03.assign.revoke`, `cadm03.delegate.manage` (`Cadm03PermissionMatrix.java:16-21`) | `cadm04.directory.view`, `cadm04.detail.view`, `cadm04.quality.manage`, `cadm04.link.request`, `cadm04.link.review` (`Cadm04PermissionMatrix.java:16-20`, `20261203180000_cadm04_foundation_keys_and_schema.sql:12-16`) |
| **Allowlist Setting** | None (fixed role matrix) | `CAMPX_CADM03_ALLOWLIST` / `-Dcampx.cadm03.allowlist`, empty by default (`FirstReleaseAllowlist.java:18`) | `CAMPX_CADM04_ALLOWLIST` / `-Dcampx.cadm04.allowlist`, empty by default (`FirstReleaseAllowlist.java:17-18`) |
| **Route-Guard Exception** | Fixed per-role helpers in `frontend/src/middleware.ts` | Fixed per-role helpers in `frontend/src/middleware.ts` | `frontend/src/middleware.ts:354-380`: allows `/college/directory` and `/college/directory/*` for roles in `CAMPX_CADM04_ALLOWLIST` (excluding `R03` Institution Admin, `R28` Auditor, `DEAN`) while keeping other `/college/*` routes closed |
| **Rate Limiter** | — | — | In-service sliding-window `Cadm04RateLimiter` (`60` req/min per `(collegeId, userId)`), `Cadm04RateLimiter.java:12-46` |

---

## 3. `core.campuses` — Writers, Readers, and Ownership Consistency

- **Database schema (`docs/engineering/DB_SCHEMA_SNAPSHOT.md:3971-4025`, `database/migrations/Scripts_V3.0/20_tables.sql:83-104`):**
  - `core.campuses` (`id`, `tenant_id`, `college_id`, `code`, `name`, `address_id`, `is_primary`, `status`, `created_at`, `updated_at`, `created_by`, `updated_by`, `row_version`, `deleted_at`).
  - RLS policies (`60_rls.sql`, `DB_SCHEMA_SNAPSHOT.md:4010-4015`): `adm02.view`, `adm02.write`, `adm02.manage`.
- **Actual writer in Java:**
  - `PostgresCampusRepository` in legacy `institute-admin-service` (`ADM-01`, `:8081`) implements `createCampus`, `updateCampus`, `deleteCampus` (`PostgresCampusRepository.java:43-271`).
  - **CRITICAL DISCREPANCY:** `CampusRepository` is **not wired** into `InstituteAdminController` or `InstituteAdminDomainService` (`git grep -n "Campus" -- services/administration-services/institute-admin-service/src/main/` shows references only in `InstituteModels.java`, `CampusRepository.java`, `InMemoryCampusRepository.java`, and `PostgresCampusRepository.java`).
  - `iadm-01-tenant-lifecycle-service` (`IADM-01`, `:8099`) manages `core.tenants` and `core.colleges` only (`Iadm01Controller.java:89-130`, `TenantLifecycleService.java`). It has **zero references** to `core.campuses` and **no campus read/write endpoint** today.
  - `cadm-01-college-profile-service` (`CADM-01`, `:8107`) reads/writes `core.colleges` and `cadm01.*` only (`Cadm01DomainService.java:138, 450, 498, 663`). It has **zero references** to `core.campuses`.
- **Actual readers in Java:**
  - `PostgresCampusRepository.findById`, `findByCode`, `listCampuses` (`institute-admin-service`, unwired dead code).
  - No active runtime service reads `core.campuses` via a service contract or direct SQL today.
- **Consistency with IADM-01 & CADM-01 V1.2:**
  - Conceptually consistent (IADM-01 owns college/campus tenant identity; CADM-01 owns only delegated college profile fields), **but** in the live codebase `iadm-01-tenant-lifecycle-service` (`:8099`) does not yet expose a `core.campuses` read contract — only `core.tenants` and `core.colleges`.

---

## 4. `core.rooms` — Writers, Readers, and Step 0 Outcome Table

- **Database schema (`docs/engineering/DB_SCHEMA_SNAPSHOT.md:4925-4980`, `database/migrations/Scripts_V3.0/20_tables.sql:534-557`):**
  - `core.rooms` (`id`, `tenant_id`, `campus_id`, `building`, `code`, `name`, `room_type`, `capacity`, `status`, `created_at`, `updated_at`, `created_by`, `updated_by`, `row_version`, `deleted_at`).
  - RLS policies (`DB_SCHEMA_SNAPSHOT.md:4966-4971`): `adm02.view`, `adm02.write`, `adm02.manage` via `iam.sc_core_campuses(...)`.
- **Actual writer in Java:** **NONE FOUND.** No service in `services/` inserts, updates, or deletes `core.rooms`.
- **Actual reader in Java:** Only `timetable-management-service` (`CADM-09`, `:8087`) in `PostgresTimetableRepository.java:684` (`LEFT JOIN core.rooms r ON r.id = tte.room_id AND r.tenant_id = tte.tenant_id`), which accesses the database directly (not via a service contract).

### Blueprint §7 Outcome Table (Filled from Step 0)

| Object | Step 0 Outcome | Evidence | Consequence for CADM-05 V1 |
|---|---|---|---|
| `core.campuses` | **No active runtime writer** (only unwired legacy `PostgresCampusRepository` in `institute-admin-service` `:8081`; `iadm-01-tenant-lifecycle-service` `:8099` has no campus endpoint) | `PostgresCampusRepository.java:16-271`; `Iadm01Controller.java:89-130` | Keep CADM-05 read-only; no CADM-05 writer. Requires additive read-only endpoint in `IADM-01` (`:8099`) or campus view stays unavailable. |
| `core.rooms` | **No writer found** (`0` writers in repo; `1` direct SQL join reader in `timetable-management-service`) | `git grep "core.rooms" -- services/` → 1 hit (`PostgresTimetableRepository.java:684`) | Keep CADM-05 read-only; no CADM-05 writer. Without an owning service contract, room view remains **unavailable** (`dependency not available`, `CADM-05-US-023`). |

---

## 5. `timetable-management-service` (`:8087`, CADM-09) Room Source

- **Direct SQL join:** `PostgresTimetableRepository.java:678, 684` (`findSlotResponsesByVersionId`) executes `LEFT JOIN core.rooms r ON r.id = tte.room_id AND r.tenant_id = tte.tenant_id` and selects `r.room_number as room_code`. Note: `core.rooms` in `DB_SCHEMA_SNAPSHOT.md:4934` has column `code`, **not** `room_number`.
- **In-memory room validation:** `TimetableDomainService.java:142, 654-661` (`validateRoomReference`) validates `roomId` against an in-memory `ConcurrentHashMap<String, RoomRef> activeRooms` (not a room-owning microservice).
- **Conclusion:** `timetable-management-service` does **not** read rooms from a room-owning service contract; it uses an in-memory `activeRooms` map in `TimetableDomainService` and a direct `LEFT JOIN core.rooms` in `PostgresTimetableRepository`.

---

## 6. `college-admin-service` (`:8082`, ADM-02) Campus/Room Inspection

- **Zero `core.campuses` or `core.rooms` queries** (`git grep -n "core\.campuses\|core\.rooms" -- services/administration-services/college-admin-service/` → 0 hits).
- **Legacy references found (all non-authoritative):**
  - `CollegeModels.java:1396` (`DepartmentDetails.campusId`), `CollegeAdminController.java:1709` (`"campusId"` JSON field), `CollegeAdminDomainService.java:2726, 2875` (defaults `"campusId"` to `"MAIN"`).
  - `InMemoryCollegeProfileRepository.java:25, 27` & `CollegeAdminDomainService.java:345, 347` (default display name `"NCET Campus"`).
  - `CollegeAdminDomainService.java:399, 464` (permission descriptions mentioning campuses/room compliance).
- **Classification:** Legacy code only, not proof of ownership.

---

## 7. Campus Scope Meaning & Resolution Today

- **Can one college have multiple campuses?** **Yes.** `core.campuses` has `college_id` (non-null) and `is_primary` (`DB_SCHEMA_SNAPSHOT.md:3978, 3982`), with unique index `uq_campuses_tenant_id_college_id_code` (`line 4024`).
- **How caller campus scope is resolved today:**
  - `JdbcIdentityResolver.java:150` (`api-gateway`) resolves `tenant_id`, `college_id`, and `department_id` from `iam.user_profiles` — **there is no `campus_id` column on `iam.user_profiles`**.
  - PostgreSQL scope function `iam.sc_core_campuses(p_perm, p_write)` (`database/migrations/Scripts_V3.0/55_scope_functions.sql:56-58`) resolves accessible campus IDs by `t.tenant_id = core.current_tenant_id()` and `t.college_id in (select unnest(iam.perm_colleges(p_perm)))` (or `iam.perm_all(p_perm)`).
  - **Result:** Campus scope today is **college-level** (`tenantId` + `collegeId` from verified Gateway headers), not a separate per-campus user claim.

---

## 8. Fields Exposed by Schema / Owning Services

- **`core.campuses` (`DB_SCHEMA_SNAPSHOT.md:3974-3995`):**
  - Fields: `id`, `tenant_id`, `college_id`, `code`, `name`, `address_id`, `is_primary`, `status`, `created_at`, `updated_at` (freshness).
  - `status` values (verbatim `ck_campuses_status`): `ACTIVE`, `SUSPENDED`, `INACTIVE`, `ARCHIVED`.
  - No `DECOMMISSIONED` status; no `operational_availability` field.
- **`core.rooms` (`DB_SCHEMA_SNAPSHOT.md:4928-4951`):**
  - Fields: `id`, `tenant_id`, `campus_id`, `building`, `code`, `name`, `room_type` (`CLASSROOM`, `LAB`, `SEMINAR`, `AUDITORIUM`, `EXAM_HALL`, `OFFICE`, `OTHER`), `capacity` (`integer >= 0`, nullable), `status`, `created_at`, `updated_at` (freshness).
  - `status` values (verbatim `ck_rooms_status`): `ACTIVE`, `INACTIVE`, `MAINTENANCE`.
  - No `DECOMMISSIONED` status; no `OPEN` / `CLOSED` / `OUT_OF_SERVICE` operational availability field.

---

## 9. API Gateway (`:8080`)

- **Routes (`GatewayConfig.java:54-92`):** Specific prefixes `/api/v1/iadm/01`..`08` (`:8099`..`:8106`), `/api/v1/cadm/01`..`04` (`:8107`..`:8110`), `/api/v1/college-admin` (`:8082`). Port `8111` and prefix `/api/v1/cadm/05` are unused.
- **Rate limiter:** **None** in `api-gateway` (`git grep -i "rate\|limit" -- api-gateway/src/main/` → 0 rate-limiter classes). Must be enforced inside CADM-05 service (like `Cadm04RateLimiter`), with Gateway-level rate limiting recorded as carry-over.
- **Identity cache (`JdbcIdentityResolver.java:54-59`):** `ConcurrentHashMap<String, CacheEntry> IDENTITY_CACHE` with `CACHE_TTL_MS = 15 * 1000L` (15-second TTL).

---

## 10. Shared Audit (`audit.log_event` & `audit.events`)

- `audit.log_event(uuid, uuid, text, text, uuid, text, text, inet, jsonb, uuid)` is `SECURITY DEFINER` and granted to `authenticated, service_role` (`20261122010300_iadm01_grant_audit_log_event.sql:6-7`).
- CADM-04 proved live write + read-back in DEV (`docs/cadm/cadm-04/evidence/US007_US029_AUDIT_PROOF.md:10-14`).
- **In this read-only Step 0:** No `audit.log_event` write was executed because no CADM-05 execution identity exists yet. In `CADM-05-US-007`, CADM-05 will reuse `DurableAuditWriter` (`SELECT audit.log_event(...)` with `CADM05_%` actions, fail-closed, no CADM-05 audit table) and verify live write + read-back from `audit.events` in DEV.

---

## 11. Existing Permission Keys for R04, R05, R08, R31

- `core.campuses` and `core.rooms` RLS (`DB_SCHEMA_SNAPSHOT.md:4010-4015, 4966-4971`) checks `adm02.view`, `adm02.write`, `adm02.manage`.
- In `database/migrations/Scripts_V3.0/80_seed.sql`:
  - `COLLEGE_ADMIN` (`R04`) holds `adm02.manage`, `adm02.review`, `adm02.view`, `adm02.view.all`, `adm02.write` (`lines 851-855`).
  - `INSTITUTION_ADMIN` (`R03`, `lines 1911-1915`) and `AUDITOR` (`R28`, `lines 771-772`) also hold `adm02.*` keys — both are **denied** in CADM-05 V1.
  - `PRINCIPAL` (`R05`), `HOD` (`R08`), and `REGISTRAR` (`R31`) hold **zero** `adm02.*` or campus/room keys in `80_seed.sql`.
- Therefore, reusing `adm02.*` would both grant `R03`/`R28` and exclude `R05`/`R08`/`R31`. Additive read-only `cadm05.*` keys are required if V1 is built.

---

## 12. Existing UI, Stitch Designs, Tests, and Module Registry

- **UI pages:** None under `/college/resources`, `/college/campuses`, or `/college/rooms`.
- **Stitch designs (`docs/design/stitch/`):** None for `cadm-05` or campus resources.
- **Tests:** None for CADM-05.
- **Module registry (`docs/MODULE_STATUS_REGISTRY.csv:14`):** `CADM-05,College Operations Module 05 (unassigned),Not started,No service / frontend / story CSV in repo,Repo scan 2026-12-03,Not started,2026-12-03`.

---

## Decisions D-1 to D-9 (For Owner Approval)

| ID | Decision Topic | Step 0 Facts | Recommended Default | Effect on Stories |
|---|---|---|---|---|
| **D-1** | **CADM-05 boundary** | `CADM-02` (`:8108`), `CADM-03` (`:8109`), `CADM-04` (`:8110`) are separate Java services under `services/administration-services/` with `/api/v1/cadm/02..04` Gateway prefixes. Port `8111` is free. | **Separate Java service** `cadm-05-campus-resources-service` on port **`8111`**, Gateway prefix **`/api/v1/cadm/05`**, zero CADM-05 DB tables. | Unblocks `CADM-05-US-002` (CADM-05 boundary behind the API Gateway) and `US-029` (Request-rate limits). |
| **D-2** | **Campus read route** | `iadm-01-tenant-lifecycle-service` (`:8099`) manages `core.tenants` and `core.colleges` only and has no `core.campuses` endpoint today; legacy `PostgresCampusRepository` in `ADM-01` (`:8081`) is unwired dead code. | **Add a minimal additive read-only endpoint in `IADM-01` (`:8099`)** (e.g., `GET /api/v1/iadm/01/campuses` scoped by `tenantId`/`collegeId`) so CADM-05 reads via IADM-01's contract. Needs owner's YES. | Unblocks `CADM-05-US-006` (Read adapters), `US-010` (Browse active campuses), `US-012` (Open a campus detail). If NO, campus views show `dependency not available` (`US-023`). |
| **D-3** | **Room read route & owner** | Step 0 outcome for `core.rooms`: **no writer found** (`0` writers in repo; `college-admin-service` `:8082` has no room code; `timetable-management-service` `:8087` only does a direct `LEFT JOIN core.rooms` + in-memory `activeRooms`). | **Keep room view unavailable (`dependency not available`)** per Blueprint V1.1 §7 until the owner designates a room-owning service and contract (no CADM-05 writer, no DB bypass). | `CADM-05-US-011` (Search active rooms), `US-013` (Open a room detail), `US-018` (Operational availability), `US-030` (Search is fast enough) remain in controlled unavailable state (`US-023`) until a room-owning contract is approved. |
| **D-4** | **Campus scope meaning & resolution** | One college can have multiple `core.campuses` (`college_id`, `is_primary`), but `iam.user_profiles` has no `campus_id` and `iam.sc_core_campuses` resolves scope by `tenant_id` + `college_id`. | **College-level campus scope**: resolve `tenantId` and `collegeId` from Gateway-verified headers; fail closed if missing/ambiguous; ignore/reject client `departmentId` or cross-college `collegeId`/`campusId`. | Unblocks `CADM-05-US-003` (Trusted college and campus context or deny), `US-015` (HOD college/campus level, no department filter), `US-026` (Other colleges' data never visible). |
| **D-5** | **Permission keys** | `adm02.*` keys are held by `R03`/`R28` (denied in V1) and missing from `R05`/`R08`/`R31`. | **Additive, read-only `cadm05.*` keys** (`cadm05.resources.view`, `cadm05.detail.view`) granted only to `R04`, `R05`, `R08`, `R31` within the `R04` ceiling; all existing keys unchanged (hash-verified); zero write keys. | Unblocks `CADM-05-US-004` (Allowlist switch), `US-025` (Nine roles denied), `US-035` (Nothing else broken). |
| **D-6** | **Allowlist setting & DEV values** | `CADM-03` and `CADM-04` use `CAMPX_CADM03_ALLOWLIST` / `CAMPX_CADM04_ALLOWLIST` (empty by default). | **`CAMPX_CADM05_ALLOWLIST`** / `-Dcampx.cadm05.allowlist`, **empty by default** in code/production; set to `R04,R05,R08,R31` in DEV `start_stack.ps1` for demo verification. | Unblocks `CADM-05-US-004` (Allowlist switch, empty by default) and `US-024` (Empty allowlist denies everyone). |
| **D-7** | **Status, availability & decommissioned fields** | `core.campuses.status`: `ACTIVE`, `SUSPENDED`, `INACTIVE`, `ARCHIVED`. `core.rooms.status`: `ACTIVE`, `INACTIVE`, `MAINTENANCE` (plus `capacity`, `room_type`, `building`, `updated_at`). Neither table has `DECOMMISSIONED` or `OPEN`/`CLOSED`/`OUT_OF_SERVICE`. | Display source `status` **verbatim**; show `operationalAvailability` as `"not supplied"` / `"unknown"` (`US-018`); keep **`CADM-05-US-020` (Separate read-only view of decommissioned resources) HELD** until a source decommissioned status exists. | Directly governs `CADM-05-US-017` (Source status verbatim), `US-018` (Operational availability, not timetable occupancy), `US-019` (Active resources by default), and keeps `US-020` **HELD**. |
| **D-8** | **Screens, routes & route-guard exception** | Zero UI pages or Stitch designs exist today. `middleware.ts:354-380` implements the `CAMPX_CADM04_ALLOWLIST` exception for `/college/directory`. | Routes: `/college/resources` (Screens A & B), `/college/resources/campuses/[id]` and `/college/resources/rooms/[id]` (Screen C). Add Stitch designs first (`US-034`). Add `CAMPX_CADM05_ALLOWLIST`-driven exception in `middleware.ts` for `/college/resources` and `/college/resources/*` (only `R04`, `R05`, `R08`, `R31`; `R03` & `R28` denied). | Unblocks `CADM-05-US-010..016`, `US-031` (Allowlisted roles open screen; other `/college` pages stay closed), `US-034` (Stitch match). |
| **D-9** | **Shared audit** | `audit.log_event` is `SECURITY DEFINER`, granted to `authenticated, service_role`, and proven in DEV by CADM-04 (`audit.events` read-back). | Reuse `audit.log_event` (`CADM05_%` actions, fail-closed on denials/write attempts, no CADM-05 audit table); prove live write + read-back with CADM-05's execution identity in `CADM-05-US-007`. | Unblocks `CADM-05-US-007` (Shared audit client for denials), `US-005` (Zero writes enforced), `US-032` (Ordinary reads not individually audited). |
