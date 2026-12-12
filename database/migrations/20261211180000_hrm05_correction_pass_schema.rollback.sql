-- Rollback for 20261211180000_hrm05_correction_pass_schema.sql (DEV only)
DROP TRIGGER IF EXISTS trg_salary_fixations_immutable_amounts ON hrm.salary_fixations;
DROP FUNCTION IF EXISTS hrm.prevent_approved_fixation_amount_mutation();
DROP TABLE IF EXISTS hrm.batch_seal_exclusions;
ALTER TABLE hrm.fixation_snapshots
  DROP COLUMN IF EXISTS statutory_rate_version_ref,
  DROP COLUMN IF EXISTS exit_date,
  DROP COLUMN IF EXISTS join_date,
  DROP COLUMN IF EXISTS structure_segments_json;
ALTER TABLE hrm.payroll_fixation_batches
  DROP COLUMN IF EXISTS voided_by,
  DROP COLUMN IF EXISTS voided_at,
  DROP COLUMN IF EXISTS is_voided;
