-- Rollback for 20261207130000_perm_colleges_any_timetable_only.sql (DEV only).
-- Restores the broadened perm_colleges from 20261207120000 and drops perm_colleges_any.

BEGIN;

DROP POLICY IF EXISTS timetables_select ON acd.timetables;
CREATE POLICY timetables_select ON acd.timetables
  FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('acd09.view'))
      OR (college_id IN (SELECT unnest(iam.perm_colleges('acd09.view'))))
    )
  );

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
       OR (t.college_id IN (SELECT unnest(iam.perm_colleges(p_perm))))
     )
$$;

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

DROP FUNCTION IF EXISTS iam.perm_colleges_any(text);

COMMIT;
