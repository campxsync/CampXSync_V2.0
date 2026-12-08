-- Rollback for 20261208120000_cadm09_drop_attendance_timetable_rls_policy.sql (DEV only)
-- Restores timetable_entries_acd06_attendance_select if Attendance direct-SQL fallback is ever needed.

BEGIN;

DROP POLICY IF EXISTS timetable_entries_acd06_attendance_select ON acd.timetable_entries;
CREATE POLICY timetable_entries_acd06_attendance_select
  ON acd.timetable_entries
  FOR SELECT
  TO authenticated
  USING (
    tenant_id = core.current_tenant_id()
    AND (iam.has_permission('acd08.view') OR iam.has_permission('acd08.write'))
  );

COMMIT;
