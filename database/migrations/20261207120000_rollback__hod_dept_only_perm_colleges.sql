-- Rollback for 20261207120000_hod_dept_only_perm_colleges.sql (DEV only).
-- Restores pre-decision perm_colleges (college-wide grants only) and
-- re-activates the synthetic college-wide HOD assignment if soft-deleted.

BEGIN;

CREATE OR REPLACE FUNCTION iam.perm_colleges(p_code text)
RETURNS uuid[]
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path TO ''
AS $$
  SELECT coalesce(
    array(
      SELECT g.college_id
        FROM iam.grant_scopes(p_code) g
       WHERE g.college_id IS NOT NULL
         AND g.department_id IS NULL
    ),
    '{}'::uuid[]
  )
$$;

UPDATE iam.role_assignments ra
SET deleted_at = NULL,
    updated_at = now()
FROM iam.roles r
WHERE ra.role_id = r.id
  AND r.code = 'HOD'
  AND ra.department_id IS NULL
  AND ra.user_id = 'c08a0000-0000-4000-8000-000000000008'
  AND ra.college_id = 'a0000000-0000-0000-0000-000000000002'
  AND ra.id = 'c08a0000-0000-4000-8000-00000000c001';

COMMIT;
