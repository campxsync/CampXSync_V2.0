# G-CRS-01 — Course RLS Live DEV Verification

**Date:** 2026-12-05  
**Branch:** `feature/java-backend-integration`  
**Gate:** G-CRS-01 (read-only)  
**Result:** **PASS** — live DEV Course RLS policy families identified with sufficient database evidence.  
**Scope:** Read-only verification only. No migrations, DDL, grants, code, tests, or commits.

---

## 1. DEV project identity (no secrets)

| Check | Result |
|---|---|
| Intended non-production DEV ref (repo / AGENTS / PROGRESS) | `azulbaxszsqxymqmlwfe` (CampXSync-Architecture-Dev) |
| Forbidden production ref | `ekspahbsbwdpraaqfqui` — **not contacted** |
| Forbidden legacy staging | `kpwdvvcschankgggitnj` — **not contacted** |
| `.env.audit` `CAMPX_SUPABASE_URL` host | `azulbaxszsqxymqmlwfe.supabase.co` → ref **`azulbaxszsqxymqmlwfe`** (`is_dev=true`, `is_prod=false`) |
| Supabase MCP `list_projects` | **Only** project returned: name **CampXSync-Architecture-Dev**, ref **`azulbaxszsqxymqmlwfe`**, status **ACTIVE_HEALTHY**, region `ap-south-1` |
| Supabase MCP `get_project` | Same identity confirmed before SQL |

**Step 0 conclusion:** Target positively identified as the intended non-production DEV project. SQL executed only against `project_id=azulbaxszsqxymqmlwfe`.

---

## 2. Verification method and read-only queries

**Method:** Supabase MCP `execute_sql` against DEV (catalog / `pg_policies` / `pg_class` only). No `APPLY`, no `CREATE`/`ALTER`/`DROP`, no grants, no DML.

Queries (paraphrased; executed as SELECT-only):

1. RLS flags for `acd.courses`, `course_versions`, `course_prerequisites`, `course_program_map`, `course_offerings` (+ curricula tables for comparison).
2. Full `pg_policies` rows (policy name, roles, cmd, `qual`, `with_check`) for Course-related tables.
3. Regex extract of `acdNN.*` permission keys per policy.
4. Duplicate-policy check (policy count per table/cmd).
5. Curriculum policy key extract (shared-family comparison).
6. Existence of helper `core.is_active_course_in_tenant(uuid)`.
7. `list_migrations` / `supabase_migrations.schema_migrations` scan for `V20261011` / course-RLS names (no match for those local filenames in the MCP migration list returned).

---

## 3. Relevant Course tables inspected

| Table | RLS enabled | RLS forced | Policies (count) |
|---|---|---|---|
| `acd.courses` | **true** | **false** | 4 (select/insert/update/delete) |
| `acd.course_versions` | **true** | **false** | 4 |
| `acd.course_prerequisites` | **true** | **false** | 4 |
| `acd.course_program_map` | **true** | **false** | 4 |
| `acd.course_offerings` | **true** | **false** | 4 (Batch/Section family — see notes) |

All policies target role **`authenticated`**, **PERMISSIVE**, one policy per command (no overlapping duplicate policies).

---

## 4. Actual live RLS policy findings

### 4.1 `acd.courses` — family **`acd03.*`**

| Policy | Cmd | Keys |
|---|---|---|
| `courses_select` | SELECT | `acd03.view` (+ tenant + department scope / null-dept view path) |
| `courses_insert` | INSERT | `acd03.write` |
| `courses_update` | UPDATE | `acd03.write` |
| `courses_delete` | DELETE | `acd03.manage` |

Matches baseline `Scripts_V3.0/60_rls.sql` shape. Does **not** match `V20261011_01__fix_acd01_courses_rls_policies.sql` (`acd01.*`).

### 4.2 `acd.course_versions` — family **`acd03.*`**

| Policy | Cmd | Keys |
|---|---|---|
| `*_select` | SELECT | `acd03.view` via `core.courses_in_scope` |
| `*_insert` / `*_update` | INSERT / UPDATE | `acd03.write` |
| `*_delete` | DELETE | `acd03.manage` |

### 4.3 `acd.course_prerequisites` — family **`acd03.*`**

Same pattern as versions: `acd03.view` / `acd03.write` / `acd03.manage`.

### 4.4 `acd.course_program_map` — family **`acd01.*`** (divergent)

Live expressions match **Option C / asymmetric** repo script `V20261024_01__asymmetric_course_program_map_rls.sql` (not the baseline `acd03` OR-symmetric policies):

| Policy | Cmd | Keys / notes |
|---|---|---|
| `course_program_map_select` | SELECT | `acd01.view` (program **or** course scope) |
| `course_program_map_insert` | INSERT | `acd01.write` + **`core.is_active_course_in_tenant(course_id)`** (helper **exists** on DEV) |
| `course_program_map_update` | UPDATE | `acd01.write` + active-course check on WITH CHECK |
| `course_program_map_delete` | DELETE | `acd01.manage` (program-driven) |

### 4.5 `acd.course_offerings` — family **`acd07.*`** (out of Course family)

Uses `acd07.view` / `acd07.write` / `acd07.manage` (+ `acd07.view.own` on SELECT). Consistent with Section/Batch ownership of offerings, not Course Management `acd03.*`. Recorded for completeness; not the G-CRS-01 `acd01` vs `acd03` dispute for master course rows.

### 4.6 Curriculum (comparison)

`acd.curricula`, `curriculum_versions`, `curriculum_subjects` live policies use **`acd03.*`** (including `acd03.approve` on version update). Aligns with V1.1 shared Course/Curriculum family at the DB layer for curriculum tables.

---

## 5. Permission families in live Course policies (summary)

| Table | Live family |
|---|---|
| `acd.courses` | **`acd03`** |
| `acd.course_versions` | **`acd03`** |
| `acd.course_prerequisites` | **`acd03`** |
| `acd.course_program_map` | **`acd01`** |
| `acd.course_offerings` | **`acd07`** |

**No live policies on `courses` / `course_versions` / `course_prerequisites` reference `acd01.*`.**

---

## 6. Comparison: repo scripts vs live DEV vs accepted V1.1 design

| Source | `courses` / versions / prereqs | `course_program_map` |
|---|---|---|
| Baseline `60_rls.sql` | `acd03.*` | `acd03.*` (symmetric OR) |
| `V20261011_01__fix_acd01_…` (repo; “do not execute until authorized”) | Would set **`acd01.*`** | Would set **`acd01.*`** (pre–Option C) |
| `V20261024_01__asymmetric_…` (repo) | (unchanged by that file) | **`acd01.*`** + asymmetric + helper |
| **Live DEV (this pass)** | **`acd03.*`** | **`acd01.*`** asymmetric + helper present |
| **Accepted V1.1 design** | **`acd03.*`** | **`acd03.*`** (same Course family; resource-type separation vs Curriculum is Java G-AUTH-02 + RLS scope, not `acd01`) |

**Distinctions:**

- Repository still contains an unapplied/unauthorized-looking `V20261011` that would move core course tables to `acd01.*` — **live DEV did not apply that outcome** for those three tables.
- Live DEV **did** end up with `course_program_map` on `acd01.*` in the V20261024 Option C shape (helper present). That path is **not** recorded under the MCP `list_migrations` names returned in this pass (local filenames may have been applied outside that ledger or under different names) — **apply provenance remains uncertain**; **live policy text is certain**.
- Java Course RLS tests that assert **`acd01.*`** on mappings align with **live program_map**, but **diverge from V1.1** and from live `acd.courses` (`acd03`).

---

## 7. Conflicts, duplicates, gaps, uncertainties

| Finding | Severity for G-CRS-01 |
|---|---|
| Core course tables already on **`acd03.*`** (matches V1.1) | Informational — good for design |
| `course_program_map` still on **`acd01.*`** while design wants **`acd03.*`** | **Design/live mismatch** — feeds G-CRS-02 |
| Same shared family `acd03` on courses **and** curricula in RLS | Expected by V1.1; resource-type separation remains a **Java G-AUTH-02** concern, not resolved by this gate |
| RLS **enabled but not FORCE**d on inspected course tables | Defense-in-depth gap vs project “FORCE RLS” norm — **out of G-CRS-01 family ID scope**; note for later hardening |
| No duplicate policies per command | Clean |
| Whether `V20261011` / `V20261024` appear in migration history under those exact names | **Uncertain** from MCP migration list; does not change live policy evidence |
| Production never queried | Confirmed |

---

## 8. G-CRS-01 status

**PASS.**

Live DEV evidence is sufficient to identify Course RLS permission families:

- Master course path (`courses`, `course_versions`, `course_prerequisites`) → **`acd03.*`**
- `course_program_map` → **`acd01.*`** (asymmetric)

This closes the prior “unknown live apply state of `V20261011` on core course tables” uncertainty for G-CRS-01.

---

## 9. Is a corrective migration necessary?

| Area | Corrective migration needed for V1.1? |
|---|---|
| `acd.courses` / `course_versions` / `course_prerequisites` | **No** for family alignment — already `acd03.*` |
| `acd.course_program_map` | **Yes (appears necessary)** — retarget permission keys from `acd01.*` → `acd03.*` **while preserving** Option C asymmetric guards / `is_active_course_in_tenant` unless owner explicitly revisits Option C |
| Apply `V20261011` as written | **Must not** — would **regress** core course tables from correct `acd03.*` to incorrect `acd01.*` |
| Retarget Java tests to `acd03.*` | Required **after** approved non-prod corrective apply (G-CRS-02 sequence) — **not** this task |

---

## 10. Precise next action and approval required

1. **Owner review** of this evidence report.  
2. **Authorize G-CRS-02 preparation only** (separate task): draft a **new** corrective migration that retargets **`acd.course_program_map`** policies from `acd01.*` → `acd03.*` without applying `V20261011`; keep Option C structure unless owner says otherwise.  
3. Explicit non-production apply approval before any DDL.  
4. Only then retarget Course RLS tests and run regression / tenant isolation.  
5. Do **not** start Course feature implementation solely on this gate.

**Stopped after G-CRS-01.** Awaiting owner instruction.
