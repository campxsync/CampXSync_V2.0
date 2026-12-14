# CampXSync Project Documentation Index (V2.3)

- **Inspection date:** `2026-12-14`
- **Active Handover Package:** `docs/project-handover/v2.3/` (12 files)
- **Archived Handover Packs:** `docs/project-handover/v2/`, `docs/project-handover/v2.1/`, `docs/project-handover/v2.2/`
- **Generator CLI:** `python scripts/docs/generate_handover_pack.py --version <vX.Y> --update-root`
- **Human Wave Notes:** `docs/project-handover/HANDOVER_NOTES.md`

---

## 1. Handover Pack V2.3 Files (`docs/project-handover/v2.3/`)

| # | Document | Purpose |
|---:|---|---|
| 1 | [CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md](./CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md) | Operator manual, port map, stack commands, domain summary & resume steps |
| 2 | [CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_V2.3.md](./CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_V2.3.md) | Master V2.3 handover snapshot, live metrics & resume block |
| 3 | [PROJECT_BRANCH_RECONCILIATION.md](./PROJECT_BRANCH_RECONCILIATION.md) | Live git branches, commits since `2026-12-07`, and working tree |
| 4 | [PROJECT_CROSS_REPORT_DISCREPANCY_REGISTER.md](./PROJECT_CROSS_REPORT_DISCREPANCY_REGISTER.md) | Reconciliation posture & open discrepancies |
| 5 | [PROJECT_DATABASE_AND_MIGRATION_INVENTORY.md](./PROJECT_DATABASE_AND_MIGRATION_INVENTORY.md) | Live `database/migrations/` inventory (applied vs. drafted/unapplied) |
| 6 | [PROJECT_DEMO_AND_OPERATIONAL_READINESS.md](./PROJECT_DEMO_AND_OPERATIONAL_READINESS.md) | Dynamically discovered restart proofs, Playwright results, Step-0 & Stitch references |
| 7 | [PROJECT_DOCUMENTATION_INDEX.md](./PROJECT_DOCUMENTATION_INDEX.md) | This index |
| 8 | [PROJECT_MODULE_IMPLEMENTATION_REGISTER.md](./PROJECT_MODULE_IMPLEMENTATION_REGISTER.md) | All 52 rows reconciled from `docs/MODULE_STATUS_REGISTRY.csv` + pre-registry modules |
| 9 | [PROJECT_PENDING_WORK_AND_DEPENDENCY_REGISTER.md](./PROJECT_PENDING_WORK_AND_DEPENDENCY_REGISTER.md) | All 192 rows from `PENDING_AND_BLOCKED_USER_STORIES.csv` grouped by domain + external dependencies |
| 10 | [PROJECT_SCREEN_AND_ROUTE_INVENTORY.md](./PROJECT_SCREEN_AND_ROUTE_INVENTORY.md) | Live `frontend/src/app/` pages (157), BFF routes (204), allowlists (14) |
| 11 | [PROJECT_SECURITY_AND_RBAC_AUDIT.md](./PROJECT_SECURITY_AND_RBAC_AUDIT.md) | Dynamically parsed `FORCE RLS` table inventory (185 tables), Gateway limiters & RBAC posture |
| 12 | [PROJECT_SERVICE_AND_API_INVENTORY.md](./PROJECT_SERVICE_AND_API_INVENTORY.md) | Live `services/` (47 dirs), `GatewayConfig.java` (97 routes) & `GatewayRateLimiter.java` |

---

## 2. Reports in `docs/reports/` (88 Markdown Reports)
- `docs/reports/ACD01_BULK_IMPORT_CONTRACT_REPORT.md`
- `docs/reports/ACD01_BULK_IMPORT_DEFAULTS.md`
- `docs/reports/ACD_BUILD_PLAN.md`
- `docs/reports/ACD_G_CRS_01_COURSE_RLS_DEV_VERIFICATION.md`
- `docs/reports/ACD_G_CRS_02_COURSE_RLS_CORRECTIVE_MIGRATION_IMPLEMENTATION.md`
- `docs/reports/ACD_G_R04_01_IMPLEMENTATION_EVIDENCE_REPORT.md`
- `docs/reports/ACD_POST_STEP0_IMPLEMENTATION_TRAIL_REPORT.md`
- `docs/reports/ACD_RBAC_CROSSWALK_VERIFICATION.md`
- `docs/reports/ACD_RBAC_IMPLEMENTATION_GATES.md`
- `docs/reports/ACD_RECONCILIATION_REPORT.md`
- `docs/reports/ACD_WAVE_A_IMPLEMENTATION_CLOSURE_REPORT.md`
- `docs/reports/ACD_WAVE_B_IMPLEMENTATION_CLOSURE_REPORT.md`
- `docs/reports/ACD_WAVE_C_IMPLEMENTATION_CLOSURE_REPORT.md`
- `docs/reports/ACD_WAVE_D_G_RAM_01_CAPACITY.md`
- `docs/reports/ACD_WAVE_D_IMPLEMENTATION_CLOSURE_REPORT.md`
- `docs/reports/ACD_WAVE_E_G_R04_02_CADM09_BYPASS.md`
- `docs/reports/ACD_WAVE_E_IMPLEMENTATION_CLOSURE_REPORT.md`
- `docs/reports/ACD_WAVE_E_R04_WRITE_INVENTORY.md`
- `docs/reports/AUTONOMOUS_DECISIONS_LOG.md`
- `docs/reports/CADM08_BUILD_DEFAULTS.md`
- `docs/reports/CADM08_BUILD_REPORT.md`
- `docs/reports/CADM08_COURSE_IMPORT_ADAPTER_REPORT.md`
- `docs/reports/CADM08_IMPORT_CONTRACT_CANDIDATES_REPORT.md`
- `docs/reports/CADM08_OWNER_DECISIONS_2026-12-07.md`
- `docs/reports/CADM08_STEP0_REPORT.md`
- `docs/reports/CADM09_ATTENDANCE_API_MIGRATION_REPORT.md`
- `docs/reports/CADM09_BUILD_DEFAULTS.md`
- `docs/reports/CADM09_BUILD_REPORT.md`
- `docs/reports/CADM09_FACULTY_VIEW_REPORT.md`
- `docs/reports/CADM09_RECONCILIATION_REPORT.md`
- `docs/reports/CADM09_SCHEMA_RLS_PROPOSAL.md`
- `docs/reports/CADM09_STEP0_REPORT.md`
- `docs/reports/COMPLETION_REPORT.md`
- `docs/reports/CURSOR_WORK_AUDIT_REPORT_2026-11-09.md`
- `docs/reports/DEMO_PERSONAS_PROOF.md`
- `docs/reports/F2_CORRECTIVE_PASS_REPORT.md`
- `docs/reports/F2_FINAL_EVIDENCE_FOR_COMMIT.md`
- `docs/reports/F2_HOD_DEPARTMENT_TIMETABLE_AUTHORIZATION_REPORT.md`
- `docs/reports/F2_RBAC_CROSSWALK_RECONCILIATION.md`
- `docs/reports/FIXPASS_BATCH_TIMETABLE_STARTUP_PROOF.md`
- `docs/reports/FOLLOWUP_PREFERENCES_BATCH_DIAGNOSIS_2026-11-17.md`
- `docs/reports/GATEWAY_RATE_LIMITER_DEFAULTS.md`
- `docs/reports/GATEWAY_RATE_LIMITER_REPORT.md`
- `docs/reports/HOD_DEPARTMENT_SCOPE_WIRING_REPORT.md`
- `docs/reports/HRM01_BUILD_DEFAULTS.md`
- `docs/reports/HRM01_BUILD_REPORT.md`
- `docs/reports/HRM01_SCHEMA_RLS_PROPOSAL.md`
- `docs/reports/HRM01_STEP0_REPORT.md`
- `docs/reports/HRM02_BUILD_DEFAULTS.md`
- `docs/reports/HRM02_BUILD_REPORT.md`
- `docs/reports/HRM02_SCHEMA_RLS_PROPOSAL.md`
- `docs/reports/HRM02_STEP0_REPORT.md`
- `docs/reports/HRM03_BUILD_DEFAULTS.md`
- `docs/reports/HRM03_BUILD_REPORT.md`
- `docs/reports/HRM03_SCHEMA_RLS_PROPOSAL.md`
- `docs/reports/HRM03_STEP0_REPORT.md`
- `docs/reports/HRM04_BUILD_DEFAULTS.md`
- `docs/reports/HRM04_BUILD_REPORT.md`
- `docs/reports/HRM04_SCHEMA_RLS_PROPOSAL.md`
- `docs/reports/HRM04_STEP0_REPORT.md`
- `docs/reports/HRM05_BUILD_DEFAULTS.md`
- `docs/reports/HRM05_BUILD_REPORT.md`
- `docs/reports/HRM05_SCHEMA_RLS_PROPOSAL.md`
- `docs/reports/HRM05_STEP0_REPORT.md`
- `docs/reports/HRM06_BUILD_DEFAULTS.md`
- `docs/reports/HRM06_BUILD_REPORT.md`
- `docs/reports/HRM06_SCHEMA_RLS_PROPOSAL.md`
- `docs/reports/HRM06_STEP0_REPORT.md`
- `docs/reports/ID_GLOSSARY.md`
- `docs/reports/OWNER_DECISIONS_NEEDED.md`
- `docs/reports/PENDING_RECONCILIATION_REPORT.md`
- `docs/reports/PERSONAS_TO_SEED.md`
- `docs/reports/STM07_BATCH4_OWNER_DECISIONS_2026-11-17.md`
- `docs/reports/STM07_EN005_INTEGRATION_MATRIX.md`
- `docs/reports/STM07_GO_LIVE_READINESS.md`
- `docs/reports/STM07_PLAIN_LANGUAGE_STATUS.md`
- `docs/reports/STM07_REGISTRAR_PILOT_APP_METADATA_BEFORE_AFTER_2026-11-17.md`
- `docs/reports/STM07_REGISTRAR_ROLE_ASSIGNMENT_BEFORE_AFTER_2026-11-17.md`
- `docs/reports/STM10_BUILDABLE_NOW.md`
- `docs/reports/STM10_EN003_IAM_GATEWAY_TENANT_EVIDENCE.md`
- `docs/reports/STM_CROSS_EN_001_SCHEMA_AUDIT.md`
- `docs/reports/STM_CROSS_EN_002_SERVICE_OWNERSHIP.md`
- `docs/reports/STM_CROSS_EN_010_STM03_06_COVERAGE.md`
- `docs/reports/TENANT_ADMIN_WILDCARD_AUDIT.md`
- `docs/reports/TRACEABILITY_VERIFICATION.md`
- `docs/reports/UI_INDEPENDENCE_AUDIT_REPORT.md`
- `docs/reports/WAVE1E_ACD01_STARTUP_PROOF.md`
- `docs/reports/WAVE_COMPLETION_REPORT_TEMPLATE.md`

---

## 3. User Story CSV Backlogs (`docs/user-stories/` — 42 Files)

| File | Story Rows |
|---|---:|
| `docs/user-stories/ACD-01_Course_Management_User_Stories.csv` | 83 |
| `docs/user-stories/ACD-02_Curriculum_Management_User_Stories.csv` | 82 |
| `docs/user-stories/ACD-03_Subject_Management_User_Stories.csv` | 80 |
| `docs/user-stories/ACD-04_Batch_Management_User_Stories.csv` | 76 |
| `docs/user-stories/ACD-05_Timetable_Management_User_Stories.csv` | 79 |
| `docs/user-stories/ACD-06_Attendance_Management_User_Stories.csv` | 97 |
| `docs/user-stories/ACD-07_Authoritative_User_Stories.csv` | 64 |
| `docs/user-stories/ACD-07_academic_calendar_user_stories.csv` | 64 |
| `docs/user-stories/ACD-08_learning_resources_user_stories.csv` | 65 |
| `docs/user-stories/ACD-08_learning_resources_user_stories_REFINED.csv` | 65 |
| `docs/user-stories/ACD-09_assessment_mapping_user_stories.csv` | 70 |
| `docs/user-stories/ACD-10_Reporting_Analytics_User_Stories.csv` | 60 |
| `docs/user-stories/ADM-01_institute_admin_user_stories.csv` | 42 |
| `docs/user-stories/ADM-02_college_admin_user_stories.csv` | 40 |
| `docs/user-stories/CADM-04_Student_Faculty_Directory_User_Stories.csv` | 53 |
| `docs/user-stories/CADM-05_Campus_Resources_User_Stories.csv` | 36 |
| `docs/user-stories/CADM-06_User_Stories.csv` | 45 |
| `docs/user-stories/CADM-07_User_Stories.csv` | 41 |
| `docs/user-stories/CADM08_USER_STORIES.csv` | 63 |
| `docs/user-stories/CADM09_USER_STORIES.csv` | 73 |
| `docs/user-stories/CampXSync_CADM-01_User_Stories.csv` | 35 |
| `docs/user-stories/CampXSync_CADM-02_User_Stories.csv` | 42 |
| `docs/user-stories/CampXSync_CADM-03_User_Stories.csv` | 42 |
| `docs/user-stories/CampXSync_IADM-02_College_Delegation_Addendum_Stories.csv` | 16 |
| `docs/user-stories/CampXSync_IADM-02_User_Stories.csv` | 32 |
| `docs/user-stories/CampXSync_IADM-03_User_Stories.csv` | 40 |
| `docs/user-stories/CampXSync_STM-03_to_STM-10_Implementation_Backlog_RBAC_Validated.csv` | 220 |
| `docs/user-stories/HRM01_USER_STORIES.csv` | 65 |
| `docs/user-stories/HRM02_USER_STORIES.csv` | 78 |
| `docs/user-stories/HRM03_USER_STORIES_V1_1_FINAL.csv` | 81 |
| `docs/user-stories/HRM04_USER_STORIES_V1_1_FINAL.csv` | 68 |
| `docs/user-stories/HRM05_USER_STORIES_V1_1_FINAL.csv` | 64 |
| `docs/user-stories/HRM06_USER_STORIES_V1_1_FINAL.csv` | 45 |
| `docs/user-stories/HRM07_USER_STORIES_V1_1_1_FINAL.csv` | 47 |
| `docs/user-stories/HRM08_USER_STORIES_V1_1_1.csv` | 53 |
| `docs/user-stories/IADM-01_User_Stories.csv` | 32 |
| `docs/user-stories/IADM-03-user-stories.csv` | 25 |
| `docs/user-stories/IADM-04_User_Stories.csv` | 40 |
| `docs/user-stories/IADM-05-user-stories.csv` | 32 |
| `docs/user-stories/IADM-06-user-stories.csv` | 28 |
| `docs/user-stories/IADM-07-user-stories.csv` | 32 |
| `docs/user-stories/IADM-08-user-stories.csv` | 24 |
