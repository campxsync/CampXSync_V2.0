# CADM-02-US-009 — DDL apply evidence (DEV)

**Date:** 2026-12-01  
**Owner approval:** `APPROVE DDL CADM-02-US-009`  
**Migration:** `database/migrations/20261201163000_cadm02_foundation_keys.sql`  
**Target:** `azulbaxszsqxymqmlwfe` ONLY  
**FORCE RLS on `iam.user_profiles`:** not touched  
**Push:** not performed

---

## 1. Project identity (pre-apply)

| Field | Value |
|---|---|
| id / ref | `azulbaxszsqxymqmlwfe` |
| name | CampXSync-Architecture-Dev |
| status | ACTIVE_HEALTHY |
| region | ap-south-1 |
| db host | `db.azulbaxszsqxymqmlwfe.supabase.co` |

**PASS** — matches approved DEV target.

---

## 2. Pre-apply concurrency / existence checks

| Check | Result |
|---|---|
| Active exact 3 permission keys | **0** |
| Any `cadm02.%` permission rows | **0** |
| Active exact 6 template pairs | **0** |
| Any `cadm02.%` template rows | **0** |
| Any `cadm02.%` role_permissions | **0** |

**PASS** — no concurrent CADM-02 permission writes detected.

---

## 3. Before-state hashes (recomputed immediately pre-apply)

| Set | Count | md5 | Expected | Match |
|---|---:|---|---|---|
| permissions_active_non_cadm02 | 685 | `a610253a767dc7400f27be9fbe231b75` | same | **PASS** |
| role_template_permissions_active_non_cadm02 | 2260 | `ba0fe4b0b8094b31be4a3ab7cada7135` | same | **PASS** |
| role_permissions_joined_non_cadm02_perm | 286894 | `9416522375e9f733a7f637e39215d9a5` | same | **PASS** |

---

## 4. Apply

Applied via Supabase MCP `apply_migration`:

- **name:** `cadm02_foundation_keys`
- **query:** exact reviewed forward body (`BEGIN` … three INSERTs … `COMMIT`)
- **result:** `success: true`
- No other migration applied
- Rollback sibling **not** executed

---

## 5. After-apply catalog verification

| Metric | Expected | Actual |
|---|---:|---:|
| Exact 3 permissions (active) | 3 | **3** |
| Exact 6 role-template pairs | 6 | **6** |
| Materialized role_permissions for those codes | 762 | **762** |
| `iam.user_profiles.relforcerowsecurity` | false (unchanged) | **false** |

Supabase migration history includes version `20261201111400` / name `cadm02_foundation_keys`.

Template pairs present:

- COLLEGE_ADMIN × view/manage/history  
- PRINCIPAL × view  
- HOD × view  
- REGISTRAR × view  

---

## 6. After-apply non-CADM-02 hashes (must be unchanged)

| Set | Count | md5 | Match |
|---|---:|---|---|
| permissions_active_non_cadm02 | 685 | `a610253a767dc7400f27be9fbe231b75` | **PASS** |
| role_template_permissions_active_non_cadm02 | 2260 | `ba0fe4b0b8094b31be4a3ab7cada7135` | **PASS** |
| role_permissions_joined_non_cadm02_perm | 286894 | `9416522375e9f733a7f637e39215d9a5` | **PASS** |

---

## 7. Post-apply `iam.has_permission` probes

| Persona | view | manage | history | Status |
|---|---|---|---|---|
| R04 | t | t | t | **PASS** |
| R05 | t | f | f | **PASS** |
| R08 | — | — | — | **NOT VERIFIED** (`HOD_ASSIGNMENTS=0`; no legitimate HOD assignment) |
| R31 | t | f | f | **PASS** |
| R03 | f | f | f | **PASS** |
| R28 | f | f | f | **PASS** |
| R04 cross-tenant view/manage | f / f | | | **PASS** |

---

## 8. Docs / status updates

- This evidence file  
- CSV / PROGRESS / CURSOR_START_HERE updated to reflect DEV apply complete (US-009 still notes R08 NOT VERIFIED)  
- Local commit reference recorded below  

---

## Verdict

**DDL apply SUCCEEDED on DEV `azulbaxszsqxymqmlwfe`.**  
Non-CADM-02 hashes unchanged. Persona DB probes match expected grants except **R08 = NOT VERIFIED**.
