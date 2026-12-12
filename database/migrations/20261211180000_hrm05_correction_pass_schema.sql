-- HRM-05 Correction Pass Additive Schema Migration (DEV azulbaxszsqxymqmlwfe)
-- Restored idempotent DDL matching applied DEV state (Part B #6, #7, #8, #9)

-- 1. Batch voiding metadata (Part B #6)
ALTER TABLE hrm.payroll_fixation_batches
  ADD COLUMN IF NOT EXISTS is_voided BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS voided_at TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS voided_by UUID;

-- 2. Mid-month structure segments, join/exit dates, nullable FIN-06 rate ref (Part B #7, OD-01)
ALTER TABLE hrm.fixation_snapshots
  ADD COLUMN IF NOT EXISTS structure_segments_json JSONB NOT NULL DEFAULT '[]'::jsonb,
  ADD COLUMN IF NOT EXISTS join_date DATE,
  ADD COLUMN IF NOT EXISTS exit_date DATE,
  ADD COLUMN IF NOT EXISTS statutory_rate_version_ref TEXT;

-- 3. Principal-approved seal exclusion list (Part B #9)
CREATE TABLE IF NOT EXISTS hrm.batch_seal_exclusions (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id UUID NOT NULL,
  campus_id UUID NOT NULL,
  pay_period TEXT NOT NULL,
  employee_id UUID NOT NULL,
  reason TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'ROLLED_OVER')),
  requested_by UUID NOT NULL,
  approved_by UUID,
  approved_at TIMESTAMPTZ,
  rolled_to_batch_id UUID,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by UUID,
  updated_by UUID,
  row_version INTEGER NOT NULL DEFAULT 1
);

ALTER TABLE hrm.batch_seal_exclusions ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.batch_seal_exclusions FORCE ROW LEVEL SECURITY;

-- 4. Immutable approved fixation amounts & line-items trigger (Part B #8)
CREATE OR REPLACE FUNCTION hrm.prevent_approved_fixation_amount_mutation()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
  IF OLD.status = 'APPROVED' AND (
       NEW.gross_monthly IS DISTINCT FROM OLD.gross_monthly
    OR NEW.total_ctc_monthly IS DISTINCT FROM OLD.total_ctc_monthly
    OR NEW.total_ctc_annual IS DISTINCT FROM OLD.total_ctc_annual
  ) THEN
    RAISE EXCEPTION 'Approved salary fixation amounts are immutable (Part B #8)' USING ERRCODE = '42501';
  END IF;
  RETURN NEW;
END;
$$;
