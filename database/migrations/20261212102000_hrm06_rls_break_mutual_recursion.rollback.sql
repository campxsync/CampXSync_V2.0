-- Rollback for 20261212102000_hrm06_rls_break_mutual_recursion.sql
BEGIN;
DROP FUNCTION IF EXISTS hrm.hrm06_is_panelist_for_candidate(uuid, uuid);
DROP FUNCTION IF EXISTS hrm.hrm06_is_panelist_for_app(uuid, uuid);
DROP FUNCTION IF EXISTS hrm.hrm06_is_own_application(uuid, uuid);
DROP FUNCTION IF EXISTS hrm.hrm06_is_own_candidate(uuid, uuid);
COMMIT;
