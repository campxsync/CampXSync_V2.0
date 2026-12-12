-- Rollback for 20261212100000_hrm06_foundation_schema_and_force_rls.sql
BEGIN;
DROP TRIGGER IF EXISTS trg_rec_stage_history_append_only ON hrm.rec_stage_history;
DROP FUNCTION IF EXISTS hrm.prevent_mutation_rec_stage_history();

DROP TABLE IF EXISTS hrm.rec_onboarding_tasks CASCADE;
DROP TABLE IF EXISTS hrm.rec_joining_forms CASCADE;
DROP TABLE IF EXISTS hrm.rec_onboarding_cases CASCADE;
DROP TABLE IF EXISTS hrm.rec_offers CASCADE;
DROP TABLE IF EXISTS hrm.rec_interview_scorecards CASCADE;
DROP TABLE IF EXISTS hrm.rec_conflict_declarations CASCADE;
DROP TABLE IF EXISTS hrm.rec_interviews CASCADE;
DROP TABLE IF EXISTS hrm.rec_stage_history CASCADE;
DROP TABLE IF EXISTS hrm.rec_applications CASCADE;
DROP TABLE IF EXISTS hrm.rec_candidates CASCADE;
DROP TABLE IF EXISTS hrm.rec_postings CASCADE;
DROP TABLE IF EXISTS hrm.rec_requisitions CASCADE;
DROP TABLE IF EXISTS hrm.rec_templates CASCADE;

DROP FUNCTION IF EXISTS hrm.hrm06_jwt_sub();
DROP FUNCTION IF EXISTS hrm.hrm06_jwt_role();
DROP FUNCTION IF EXISTS hrm.hrm06_jwt_claim(text);
COMMIT;
