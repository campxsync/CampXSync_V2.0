-- DEV-only HOD (R08) department-scope seed (idempotent).
-- Ref: azulbaxszsqxymqmlwfe only. No HRM DDL. Marks synthetic via name prefix + preferences.
-- Does NOT create auth.users — requires existing hod.campx@gmail.com.

DO $$
DECLARE
  v_tenant uuid := 'a0000000-0000-0000-0000-000000000001';
  v_college uuid := 'a0000000-0000-0000-0000-000000000002';
  v_profile uuid := 'c08a0000-0000-4000-8000-000000000008';
  v_person uuid := 'c08a0000-0000-4000-8000-000000000081';
  v_employee uuid := 'c08a0000-0000-4000-8000-000000000082';
  v_dept_own uuid := 'c08a0000-0000-4000-8000-0000000000d1';
  v_dept_other uuid := 'c08a0000-0000-4000-8000-0000000000d2';
  v_other_person uuid := 'c08a0000-0000-4000-8000-0000000000e1';
  v_other_profile uuid := 'c08a0000-0000-4000-8000-0000000000e2';
  v_email text := 'hod.campx@gmail.com';
  v_auth_exists boolean;
BEGIN
  SELECT EXISTS(SELECT 1 FROM auth.users WHERE id = v_profile OR lower(email) = lower(v_email))
    INTO v_auth_exists;
  IF NOT v_auth_exists THEN
    RAISE EXCEPTION 'STOP: Auth user % / % not found — do not create accounts here', v_email, v_profile;
  END IF;

  INSERT INTO core.persons (id, tenant_id, first_name, last_name, display_name, primary_email, status)
  VALUES (v_person, v_tenant, 'Dev', 'HOD', '[SYNTHETIC] Dr. Dev HOD (R08)', v_email, 'ACTIVE')
  ON CONFLICT (id) DO UPDATE SET
    display_name = EXCLUDED.display_name,
    primary_email = EXCLUDED.primary_email,
    deleted_at = NULL,
    updated_at = now();

  INSERT INTO core.persons (id, tenant_id, first_name, last_name, display_name, primary_email, status)
  VALUES (v_other_person, v_tenant, 'Other', 'Dept', '[SYNTHETIC] CADM-02 Other Dept User',
          'other.dept.cadm02@campxsync.test', 'ACTIVE')
  ON CONFLICT (id) DO UPDATE SET
    display_name = EXCLUDED.display_name,
    deleted_at = NULL,
    updated_at = now();

  INSERT INTO hrm.employees (id, tenant_id, person_id, college_id, department_id, employee_no, employment_type, status)
  VALUES (v_employee, v_tenant, v_person, v_college, v_dept_own, 'SYNTH-HOD-R08', 'PERMANENT', 'ACTIVE')
  ON CONFLICT (id) DO UPDATE SET
    person_id = EXCLUDED.person_id,
    department_id = EXCLUDED.department_id,
    employee_no = EXCLUDED.employee_no,
    deleted_at = NULL,
    updated_at = now();

  INSERT INTO core.departments (id, tenant_id, college_id, code, name, head_employee_id, status)
  VALUES (v_dept_own, v_tenant, v_college, 'CADM02_HOD_CS', '[SYNTHETIC] CADM-02 HOD Computer Science', v_employee, 'ACTIVE')
  ON CONFLICT (id) DO UPDATE SET
    code = EXCLUDED.code,
    name = EXCLUDED.name,
    head_employee_id = v_employee,
    deleted_at = NULL,
    updated_at = now();

  INSERT INTO core.departments (id, tenant_id, college_id, code, name, head_employee_id, status)
  VALUES (v_dept_other, v_tenant, v_college, 'CADM02_OTHER_EC', '[SYNTHETIC] CADM-02 Other Electronics', NULL, 'ACTIVE')
  ON CONFLICT (id) DO UPDATE SET
    code = EXCLUDED.code,
    name = EXCLUDED.name,
    head_employee_id = NULL,
    deleted_at = NULL,
    updated_at = now();

  INSERT INTO iam.user_profiles (id, tenant_id, person_id, college_id, department_id, email, full_name, status, preferences)
  VALUES (v_profile, v_tenant, v_person, v_college, v_dept_own, v_email, 'Dr. Dev HOD (R08)', 'ACTIVE',
          '{"campx_synthetic":true,"seed":"cadm_hod_r08"}'::jsonb)
  ON CONFLICT (id) DO UPDATE SET
    person_id = EXCLUDED.person_id,
    college_id = EXCLUDED.college_id,
    department_id = EXCLUDED.department_id,
    email = EXCLUDED.email,
    preferences = EXCLUDED.preferences,
    deleted_at = NULL,
    updated_at = now();

  INSERT INTO iam.user_profiles (id, tenant_id, person_id, college_id, department_id, email, full_name, status, preferences)
  VALUES (v_other_profile, v_tenant, v_other_person, v_college, v_dept_other,
          'other.dept.cadm02@campxsync.test', 'CADM-02 Other Dept User', 'ACTIVE',
          '{"campx_synthetic":true,"seed":"cadm_hod_r08"}'::jsonb)
  ON CONFLICT (id) DO UPDATE SET
    person_id = EXCLUDED.person_id,
    department_id = EXCLUDED.department_id,
    preferences = EXCLUDED.preferences,
    deleted_at = NULL,
    updated_at = now();
END $$;
