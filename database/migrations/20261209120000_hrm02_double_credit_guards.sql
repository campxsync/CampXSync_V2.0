-- HRM-02 Double-Credit Protection (US-009, US-030, US-055)
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.

BEGIN;

CREATE UNIQUE INDEX IF NOT EXISTS uq_leave_ledger_opening_balance_once
  ON hrm.leave_ledger (tenant_id, employee_id, leave_type_id, EXTRACT(YEAR FROM effective_date))
  WHERE entry_type IN ('OPENING', 'OPENING_BALANCE');

COMMIT;
