-- Rollback for 20261211100000_hrm05_foundation_schema_and_force_rls.sql
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. Preserves all pre-existing hrm.* and pay.* tables.

BEGIN;

DROP TRIGGER IF EXISTS trg_batch_acknowledgements_append_only ON hrm.batch_acknowledgements;
DROP FUNCTION IF EXISTS hrm.prevent_mutation_batch_acknowledgements();
DROP TRIGGER IF EXISTS trg_fixation_snapshots_append_only ON hrm.fixation_snapshots;
DROP FUNCTION IF EXISTS hrm.prevent_mutation_fixation_snapshots();

DROP TABLE IF EXISTS
  hrm.batch_acknowledgements,
  hrm.fixation_snapshots,
  hrm.payroll_fixation_batches,
  hrm.upstream_input_snapshots,
  hrm.approval_delegations,
  hrm.pay_adjustments,
  hrm.tax_declarations,
  hrm.tax_declaration_windows,
  hrm.statutory_profiles,
  hrm.salary_fixation_items,
  hrm.salary_fixations,
  hrm.increment_policies,
  hrm.statutory_slabs,
  hrm.pay_grade_templates,
  hrm.pay_grades,
  hrm.pay_components
CASCADE;

COMMIT;
