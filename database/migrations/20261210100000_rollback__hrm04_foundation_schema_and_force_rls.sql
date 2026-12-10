-- Rollback for 20261210100000_hrm04_foundation_schema_and_force_rls.sql
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.

BEGIN;

DROP TRIGGER IF EXISTS trg_perf_snapshots_append_only ON hrm.perf_snapshots;
DROP FUNCTION IF EXISTS hrm.prevent_mutation_perf_snapshots();

DROP TABLE IF EXISTS hrm.perf_idempotency_keys CASCADE;
DROP TABLE IF EXISTS hrm.perf_snapshots CASCADE;
DROP TABLE IF EXISTS hrm.perf_pip CASCADE;
DROP TABLE IF EXISTS hrm.perf_calibration CASCADE;
DROP TABLE IF EXISTS hrm.perf_reviews CASCADE;
DROP TABLE IF EXISTS hrm.perf_appraisals CASCADE;
DROP TABLE IF EXISTS hrm.perf_goals CASCADE;
DROP TABLE IF EXISTS hrm.perf_delegations CASCADE;
DROP TABLE IF EXISTS hrm.perf_participants CASCADE;
DROP TABLE IF EXISTS hrm.perf_cycles CASCADE;

COMMIT;
