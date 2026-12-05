-- =============================================================================
-- Rollback: 20261205184500_rollback__acd_course_program_map_rls_acd03.sql
-- Restores acd.course_program_map Option C policies to pre-G-CRS-02 keys (acd01.*).
-- Does NOT drop core.is_active_course_in_tenant.
-- DEV only. Do not apply unless explicitly authorized.
-- =============================================================================

BEGIN;

DROP POLICY IF EXISTS course_program_map_select ON acd.course_program_map;
DROP POLICY IF EXISTS course_program_map_insert ON acd.course_program_map;
DROP POLICY IF EXISTS course_program_map_update ON acd.course_program_map;
DROP POLICY IF EXISTS course_program_map_delete ON acd.course_program_map;

CREATE POLICY course_program_map_select ON acd.course_program_map
FOR SELECT TO authenticated
USING (
  (tenant_id = (SELECT core.current_tenant_id())) AND
  (
    (SELECT iam.perm_all('acd01.view'::text)) OR
    (program_id IN (SELECT core.programs_in_scope('acd01.view'::text, false))) OR
    (course_id IN (SELECT core.courses_in_scope('acd01.view'::text, false)))
  )
);

CREATE POLICY course_program_map_insert ON acd.course_program_map
FOR INSERT TO authenticated
WITH CHECK (
  (tenant_id = (SELECT core.current_tenant_id())) AND
  (core.is_active_course_in_tenant(course_id)) AND
  (
    (SELECT iam.perm_all('acd01.write'::text)) OR
    (program_id IN (SELECT core.programs_in_scope('acd01.write'::text, true)))
  )
);

CREATE POLICY course_program_map_update ON acd.course_program_map
FOR UPDATE TO authenticated
USING (
  (tenant_id = (SELECT core.current_tenant_id())) AND
  (
    (SELECT iam.perm_all('acd01.write'::text)) OR
    (program_id IN (SELECT core.programs_in_scope('acd01.write'::text, true)))
  )
)
WITH CHECK (
  (tenant_id = (SELECT core.current_tenant_id())) AND
  (core.is_active_course_in_tenant(course_id)) AND
  (
    (SELECT iam.perm_all('acd01.write'::text)) OR
    (program_id IN (SELECT core.programs_in_scope('acd01.write'::text, true)))
  )
);

CREATE POLICY course_program_map_delete ON acd.course_program_map
FOR DELETE TO authenticated
USING (
  (tenant_id = (SELECT core.current_tenant_id())) AND
  (
    (SELECT iam.perm_all('acd01.manage'::text)) OR
    (program_id IN (SELECT core.programs_in_scope('acd01.manage'::text, true)))
  )
);

COMMIT;
