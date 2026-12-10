-- Rollback for 20261209120000_hrm02_double_credit_guards.sql
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.

BEGIN;

DROP INDEX IF EXISTS hrm.uq_leave_ledger_opening_balance_once;

COMMIT;
