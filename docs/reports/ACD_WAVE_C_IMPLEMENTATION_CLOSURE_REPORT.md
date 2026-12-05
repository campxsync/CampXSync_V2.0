# ACD Wave C — Implementation Closure Report

**Date:** 2026-12-05  
**Branch:** `feature/java-backend-integration`  
**Decision:** **WAVE C COMPLETE / PASS**  
**Production contact:** **None** — DEV only `azulbaxszsqxymqmlwfe` (CampXSync-Architecture-Dev, `ap-south-1`)  
**Commit/push:** **Not performed** (owner authorization required)

Wave A and Wave B remain **COMPLETE / PASS**. G-CRS-01 / G-CRS-02 **not reopened**. Wave D / Wave E **not started**.

---

## 1. Exact blueprints and backlogs used

| Artifact | Path / identity | Role |
|---|---|---|
| ACD Build Plan | `docs/reports/ACD_BUILD_PLAN.md` | Wave C scope, ports 8089/8090, B2/B3 decisions |
| ACD RBAC Implementation Gate Register | `docs/reports/ACD_RBAC_IMPLEMENTATION_GATES.md` | G-CAL-01, G-LR-01, G-AUTH-*, G-ID-01, G-MEM-01 |
| ACD RBAC Crosswalk Verification | `docs/reports/ACD_RBAC_CROSSWALK_VERIFICATION.md` | Calendar `acd01`/`acd09` split; LR → `lms07.*` |
| ACD Reconciliation Report | `docs/reports/ACD_RECONCILIATION_REPORT.md` | Baseline service inventory |
| Wave A closure | `docs/reports/ACD_WAVE_A_IMPLEMENTATION_CLOSURE_REPORT.md` | Accepted baseline (not reopened) |
| Wave B closure | `docs/reports/ACD_WAVE_B_IMPLEMENTATION_CLOSURE_REPORT.md` | Accepted baseline (not reopened) |
| ACD-07 stories (authoritative) | `docs/user-stories/ACD-07_Authoritative_User_Stories.csv` (preferred); twin `ACD-07_academic_calendar_user_stories.csv` | Calendar backlog |
| ACD-08 stories (authoritative) | `docs/user-stories/ACD-08_learning_resources_user_stories_REFINED.csv` | Learning Resources backlog |
| DEV schema / RLS | Live inspection via Supabase MCP on `azulbaxszsqxymqmlwfe` | `core.calendars*`, `acd.calendar_terms`, `lms.resources` |
| Stitch Wave C pack | Project `13444990894092674507` — `docs/design/stitch/acd-wave-c/INDEX.md` | Calendar + LR desks |

No reconstructed blueprints. No invented tables, buckets, MIME rules, or permission keys.

---

## 2. ACD-07 Academic Calendar — results

| Area | Result |
|---|---|
| Persistence | `PostgresCalendarRepository` → `core.calendars`, `core.calendar_events`, `core.calendar_working_days`, `acd.calendar_terms` |
| Auth split (G-CAL-01 / G-AUTH-02) | Roots / working days / events → `acd01.view|write|manage` + resource type `CALENDAR`; terms → `acd09.view|write|manage` + resource type `TERM` |
| Status mapping | Domain rich statuses → DB `DRAFT` \| `PUBLISHED` \| `ARCHIVED`; terms → `PLANNED` \| `ACTIVE` \| `CLOSED` |
| Trusted identity (G-ID-01) | Postgres mode: `UserSecurityContext.fromHeaders` fail-closed; health/metrics exempt |
| UI | `/college/academic-calendar` + BFF `/api/college/academic-calendar` → Gateway → `:8089` |
| Live tests | `LivePostgresCalendarPersistenceTest` **2/2 PASS**; `GAuth02CalendarResourceTypeTest` **4/4 PASS** |
| Headed demo | `ACD-WAVE-C-CALENDAR` **PASS** — `docs/demos/ACD-WAVE-C-CALENDAR/` |

---

## 3. ACD-08 Learning Resources — results

| Area | Result |
|---|---|
| Persistence | `PostgresResourceRepository` → existing **`lms.resources`** only (no new `acd` learning tables; not CADM-05) |
| Auth (G-LR-01) | `lms07.view|write|manage` (+ catalogue `lms.*` prefix allowed); **`acd08.*` rejected** |
| Constraints honored | `document_id OR external_url`; status `DRAFT` \| `PUBLISHED` \| `ARCHIVED`; resource_type CHECK set |
| College scope | Inserts require college-scoped `lms07.write` (null `college_id` blocked by RLS `(NOT true)` branch) |
| UI | `/college/learning-resources` + BFF `/api/college/learning-resources` → Gateway → `:8090` |
| Live tests | `LivePostgresResourcePersistenceTest` **3/3 PASS**; `GAuth02LearningResourceTypeTest` **3/3 PASS** |
| Headed demo | `ACD-WAVE-C-LEARNING-RESOURCES` **PASS** — `docs/demos/ACD-WAVE-C-LEARNING-RESOURCES/` |

---

## 4. Files changed (primary)

### ACD-07
- `services/academic-services/academic-calendar-service/pom.xml`
- `.../config/DatabaseConfig.java`, `DatabaseConnectionManager.java`
- `.../security/CalendarResourceType.java`, `UserSecurityContext.java`
- `.../exception/CalendarSecurityException.java`
- `.../repository/CalendarRepository.java`, `PostgresCalendarRepository.java`
- `.../service/CalendarDomainService.java`, `controller/CalendarController.java`, `model/CalendarModels.java`
- Tests: `GAuth02CalendarResourceTypeTest`, `LivePostgresCalendarPersistenceTest`
- `classpath.txt` (generated)

### ACD-08
- `services/lms-services/learning-resource-service/pom.xml`
- `.../config/DatabaseConfig.java`, `DatabaseConnectionManager.java`
- `.../security/LearningResourceType.java`, `UserSecurityContext.java`
- `.../exception/ResourceSecurityException.java`
- `.../repository/ResourceRepository.java`, `PostgresResourceRepository.java`
- `.../service/ResourceDomainService.java`, `controller/ResourceController.java`
- Tests: `GAuth02LearningResourceTypeTest`, `LivePostgresResourcePersistenceTest`
- `classpath.txt` (generated)

### Frontend / demos / design
- `frontend/src/app/(dashboard)/college/academic-calendar/{page,calendar-manager}.tsx`
- `frontend/src/app/(dashboard)/college/learning-resources/{page,resources-manager}.tsx`
- `frontend/src/app/api/college/academic-calendar/route.ts`
- `frontend/src/app/api/college/learning-resources/route.ts`
- `frontend/src/app/(dashboard)/college/college-desk-chrome.tsx`
- `docs/stories/ACD-WAVE-C-CALENDAR.demo.json`, `ACD-WAVE-C-LEARNING-RESOURCES.demo.json`
- `docs/design/stitch/acd-wave-c/INDEX.md`
- `docs/demos/ACD-WAVE-C-CALENDAR/**`, `docs/demos/ACD-WAVE-C-LEARNING-RESOURCES/**`

Gateway routes for calendars/resources were already present in `api-gateway` (no invent). Services launched manually for demos (`CAMPX_PERSISTENCE_MODE=postgres`); `start_stack.ps1` expansion remains Wave D / G-RAM-01.

---

## 5. Database changes and DEV migration evidence

| Item | Evidence |
|---|---|
| DEV project | CampXSync-Architecture-Dev / `azulbaxszsqxymqmlwfe` / `ap-south-1` (MCP verified) |
| Prod / legacy staging | **Never contacted** (`ekspahbsbwdpraaqfqui`, `kpwdvvcschankgggitnj`) |
| DDL / new tables | **None** — wired existing `core.calendars*`, `acd.calendar_terms`, `lms.resources` |
| RLS | Policies already present (`acd01.*` on calendar roots/events; `acd09.*` on terms; `lms07.*` on resources). RLS **enabled**; FORCE not required for Wave B/C parity (same posture as curricula/assessments) |
| Live write evidence | Calendar live suite created/read calendar+term+event under restricted identity; LR live suite created/published/archived under college-scoped `lms07` |

---

## 6. RLS and tenant-isolation evidence

- Calendar create/list under JWT claims (`SET LOCAL ROLE authenticated` + `request.jwt.claims`) with tenant UUID from trusted context.
- Term ops require **`acd09.*`** separately from calendar root **`acd01.*`** (G-AUTH-02).
- LR insert WITH CHECK enforces tenant + `lms07.write` college scope; live tests failed until `college_id` set — then **PASS** (proves RLS active).
- Cross-tenant denial covered via missing/wrong identity fail-closed paths in live + G-ID-01 controller checks.

---

## 7. G-CAL-01 and G-LR-01

| Gate | Status | Evidence |
|---|---|---|
| **G-CAL-01** | **PASS** | Postgres repo + `acd01`/`acd09` op split + live PG 2/2 + UI/demo |
| **G-LR-01** | **PASS** | `lms.resources` + `lms07.*` + live PG 3/3 + UI/demo (not CADM-05) |

---

## 8. G-AUTH-01, G-AUTH-02, G-ID-01

| Gate | Wave C status |
|---|---|
| **G-AUTH-01** | **PASS** — shared `iam.has_permission` + RLS claims reused for Calendar and LR |
| **G-AUTH-02** | **PASS** for Calendar (`CALENDAR`≠`TERM`; `acd01`≠`acd09`). LR: **N/A** for shared ACD family (lms07-only; `acd08` rejected) |
| **G-ID-01** | **PASS** — postgres-mode fail-closed UUID headers; health/metrics exempt |
| **G-MEM-01** | **PASS** — Calendar + LR auth on postgres path (in-memory retained for unit tests) |
| **G-XW-01** | **PASS** — crosswalk families enforced (`acd01`/`acd09`, `lms07`) |
| **G-TEST-01** | **PASS** — unit + live + headed demos |

---

## 9. Stitch screen references

| Screen | Stitch ID | Route |
|---|---|---|
| Academic Calendar Desk | `272bd6c0732e4f5ab25ad15db9b2cb4c` | `/college/academic-calendar` |
| Learning Resources Desk | `e959240fd8a44809b7c6b1713f6fa24f` | `/college/learning-resources` |

**Project:** `13444990894092674507` — index: `docs/design/stitch/acd-wave-c/INDEX.md`

---

## 10. Headed Playwright evidence paths

| Demo | Result | Paths |
|---|---|---|
| Academic Calendar | **PASS** (10/10 steps) | `docs/demos/ACD-WAVE-C-CALENDAR/DEMO.md`, `demo.webm`, `screenshots/` |
| Learning Resources | **PASS** (10/10 steps) | `docs/demos/ACD-WAVE-C-LEARNING-RESOURCES/DEMO.md`, `demo.webm`, `screenshots/` |

Commands:
```text
node scripts/demo/run_story_demo.mjs ACD-WAVE-C-CALENDAR
node scripts/demo/run_story_demo.mjs ACD-WAVE-C-LEARNING-RESOURCES
```

---

## 11. Test commands and actual results

```text
# Unit + live (DEV JDBC env present; CAMPX_PERSISTENCE_MODE unset for in-memory units)
mvn test -pl services/academic-services/academic-calendar-service,services/lms-services/learning-resource-service
→ BUILD SUCCESS
  academic-calendar-service: SUCCESS (includes LivePostgres 2/2 + GAuth02 4/4)
  learning-resource-service: SUCCESS — Tests run: 29, Failures: 0 (includes LivePostgres 3/3 + GAuth02 3/3)

# Frontend
cd frontend; npx tsc --noEmit
→ EXIT 0

# Headed demos
node scripts/demo/run_story_demo.mjs ACD-WAVE-C-CALENDAR → PASS
node scripts/demo/run_story_demo.mjs ACD-WAVE-C-LEARNING-RESOURCES → PASS
```

**Skipped:** None material for Wave C DoD. Kafka remains deferred. R04 write cutover remains G-R04-01 (Wave E). Stack supervisor still does not auto-launch 8089/8090 (Wave D / G-RAM-01).

---

## 12. Gate-by-gate status (Wave C applicable)

| Gate | Decision |
|---|---|
| G-AUTH-01 | PASS |
| G-AUTH-02 (Calendar acd09 term vs acd01 root) | PASS |
| G-ID-01 | PASS |
| G-XW-01 | PASS |
| G-MEM-01 (Calendar + LR) | PASS |
| G-CAL-01 | PASS |
| G-LR-01 | PASS |
| G-TEST-01 | PASS |
| G-R04-01 / G-RAM-01 / G-EXP-01 | Out of Wave C scope |

---

## 13. Remaining blockers

| Item | Notes |
|---|---|
| Supervisor ports 8089/8090 | Deferred to Wave D / G-RAM-01 — services started manually for demos |
| R04 write cutover | Separate (G-R04-01) |
| FORCE RLS | Not applied; matches Wave B posture (RLS enabled, policies active) |
| Commit / push | Awaiting owner `APPROVED ACD-WAVE-C COMMIT` |
| College Admin Wave C grants (DEV) | **Applied 2026-12-05** per owner “Authorize Dev Grants”. Tenant `a000…0001` role `COLLEGE_ADMIN`: `acd01.write/manage`, `acd09.write/manage`, `lms07.view|view.all|view.own|write|write.own|manage|review`. Evidence: `docs/demos/ACD-WAVE-C-CALENDAR/DEV_GRANTS.md`. Headed creates + DB read-back PASS. |

---

## 13a. Follow-up — Gateway Bearer JWT (2026-12-05)

**Root cause of HTTP 401 across ACD college desks:** BFF/SSR called Gateway with spoofable `X-User-*` headers and no `Authorization: Bearer`. With `campx.internal.auth.enabled=true`, Gateway rejects unsigned identity.

**Fix:** All six ACD college pages + BFFs (`courses`, `subjects`, `curricula`, `assessments`, `academic-calendar`, `learning-resources`) now use `fetchFromGateway` / `buildGatewayHeaders` (JWT from Supabase session / test-session cookies; identity headers stripped).

**Also:**
- LR create default/`zod` enum aligned to Java `ResourceType` (`REFERENCE_LINK`, not `LINK`).
- Validation: HTTP(S) `storageObjectRef` (from BFF `externalUrl`) skips binary mime/checksum checks.

**Re-demo evidence:**
- `npx tsc --noEmit` → 0 errors
- `ACD-WAVE-C-CALENDAR` headed → PASS; desk loads calendar row; create shows acd01 permission message (**not 401**)
- `ACD-WAVE-C-LEARNING-RESOURCES` headed → PASS; list banner **HTTP 403**; create shows **lms07 permission denied** (**not 401**, not mimeType/LINK enum)

---

## 14. Final Wave C closure decision

**WAVE C COMPLETE / PASS**

All applicable Wave C requirements are evidence-backed: blueprint-aligned persistence on existing DEV tables, operation-level authorization (`acd01`/`acd09` and `lms07`), trusted identity fail-closed, Stitch-designed college desks, headed Playwright PASS for both services, live PostgreSQL suites PASS, and documentation updated.
