-- ACD-G-R04-01 CUTOVER (PREPARED — apply only under owner "APPROVED ACD-G-R04-01 CUTOVER"
-- or during temporary DEV rehearsal that MUST be rolled back).
-- DEV only: azulbaxszsqxymqmlwfe
--
-- D2 scope: remove COLLEGE_ADMIN (R04) write/manage on acd09 (timetable permission family);
-- keep view/view.all. Does NOT touch Wave A–C families (acd01–acd04 course/subject/etc.).
-- Does NOT invent grants. Pair with Java Decision-6 deviation retirement in prepared patches.

BEGIN;

-- Snapshot-check: acd09.write / acd09.manage for COLLEGE_ADMIN exist only on demo tenant
-- (verified 2026-12-06: tenant_rows=1 each).

DELETE FROM iam.role_permissions rp
USING iam.roles r, iam.permissions p
WHERE rp.role_id = r.id
  AND rp.tenant_id = r.tenant_id
  AND rp.permission_id = p.id
  AND r.code = 'COLLEGE_ADMIN'
  AND p.code IN ('acd09.write', 'acd09.manage');

COMMIT;

-- After apply, COLLEGE_ADMIN retains acd09.view / acd09.view.all (and acd05/07/08 view* as before).
-- Java must also refuse COLLEGE_ADMIN temporary write deviation for acd07/acd08/acd09
-- (see scripts/dev/acd_g_r04_01_cutover/PREPARED_JAVA_BFF_PATCH.md).
