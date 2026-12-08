-- Rollback for 20261208180000_hrm01_foundation_schema_and_force_rls.sql
BEGIN;

DROP TABLE IF EXISTS hrm.employee_change_requests;
DROP TABLE IF EXISTS hrm.employee_idempotency_keys;
DROP TABLE IF EXISTS hrm.employee_document_refs;

DROP INDEX IF EXISTS hrm.uq_emp_assignments_active_primary;

ALTER TABLE hrm.employees DROP CONSTRAINT IF EXISTS ck_employees_status;
ALTER TABLE hrm.employees ADD CONSTRAINT ck_employees_status CHECK (
  status IN ('ACTIVE', 'ON_LEAVE', 'SUSPENDED', 'NOTICE_PERIOD', 'EXITED', 'RETIRED')
);

ALTER TABLE hrm.employees NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.designations NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.employee_assignments NO FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.employment_events NO FORCE ROW LEVEL SECURITY;
ALTER TABLE core.person_contacts NO FORCE ROW LEVEL SECURITY;
ALTER TABLE core.person_emergency_contacts NO FORCE ROW LEVEL SECURITY;
ALTER TABLE core.person_identifiers NO FORCE ROW LEVEL SECURITY;
ALTER TABLE core.person_qualifications NO FORCE ROW LEVEL SECURITY;
ALTER TABLE core.person_experience NO FORCE ROW LEVEL SECURITY;
ALTER TABLE core.addresses NO FORCE ROW LEVEL SECURITY;

COMMIT;
