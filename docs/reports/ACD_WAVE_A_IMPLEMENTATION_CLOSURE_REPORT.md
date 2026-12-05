# ACD Wave A — Implementation Closure Report (Final)

**Date:** 2026-12-05  
**Branch:** `feature/java-backend-integration`  
**Mode:** Final closure execution (persistence + headed UI + regression)  
**Overall Wave A status:** **COMPLETE / PASS**  
**Commit / push:** **None**  
**Production contact:** **None** — DEV only `azulbaxszsqxymqmlwfe` (CampXSync-Architecture-Dev, `ap-south-1`)

---

## 1. Work completed

### Course Management (ACD-01 → `acd03.*`, offerings → `acd07.*`)
| Satellite | Persistence | Notes |
|---|---|---|
| Versions / prerequisites | `acd.course_versions` / `acd.course_prerequisites` | Prior PASS retained |
| Catalog | Projection of ACTIVE `acd.courses` | No separate catalog table (none exists) |
| Policies (attendance + evaluation) | `acd.courses.metadata` jsonb keys | No dedicated policy tables |
| Documents | `acd.courses.metadata.documents` array | Course service does not write `doc.documents` |
| Offerings | `acd.course_offerings` | RLS/`iam` family **`acd07.*`** (existing schema) |

### Subject Management (ACD-03 → `acd04.*`)
Versions / prerequisites / equivalencies on PostgreSQL — prior PASS retained; re-verified live.

### College UI (headed)
| Route | Demo ID | Result |
|---|---|---|
| `/college/courses` | `ACD-WAVE-A-COURSES` | **PASS** (11/11 steps) |
| `/college/subjects` | `ACD-WAVE-A-SUBJECTS` | **PASS** (11/11 steps) |

### Authorization / identity (Wave A)
| Gate | Status |
|---|---|
| G-AUTH-01 | **PASS (Wave A)** — `iam.has_permission` in Course + Subject |
| G-AUTH-02 | **PASS (Wave A Course)** — `requireCourseFamilyPermission` (`acd03.*` only). Full Course≠Curriculum resource-type separation = **OUT OF SCOPE (Wave B)** |
| G-ID-01 | **PASS (Wave A)** — fail-closed headers; no default-admin |
| G-XW-01 | **PASS (Wave A)** — `acd03` / `acd04` (+ offerings `acd07`) |
| G-CRS-01 / G-CRS-02 | **PASS** — not reopened |
| G-TEST-01 | **PASS (Wave A)** — live PG + RLS + headed demos executed |

---

## 2. Files changed (this closure pass + Wave A baseline)

### Created / updated (high-signal)
- `PostgresCourseSatelliteRepository` / `CourseSatelliteRepository` — versions, prereqs, metadata policies/docs, offerings
- `CourseDomainService` — postgres wiring for catalog/policies/docs/offerings
- `LivePostgresCourseSatellitePersistenceTest` — versions/prereqs + metadata/catalog/offering live
- Subject satellite/auth tests (prior)
- `frontend/.../college/courses/**`, `.../subjects/**`, BFF routes
- `docs/stories/ACD-WAVE-A-COURSES.demo.json`, `ACD-WAVE-A-SUBJECTS.demo.json`
- `docs/demos/ACD-WAVE-A-COURSES/**`, `docs/demos/ACD-WAVE-A-SUBJECTS/**`
- `docs/design/stitch/acd-wave-a/INDEX.md`
- `scripts/dev/start_wave_a_desk.ps1` (lean desk stack for low-RAM headed demos)
- `scripts/dev/start_stack.ps1` — UTF-8 BOM + ASCII dash fix (parse failure unblocker)
- Gate/plan docs + this report

### Still in-memory (OUT OF SCOPE for this Wave A §2 list)
Accreditation maps, idempotency/inbox/outbox/DLQ, histories, curriculumMaps, subjectMappings, archiveRecords — not in the final-closure Catalog/Offerings/Policies/Documents requirement set; no approved dedicated tables for accreditation in `acd`.

---

## 3. Database changes and DEV migration evidence

| Item | Evidence |
|---|---|
| DEV project | MCP `list_projects`: CampXSync-Architecture-Dev / `azulbaxszsqxymqmlwfe` / `ap-south-1` |
| G-CRS-02 migration | Already applied earlier (`acd_course_program_map_rls_acd03`); not reapplied |
| New DDL this pass | **None** — reused `acd.courses.metadata`, `acd.course_offerings` |
| Production | Never contacted |

---

## 4. Headed Playwright journeys and screenshot evidence

### Courses — `docs/demos/ACD-WAVE-A-COURSES/`
- Spec: `docs/stories/ACD-WAVE-A-COURSES.demo.json`
- Video: `docs/demos/ACD-WAVE-A-COURSES/demo.webm`
- Report: `docs/demos/ACD-WAVE-A-COURSES/DEMO.md`
- Screenshots: `screenshots/01_authenticate_college_admin.png` … `11_db_seed_still_present.png`
- Command: `node scripts/demo/run_story_demo.mjs ACD-WAVE-A-COURSES` → **All 11 steps PASS**

### Subjects — `docs/demos/ACD-WAVE-A-SUBJECTS/`
- Spec: `docs/stories/ACD-WAVE-A-SUBJECTS.demo.json`
- Video: `docs/demos/ACD-WAVE-A-SUBJECTS/demo.webm`
- Report: `docs/demos/ACD-WAVE-A-SUBJECTS/DEMO.md`
- Screenshots: `screenshots/01_…` … `11_…`
- Command: `node scripts/demo/run_story_demo.mjs ACD-WAVE-A-SUBJECTS` → **All 11 steps PASS**

Stack for demos: lean `scripts/dev/start_wave_a_desk.ps1` (8083/8085/8080/3000) — full `start_stack.ps1` blocked by host free RAM &lt; 3 GB.

---

## 5. Test commands and actual results

| Command / suite | Type | Result |
|---|---|---|
| `LivePostgresCourseSatellitePersistenceTest` | Live PG | **2/2 PASS** |
| `CoursePersistenceAndTenantIsolationRegressionTest` | Unit/regression | **10/10 PASS** |
| `UserSecurityContextFromHeadersTest` (Course) | Unit | **5/5 PASS** |
| `PostgresCourseRestrictedIdentityRlsIntegrationTest` | Live RLS | **16/16 PASS** |
| `LivePostgresSubjectPersistenceTest` (`-Dcampx.approve.acd04.write=true`) | Live PG | **1/1 PASS** |
| `UserSecurityContextFromHeadersTest` (Subject) | Unit | **5/5 PASS** |
| `npx tsc --noEmit` (frontend) | Typecheck | **0 errors** |
| Headed `ACD-WAVE-A-COURSES` | Browser | **PASS** |
| Headed `ACD-WAVE-A-SUBJECTS` | Browser | **PASS** |

---

## 6. Gate-by-gate status

| Gate | Decision | Evidence |
|---|---|---|
| G-DOC-01 | **PASS** | V1.1 docs |
| G-XW-01 | **PASS (Wave A)** | `acd03`/`acd04`/`acd07` offerings |
| G-AUTH-01 | **PASS (Wave A)** | `iam.has_permission` |
| G-AUTH-02 | **PASS (Wave A Course)**; Curriculum half **OUT OF SCOPE (Wave B)** | Family prefix on Course |
| G-ID-01 | **PASS (Wave A)** | Header tests |
| G-CRS-01 | **PASS** | Unchanged |
| G-CRS-02 | **PASS** | Unchanged |
| G-TEST-01 | **PASS (Wave A)** | Live + headed |
| G-R04-01 | **OUT OF SCOPE** (Wave E cutover) | Temporary college_admin desks remain |
| G-MEM-01 | **OUT OF SCOPE** (Waves B/C) | — |

---

## 7. Remaining blockers

**None for Wave A acceptance.**  

Documented non-blockers / later waves:
- Course≠Curriculum G-AUTH-02 depth → Wave B Curriculum service
- R04 write cutover → G-R04-01 / Wave E
- Accreditation / advanced maps without approved tables → not in final §2 list
- Full multi-service `start_stack.ps1` on this host needs ≥3 GB free RAM (lean desk script used for demos)

---

## 8. Final Wave A closure decision

# **COMPLETE / PASS**

All applicable Wave A acceptance requirements have evidence-backed PASS status, including:
- Remaining Course catalog / offerings / policies / documents persistence (existing schema only)
- Subject PostgreSQL spine retained and re-verified
- Authorization and identity gates for Wave A services
- Both headed Playwright demonstrations with screenshots and `.webm` video

No commit or push was performed. Production was never contacted.
