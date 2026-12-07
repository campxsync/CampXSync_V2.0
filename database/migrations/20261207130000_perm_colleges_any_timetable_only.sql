-- AUDIT FIX (DEV only: azulbaxszsqxymqmlwfe)
-- After 20261207120000 broadened iam.perm_colleges to include department-scoped
-- grants, college-only RLS (e.g. acd.batches via acd07.*, core.departments via
-- adm07.*, programs_in_scope college branch) could expose college-wide rows to a
-- department-only HOD (R08).
--
-- Fix:
-- 1) Restore iam.perm_colleges to college-wide grants only (department_id IS NULL).
-- 2) Add iam.perm_colleges_any for "any grant that names a college" (dept or college).
-- 3) Use perm_colleges_any only for timetable desk READ paths (timetables SELECT +
--    sc_acd_timetables when p_write=false). Write paths stay on perm_colleges.

BEGIN;

-- 1) Restore original college-wide-only semantics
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

COMMENT ON FUNCTION iam.perm_colleges(text) IS
  'Colleges where the caller holds a college-wide (department_id IS NULL) grant for p_code.';

-- 2) New helper: colleges reachable via college-wide OR department-scoped grants
CREATE OR REPLACE FUNCTION iam.perm_colleges_any(p_code text)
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

COMMENT ON FUNCTION iam.perm_colleges_any(text) IS
  'Colleges named by any grant_scopes row for p_code (college-wide or department-scoped). '
  'Use for timetable desk SELECT only; do not use for college-wide write RLS.';

GRANT EXECUTE ON FUNCTION iam.perm_colleges_any(text) TO authenticated;

-- 3a) Timetable roots: SELECT uses any; INSERT/UPDATE/DELETE stay college-wide-only
DROP POLICY IF EXISTS timetables_select ON acd.timetables;
CREATE POLICY timetables_select ON acd.timetables
  FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('acd09.view'))
      OR (college_id IN (SELECT unnest(iam.perm_colleges_any('acd09.view'))))
    )
  );

-- 3b) Scope helper: read uses any; write uses college-wide-only
CREATE OR REPLACE FUNCTION iam.sc_acd_timetables(p_perm text, p_write boolean DEFAULT false)
RETURNS SETOF uuid
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path TO ''
AS $$
  SELECT t.id
    FROM acd.timetables t
   WHERE t.tenant_id = core.current_tenant_id()
     AND (
       (SELECT iam.perm_all(p_perm))
       OR (
         CASE
           WHEN p_write THEN t.college_id IN (SELECT unnest(iam.perm_colleges(p_perm)))
           ELSE t.college_id IN (SELECT unnest(iam.perm_colleges_any(p_perm)))
         END
       )
     )
$$;

COMMIT;
