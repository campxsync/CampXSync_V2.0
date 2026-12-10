-- Rollback: HRM-03 Foundation Schema & FORCE ROW LEVEL SECURITY
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.

BEGIN;

DROP TRIGGER IF EXISTS trg_attendance_punches_append_only ON hrm.attendance_punches;
DROP TRIGGER IF EXISTS trg_attendance_adjustments_append_only ON hrm.attendance_adjustments;
DROP TRIGGER IF EXISTS trg_attendance_history_append_only ON hrm.attendance_history;

DROP TABLE IF EXISTS hrm.attendance_idempotency_keys;
DROP TABLE IF EXISTS hrm.attendance_history;
DROP TABLE IF EXISTS hrm.attendance_monthly_summaries;
DROP TABLE IF EXISTS hrm.attendance_daily_summaries;
DROP TABLE IF EXISTS hrm.attendance_adjustments;
DROP TABLE IF EXISTS hrm.attendance_delegations;
DROP TABLE IF EXISTS hrm.attendance_regularization_approvals;
DROP TABLE IF EXISTS hrm.attendance_calculations;
DROP TABLE IF EXISTS hrm.attendance_policy_versions;

ALTER TABLE hrm.shift_assignments DROP CONSTRAINT IF EXISTS fk_shift_assignments_schedule;
ALTER TABLE hrm.shift_assignments DROP CONSTRAINT IF EXISTS fk_shift_assignments_shift;
ALTER TABLE hrm.shift_assignments DROP CONSTRAINT IF EXISTS fk_shift_assignments_employee;
DROP TABLE IF EXISTS hrm.attendance_schedules;

ALTER TABLE hrm.shifts NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.shift_assignments NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_policies NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_punches NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_days NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.attendance_regularizations NO FORCE ROW LEVEL SECURITY;

COMMIT;
