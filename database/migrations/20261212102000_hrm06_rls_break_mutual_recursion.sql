-- HRM-06 RLS Mutual-Recursion Breaker (SECURITY DEFINER helpers for candidate/panelist self-isolation)
BEGIN;
CREATE OR REPLACE FUNCTION hrm.hrm06_is_own_candidate(p_tenant uuid, p_cand_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = hrm, core, public AS $$
  SELECT EXISTS (SELECT 1 FROM hrm.rec_candidates c WHERE c.tenant_id = p_tenant AND c.id = p_cand_id AND c.candidate_user_id = hrm.hrm06_jwt_sub());
$$;
CREATE OR REPLACE FUNCTION hrm.hrm06_is_own_application(p_tenant uuid, p_app_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = hrm, core, public AS $$
  SELECT EXISTS (SELECT 1 FROM hrm.rec_applications a JOIN hrm.rec_candidates c ON c.tenant_id = a.tenant_id AND c.id = a.candidate_id WHERE a.tenant_id = p_tenant AND a.id = p_app_id AND c.candidate_user_id = hrm.hrm06_jwt_sub());
$$;
CREATE OR REPLACE FUNCTION hrm.hrm06_is_panelist_for_app(p_tenant uuid, p_app_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = hrm, core, public AS $$
  SELECT EXISTS (SELECT 1 FROM hrm.rec_interviews i WHERE i.tenant_id = p_tenant AND i.application_id = p_app_id AND (i.panelist_assignments_json::text ILIKE '%' || COALESCE(hrm.hrm06_jwt_claim('sub'), '__none__') || '%' OR i.id::text = COALESCE(hrm.hrm06_jwt_claim('interview_round_id'), '__none__')));
$$;
CREATE OR REPLACE FUNCTION hrm.hrm06_is_panelist_for_candidate(p_tenant uuid, p_cand_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = hrm, core, public AS $$
  SELECT EXISTS (SELECT 1 FROM hrm.rec_applications a JOIN hrm.rec_interviews i ON i.tenant_id = a.tenant_id AND i.application_id = a.id WHERE a.tenant_id = p_tenant AND a.candidate_id = p_cand_id AND (i.panelist_assignments_json::text ILIKE '%' || COALESCE(hrm.hrm06_jwt_claim('sub'), '__none__') || '%' OR i.id::text = COALESCE(hrm.hrm06_jwt_claim('interview_round_id'), '__none__')));
$$;
GRANT EXECUTE ON FUNCTION hrm.hrm06_is_own_candidate(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm06_is_own_application(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm06_is_panelist_for_app(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION hrm.hrm06_is_panelist_for_candidate(uuid, uuid) TO authenticated;
COMMIT;
