-- CADM-09 Prompt 5: Drop narrow Attendance direct-SQL RLS bypass policy on acd.timetable_entries
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. Reversible via 20261208120000_rollback__cadm09_drop_attendance_timetable_rls_policy.sql.
-- Closes FINDING-CADM09-04 after migrating PostgresAttendanceRepository to CADM-09 GET /attendance-entries.

BEGIN;

DROP POLICY IF EXISTS timetable_entries_acd06_attendance_select ON acd.timetable_entries;

COMMIT;
