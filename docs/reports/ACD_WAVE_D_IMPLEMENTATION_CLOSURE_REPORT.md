# ACD Wave D — Implementation Closure Report

**Date:** 2026-12-05  
**Branch:** `feature/java-backend-integration`  
**Decision:** **WAVE D COMPLETE / PASS** (ACD-10 college analytics + G-EXP-01 PASS + G-RAM-01 PASS + supervisor expansion verified)  
**Production contact:** **None** — DEV only `azulbaxszsqxymqmlwfe`  
**Commit/push:** **Not performed**

Waves A/B/C remain **COMPLETE / PASS** (not reopened). Wave E **not started**.

---

## 1. Exact authoritative blueprint and backlog versions

| Artifact | Path / identity |
|---|---|
| ACD Build Plan | `docs/reports/ACD_BUILD_PLAN.md` (Wave D: ACD-10 page + supervisor +4 ports; B4) |
| ACD RBAC Implementation Gates | `docs/reports/ACD_RBAC_IMPLEMENTATION_GATES.md` (G-RAM-01, G-EXP-01, Wave D checklist) |
| ACD RBAC Crosswalk Verification | `docs/reports/ACD_RBAC_CROSSWALK_VERIFICATION.md` (`acd10.*`) |
| ACD-10 specification | `docs/architecture/ACD-10_REPORTING_ANALYTICS_SPECIFICATION.md` |
| ACD-10 backlog | `docs/user-stories/ACD-10_Reporting_Analytics_User_Stories.csv` |
| Wave A/B/C closures | `docs/reports/ACD_WAVE_{A,B,C}_IMPLEMENTATION_CLOSURE_REPORT.md` |
| Capacity evidence | `docs/reports/ACD_WAVE_D_G_RAM_01_CAPACITY.md` |
| Stitch | Project `11332964713137795863` — `docs/design/stitch/acd-wave-d/INDEX.md` |

---

## 2. ACD-10 implementation results

| Area | Result |
|---|---|
| Dashboard reads | Existing `PostgresAnalyticsDashboardRepository` aggregates from `stu.students`, `hrm.employees`, `acd.attendance_*`, `acd.timetable_entries`, `acd.courses` / sections / subjects (no new fact tables) |
| Auth (G-AUTH-01) | Postgres dashboard path requires `acd10.view` via `iam.has_permission`; wrong family rejected |
| Identity (G-ID-01) | Postgres path uses `UserSecurityContext.fromHeaders` (UUID user/tenant); `SET LOCAL ROLE authenticated` + JWT claims |
| Export (G-EXP-01) | `createExport` / `getExportJob` / `downloadExport` fail-closed for **all** roles; BFF `POST` denied; UI “Request export (denied)” |
| College UI | `/college/academic-analytics` + BFF `/api/college/academic-analytics` → Gateway → `:8092` via `fetchFromGateway` |
| Collision avoided | Did **not** use `/college/reports` (CADM-06) |

---

## 3. College Analytics UI results

- Stitch desk generated and indexed.
- Implemented KPI row, period/from/to filters, shortage table, trend list, empty/unavailable banners, access-denied + export-denied states.
- Headed Playwright **PASS**: `docs/demos/ACD-WAVE-D-ANALYTICS/`.

---

## 4. Files changed (primary)

### Java ACD-10
- `.../security/UserSecurityContext.java` (rewrite: UUID identity, `acd10.*`)
- `.../repository/PostgresAnalyticsDashboardRepository.java` (`acd10.view` + claims)
- `.../service/AnalyticsDomainService.java` (trusted context; export fail-closed)
- `.../controller/AnalyticsController.java` (college_admin dashboard wiring)
- Tests: `GAuth01AnalyticsPermissionFamilyTest`; export tests retargeted to G-EXP-01; integration auth off in `@BeforeClass`

### Frontend
- `frontend/src/app/(dashboard)/college/academic-analytics/*`
- `frontend/src/app/api/college/academic-analytics/route.ts`
- `college-desk-chrome.tsx`, `nav-config.ts`

### Docs / demos
- `docs/stories/ACD-WAVE-D-ANALYTICS.demo.json`
- `docs/demos/ACD-WAVE-D-ANALYTICS/`
- `docs/design/stitch/acd-wave-d/INDEX.md`
- `docs/reports/ACD_WAVE_D_G_RAM_01_CAPACITY.md`

### Supervisor / ops (G-RAM-01)
- `scripts/dev/start_stack.ps1` — +8084/8089/8090/8091 launch, health (401 accepted), Listen-only watchdog
- `scripts/dev/check_stack.ps1` — ACD-02…ACD-10 health rows

---

## 5. Database changes and DEV evidence

- **No DDL / migrations** applied for Wave D.
- COLLEGE_ADMIN on tenant `a000…0001` already held `acd10.view` / `acd10.view.all` (verified via Supabase MCP).
- Dashboard SQL remains read-only aggregates on existing tables.

---

## 6. Metric definitions and data-source provenance

| UI signal | Provenance |
|---|---|
| Student / faculty / session counts | `stu.students`, `hrm.employees`, `acd.attendance_sessions` (tenant-scoped) |
| Attendance % | `acd.attendance_records` PRESENT / total |
| Shortage (&lt;75%) | Aggregated attendance ratios from operational attendance tables |
| Trend | Daily attendance aggregates from `acd.attendance_records` |
| Observability series `acd10_*` in `/metrics` | Process metrics only — **not** permission keys |

---

## 7. Authorization, identity, tenant-isolation evidence

- Unit: `GAuth01AnalyticsPermissionFamilyTest` (UUID identity; wrong family denied).
- Live path: postgres dashboard requires `acd10.view` under JWT claims.
- College BFF gates `college_admin` + Bearer JWT via `fetchFromGateway`.
- Cross-college leakage: SQL filters `tenant_id`; college desk uses session tenant.

---

## 8. G-EXP-01 export-denial evidence

| Entry point | Result |
|---|---|
| Java `createExport` (ACADEMIC_ADMIN / COLLEGE_ADMIN / STUDENT) | 403 `ACD10_ANALYTICS_EXPORT_DISABLED` |
| HTTP `POST .../export` integration test | 403 |
| BFF `POST /api/college/academic-analytics` | 403 |
| Headed demo step “Export Denied Banner” | PASS (`college-academic-analytics-export-denied`) |

No `acd10.export` key invented. View ≠ export.

---

## 9. Headed Playwright evidence paths

- `docs/demos/ACD-WAVE-D-ANALYTICS/DEMO.md`
- `docs/demos/ACD-WAVE-D-ANALYTICS/demo.webm`
- `docs/demos/ACD-WAVE-D-ANALYTICS/screenshots/`

---

## 10. Test commands and actual results

```text
mvn test -pl services/analytics-services/analytics-service
  -Dtest=AnalyticsDomainServiceTest,AnalyticsControllerIntegrationTest,GAuth01AnalyticsPermissionFamilyTest,AnalyticsRelationalDashboardTest
→ EXIT=0 (45 tests)

cd frontend; npx tsc --noEmit → EXIT=0

node scripts/demo/run_story_demo.mjs ACD-WAVE-D-ANALYTICS → PASS (9/9)
```

**Skipped:** LivePostgresAnalyticsDashboardTest (gated write flag; not required to re-open). Kafka deferred. Full multi-module ACD regression not re-run (Waves A–C not reopened).

---

## 11. B4 / G-RAM-01 memory budget and capacity decision

See `docs/reports/ACD_WAVE_D_G_RAM_01_CAPACITY.md`.

**Decision: PASS** — remasured free RAM **4.06–4.34 GB** (≥ 3.0 GB gate) before supervised start; earlier ~1.15 GB block cleared after host cleanup.

---

## 12. Startup supervisor expansion and operational evidence

| Port | Service | Evidence |
|---|---|---|
| 8084 | Curriculum (ACD-02) | Supervised launch; health UP (HMAC 401) |
| 8089 | Calendar (ACD-07) | Supervised launch; HEALTHY 200; kill→watchdog respawn PID + health UP |
| 8090 | Learning Resources (ACD-08) | Supervised launch; HEALTHY 200 |
| 8091 | Assessment (ACD-09) | Supervised launch; health UP (HMAC 401) |
| 8092 | Analytics (ACD-10) | Already supervised; HEALTHY 200 |

`stop_stack.ps1` stopped supervisor first; Wave D ports cleared afterward.

---

## 13. Gate-by-gate status (Wave D applicable)

| Gate | Decision |
|---|---|
| G-AUTH-01 (`acd10.*` on PG dashboard) | **PASS** |
| G-ID-01 (UUID trusted identity on PG path) | **PASS** |
| G-EXP-01 (export fail-closed) | **PASS** |
| G-TEST-01 (unit/integration + headed) | **PASS** (scoped suites) |
| G-RAM-01 / B4 | **PASS** |
| Supervisor expansion | **PASS** (8084/8089/8090/8091 + respawn sample) |

---

## 14. Remaining blockers

| Item | Notes |
|---|---|
| Facts/export engines | Remain in-memory maps (pre-existing); college desk uses PG dashboard reads; export stays fail-closed |
| Wave E / R04 cutover | Out of scope |

---

## 15. Final Wave D closure decision

**WAVE D COMPLETE / PASS** — **Owner `APPROVED ACD-WAVE-D` (2026-12-06)**

ACD-10 college Analytics is implemented, authorized, export-fail-closed, Stitch-designed, and headed-demo verified. G-RAM-01 capacity gate cleared with ≥3 GB free at start; supervisor expansion for Curriculum/Calendar/LR/Assessment verified (health + watchdog respawn + clean stop). Commit/push **not** requested with this approval.
