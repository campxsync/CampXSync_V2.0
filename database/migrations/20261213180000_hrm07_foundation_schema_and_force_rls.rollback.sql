-- ============================================================================
-- Rollback: 20261213180000_hrm07_foundation_schema_and_force_rls.rollback.sql
-- Target:   DEV Supabase PostgreSQL (azulbaxszsqxymqmlwfe) ONLY.
-- Reverses all 13 hrm.exit_* tables, triggers, helpers, and expected_exit_date.
-- ============================================================================

BEGIN;

DROP FUNCTION IF EXISTS hrm.hrm07_verify_letter_public(text);
DROP FUNCTION IF EXISTS hrm.hrm07_case_in_campus(uuid, uuid);
DROP FUNCTION IF EXISTS hrm.hrm07_case_in_hod_dept(uuid, uuid);
DROP FUNCTION IF EXISTS hrm.hrm07_is_own_case(uuid, uuid);
DROP FUNCTION IF EXISTS hrm.hrm07_has_active_delegation(uuid, uuid);
DROP FUNCTION IF EXISTS hrm.prevent_mutation_exit_append_only() CASCADE;

DROP TABLE IF EXISTS hrm.exit_post_closure_addenda;
DROP TABLE IF EXISTS hrm.exit_closure_snapshots;
DROP TABLE IF EXISTS hrm.exit_settlement_inputs;
DROP TABLE IF EXISTS hrm.exit_interviews;
DROP TABLE IF EXISTS hrm.exit_handovers;
DROP TABLE IF EXISTS hrm.exit_clearances;
DROP TABLE IF EXISTS hrm.exit_approval_delegations;
DROP TABLE IF EXISTS hrm.exit_approvals;
DROP TABLE IF EXISTS hrm.exit_stage_history;
DROP TABLE IF EXISTS hrm.exit_cases;
DROP TABLE IF EXISTS hrm.exit_templates;
DROP TABLE IF EXISTS hrm.exit_clearance_units;
DROP TABLE IF EXISTS hrm.exit_policies;

DROP FUNCTION IF EXISTS hrm.hrm07_is_unit_signatory(text, text, text);
DROP FUNCTION IF EXISTS hrm.hrm07_current_employee_id();
DROP FUNCTION IF EXISTS hrm.hrm07_jwt_department_id();
DROP FUNCTION IF EXISTS hrm.hrm07_jwt_college_id();
DROP FUNCTION IF EXISTS hrm.hrm07_jwt_tenant_id();
DROP FUNCTION IF EXISTS hrm.hrm07_jwt_sub();
DROP FUNCTION IF EXISTS hrm.hrm07_jwt_role();
DROP FUNCTION IF EXISTS hrm.hrm07_jwt_claims();

ALTER TABLE hrm.employees
  DROP COLUMN IF EXISTS expected_exit_date;

COMMIT;
