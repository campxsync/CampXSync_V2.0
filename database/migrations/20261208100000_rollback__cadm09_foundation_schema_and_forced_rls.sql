-- Rollback for 20261208100000_cadm09_foundation_schema_and_forced_rls.sql (DEV only)
BEGIN;

DROP POLICY IF EXISTS timetable_idempotency_keys_iso ON acd.timetable_idempotency_keys;
DROP POLICY IF EXISTS timetable_period_slots_iso ON acd.timetable_period_slots;
DROP POLICY IF EXISTS timetable_period_templates_iso ON acd.timetable_period_templates;
DROP POLICY IF EXISTS timetable_conflicts_college_isolation ON acd.timetable_conflicts;
DROP POLICY IF EXISTS timetable_entries_college_isolation ON acd.timetable_entries;
DROP POLICY IF EXISTS timetable_versions_college_isolation ON acd.timetable_versions;
DROP POLICY IF EXISTS timetables_college_isolation ON acd.timetables;
DROP POLICY IF EXISTS timetable_entries_acd06_attendance_select ON acd.timetable_entries;

ALTER TABLE acd.timetables NO FORCE ROW LEVEL SECURITY;
ALTER TABLE acd.timetable_versions NO FORCE ROW LEVEL SECURITY;
ALTER TABLE acd.timetable_entries NO FORCE ROW LEVEL SECURITY;
ALTER TABLE acd.timetable_conflicts NO FORCE ROW LEVEL SECURITY;

DROP INDEX IF EXISTS acd.idx_timetables_context_lookup;
ALTER TABLE acd.timetable_conflicts DROP COLUMN IF EXISTS college_id;

DROP INDEX IF EXISTS acd.idx_timetable_entries_scope;
DROP INDEX IF EXISTS acd.idx_timetable_entries_grid;
ALTER TABLE acd.timetable_entries
  DROP COLUMN IF EXISTS legacy_room_label,
  DROP COLUMN IF EXISTS legacy_faculty_label,
  DROP COLUMN IF EXISTS period_slot_id,
  DROP COLUMN IF EXISTS college_id;

DROP INDEX IF EXISTS acd.uq_timetable_versions_one_published;
DROP INDEX IF EXISTS acd.uq_timetable_versions_no;
ALTER TABLE acd.timetable_versions
  DROP COLUMN IF EXISTS validation_summary,
  DROP COLUMN IF EXISTS period_template_id,
  DROP COLUMN IF EXISTS superseded_by_version_id,
  DROP COLUMN IF EXISTS superseded_at,
  DROP COLUMN IF EXISTS published_by,
  DROP COLUMN IF EXISTS college_id;

DROP TABLE IF EXISTS acd.timetable_idempotency_keys;
DROP TABLE IF EXISTS acd.timetable_period_slots;
DROP TABLE IF EXISTS acd.timetable_period_templates;

COMMIT;
