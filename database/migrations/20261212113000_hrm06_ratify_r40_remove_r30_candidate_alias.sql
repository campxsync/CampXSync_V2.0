-- ============================================================================
-- Migration: 20261212113000_hrm06_ratify_r40_remove_r30_candidate_alias.sql
-- Purpose:   Owner Decision P0.1 Option A — Ratify R40 = CANDIDATE and preserve
--            R30 = GUEST. Remove 'R30' as a CANDIDATE alias from all HRM-06
--            FORCE RLS policies and explicitly deny GUEST / R30 from
--            rec_postings, rec_candidates, and rec_stage_history.
-- Target:    DEV Supabase azulbaxszsqxymqmlwfe ONLY
-- ============================================================================

BEGIN;

-- 1. hrm.rec_postings: remove 'R30' from candidate branch; deny 'R30'/'GUEST' from authenticated select
DROP POLICY IF EXISTS p_rec_postings_auth_select ON hrm.rec_postings;
CREATE POLICY p_rec_postings_auth_select ON hrm.rec_postings FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() NOT IN ('PUBLIC_CAREERS', '', 'R30', 'GUEST')
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','HOD','R08','COLLEGE_ADMIN','R04','AUDITOR','R28','SERVICE_CLIENT','R27')
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40') AND status = 'OPEN' AND channel IN ('EXTERNAL','BOTH'))
    OR (status = 'OPEN' AND channel IN ('INTERNAL','BOTH'))
  )
);

-- 2. hrm.rec_candidates: remove 'R30' from select and write policies
DROP POLICY IF EXISTS p_rec_candidates_select ON hrm.rec_candidates;
CREATE POLICY p_rec_candidates_select ON hrm.rec_candidates FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','HOD','R08','AUDITOR','R28')
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40','FACULTY','R10','EMPLOYEE','DEAN','R07','PROGRAM_COORDINATOR','R09')
        AND candidate_user_id = hrm.hrm06_jwt_sub())
    OR (hrm.hrm06_jwt_role() IN ('FACULTY','R10','EXTERNAL_PANELIST')
        AND hrm.hrm06_is_panelist_for_candidate(tenant_id, id))
  )
);

DROP POLICY IF EXISTS p_rec_candidates_write ON hrm.rec_candidates;
CREATE POLICY p_rec_candidates_write ON hrm.rec_candidates FOR ALL TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18')
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40','FACULTY','R10','EMPLOYEE','HOD','R08','DEAN','R07','PROGRAM_COORDINATOR','R09','REGISTRAR','R31')
        AND candidate_user_id = hrm.hrm06_jwt_sub())
  )
)
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18')
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40','FACULTY','R10','EMPLOYEE','HOD','R08','DEAN','R07','PROGRAM_COORDINATOR','R09','REGISTRAR','R31')
        AND candidate_user_id = hrm.hrm06_jwt_sub())
  )
);

-- 3. hrm.rec_stage_history: explicitly deny R30 / GUEST from inserting stage history
DROP POLICY IF EXISTS p_rec_stage_history_insert ON hrm.rec_stage_history;
CREATE POLICY p_rec_stage_history_insert ON hrm.rec_stage_history FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() NOT IN ('', 'PUBLIC_CAREERS', 'COLLEGE_ADMIN', 'R04', 'AUDITOR', 'R28', 'GUEST', 'R30')
);

COMMIT;
