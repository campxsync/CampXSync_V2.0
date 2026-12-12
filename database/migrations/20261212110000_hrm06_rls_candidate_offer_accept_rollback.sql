-- ============================================================================
-- Rollback: 20261212110000_hrm06_rls_candidate_offer_accept_rollback.sql
-- ============================================================================

BEGIN;

DROP POLICY IF EXISTS p_rec_onboarding_cases_candidate_insert ON hrm.rec_onboarding_cases;
DROP POLICY IF EXISTS p_rec_onboarding_tasks_candidate_seed_insert ON hrm.rec_onboarding_tasks;
DROP FUNCTION IF EXISTS hrm.hrm06_release_vacancy_on_offer_decline(uuid, uuid);

COMMIT;
