-- DEV-only rollback for HOD R08 synthetic seed. Auth user retained.
DO $$
DECLARE
  v_profile uuid := 'c08a0000-0000-4000-8000-000000000008';
  v_person uuid := 'c08a0000-0000-4000-8000-000000000081';
  v_employee uuid := 'c08a0000-0000-4000-8000-000000000082';
  v_dept_own uuid := 'c08a0000-0000-4000-8000-0000000000d1';
  v_dept_other uuid := 'c08a0000-0000-4000-8000-0000000000d2';
  v_other_person uuid := 'c08a0000-0000-4000-8000-0000000000e1';
  v_other_profile uuid := 'c08a0000-0000-4000-8000-0000000000e2';
BEGIN
  UPDATE core.departments SET head_employee_id = NULL, updated_at = now() WHERE id = v_dept_own;
  UPDATE hrm.employees SET deleted_at = now(), updated_at = now() WHERE id = v_employee;
  UPDATE core.departments SET deleted_at = now(), updated_at = now() WHERE id IN (v_dept_own, v_dept_other);
  UPDATE core.persons SET deleted_at = now(), updated_at = now() WHERE id IN (v_person, v_other_person);
  UPDATE iam.user_profiles SET deleted_at = now(), updated_at = now() WHERE id = v_other_profile;
  UPDATE iam.user_profiles
     SET department_id = NULL,
         preferences = '{}'::jsonb,
         updated_at = now()
   WHERE id = v_profile;
END $$;
