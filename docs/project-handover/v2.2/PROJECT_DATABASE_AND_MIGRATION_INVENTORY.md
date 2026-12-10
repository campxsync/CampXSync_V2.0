# Project Database and Migration Inventory (V2.2)

**Inspection date:** 2026-12-10 (V2.2 HRMS Wave Update)  
**Branch tip:** `feature/java-backend-integration` @ `17840b87`  
**LPR tip:** `d7c9cc3f19c624fefc8061a2dcafb4b1a28fb406`  
**No branch switch / commit / push / migration / production access**  


**Approved DEV project name:** CampXSync-Architecture-Dev · ref `azulbaxszsqxymqmlwfe` (DOCUMENTED). This audit **did not** connect to it.

**CADM-07:** no cadm07 migration on tip (VERIFIED).


**DDL tip:** `origin/feature/java-backend-integration` @ `b7822ca19ccaaafce322b71c1270f1bba1878ebb`  
**Live DB inspection:** NOT PERFORMED. Applied state = NOT VERIFIED.

## Authorized environments

| Ref | Role | Rule |
| --- | --- | --- |
| `azulbaxszsqxymqmlwfe` | DEV | Only allowed agent/dev target |
| `kpwdvvcschankgggitnj` | Legacy staging | Banned |
| `ekspahbsbwdpraaqfqui` | Production | FORBIDDEN |

## Bootstrap Scripts_V3.0 (VERIFIED on JAVA)

Path: `database/migrations/Scripts_V3.0/`

Order (DOCUMENTED README): `00`→`10`→`20`→`30`→`40`→`45`→`50`→**`55`**→`60`→`70`→`75`→`80`→`85`, then auth hook, tenant, TENANT_ADMIN, `sys.ensure_partitions(3)`.

**README:** local Postgres 16 stubbed auth; never run blindly on real Supabase.

### Schemas (VERIFIED)

`iam sys core stu cfg plat wf doc audit acd lms obe exm fin tax bud pay hrm cam rpt`

Parent handover gap: Scripts absent on LPR; present on JAVA at path above.

**`Documentation/DatabaseDesign/`:** **Absent** on both JAVA and LPR tips (VERIFIED). Do not search that path for bootstrap — use `database/migrations/Scripts_V3.0/`.

**Staging-ref conflict:** Older wave/archive docs may still name `kpwdvvcschankgggitnj` as staging; current `AGENTS.md` on JAVA/LPR **bans** that ref. Prefer AGENTS.md.

## Incremental migrations

Inventoried SQL paths including Scripts: **112**.

### Non-bootstrap files

- `database/migrations/20261027000300_extend_partitions_and_schedule_maintenance.sql`
- `database/migrations/20261101000100_create_stu_admissions_tables.sql`
- `database/migrations/20261102000100_stu_admissions_tighten_grants.sql`
- `database/migrations/20261105000100_stm01_student_ownership_rls.sql`
- `database/migrations/20261105000200_stm01_applicant_documents_rls.sql`
- `database/migrations/20261105000300_seed_student2_applicant.sql`
- `database/migrations/20261105000400_provision_apex_sci.sql`
- `database/migrations/20261107000100_create_stu_enrollment_tables.sql`
- `database/migrations/20261107000200_rbac_stu_catalogue_addendum.sql`
- `database/migrations/20261107000300_create_stu_enrollment_catalogue_tables.sql`
- `database/migrations/20261107000400_create_stu_lifecycle_tables.sql`
- `database/migrations/20261107000500_add_lifecycle_request_effective_date.sql`
- `database/migrations/20261107000500_rbac_stu04_catalogue_addendum.sql`
- `database/migrations/20261107000600_persons_insert_null_photo_pii_write.sql`
- `database/migrations/20261112000100_create_doc_stage_requirements.sql`
- `database/migrations/20261116000100_create_doc_document_expiry_notifications.sql`
- `database/migrations/20261116000200_create_stu_iam_link_and_provisioning.sql`
- `database/migrations/20261117000100_create_stu_student_portal_preferences.sql`
- `database/migrations/20261120000100_rbac_phase1_database_foundation.sql`
- `database/migrations/20261120000200_rbac_phase2_narrow_r04_r03.sql`
- `database/migrations/20261120000300_rbac_phase3_code_alignment.sql`
- `database/migrations/20261120000400_rbac_phase4_verification_and_patch.sql`
- `database/migrations/20261121000100_iadm_assign_institution_admin_auth_uid.sql`
- `database/migrations/20261122010000_iadm01_lifecycle_foundation.sql`
- `database/migrations/20261122010100_iadm01_demo_seed_s1.sql`
- `database/migrations/20261122010200_iadm01_lifecycle_status_enums.sql`
- `database/migrations/20261122010300_iadm01_grant_audit_log_event.sql`
- `database/migrations/20261122010400_iadm01_create_first_admin_profile.sql`
- `database/migrations/20261122010500_iadm01_institute_user_profile.sql`
- `database/migrations/20261122010600_iadm01_college_secdef_helpers.sql`
- `database/migrations/20261122010700_iadm01_college_read_helpers.sql`
- `database/migrations/20261122010800_iadm01_assign_college_admin.sql`
- `database/migrations/20261122010900_iadm01_auth_user_by_email.sql`
- `database/migrations/20261122011000_iadm01_profile_other_tenant.sql`
- `database/migrations/20261123010000_iadm02_foundation.sql`
- `database/migrations/20261123010100_iadm02_demo_seed.sql`
- `database/migrations/20261123010200_iadm02_consumer_scope_iam.sql`
- `database/migrations/20261123010300_iadm02_cutover_force_policies.sql`
- `database/migrations/20261124100000_iadm03_foundation.sql`
- `database/migrations/20261124100100_iadm03_demo_seed.sql`
- `database/migrations/20261124120000_iadm03_access_requests.sql`
- `database/migrations/20261124130000_iadm03_catalog_change_requests.sql`
- `database/migrations/20261124140000_iadm03_access_review_rls.sql`
- `database/migrations/20261125100000_iadm03_audit_evidence_read.sql`
- `database/migrations/20261125110000_iadm04_foundation_keys.sql`
- `database/migrations/20261125120000_iadm04_plat_evolve.sql`
- `database/migrations/20261125121000_iadm04_demo_seed.sql`
- `database/migrations/20261125122000_iadm04_billing_rls.sql`
- `database/migrations/20261125130000_iadm04_s2_finance.sql`
- `database/migrations/20261125140000_iadm04_s3_online_payments.sql`
- `database/migrations/20261125150000_iadm04_s4_lifecycle_usage.sql`
- `database/migrations/20261125160000_iadm04_s5_force_rls_notices.sql`
- `database/migrations/20261125161000_iadm04_s5_r03_demo_persona.sql`
- `database/migrations/20261125170000_iadm05_foundation_keys.sql`
- `database/migrations/20261125170100_iadm05_gov_schema.sql`
- `database/migrations/20261125170200_iadm05_s1_demo_seed.sql`
- `database/migrations/20261125170300_iadm05_s2_demo_requests.sql`
- `database/migrations/20261125170400_iadm05_s3_erasure_sharing_seed.sql`
- `database/migrations/20261125180000_iadm06_foundation_keys.sql`
- `database/migrations/20261125180100_iadm06_anl_schema.sql`
- `database/migrations/20261125180200_iadm06_catalogue_and_policy_seed.sql`
- `database/migrations/20261126130000_iadm07_foundation_keys.sql`
- `database/migrations/20261126130100_iadm07_sec_schema.sql`
- `database/migrations/20261126130200_iadm07_s1_demo_seed.sql`
- `database/migrations/20261126180000_iadm08_foundation_keys.sql`
- `database/migrations/20261127010000_iadm03_v2_keys_and_schema.sql`
- `database/migrations/20261127140000_iadm07_rls_write_tenant_guard.sql`
- `database/migrations/20261128150000_iadm_rls_write_tenant_guard.sql`
- `database/migrations/20261129180000_cadm01_foundation_keys.sql`
- `database/migrations/20261130120000_iadm02_college_delegation.sql`
- `database/migrations/20261201140000_iadm02_effective_college_view.sql`
- `database/migrations/20261201163000_cadm02_foundation_keys.sql`
- `database/migrations/20261201170000_cadm02_user_profiles_force_rls_REPORT_ONLY.sql`
- `database/migrations/20261202180000_cadm03_foundation_keys_and_schema.sql`
- `database/migrations/20261202190000_cadm03_shared_iam_assign.sql`
- `database/migrations/20261202200000_cadm03_delegation_link.sql`
- `database/migrations/20261202210000_cadm03_plat_execute_lockdown.sql`
- `database/migrations/20261202220000_cadm03_registrar_delegation_grants.sql`
- `database/migrations/20261203180000_cadm04_foundation_keys_and_schema.sql`
- `database/migrations/20261204180000_cadm05_foundation_keys_and_iadm01_campus_read.sql`
- `database/migrations/20261204200000_cadm06_foundation_keys_and_schema.sql`
- `database/migrations/20261205184500_acd_course_program_map_rls_acd03.sql`
- `database/migrations/20261206090000_acd_g_r04_01_cutover_r04_write_retire.sql`
- `database/migrations/20261206090000_snapshot__acd_g_r04_01_r04_grants.sql`
- `database/migrations/20261207120000_hod_dept_only_perm_colleges.sql`
- `database/migrations/20261207130000_perm_colleges_any_timetable_only.sql`
- `database/migrations/20261207180000_cadm08_foundation_keys_and_schema.sql`
- `database/migrations/20261207193000_cadm08_principal_import_grant.sql`
- `database/migrations/V20261011_01__fix_acd01_courses_rls_policies.sql`
- `database/migrations/V20261014_01__enable_rls_on_monthly_partition_children.sql`
- `database/migrations/V20261014_02__provision_test_tenant_staging.sql`
- `database/migrations/V20261014_03__provision_staging_college_admin_identity.sql`
- `database/migrations/V20261020_01__complete_partition_security_hardening.sql`
- `database/migrations/V20261024_01__asymmetric_course_program_map_rls.sql`

Paired rollbacks: **~86** `*rollback*` SQL files under `database/migrations/` on JAVA (VERIFIED count from explore audit). `Scripts_V3.0/generator/` also present on JAVA.

## Ownership

| Schema family | Owners |
| --- | --- |
| core/plat/cfg/iam | Platform / IADM |
| stu/doc | STM |
| acd/lms/obe | ACD/LMS |
| audit/sys/wf | Shared |
| exm/fin/tax/bud/pay/hrm/cam/rpt | Future domains (schema-first) |
| cadm06/cadm08 (+ cadm05 keys) | CADM dated migrations |

## Validation / backup

Live completeness NOT VERIFIED. Backup/RPO **OWNER DECISION REQUIRED**. Production migrations halted (Wave 11).

---

## V2.2 Update — HRMS Wave DEV Migrations, `FORCE RLS`, Triggers & Partitions (`azulbaxszsqxymqmlwfe`)

### 1. Migration & Rollback Ledger (2026-12-08 to 2026-12-10)
| Module | Forward Migration | Paired Rollback | IAM / Schema Snapshot | Summary |
|---|---|---|---|---|
| **HRM-01** | `20261208180000_hrm01_foundation_schema_and_force_rls.sql` | `20261208180000_rollback__hrm01_foundation_schema_and_force_rls.sql` | — | `employee_document_refs`, `employee_idempotency_keys`, `employee_change_requests` (`ck_emp_cr_sod`), 11 employee statuses, `FORCE Row-Level Security (RLS)` on `7 hrm.*` + `7 core.*` tables |
| **HRM-01** | `20261208181000_hrm01_iam_r10_view_own_and_dev_personas.sql` | `20261208181000_rollback__hrm01_iam_r10_view_own_and_dev_personas.sql` | `20261208181000_snapshot__hrm01_iam_and_schema.json` | `FACULTY` `hrm01.view.own` across 127 tenants + `SYNTH-HRM01-R17/R18` DEV personas (`iam.permissions` SHA-256 `c314cd00...6c0d`) |
| **HRM-02** | `20261209100000_hrm02_foundation_schema_and_force_rls.sql` | `20261209100000_rollback__hrm02_foundation_schema_and_force_rls.sql` | — | Altered `6` `hrm.leave_*` tables, added `9` V1.1 tables, `FORCE Row-Level Security (RLS)` on all `15` tables, append-only triggers on `leave_ledger` & `leave_history` |
| **HRM-02** | `20261209101000_hrm02_iam_r10_view_own.sql` | `20261209101000_rollback__hrm02_iam_r10_view_own.sql` | `20261209101000_snapshot__hrm02_iam_and_schema.json` | `FACULTY` `hrm02.view.own` across 127 tenants (`iam.permissions` SHA-256 `03abdee3...4c62`) |
| **HRM-02** | `20261209120000_hrm02_double_credit_guards.sql` | `20261209120000_rollback__hrm02_double_credit_guards.sql` | `20261209120000_snapshot__hrm02_double_credit_guards.json` | `uq_leave_ledger_opening_balance_once` double-credit guard |
| **HRM-03** | `20261209150000_hrm03_foundation_schema_and_force_rls.sql` | `20261209150000_rollback__hrm03_foundation_schema_and_force_rls.sql` | — | Altered `6` attendance tables, added `10` V1.1 tables, `FORCE Row-Level Security (RLS)` on all `16` tables, append-only triggers (`attendance_punches`, `adjustments`, `history`), `sys.ensure_partitions(12)` (`p202610`–`p202712`) |
| **HRM-03** | `20261209151000_hrm03_iam_grants.sql` | `20261209151000_rollback__hrm03_iam_grants.sql` | `20261209151000_snapshot__hrm03_iam_and_schema.json` | `hrm03.view.own` (10 roles), `REGISTRAR` `write.own`, `PRINCIPAL` `hrm03.review` (`iam.permissions` SHA-256 `9ce1af21...e31c`) |
| **HRM-03** | `20261210110000_hrm03_r04_r28_write_own.sql` | `20261210110000_rollback__hrm03_r04_r28_write_own.sql` | `20261210110000_snapshot__hrm03_r04_r28_write_own.json` | `hrm03.write.own` for `College Admin (R04)` & `Auditor (R28)` own record |
| **HRM-04** | `20261210100000_hrm04_foundation_schema_and_force_rls.sql` | `20261210100000_rollback__hrm04_foundation_schema_and_force_rls.sql` | — | `10` `hrm.perf_*` tables (`perf_cycles`, `perf_participants`, `perf_delegations`, `perf_goals`, `perf_appraisals`, `perf_reviews`, `perf_calibration`, `perf_pip`, `perf_snapshots`, `perf_idempotency_keys`), all `FORCE Row-Level Security (RLS)`, explicit `R04` RLS denial (`D-RBAC-M12`), append-only trigger on `perf_snapshots` |
| **HRM-04** | `20261210101000_hrm04_iam_grants.sql` | `20261210101000_rollback__hrm04_iam_grants.sql` | `20261210101000_snapshot__hrm04_iam_and_schema.json` | `hrm04.view.own` (9 employee-linked roles), `REGISTRAR` `view+write.own`, `PRINCIPAL` `hrm04.review`; `College Admin (R04)` remains at `0` grants |
