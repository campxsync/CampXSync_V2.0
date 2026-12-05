# ACD Wave B — Implementation Closure Report

**Date:** 2026-12-05  
**Branch:** `feature/java-backend-integration`  
**Mode:** One-pass implementation + demonstration + closure  
**Overall Wave B status:** **COMPLETE / PASS**  
**Commit / push:** **None**  
**Production contact:** **None** — DEV only `azulbaxszsqxymqmlwfe` (CampXSync-Architecture-Dev, `ap-south-1`)

Wave A remains **COMPLETE / PASS**. G-CRS-01 / G-CRS-02 **not reopened**. Wave C **not started**.

---

## 1. Exact blueprints and backlogs used

| Artifact | Path / identity | Notes |
|---|---|---|
| Build plan | `docs/reports/ACD_BUILD_PLAN.md` | Wave B = Curriculum (8084) + Assessment Mapping (8091) |
| RBAC gates | `docs/reports/ACD_RBAC_IMPLEMENTATION_GATES.md` | G-AUTH-01/02, G-ID-01, G-XW-01 progressive |
| Crosswalk | `docs/reports/ACD_RBAC_CROSSWALK_VERIFICATION.md` | Course+Curriculum `acd03.*`; Assessment `acd09.*` |
| Curriculum stories | `docs/user-stories/ACD-02_Curriculum_Management_User_Stories.csv` | 82 stories — authoritative backlog |
| Assessment stories | `docs/user-stories/ACD-09_assessment_mapping_user_stories.csv` | 70 stories — authoritative backlog |
| Wave A baseline | `docs/reports/ACD_WAVE_A_IMPLEMENTATION_CLOSURE_REPORT.md` | Auth/identity patterns reused |
| DEV schema | Live inspection via Supabase MCP on `azulbaxszsqxymqmlwfe` | No reconstructed Mongo designs |

**Not used as persistence specs:** legacy MongoDB collection proposals in AssessmentModels comments.

---

## 2. Curriculum Management results (ACD-02)

| Area | Result |
|---|---|
| Persistence | `PostgresCurriculumRepository` → `acd.curricula`, `acd.curriculum_versions`, `acd.curriculum_subjects` |
| Domain mapping | Java `courseId` field stores DB `program_id` (approved schema has `program_id`, not course FK) |
| Status mapping | Domain `REVIEW`↔`UNDER_REVIEW`, `RETIRED`↔`ARCHIVED` |
| Auth | `UserSecurityContext.requireCurriculumFamilyPermission` — `acd03.*` + `ResourceType.CURRICULUM` |
| Identity | Postgres mode: fail-closed UUID `X-User-Id` / `X-Tenant-Id` (G-ID-01) |
| API | Gateway routes already present; create/list/get/version wired to PG when `campx.persistence.mode=postgres` |
| UI | `/college/curricula` + BFF `/api/college/curricula` |
| Stitch | Project `5404825188994489287` screen `17d7906bb5ea412a8c5d05dd2b32351f` |
| Headed demo | `ACD-WAVE-B-CURRICULA` — **PASS** (10/10) |

Unit-test / in-memory ConcurrentHashMap path retained for existing domain suite (no silent mock in postgres mode).

---

## 3. Assessment Mapping results (ACD-09)

| Area | Result |
|---|---|
| Persistence | `PostgresAssessmentRepository` → `acd.assessment_structures`, `acd.assessment_components` |
| Auth | `requireAssessmentFamilyPermission` — `acd09.*` + `AssessmentResourceType.ASSESSMENT` |
| Identity | Postgres mode fail-closed UUID headers |
| Schema constraint | CHECK allows status **`DRAFT` \| `ACTIVE` \| `RETIRED` only** — domain REVIEW/APPROVED/PUBLISHED map to `ACTIVE` |
| Rubrics / CO-PO | **Deferred** — no approved tables on DEV; not invented |
| Exam/result execution | **Out of scope** (mapping structures only) |
| UI | `/college/assessments` + BFF `/api/college/assessments` |
| Stitch | Screen `792a0fa80e7b43aea55866f5cb3ec04f` |
| Headed demo | `ACD-WAVE-B-ASSESSMENTS` — **PASS** (10/10) |

---

## 4. Files changed (high-signal)

### Curriculum service
- `pom.xml` — PostgreSQL + HikariCP
- `config/DatabaseConfig.java`, `DatabaseConnectionManager.java`
- `security/UserSecurityContext.java`, `ResourceType.java`
- `exception/CurriculumSecurityException.java`
- `repository/CurriculumRepository.java`, `PostgresCurriculumRepository.java`
- `service/CurriculumDomainService.java` — postgres wiring
- `controller/CurriculumController.java` — G-ID-01 + programId create
- Tests: `GAuth02ResourceTypeTest`, `LivePostgresCurriculumPersistenceTest`

### Assessment service
- `pom.xml` — PostgreSQL + HikariCP
- `config/*`, `security/*`, `exception/AssessmentSecurityException.java`
- `repository/AssessmentRepository.java`, `PostgresAssessmentRepository.java`
- `service/AssessmentDomainService.java`, `controller/AssessmentController.java`
- Tests: `GAuth02AssessmentResourceTypeTest`, `LivePostgresAssessmentPersistenceTest`

### Course (G-AUTH-02 bidirectional)
- `security/AcdResourceType.java`
- `UserSecurityContext.requireCourseFamilyPermission(..., AcdResourceType)`
- `CourseSecurityException.wrongResourceType`
- `GAuth02CourseResourceTypeTest`

### Frontend
- `/college/curricula/**`, `/college/assessments/**`
- BFF `api/college/curricula/route.ts`, `api/college/assessments/route.ts`
- `college-desk-chrome.tsx`, `nav-config.ts`

### Docs / demos / Stitch
- `docs/stories/ACD-WAVE-B-CURRICULA.demo.json`, `ACD-WAVE-B-ASSESSMENTS.demo.json`
- `docs/demos/ACD-WAVE-B-CURRICULA/**`, `docs/demos/ACD-WAVE-B-ASSESSMENTS/**`
- `docs/design/stitch/acd-wave-b/INDEX.md`
- This report + gate/plan updates

---

## 5. Database changes and DEV migration evidence

| Item | Evidence |
|---|---|
| DEV project | CampXSync-Architecture-Dev / `azulbaxszsqxymqmlwfe` / `ap-south-1` (MCP verified) |
| New DDL this wave | **None** — reused existing `acd.curricula*`, `acd.assessment_*` |
| Rollback artifact | N/A (no migration applied) |
| Production / legacy staging | Never contacted |

---

## 6. RLS and tenant-isolation evidence

| Table | RLS posture (live) |
|---|---|
| `acd.curricula` | tenant + `acd03.view/write/manage` via `programs_in_scope` |
| `acd.assessment_structures` | tenant + `acd09.view/write/manage` via `subjects_in_scope` |

Live tests execute under `SET LOCAL ROLE authenticated` + JWT claims as Academic Admin (not service_role for CRUD path). Cross-tenant penetration suite remains **not claimed** (same posture as Wave A).

---

## 7. G-AUTH-01, G-AUTH-02, G-ID-01 status

| Gate | Wave B status | Evidence |
|---|---|---|
| **G-AUTH-01** | **PASS** | Curriculum + Assessment call `iam.has_permission` under authenticated JWT claims |
| **G-AUTH-02** | **PASS** | Course rejects `CURRICULUM`; Curriculum rejects `COURSE`; Assessment rejects `TIMETABLE`/`acd03.*` (`GAuth02*Test` + live reject tests) |
| **G-ID-01** | **PASS** | Postgres mode `fromHeaders` fail-closed; no default-admin |
| **G-XW-01** | **PASS** | Curriculum `acd03.*`; Assessment `acd09.*` |
| **G-MEM-01** | **PASS** | Auth wired with / before persistence (postgres path) |
| **G-TEST-01** | **PASS** | Live PG + unit + headed demos executed |

---

## 8. Stitch screen references

See `docs/design/stitch/acd-wave-b/INDEX.md`.

---

## 9. Headed Playwright journeys and evidence paths

| Demo | Spec | Video | Report | Result |
|---|---|---|---|---|
| Curricula | `docs/stories/ACD-WAVE-B-CURRICULA.demo.json` | `docs/demos/ACD-WAVE-B-CURRICULA/demo.webm` | `docs/demos/ACD-WAVE-B-CURRICULA/DEMO.md` | **PASS** 10/10 |
| Assessments | `docs/stories/ACD-WAVE-B-ASSESSMENTS.demo.json` | `docs/demos/ACD-WAVE-B-ASSESSMENTS/demo.webm` | `docs/demos/ACD-WAVE-B-ASSESSMENTS/DEMO.md` | **PASS** 10/10 |

---

## 10. Test commands and actual results

```text
mvn test -pl services/academic-services/curriculum-service
→ Tests run: 51, Failures: 0, Errors: 0, Skipped: 0  BUILD SUCCESS
  (includes LivePostgresCurriculumPersistenceTest 2/2 PASS)

mvn test -pl services/academic-services/assessment-mapping-service
→ Tests run: 23, Failures: 0, Errors: 0, Skipped: 0  BUILD SUCCESS
  (includes LivePostgresAssessmentPersistenceTest 2/2 PASS)

mvn test -pl services/academic-services/course-management-service -Dtest=GAuth02CourseResourceTypeTest
→ BUILD SUCCESS

cd frontend; npx tsc --noEmit
→ 0 errors

node scripts/demo/run_story_demo.mjs ACD-WAVE-B-CURRICULA
→ All 10 Demo Steps Completed Successfully

node scripts/demo/run_story_demo.mjs ACD-WAVE-B-ASSESSMENTS
→ All 10 Demo Steps Completed Successfully
```

---

## 11. Gate-by-gate status (Wave B applicable)

| Gate | Status |
|---|---|
| G-DOC-01 | PASS (docs updated) |
| G-XW-01 | PASS Wave B |
| G-AUTH-01 | PASS Wave B |
| G-AUTH-02 | PASS Wave B (Curriculum + Assessment; Course bidirectional) |
| G-ID-01 | PASS Wave B |
| G-MEM-01 | PASS Wave B |
| G-TEST-01 | PASS Wave B |
| G-R04-01 | OPEN (unchanged — desk still college_admin temporary) |
| G-CRS-01/02 | PASS (not reopened) |

---

## 12. Remaining blockers / deferred (honest)

1. **Rubrics / CO-PO / outcome_mappings tables** — not present on DEV; deferred until approved DDL (no invent).
2. **Assessment status CHECK** — only `DRAFT|ACTIVE|RETIRED`; full REVIEW→APPROVED→PUBLISHED domain labels persist as `ACTIVE`.
3. **Not every CSV endpoint** is postgres-backed yet (histories, outbox, API-key external path remain in-memory for unit coverage). Core create/list/get/version/components + college desks are.
4. **`start_stack.ps1`** still does not supervise 8084/8091 by default — services started manually for demos (supervisor expansion is Wave D note in build plan).
5. **R04 write cutover** remains separate (G-R04-01).
6. **Kafka** remains deferred.

---

## 13. Final Wave B closure decision

**Wave B COMPLETE / PASS.**

Evidence-backed: blueprint-aligned persistence on existing DEV tables, authorization + trusted identity, Stitch-designed college UI, headed Playwright demos for both services, regression suites green, gates updated. No commit/push performed.
