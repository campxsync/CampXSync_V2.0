-- Rollback for 20261209100000_hrm02_foundation_schema_and_force_rls.sql
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.

BEGIN;

DROP TRIGGER IF EXISTS trg_leave_ledger_append_only ON hrm.leave_ledger;
DROP TRIGGER IF EXISTS trg_leave_history_append_only ON hrm.leave_history;
DROP FUNCTION IF EXISTS hrm.prevent_leave_append_only_mutation();

DROP POLICY IF EXISTS leave_ledger_insert ON hrm.leave_ledger;
DROP POLICY IF EXISTS leave_applications_select ON hrm.leave_applications;

DROP TABLE IF EXISTS hrm.leave_idempotency_keys;
DROP TABLE IF EXISTS hrm.leave_history;
DROP TABLE IF EXISTS hrm.holiday_calendars;
DROP TABLE IF EXISTS hrm.leave_cancellations_modifications;
DROP TABLE IF EXISTS hrm.leave_delegations;
DROP TABLE IF EXISTS hrm.leave_approvals;
DROP TABLE IF EXISTS hrm.employee_leave_balances;
DROP TABLE IF EXISTS hrm.leave_entitlement_rules;
DROP TABLE IF EXISTS hrm.leave_policy_versions;

ALTER TABLE hrm.leave_types NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_policies NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_entitlements NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_applications NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_application_days NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.leave_ledger NO FORCE ROW LEVEL SECURITY;

COMMIT;
