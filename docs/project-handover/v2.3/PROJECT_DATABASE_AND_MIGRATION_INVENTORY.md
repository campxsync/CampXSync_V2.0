# CampXSync Database & Migration Inventory (V2.3)

- **Inspection date:** `2026-12-14`
- **Target DEV Database:** Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`)
- **Total SQL Files in `database/migrations/`:** `242` (`238` applied/baseline + `4` untracked/drafted)
- **Snapshot JSONs:** `10`

---

## 1. DRAFTED — NOT APPLIED TO DEV (Untracked SQL Files Detected via `git status`)

| Migration File | Size | DEV Execution Status |
|---|---:|---|
| `20261214123000_hrm08_rbac_14_canonical_permissions.rollback.sql` | 1.9 KB | **ROLLBACK (DRAFTED)** |
| `20261214123000_hrm08_rbac_14_canonical_permissions.sql` | 11.9 KB | **DRAFTED - NOT APPLIED TO DEV** |
| `20261214124000_hrm08_foundation_schema_and_force_rls.rollback.sql` | 2.1 KB | **ROLLBACK (DRAFTED)** |
| `20261214124000_hrm08_foundation_schema_and_force_rls.sql` | 56.7 KB | **DRAFTED - NOT APPLIED TO DEV** |

---

## 2. Applied / Baseline Migrations (`database/migrations/*.sql`)

| Migration File | Size | Status |
|---|---:|---|
| `20261027000300_extend_partitions_and_schedule_maintenance.sql` | 3.0 KB | APPLIED / REPO BASELINE |
| `20261101000100_create_stu_admissions_tables.sql` | 19.0 KB | APPLIED / REPO BASELINE |
| `20261101000100_rollback__create_stu_admissions_tables.sql` | 1.7 KB | APPLIED / REPO BASELINE |
| `20261102000100_rollback__stu_admissions_tighten_grants.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261102000100_stu_admissions_tighten_grants.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261105000100_rollback__stm01_student_ownership_rls.sql` | 1.2 KB | APPLIED / REPO BASELINE |
| `20261105000100_stm01_student_ownership_rls.sql` | 7.3 KB | APPLIED / REPO BASELINE |
| `20261105000200_rollback__stm01_applicant_documents_rls.sql` | 1.3 KB | APPLIED / REPO BASELINE |
| `20261105000200_stm01_applicant_documents_rls.sql` | 4.5 KB | APPLIED / REPO BASELINE |
| `20261105000300_rollback__seed_student2_applicant.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261105000300_seed_student2_applicant.sql` | 4.1 KB | APPLIED / REPO BASELINE |
| `20261105000400_provision_apex_sci.sql` | 8.5 KB | APPLIED / REPO BASELINE |
| `20261105000400_rollback__provision_apex_sci.sql` | 1.4 KB | APPLIED / REPO BASELINE |
| `20261107000100_create_stu_enrollment_tables.sql` | 4.3 KB | APPLIED / REPO BASELINE |
| `20261107000100_rollback__create_stu_enrollment_tables.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261107000200_rbac_stu_catalogue_addendum.sql` | 2.8 KB | APPLIED / REPO BASELINE |
| `20261107000200_rollback__rbac_stu_catalogue_addendum.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261107000300_create_stu_enrollment_catalogue_tables.sql` | 5.6 KB | APPLIED / REPO BASELINE |
| `20261107000300_rollback__create_stu_enrollment_catalogue_tables.sql` | 0.7 KB | APPLIED / REPO BASELINE |
| `20261107000400_create_stu_lifecycle_tables.sql` | 5.7 KB | APPLIED / REPO BASELINE |
| `20261107000400_rollback__create_stu_lifecycle_tables.sql` | 0.7 KB | APPLIED / REPO BASELINE |
| `20261107000500_add_lifecycle_request_effective_date.sql` | 0.3 KB | APPLIED / REPO BASELINE |
| `20261107000500_rbac_stu04_catalogue_addendum.sql` | 1.5 KB | APPLIED / REPO BASELINE |
| `20261107000500_rollback__add_lifecycle_request_effective_date.sql` | 0.2 KB | APPLIED / REPO BASELINE |
| `20261107000500_rollback__rbac_stu04_catalogue_addendum.sql` | 0.4 KB | APPLIED / REPO BASELINE |
| `20261107000600_persons_insert_null_photo_pii_write.sql` | 0.9 KB | APPLIED / REPO BASELINE |
| `20261107000600_rollback__persons_insert_null_photo_pii_write.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261112000100_create_doc_stage_requirements.sql` | 4.9 KB | APPLIED / REPO BASELINE |
| `20261112000100_rollback__create_doc_stage_requirements.sql` | 0.8 KB | APPLIED / REPO BASELINE |
| `20261116000100_create_doc_document_expiry_notifications.sql` | 4.2 KB | APPLIED / REPO BASELINE |
| `20261116000200_create_stu_iam_link_and_provisioning.sql` | 5.3 KB | APPLIED / REPO BASELINE |
| `20261117000100_create_stu_student_portal_preferences.sql` | 4.1 KB | APPLIED / REPO BASELINE |
| `20261120000100_rbac_phase1_database_foundation.sql` | 6.4 KB | APPLIED / REPO BASELINE |
| `20261120000100_rollback__rbac_phase1_database_foundation.sql` | 2.6 KB | APPLIED / REPO BASELINE |
| `20261120000200_rbac_phase2_narrow_r04_r03.sql` | 15.1 KB | APPLIED / REPO BASELINE |
| `20261120000200_rollback__rbac_phase2_narrow_r04_r03.sql` | 3.0 KB | APPLIED / REPO BASELINE |
| `20261120000300_rbac_phase3_code_alignment.sql` | 3.8 KB | APPLIED / REPO BASELINE |
| `20261120000300_rollback__rbac_phase3_code_alignment.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261120000400_rbac_phase4_verification_and_patch.sql` | 3.2 KB | APPLIED / REPO BASELINE |
| `20261120000400_rollback__rbac_phase4_verification_and_patch.sql` | 1.9 KB | APPLIED / REPO BASELINE |
| `20261121000100_iadm_assign_institution_admin_auth_uid.sql` | 3.6 KB | APPLIED / REPO BASELINE |
| `20261121000100_rollback__iadm_assign_institution_admin_auth_uid.sql` | 2.4 KB | APPLIED / REPO BASELINE |
| `20261122010000_iadm01_lifecycle_foundation.sql` | 14.8 KB | APPLIED / REPO BASELINE |
| `20261122010000_rollback__iadm01_lifecycle_foundation.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261122010100_iadm01_demo_seed_s1.sql` | 1.5 KB | APPLIED / REPO BASELINE |
| `20261122010100_rollback__iadm01_demo_seed_s1.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261122010200_iadm01_lifecycle_status_enums.sql` | 1.2 KB | APPLIED / REPO BASELINE |
| `20261122010200_rollback__iadm01_lifecycle_status_enums.sql` | 1.0 KB | APPLIED / REPO BASELINE |
| `20261122010300_iadm01_grant_audit_log_event.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261122010300_rollback__iadm01_grant_audit_log_event.sql` | 0.2 KB | APPLIED / REPO BASELINE |
| `20261122010400_iadm01_create_first_admin_profile.sql` | 2.7 KB | APPLIED / REPO BASELINE |
| `20261122010400_rollback__iadm01_create_first_admin_profile.sql` | 0.1 KB | APPLIED / REPO BASELINE |
| `20261122010500_iadm01_institute_user_profile.sql` | 3.4 KB | APPLIED / REPO BASELINE |
| `20261122010500_rollback__iadm01_institute_user_profile.sql` | 1.9 KB | APPLIED / REPO BASELINE |
| `20261122010600_iadm01_college_secdef_helpers.sql` | 5.7 KB | APPLIED / REPO BASELINE |
| `20261122010600_rollback__iadm01_college_secdef_helpers.sql` | 0.2 KB | APPLIED / REPO BASELINE |
| `20261122010700_iadm01_college_read_helpers.sql` | 3.0 KB | APPLIED / REPO BASELINE |
| `20261122010700_rollback__iadm01_college_read_helpers.sql` | 0.1 KB | APPLIED / REPO BASELINE |
| `20261122010800_iadm01_assign_college_admin.sql` | 2.6 KB | APPLIED / REPO BASELINE |
| `20261122010800_rollback__iadm01_assign_college_admin.sql` | 0.1 KB | APPLIED / REPO BASELINE |
| `20261122010900_iadm01_auth_user_by_email.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261122010900_rollback__iadm01_auth_user_by_email.sql` | 0.1 KB | APPLIED / REPO BASELINE |
| `20261122011000_iadm01_profile_other_tenant.sql` | 2.6 KB | APPLIED / REPO BASELINE |
| `20261122011000_rollback__iadm01_profile_other_tenant.sql` | 2.3 KB | APPLIED / REPO BASELINE |
| `20261123010000_iadm02_foundation.sql` | 11.3 KB | APPLIED / REPO BASELINE |
| `20261123010000_rollback__iadm02_foundation.sql` | 1.6 KB | APPLIED / REPO BASELINE |
| `20261123010100_iadm02_demo_seed.sql` | 5.5 KB | APPLIED / REPO BASELINE |
| `20261123010100_rollback__iadm02_demo_seed.sql` | 0.8 KB | APPLIED / REPO BASELINE |
| `20261123010200_iadm02_consumer_scope_iam.sql` | 2.0 KB | APPLIED / REPO BASELINE |
| `20261123010200_rollback__iadm02_consumer_scope_iam.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261123010300_iadm02_cutover_force_policies.sql` | 0.3 KB | APPLIED / REPO BASELINE |
| `20261123010300_rollback__iadm02_cutover_force_policies.sql` | 0.1 KB | APPLIED / REPO BASELINE |
| `20261124100000_iadm03_foundation.sql` | 7.6 KB | APPLIED / REPO BASELINE |
| `20261124100000_rollback__iadm03_foundation.sql` | 2.2 KB | APPLIED / REPO BASELINE |
| `20261124100100_iadm03_demo_seed.sql` | 1.7 KB | APPLIED / REPO BASELINE |
| `20261124100100_rollback__iadm03_demo_seed.sql` | 0.2 KB | APPLIED / REPO BASELINE |
| `20261124120000_iadm03_access_requests.sql` | 3.0 KB | APPLIED / REPO BASELINE |
| `20261124120000_rollback__iadm03_access_requests.sql` | 0.4 KB | APPLIED / REPO BASELINE |
| `20261124130000_iadm03_catalog_change_requests.sql` | 3.0 KB | APPLIED / REPO BASELINE |
| `20261124130000_rollback__iadm03_catalog_change_requests.sql` | 0.4 KB | APPLIED / REPO BASELINE |
| `20261124140000_iadm03_access_review_rls.sql` | 4.0 KB | APPLIED / REPO BASELINE |
| `20261124140000_rollback__iadm03_access_review_rls.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261125100000_iadm03_audit_evidence_read.sql` | 1.6 KB | APPLIED / REPO BASELINE |
| `20261125100000_rollback__iadm03_audit_evidence_read.sql` | 0.1 KB | APPLIED / REPO BASELINE |
| `20261125110000_iadm04_foundation_keys.sql` | 4.6 KB | APPLIED / REPO BASELINE |
| `20261125110000_rollback__iadm04_foundation_keys.sql` | 0.4 KB | APPLIED / REPO BASELINE |
| `20261125120000_iadm04_plat_evolve.sql` | 5.3 KB | APPLIED / REPO BASELINE |
| `20261125120000_rollback__iadm04_plat_evolve.sql` | 1.8 KB | APPLIED / REPO BASELINE |
| `20261125121000_iadm04_demo_seed.sql` | 13.5 KB | APPLIED / REPO BASELINE |
| `20261125121000_rollback__iadm04_demo_seed.sql` | 1.2 KB | APPLIED / REPO BASELINE |
| `20261125122000_iadm04_billing_rls.sql` | 6.1 KB | APPLIED / REPO BASELINE |
| `20261125122000_rollback__iadm04_billing_rls.sql` | 2.1 KB | APPLIED / REPO BASELINE |
| `20261125130000_iadm04_s2_finance.sql` | 11.5 KB | APPLIED / REPO BASELINE |
| `20261125130000_rollback__iadm04_s2_finance.sql` | 1.5 KB | APPLIED / REPO BASELINE |
| `20261125140000_iadm04_s3_online_payments.sql` | 8.7 KB | APPLIED / REPO BASELINE |
| `20261125140000_rollback__iadm04_s3_online_payments.sql` | 0.3 KB | APPLIED / REPO BASELINE |
| `20261125150000_iadm04_s4_lifecycle_usage.sql` | 6.5 KB | APPLIED / REPO BASELINE |
| `20261125150000_rollback__iadm04_s4_lifecycle_usage.sql` | 0.2 KB | APPLIED / REPO BASELINE |
| `20261125160000_iadm04_s5_force_rls_notices.sql` | 3.2 KB | APPLIED / REPO BASELINE |
| `20261125160000_rollback__iadm04_s5_force_rls_notices.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261125161000_iadm04_s5_r03_demo_persona.sql` | 4.6 KB | APPLIED / REPO BASELINE |
| `20261125161000_rollback__iadm04_s5_r03_demo_persona.sql` | 1.0 KB | APPLIED / REPO BASELINE |
| `20261125170000_iadm05_foundation_keys.sql` | 5.6 KB | APPLIED / REPO BASELINE |
| `20261125170000_rollback__iadm05_foundation_keys.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261125170100_iadm05_gov_schema.sql` | 12.3 KB | APPLIED / REPO BASELINE |
| `20261125170100_rollback__iadm05_gov_schema.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261125170200_iadm05_s1_demo_seed.sql` | 5.5 KB | APPLIED / REPO BASELINE |
| `20261125170200_rollback__iadm05_s1_demo_seed.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261125170300_iadm05_s2_demo_requests.sql` | 3.6 KB | APPLIED / REPO BASELINE |
| `20261125170300_rollback__iadm05_s2_demo_requests.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261125170400_iadm05_s3_erasure_sharing_seed.sql` | 5.6 KB | APPLIED / REPO BASELINE |
| `20261125170400_rollback__iadm05_s3_erasure_sharing_seed.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261125180000_iadm06_foundation_keys.sql` | 3.1 KB | APPLIED / REPO BASELINE |
| `20261125180000_rollback__iadm06_foundation_keys.sql` | 0.4 KB | APPLIED / REPO BASELINE |
| `20261125180100_iadm06_anl_schema.sql` | 5.3 KB | APPLIED / REPO BASELINE |
| `20261125180100_rollback__iadm06_anl_schema.sql` | 0.3 KB | APPLIED / REPO BASELINE |
| `20261125180200_iadm06_catalogue_and_policy_seed.sql` | 5.6 KB | APPLIED / REPO BASELINE |
| `20261125180200_rollback__iadm06_catalogue_and_policy_seed.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261126130000_iadm07_foundation_keys.sql` | 3.8 KB | APPLIED / REPO BASELINE |
| `20261126130000_rollback__iadm07_foundation_keys.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261126130100_iadm07_sec_schema.sql` | 18.4 KB | APPLIED / REPO BASELINE |
| `20261126130100_rollback__iadm07_sec_schema.sql` | 0.2 KB | APPLIED / REPO BASELINE |
| `20261126130200_iadm07_s1_demo_seed.sql` | 7.0 KB | APPLIED / REPO BASELINE |
| `20261126130200_rollback__iadm07_s1_demo_seed.sql` | 0.9 KB | APPLIED / REPO BASELINE |
| `20261126180000_iadm08_foundation_keys.sql` | 2.7 KB | APPLIED / REPO BASELINE |
| `20261126180000_rollback__iadm08_foundation_keys.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261127010000_iadm03_v2_keys_and_schema.sql` | 11.5 KB | APPLIED / REPO BASELINE |
| `20261127010000_rollback__iadm03_v2_keys_and_schema.sql` | 0.4 KB | APPLIED / REPO BASELINE |
| `20261127140000_iadm07_rls_write_tenant_guard.sql` | 5.1 KB | APPLIED / REPO BASELINE |
| `20261127140000_rollback__iadm07_rls_write_tenant_guard.sql` | 3.9 KB | APPLIED / REPO BASELINE |
| `20261128150000_iadm_rls_write_tenant_guard.sql` | 8.4 KB | APPLIED / REPO BASELINE |
| `20261128150000_rollback__iadm_rls_write_tenant_guard.sql` | 5.8 KB | APPLIED / REPO BASELINE |
| `20261129180000_cadm01_foundation_keys.sql` | 3.0 KB | APPLIED / REPO BASELINE |
| `20261129180000_rollback__cadm01_foundation_keys.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261130120000_iadm02_college_delegation.sql` | 11.8 KB | APPLIED / REPO BASELINE |
| `20261130120000_rollback__iadm02_college_delegation.sql` | 1.5 KB | APPLIED / REPO BASELINE |
| `20261201140000_iadm02_effective_college_view.sql` | 2.2 KB | APPLIED / REPO BASELINE |
| `20261201140000_rollback__iadm02_effective_college_view.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261201163000_cadm02_foundation_keys.sql` | 4.3 KB | APPLIED / REPO BASELINE |
| `20261201163000_rollback__cadm02_foundation_keys.sql` | 1.2 KB | APPLIED / REPO BASELINE |
| `20261201170000_cadm02_user_profiles_force_rls_REPORT_ONLY.sql` | 0.9 KB | APPLIED / REPO BASELINE |
| `20261202180000_cadm03_foundation_keys_and_schema.sql` | 9.6 KB | APPLIED / REPO BASELINE |
| `20261202180000_rollback__cadm03_foundation_keys_and_schema.sql` | 1.2 KB | APPLIED / REPO BASELINE |
| `20261202190000_cadm03_shared_iam_assign.sql` | 10.3 KB | APPLIED / REPO BASELINE |
| `20261202190000_rollback__cadm03_shared_iam_assign.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261202200000_cadm03_delegation_link.sql` | 0.4 KB | APPLIED / REPO BASELINE |
| `20261202200000_rollback__cadm03_delegation_link.sql` | 0.1 KB | APPLIED / REPO BASELINE |
| `20261202210000_cadm03_plat_execute_lockdown.sql` | 0.9 KB | APPLIED / REPO BASELINE |
| `20261202210000_rollback__cadm03_plat_execute_lockdown.sql` | 0.4 KB | APPLIED / REPO BASELINE |
| `20261202220000_cadm03_registrar_delegation_grants.sql` | 1.0 KB | APPLIED / REPO BASELINE |
| `20261203180000_cadm04_foundation_keys_and_schema.sql` | 10.4 KB | APPLIED / REPO BASELINE |
| `20261203180000_rollback__cadm04_foundation_keys_and_schema.sql` | 0.9 KB | APPLIED / REPO BASELINE |
| `20261204180000_cadm05_foundation_keys_and_iadm01_campus_read.sql` | 6.4 KB | APPLIED / REPO BASELINE |
| `20261204180000_rollback__cadm05_foundation_keys_and_iadm01_campus_read.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261204200000_cadm06_foundation_keys_and_schema.sql` | 7.0 KB | APPLIED / REPO BASELINE |
| `20261204200000_rollback__cadm06_foundation_keys_and_schema.sql` | 0.7 KB | APPLIED / REPO BASELINE |
| `20261205184500_acd_course_program_map_rls_acd03.sql` | 3.4 KB | APPLIED / REPO BASELINE |
| `20261205184500_rollback__acd_course_program_map_rls_acd03.sql` | 2.3 KB | APPLIED / REPO BASELINE |
| `20261206090000_acd_g_r04_01_cutover_r04_write_retire.sql` | 1.1 KB | APPLIED / REPO BASELINE |
| `20261206090000_rollback__acd_g_r04_01_cutover_r04_write_retire.sql` | 1.0 KB | APPLIED / REPO BASELINE |
| `20261206090000_snapshot__acd_g_r04_01_r04_grants.sql` | 2.2 KB | APPLIED / REPO BASELINE |
| `20261207120000_cadm07_foundation_keys.sql` | 3.4 KB | APPLIED / REPO BASELINE |
| `20261207120000_hod_dept_only_perm_colleges.sql` | 2.0 KB | APPLIED / REPO BASELINE |
| `20261207120000_rollback__cadm07_foundation_keys.sql` | 0.4 KB | APPLIED / REPO BASELINE |
| `20261207120000_rollback__hod_dept_only_perm_colleges.sql` | 0.9 KB | APPLIED / REPO BASELINE |
| `20261207130000_perm_colleges_any_timetable_only.sql` | 3.0 KB | APPLIED / REPO BASELINE |
| `20261207130000_rollback__perm_colleges_any_timetable_only.sql` | 1.3 KB | APPLIED / REPO BASELINE |
| `20261207180000_cadm07_held_foundations.sql` | 19.9 KB | APPLIED / REPO BASELINE |
| `20261207180000_cadm08_foundation_keys_and_schema.sql` | 5.2 KB | APPLIED / REPO BASELINE |
| `20261207180000_rollback__cadm07_held_foundations.sql` | 1.6 KB | APPLIED / REPO BASELINE |
| `20261207180000_rollback__cadm08_foundation_keys_and_schema.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261207190000_cadm07_published_control_applicability_seed.sql` | 3.3 KB | APPLIED / REPO BASELINE |
| `20261207193000_cadm08_principal_import_grant.sql` | 1.2 KB | APPLIED / REPO BASELINE |
| `20261207193000_rollback__cadm08_principal_import_grant.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261208100000_cadm09_foundation_schema_and_forced_rls.sql` | 11.5 KB | APPLIED / REPO BASELINE |
| `20261208100000_rollback__cadm09_foundation_schema_and_forced_rls.sql` | 2.0 KB | APPLIED / REPO BASELINE |
| `20261208110000_cadm09_remove_faculty_write_own.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261208110000_rollback__cadm09_remove_faculty_write_own.sql` | 0.7 KB | APPLIED / REPO BASELINE |
| `20261208120000_cadm09_drop_attendance_timetable_rls_policy.sql` | 0.4 KB | APPLIED / REPO BASELINE |
| `20261208120000_rollback__cadm09_drop_attendance_timetable_rls_policy.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261208180000_hrm01_foundation_schema_and_force_rls.sql` | 9.5 KB | APPLIED / REPO BASELINE |
| `20261208180000_rollback__hrm01_foundation_schema_and_force_rls.sql` | 1.1 KB | APPLIED / REPO BASELINE |
| `20261208181000_hrm01_iam_r10_view_own_and_dev_personas.sql` | 4.3 KB | APPLIED / REPO BASELINE |
| `20261208181000_rollback__hrm01_iam_r10_view_own_and_dev_personas.sql` | 0.9 KB | APPLIED / REPO BASELINE |
| `20261209100000_hrm02_foundation_schema_and_force_rls.sql` | 23.4 KB | APPLIED / REPO BASELINE |
| `20261209100000_rollback__hrm02_foundation_schema_and_force_rls.sql` | 1.3 KB | APPLIED / REPO BASELINE |
| `20261209101000_hrm02_iam_r10_view_own.sql` | 0.6 KB | APPLIED / REPO BASELINE |
| `20261209101000_rollback__hrm02_iam_r10_view_own.sql` | 0.4 KB | APPLIED / REPO BASELINE |
| `20261209120000_hrm02_double_credit_guards.sql` | 0.3 KB | APPLIED / REPO BASELINE |
| `20261209120000_rollback__hrm02_double_credit_guards.sql` | 0.2 KB | APPLIED / REPO BASELINE |
| `20261209150000_hrm03_foundation_schema_and_force_rls.sql` | 29.0 KB | APPLIED / REPO BASELINE |
| `20261209150000_rollback__hrm03_foundation_schema_and_force_rls.sql` | 1.5 KB | APPLIED / REPO BASELINE |
| `20261209151000_hrm03_iam_grants.sql` | 1.7 KB | APPLIED / REPO BASELINE |
| `20261209151000_rollback__hrm03_iam_grants.sql` | 0.9 KB | APPLIED / REPO BASELINE |
| `20261210100000_hrm04_foundation_schema_and_force_rls.sql` | 25.9 KB | APPLIED / REPO BASELINE |
| `20261210100000_rollback__hrm04_foundation_schema_and_force_rls.sql` | 0.7 KB | APPLIED / REPO BASELINE |
| `20261210101000_hrm04_iam_grants.sql` | 1.7 KB | APPLIED / REPO BASELINE |
| `20261210101000_rollback__hrm04_iam_grants.sql` | 0.9 KB | APPLIED / REPO BASELINE |
| `20261210110000_hrm03_r04_r28_write_own.sql` | 0.8 KB | APPLIED / REPO BASELINE |
| `20261210110000_rollback__hrm03_r04_r28_write_own.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261211100000_hrm05_foundation_schema_and_force_rls.rollback.sql` | 0.9 KB | ROLLBACK SCRIPT |
| `20261211100000_hrm05_foundation_schema_and_force_rls.sql` | 41.7 KB | APPLIED / REPO BASELINE |
| `20261211101000_hrm05_iam_grants.rollback.sql` | 1.5 KB | ROLLBACK SCRIPT |
| `20261211101000_hrm05_iam_grants.sql` | 6.6 KB | APPLIED / REPO BASELINE |
| `20261211180000_hrm05_correction_pass_schema.rollback.sql` | 0.6 KB | ROLLBACK SCRIPT |
| `20261211180000_hrm05_correction_pass_schema.sql` | 2.1 KB | APPLIED / REPO BASELINE |
| `20261211181000_hrm05_correction_pass_iam.rollback.sql` | 0.3 KB | ROLLBACK SCRIPT |
| `20261211181000_hrm05_correction_pass_iam.sql` | 1.3 KB | APPLIED / REPO BASELINE |
| `20261212100000_hrm06_foundation_schema_and_force_rls.rollback.sql` | 1.0 KB | ROLLBACK SCRIPT |
| `20261212100000_hrm06_foundation_schema_and_force_rls.sql` | 41.9 KB | APPLIED / REPO BASELINE |
| `20261212101000_hrm06_iam_permissions_v1_1.rollback.sql` | 1.7 KB | ROLLBACK SCRIPT |
| `20261212101000_hrm06_iam_permissions_v1_1.sql` | 7.7 KB | APPLIED / REPO BASELINE |
| `20261212102000_hrm06_rls_break_mutual_recursion.rollback.sql` | 0.3 KB | ROLLBACK SCRIPT |
| `20261212102000_hrm06_rls_break_mutual_recursion.sql` | 2.2 KB | APPLIED / REPO BASELINE |
| `20261212110000_hrm06_rls_candidate_offer_accept.sql` | 3.4 KB | APPLIED / REPO BASELINE |
| `20261212110000_hrm06_rls_candidate_offer_accept_rollback.sql` | 0.5 KB | APPLIED / REPO BASELINE |
| `20261212113000_hrm06_ratify_r40_remove_r30_candidate_alias.sql` | 3.3 KB | APPLIED / REPO BASELINE |
| `20261212113000_hrm06_ratify_r40_remove_r30_candidate_alias_rollback.sql` | 2.8 KB | APPLIED / REPO BASELINE |
| `20261213113000_hrm07_rbac_amendment_r41_it_manager_and_permissions.rollback.sql` | 4.4 KB | ROLLBACK SCRIPT |
| `20261213113000_hrm07_rbac_amendment_r41_it_manager_and_permissions.sql` | 20.7 KB | APPLIED / REPO BASELINE |
| `20261213180000_hrm07_foundation_schema_and_force_rls.rollback.sql` | 1.8 KB | ROLLBACK SCRIPT |
| `20261213180000_hrm07_foundation_schema_and_force_rls.sql` | 62.8 KB | APPLIED / REPO BASELINE |
| `V20261011_01__fix_acd01_courses_rls_policies.sql` | 8.7 KB | APPLIED / REPO BASELINE |
| `V20261011_01_rollback__revert_acd01_courses_rls_policies.sql` | 11.3 KB | APPLIED / REPO BASELINE |
| `V20261014_01__enable_rls_on_monthly_partition_children.sql` | 2.6 KB | APPLIED / REPO BASELINE |
| `V20261014_01_rollback__safe_revert_partition_rls.sql` | 3.0 KB | APPLIED / REPO BASELINE |
| `V20261014_02__provision_test_tenant_staging.sql` | 4.6 KB | APPLIED / REPO BASELINE |
| `V20261014_02_rollback__revert_test_tenant_staging.sql` | 2.7 KB | APPLIED / REPO BASELINE |
| `V20261014_03__provision_staging_college_admin_identity.sql` | 4.7 KB | APPLIED / REPO BASELINE |
| `V20261014_03_rollback__revert_staging_college_admin_identity.sql` | 0.9 KB | APPLIED / REPO BASELINE |
| `V20261020_01__complete_partition_security_hardening.sql` | 4.8 KB | APPLIED / REPO BASELINE |
| `V20261020_01_rollback__revert_partition_security_hardening.sql` | 3.6 KB | APPLIED / REPO BASELINE |
| `V20261024_01__asymmetric_course_program_map_rls.sql` | 4.6 KB | APPLIED / REPO BASELINE |
| `V20261024_01_rollback__revert_asymmetric_course_program_map_rls.sql` | 3.6 KB | APPLIED / REPO BASELINE |
| `verify_phase1_rbac.sql` | 4.7 KB | APPLIED / REPO BASELINE |
| `verify_phase2_rbac.sql` | 6.0 KB | APPLIED / REPO BASELINE |
| `verify_phase3_rbac.sql` | 1.1 KB | APPLIED / REPO BASELINE |
| `verify_phase4_rbac.sql` | 2.9 KB | APPLIED / REPO BASELINE |

---

## 3. Schema & IAM Snapshot JSONs (`database/migrations/*.json`)

- `database/migrations/20261208181000_snapshot__hrm01_iam_and_schema.json`
- `database/migrations/20261209101000_snapshot__hrm02_iam_and_schema.json`
- `database/migrations/20261209120000_snapshot__hrm02_double_credit_guards.json`
- `database/migrations/20261209151000_snapshot__hrm03_iam_and_schema.json`
- `database/migrations/20261210101000_snapshot__hrm04_iam_and_schema.json`
- `database/migrations/20261210110000_snapshot__hrm03_r04_r28_write_own.json`
- `database/migrations/20261211101000_snapshot__hrm05_iam_and_schema.json`
- `database/migrations/20261211181000_snapshot__hrm05_iam_and_schema.json`
- `database/migrations/20261212101000_snapshot__hrm06_iam_and_schema.json`
- `database/migrations/20261213113000_snapshot__hrm07_rbac_amendment.json`
