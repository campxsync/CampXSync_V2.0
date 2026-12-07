-- Owner decision 2026-12-07: HOD (R08) is DEPARTMENT-ONLY.
-- DEV only: azulbaxszsqxymqmlwfe
--
-- Problem: iam.perm_colleges(p_code) previously returned colleges only from
-- grant_scopes rows where department_id IS NULL. A department-scoped HOD
-- assignment therefore yielded {} for acd09.view, so RLS hid timetable roots
-- and the college timetable desk could not load without a college-wide
-- (department empty) role_assignments row.
--
-- Fix: include distinct college_id from any grant_scopes row that has a
-- college (college-wide OR department-scoped). Department limiting for HOD
-- remains via:
--   - iam.perm_department_ids (still expands all depts ONLY for college-wide grants)
--   - CADM-04 HOD→department assignment + Java typed 403 gates
--   - Timetable desk subject/section filters bound to CADM-04 department
--
-- Also soft-deletes the temporary Wave-E college-wide HOD assignment seed
-- (department_id NULL) for the synthetic DEV HOD profile.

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
      SELECT DISTINCT g.college_id
        FROM iam.grant_scopes(p_code) g
       WHERE g.college_id IS NOT NULL
    ),
    '{}'::uuid[]
  )
$$;

COMMENT ON FUNCTION iam.perm_colleges(text) IS
  'Colleges where the caller holds p_code at college or department scope. '
  'Department-only assignments contribute their college_id so college-rooted '
  'RLS (e.g. acd.timetables) can load; department limits remain in '
  'perm_department_ids + application gates.';

-- Soft-delete Wave-E workaround: college-wide HOD assignment (department empty).
UPDATE iam.role_assignments ra
SET deleted_at = now(),
    updated_at = now()
FROM iam.roles r
WHERE ra.role_id = r.id
  AND r.code = 'HOD'
  AND ra.deleted_at IS NULL
  AND ra.department_id IS NULL
  AND ra.user_id = 'c08a0000-0000-4000-8000-000000000008'
  AND ra.college_id = 'a0000000-0000-0000-0000-000000000002';

COMMIT;
