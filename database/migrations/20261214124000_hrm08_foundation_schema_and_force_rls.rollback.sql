-- ============================================================================
-- Rollback:  20261214124000_hrm08_foundation_schema_and_force_rls.rollback.sql
-- Reverses:  20261214124000_hrm08_foundation_schema_and_force_rls.sql
-- Target:    DEV Supabase PostgreSQL (azulbaxszsqxymqmlwfe) ONLY.
-- ============================================================================

BEGIN;

DROP TRIGGER IF EXISTS trg_analytics_export_jobs_filing_immutable ON hrm.analytics_export_jobs;

DROP TABLE IF EXISTS hrm.analytics_intelligence_projections CASCADE;
DROP TABLE IF EXISTS hrm.analytics_sync_runs CASCADE;
DROP TABLE IF EXISTS hrm.analytics_export_jobs CASCADE;
DROP TABLE IF EXISTS hrm.analytics_scheduled_reports CASCADE;
DROP TABLE IF EXISTS hrm.analytics_report_definitions CASCADE;
DROP TABLE IF EXISTS hrm.analytics_self_summaries CASCADE;
DROP TABLE IF EXISTS hrm.analytics_dept_aggregates CASCADE;
DROP TABLE IF EXISTS hrm.analytics_workforce_snapshots CASCADE;
DROP TABLE IF EXISTS hrm.analytics_purpose_codes CASCADE;
DROP TABLE IF EXISTS hrm.analytics_kpi_definitions CASCADE;
DROP TABLE IF EXISTS hrm.analytics_policies CASCADE;

DROP FUNCTION IF EXISTS hrm.hrm08_guard_export_job_filing();
DROP FUNCTION IF EXISTS hrm.hrm08_has_client_grant(text, text);
DROP FUNCTION IF EXISTS hrm.hrm08_is_auditor();
DROP FUNCTION IF EXISTS hrm.hrm08_is_report_user();
DROP FUNCTION IF EXISTS hrm.hrm08_is_hod();
DROP FUNCTION IF EXISTS hrm.hrm08_is_college_admin();
DROP FUNCTION IF EXISTS hrm.hrm08_is_institution_principal();
DROP FUNCTION IF EXISTS hrm.hrm08_is_principal();
DROP FUNCTION IF EXISTS hrm.hrm08_is_hr_staff();
DROP FUNCTION IF EXISTS hrm.hrm08_is_hr_manager();
DROP FUNCTION IF EXISTS hrm.hrm08_is_service_client();
DROP FUNCTION IF EXISTS hrm.hrm08_current_employee_id();
DROP FUNCTION IF EXISTS hrm.hrm08_jwt_client_scope();
DROP FUNCTION IF EXISTS hrm.hrm08_jwt_department_id();
DROP FUNCTION IF EXISTS hrm.hrm08_jwt_college_id();
DROP FUNCTION IF EXISTS hrm.hrm08_jwt_tenant_id();
DROP FUNCTION IF EXISTS hrm.hrm08_jwt_sub();
DROP FUNCTION IF EXISTS hrm.hrm08_jwt_role();
DROP FUNCTION IF EXISTS hrm.hrm08_jwt_claims();

COMMIT;
