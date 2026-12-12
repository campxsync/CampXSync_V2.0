-- ============================================================================
-- Rollback: 20261212113000_hrm06_ratify_r40_remove_r30_candidate_alias_rollback.sql
-- Purpose:  Restore pre-ratification dual-alias (R40/R30) RLS policies
-- ============================================================================

BEGIN;

DROP POLICY IF EXISTS p_rec_postings_auth_select ON hrm.rec_postings;
CREATE POLICY p_rec_postings_auth_select ON hrm.rec_postings FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() <> 'PUBLIC_CAREERS'
  AND hrm.hrm06_jwt_role() <> ''
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','HOD','R08','COLLEGE_ADMIN','R04','AUDITOR','R28','SERVICE_CLIENT','R27')
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40','R30') AND status = 'OPEN' AND channel IN ('EXTERNAL','BOTH'))
    OR (status = 'OPEN' AND channel IN ('INTERNAL','BOTH'))
  )
);

DROP POLICY IF EXISTS p_rec_candidates_select ON hrm.rec_candidates;
CREATE POLICY p_rec_candidates_select ON hrm.rec_candidates FOR SELECT TO authenticated
USING (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05','VICE_PRINCIPAL','R06','REGISTRAR','R31','HOD','R08','AUDITOR','R28')
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40','R30','FACULTY','R10','EMPLOYEE','DEAN','R07','PROGRAM_COORDINATOR','R09')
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
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40','R30','FACULTY','R10','EMPLOYEE','HOD','R08','DEAN','R07','PROGRAM_COORDINATOR','R09','REGISTRAR','R31')
        AND candidate_user_id = hrm.hrm06_jwt_sub())
  )
)
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND (
    hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18')
    OR (hrm.hrm06_jwt_role() IN ('CANDIDATE','R40','R30','FACULTY','R10','EMPLOYEE','HOD','R08','DEAN','R07','PROGRAM_COORDINATOR','R09','REGISTRAR','R31')
        AND candidate_user_id = hrm.hrm06_jwt_sub())
  )
);

DROP POLICY IF EXISTS p_rec_stage_history_insert ON hrm.rec_stage_history;
CREATE POLICY p_rec_stage_history_insert ON hrm.rec_stage_history FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND hrm.hrm06_jwt_role() NOT IN ('', 'PUBLIC_CAREERS', 'COLLEGE_ADMIN', 'R04', 'AUDITOR', 'R28')
);

COMMIT;
