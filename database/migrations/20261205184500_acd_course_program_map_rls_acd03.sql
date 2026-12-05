-- =============================================================================
-- Migration: 20261205184500_acd_course_program_map_rls_acd03.sql
-- Gate: G-CRS-02
-- Module: ACD-01 Course Management Service
-- Target: CampXSync-Architecture-Dev ONLY (azulbaxszsqxymqmlwfe)
--
-- Purpose:
-- Retarget RLS permission keys on acd.course_program_map from acd01.* to acd03.*
-- per ACD Owner Decisions V1.1 (Course Management → acd03.*).
--
-- Preserves Option C (program-driven asymmetric) policy structure from the live
-- DEV baseline / V20261024_01__asymmetric_course_program_map_rls.sql:
--   SELECT  — acd03.view; program OR course scope
--   INSERT  — acd03.write + core.is_active_course_in_tenant(course_id); program-driven
--   UPDATE  — acd03.write; USING program authority; WITH CHECK + active-course guard
--   DELETE  — acd03.manage; program-driven
--
-- Does NOT:
--   - Modify acd.courses / course_versions / course_prerequisites / course_offerings
--   - Modify curriculum tables
--   - Redefine core.is_active_course_in_tenant
--   - Change FORCE RLS / grants / permission catalogue
--   - Apply or re-run V20261011_01__fix_acd01_courses_rls_policies.sql
-- =============================================================================

BEGIN;

DROP POLICY IF EXISTS course_program_map_select ON acd.course_program_map;
DROP POLICY IF EXISTS course_program_map_insert ON acd.course_program_map;
DROP POLICY IF EXISTS course_program_map_update ON acd.course_program_map;
DROP POLICY IF EXISTS course_program_map_delete ON acd.course_program_map;

-- SELECT: Symmetric visibility (program OR course scope) under acd03.view
CREATE POLICY course_program_map_select ON acd.course_program_map
FOR SELECT TO authenticated
USING (
  (tenant_id = (SELECT core.current_tenant_id())) AND
  (
    (SELECT iam.perm_all('acd03.view'::text)) OR
    (program_id IN (SELECT core.programs_in_scope('acd03.view'::text, false))) OR
    (course_id IN (SELECT core.courses_in_scope('acd03.view'::text, false)))
  )
);

-- INSERT: Program-driven write + universal active-course guard
CREATE POLICY course_program_map_insert ON acd.course_program_map
FOR INSERT TO authenticated
WITH CHECK (
  (tenant_id = (SELECT core.current_tenant_id())) AND
  (core.is_active_course_in_tenant(course_id)) AND
  (
    (SELECT iam.perm_all('acd03.write'::text)) OR
    (program_id IN (SELECT core.programs_in_scope('acd03.write'::text, true)))
  )
);

-- UPDATE: Program-driven write; WITH CHECK retains active-course guard
CREATE POLICY course_program_map_update ON acd.course_program_map
FOR UPDATE TO authenticated
USING (
  (tenant_id = (SELECT core.current_tenant_id())) AND
  (
    (SELECT iam.perm_all('acd03.write'::text)) OR
    (program_id IN (SELECT core.programs_in_scope('acd03.write'::text, true)))
  )
)
WITH CHECK (
  (tenant_id = (SELECT core.current_tenant_id())) AND
  (core.is_active_course_in_tenant(course_id)) AND
  (
    (SELECT iam.perm_all('acd03.write'::text)) OR
    (program_id IN (SELECT core.programs_in_scope('acd03.write'::text, true)))
  )
);

-- DELETE: Program-driven manage
CREATE POLICY course_program_map_delete ON acd.course_program_map
FOR DELETE TO authenticated
USING (
  (tenant_id = (SELECT core.current_tenant_id())) AND
  (
    (SELECT iam.perm_all('acd03.manage'::text)) OR
    (program_id IN (SELECT core.programs_in_scope('acd03.manage'::text, true)))
  )
);

COMMIT;
