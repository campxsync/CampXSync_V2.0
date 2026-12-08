-- CADM-09 Prompt 4: Remove acd09.write.own from FACULTY (R10) in DEV IAM
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. Reversible via 20261208110000_rollback__cadm09_remove_faculty_write_own.sql.
-- Closes FINDING-CADM09-03 (FACULTY write-own contradicts matrix; keep acd09.view and acd09.view.own).

BEGIN;

DELETE FROM iam.role_template_permissions
WHERE role_code = 'FACULTY'
  AND permission_code = 'acd09.write.own';

DELETE FROM iam.role_permissions rp
USING iam.roles r, iam.permissions p
WHERE rp.role_id = r.id
  AND rp.permission_id = p.id
  AND r.code = 'FACULTY'
  AND p.code = 'acd09.write.own';

COMMIT;
