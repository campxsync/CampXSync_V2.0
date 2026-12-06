-- ACD-G-R04-01 cutover readiness — PRE-CUTOVER SNAPSHOT (read-only documentation SQL)
-- DEV project: azulbaxszsqxymqmlwfe
-- Captured: 2026-12-06
-- Purpose: Exact COLLEGE_ADMIN (R04 College Admin) role_permissions for acd05/acd07/acd08/acd09
--          before any cutover rehearsal. Does NOT mutate data.
--
-- Distinct permission codes held by COLLEGE_ADMIN (all tenants aggregated):
--   acd05.review, acd05.view, acd05.view.all                          (127 tenants each)
--   acd07.review, acd07.view, acd07.view.all                          (127 tenants each)
--   acd08.view, acd08.view.all                                        (127 tenants each)
--   acd09.view, acd09.view.all                                        (127 tenants each)
--   acd09.write, acd09.manage                                         (1 tenant each — demo tenant only)
-- Demo tenant_id: a0000000-0000-0000-0000-000000000001
--
-- Java temporary R04 write deviation (Decision 6) — logic at start of this pass:
--   batch:  UserSecurityContext.requireBatchWrite — COLLEGE_ADMIN bypass when acd07.write|manage|write.own absent
--           services/academic-services/batch-management-service/.../UserSecurityContext.java ~L133-147
--   attendance: UserSecurityContext.requireAttendanceWrite — COLLEGE_ADMIN bypass when acd08.write|manage|write.own absent
--           services/attendance-services/attendance-service/.../UserSecurityContext.java ~L119-130
--   timetable: UserSecurityContext.requireScheduleWrite — COLLEGE_ADMIN bypass when acd09.write|manage|write.own absent
--           services/academic-services/timetable-management-service/.../UserSecurityContext.java ~L128-142
--   timetable faculty alloc: requireFacultyAllocationWrite — COLLEGE_ADMIN bypass for acd05.write*
--           same file ~L146-156
--
-- Verification query (run against DEV):

SELECT r.code AS role_code, p.code AS permission_code, count(*) AS tenant_rows
FROM iam.role_permissions rp
JOIN iam.roles r ON r.id = rp.role_id AND r.tenant_id = rp.tenant_id
JOIN iam.permissions p ON p.id = rp.permission_id
WHERE r.code = 'COLLEGE_ADMIN'
  AND (p.code LIKE 'acd07.%' OR p.code LIKE 'acd08.%' OR p.code LIKE 'acd09.%' OR p.code LIKE 'acd05.%')
GROUP BY r.code, p.code
ORDER BY p.code;
