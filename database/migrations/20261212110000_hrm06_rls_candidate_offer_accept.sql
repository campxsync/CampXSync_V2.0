-- ============================================================================
-- Migration: 20261212110000_hrm06_rls_candidate_offer_accept.sql
-- Purpose:   Allow CANDIDATE (self-isolated) to insert their own initial
--            ONBOARDING_IN_PROGRESS case and PENDING readiness/doc tasks when
--            accepting their own EXTENDED offer, without granting UPDATE/DELETE
--            on onboarding cases or CAMPUS_READINESS tasks. Also adds a narrow
--            SECURITY DEFINER helper for vacancy release on candidate decline.
-- Target:    DEV Supabase azulbaxszsqxymqmlwfe ONLY
-- ============================================================================

BEGIN;

-- 1. Narrow INSERT-only policy for candidate's own initial onboarding case
DROP POLICY IF EXISTS p_rec_onboarding_cases_candidate_insert ON hrm.rec_onboarding_cases;
CREATE POLICY p_rec_onboarding_cases_candidate_insert ON hrm.rec_onboarding_cases
FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND handoff_status = 'PENDING'
  AND bgv_status = 'PENDING'
  AND EXISTS (
    SELECT 1 FROM hrm.rec_candidates c
    WHERE c.tenant_id = rec_onboarding_cases.tenant_id
      AND c.id = rec_onboarding_cases.candidate_id
      AND c.candidate_user_id = hrm.hrm06_jwt_sub()
  )
);

-- 2. Narrow INSERT-only policy for candidate's own initial PENDING onboarding tasks
DROP POLICY IF EXISTS p_rec_onboarding_tasks_candidate_seed_insert ON hrm.rec_onboarding_tasks;
CREATE POLICY p_rec_onboarding_tasks_candidate_seed_insert ON hrm.rec_onboarding_tasks
FOR INSERT TO authenticated
WITH CHECK (
  tenant_id = core.current_tenant_id()
  AND status = 'PENDING'
  AND EXISTS (
    SELECT 1 FROM hrm.rec_onboarding_cases oc
    JOIN hrm.rec_candidates c
      ON c.tenant_id = oc.tenant_id AND c.id = oc.candidate_id
    WHERE oc.tenant_id = rec_onboarding_tasks.tenant_id
      AND oc.id = rec_onboarding_tasks.onboarding_case_id
      AND c.candidate_user_id = hrm.hrm06_jwt_sub()
  )
);

-- 3. Narrow SECURITY DEFINER vacancy release for candidate offer decline
CREATE OR REPLACE FUNCTION hrm.hrm06_release_vacancy_on_offer_decline(
  p_tenant_id uuid,
  p_offer_id uuid
) RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = hrm, core, pg_temp
AS $$
DECLARE
  v_req_id uuid;
BEGIN
  IF p_tenant_id IS DISTINCT FROM core.current_tenant_id() THEN
    RAISE EXCEPTION 'Tenant context mismatch' USING ERRCODE = '42501';
  END IF;

  SELECT o.requisition_id INTO v_req_id
  FROM hrm.rec_offers o
  JOIN hrm.rec_applications a ON a.tenant_id = o.tenant_id AND a.id = o.application_id
  JOIN hrm.rec_candidates c ON c.tenant_id = a.tenant_id AND c.id = a.candidate_id
  WHERE o.tenant_id = p_tenant_id
    AND o.id = p_offer_id
    AND o.status = 'DECLINED'
    AND (
      c.candidate_user_id = hrm.hrm06_jwt_sub()
      OR hrm.hrm06_jwt_role() IN ('HR_MANAGER','R17','HR_OFFICER','R18','PRINCIPAL','R05')
    );

  IF v_req_id IS NULL THEN
    RAISE EXCEPTION 'Offer decline vacancy release not permitted' USING ERRCODE = '42501';
  END IF;

  UPDATE hrm.rec_requisitions
  SET reserved_vacancies = GREATEST(reserved_vacancies - 1, 0),
      updated_at = now(),
      row_version = row_version + 1
  WHERE tenant_id = p_tenant_id AND id = v_req_id;
END;
$$;

REVOKE ALL ON FUNCTION hrm.hrm06_release_vacancy_on_offer_decline(uuid, uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hrm.hrm06_release_vacancy_on_offer_decline(uuid, uuid) TO authenticated;

COMMIT;
