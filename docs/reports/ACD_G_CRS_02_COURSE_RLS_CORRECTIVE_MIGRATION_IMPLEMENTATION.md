# G-CRS-02 — Course RLS Corrective Migration Implementation

**Date:** 2026-12-05  
**Branch:** `feature/java-backend-integration`  
**Gate:** G-CRS-02  
**Result:** **PASS**  
**Mode:** IMPLEMENT (DEV only)  
**No commit / push.**

---

## 1. Objective and accepted decisions

Align live DEV RLS on `acd.course_program_map` with ACD Owner Decisions V1.1: Course Management → **`acd03.*`**, preserving Option C asymmetric semantics established by G-CRS-01 / `V20261024_01`.

| Table | Pre-G-CRS-02 (G-CRS-01) | Decision | Post-G-CRS-02 |
|---|---|---|---|
| `acd.courses` | `acd03.*` | Preserve | `acd03.*` |
| `acd.course_versions` | `acd03.*` | Preserve | `acd03.*` |
| `acd.course_prerequisites` | `acd03.*` | Preserve | `acd03.*` |
| `acd.course_program_map` | `acd01.*` | Correct → `acd03.*` | **`acd03.*`** |
| `acd.course_offerings` | `acd07.*` | Preserve | `acd07.*` |
| Curriculum tables | `acd03.*` | Preserve | `acd03.*` |

**Never applied:** `V20261011_01__fix_acd01_courses_rls_policies.sql`.

---

## 2. Supabase MCP project verification

| Check | Result |
|---|---|
| Name | CampXSync-Architecture-Dev |
| Ref | `azulbaxszsqxymqmlwfe` |
| Region | `ap-south-1` |
| Status | ACTIVE_HEALTHY |
| Production `ekspahbsbwdpraaqfqui` | **Not contacted** |
| Legacy staging `kpwdvvcschankgggitnj` | **Not contacted** |

Verified via MCP `get_project` before apply and used only `project_id=azulbaxszsqxymqmlwfe` for `execute_sql` / `apply_migration`.

---

## 3. Source migrations inspected

- `database/migrations/Scripts_V3.0/60_rls.sql` — baseline `acd03.*` on courses + original symmetric map policies  
- `database/migrations/V20261011_01__fix_acd01_courses_rls_policies.sql` — **forbidden** broader `acd01` retarget  
- `database/migrations/V20261024_01__asymmetric_course_program_map_rls.sql` — Option C reference (`acd01.*` keys)  
- Live DEV policies captured in G-CRS-01 report  

Catalogue confirmed: `acd03.view`, `acd03.write`, `acd03.manage` exist in `iam.permissions`.

---

## 4. New migration filename

| Artifact | Path / name |
|---|---|
| Forward (repo) | `database/migrations/20261205184500_acd_course_program_map_rls_acd03.sql` |
| Rollback (repo, not applied) | `database/migrations/20261205184500_rollback__acd_course_program_map_rls_acd03.sql` |
| MCP apply name | `acd_course_program_map_rls_acd03` |
| MCP history version | `20261205121227` |

---

## 5. Exact policy changes (`acd.course_program_map` only)

| Policy | Cmd | Before keys | After keys | Structure |
|---|---|---|---|---|
| `course_program_map_select` | SELECT | `acd01.view` | **`acd03.view`** | Tenant + perm_all OR program OR course scope |
| `course_program_map_insert` | INSERT | `acd01.write` | **`acd03.write`** | Tenant + `is_active_course_in_tenant` + program-driven |
| `course_program_map_update` | UPDATE | `acd01.write` | **`acd03.write`** | USING program; WITH CHECK + active-course |
| `course_program_map_delete` | DELETE | `acd01.manage` | **`acd03.manage`** | Program-driven manage |

Roles remain `{authenticated}`. Policy names unchanged. Helper **not** redefined.

---

## 6. Option C preservation

Confirmed in migration SQL and live `pg_policies`:

- SELECT keeps program **OR** course visibility  
- INSERT/UPDATE remain **program-driven** (not course-owner write)  
- INSERT/UPDATE WITH CHECK retain **`core.is_active_course_in_tenant(course_id)`**  
- DELETE remains program-driven manage  

---

## 7. Migration execution result

- Safety review passed (single-table, keys exist, Option C, helper intact).  
- MCP `apply_migration` → **`success: true`**.  
- Recorded in `supabase_migrations.schema_migrations` as `acd_course_program_map_rls_acd03` / `20261205121227`.  
- No other migrations applied in this task.

---

## 8. Before / after live policy evidence

**Before (G-CRS-01 / pre-apply fingerprint):**  
`course_program_map` → `acd01`; courses/versions/prereqs → `acd03`; offerings → `acd07`.

**After (MCP `execute_sql`):**

| Table | Family |
|---|---|
| `courses` | `acd03` |
| `course_versions` | `acd03` |
| `course_prerequisites` | `acd03` |
| `course_program_map` | **`acd03`** |
| `course_offerings` | `acd07` |

`map_still_has_acd01` = false. Helper `core.is_active_course_in_tenant` = true.

---

## 9. Protected-table verification

Unchanged families and no DROP/CREATE against `acd.courses`, `course_versions`, `course_prerequisites`, `course_offerings`, or curriculum tables. FORCE RLS settings untouched.

---

## 10. Java test changes

| File | Change |
|---|---|
| `CoursePersistenceAndTenantIsolationRegressionTest.java` | Course + map RLS simulators retargeted `acd01`→`acd03`; wrong-family denial inverted; static check added for G-CRS-02 migration |
| `PostgresCourseRestrictedIdentityRlsIntegrationTest.java` | Comments/`acd03` assertions; privileged map fixture seed via pool connection; Academic Admin for ST12; ST16 expects HOD `acd03.manage` authorize |

---

## 11. Regression and tenant-isolation results

| Suite | Run | Passed | Failed | Errors | Skipped | Notes |
|---|---:|---:|---:|---:|---:|---|
| `CoursePersistenceAndTenantIsolationRegressionTest` | 10 | 10 | 0 | 0 | 0 | Includes map Option C sims + G-CRS-02 static SQL |
| `PostgresCourseRestrictedIdentityRlsIntegrationTest` | 16 | 16 | 0 | 0 | 0 | Live DEV; `prepareThreshold=0` on pooler JDBC |
| `PostgresHodDepartmentScopeTest` | 5 | 5 | 0 | 0 | 0 | Live DEV |
| `PostgresCourseRepositoryTest` | — | — | — | — | — | **BLOCKED / out of gate:** live inserts fail under COLLEGE_ADMIN (no `acd03.write` on courses). Courses RLS unchanged by G-CRS-02 |

Coverage exercised for mapping auth, active-course guard, Option C program authority, cross-department, cross-tenant denial, HOD manage delete, Academic Admin write/manage.

---

## 12. Exact files changed

- `database/migrations/20261205184500_acd_course_program_map_rls_acd03.sql` (**new**)  
- `database/migrations/20261205184500_rollback__acd_course_program_map_rls_acd03.sql` (**new**, not applied)  
- `services/academic-services/course-management-service/src/test/java/com/campx/academic/course/CoursePersistenceAndTenantIsolationRegressionTest.java`  
- `services/academic-services/course-management-service/src/test/java/com/campx/academic/course/repository/PostgresCourseRestrictedIdentityRlsIntegrationTest.java`  
- `docs/reports/ACD_G_CRS_02_COURSE_RLS_CORRECTIVE_MIGRATION_IMPLEMENTATION.md` (**this file**)  
- `docs/reports/ACD_RBAC_IMPLEMENTATION_GATES.md`  
- `docs/reports/ACD_BUILD_PLAN.md`  

---

## 13. Remaining limitations

- RLS enabled-but-not-FORCE on course tables: unchanged (separate hardening).  
- Historical `V20261011` / `V20261024` files remain in repo for history; must not be re-applied as written.  
- `PostgresCourseRepositoryTest` needs a write-capable Academic Admin (or equivalent) fixture before claiming course CRUD live green — not part of G-CRS-02 table scope.  
- Wave A Course Management product implementation remains open.

---

## 14. Final G-CRS-02 status

**PASS** — migration applied to verified DEV, live map policies are `acd03.*` with Option C retained, protected tables unchanged, required mapping regression / tenant-isolation live suite green, limitations documented.

---

## 15–16. Confirmations

- Production never contacted.  
- Supabase MCP used for project verify, before/after SQL, and `apply_migration`.  
- Stitch MCP intentionally not invoked (database/RLS-only task).  
- No commit or push.
