-- HRM-01 Foundation Schema, Constraints & FORCE ROW LEVEL SECURITY
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. Preserves existing hrm.employees (3) and core.persons (22) rows.

BEGIN;

-- 1. Expand hrm.employees status constraint per HRM01-OD-03
ALTER TABLE hrm.employees DROP CONSTRAINT IF EXISTS ck_employees_status;
ALTER TABLE hrm.employees ADD CONSTRAINT ck_employees_status CHECK (
  status IN (
    'DRAFT',
    'PENDING_VERIFICATION',
    'ACTIVE',
    'PROBATION',
    'ON_LEAVE',
    'SUSPENDED',
    'NOTICE_PERIOD',
    'EXITED',
    'RETIRED',
    'DECEASED',
    'ARCHIVED'
  )
);

-- 2. Partial unique index preventing overlapping open PRIMARY assignments (US-037)
CREATE UNIQUE INDEX IF NOT EXISTS uq_emp_assignments_active_primary
  ON hrm.employee_assignments (tenant_id, employee_id)
  WHERE assignment_type = 'PRIMARY' AND effective_to IS NULL AND deleted_at IS NULL;

-- 3. Employee Document Metadata References (US-031, US-032 — zero BLOB/bytea payloads)
CREATE TABLE IF NOT EXISTS hrm.employee_document_refs (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  employee_id uuid NOT NULL,
  college_id uuid NOT NULL,
  document_id uuid NOT NULL,
  document_type text NOT NULL,
  title text,
  issue_date date,
  expiry_date date,
  verification_status text NOT NULL DEFAULT 'PENDING',
  verified_by uuid,
  verified_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz,
  CONSTRAINT ck_emp_doc_refs_verif CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED', 'EXPIRED')),
  CONSTRAINT fk_emp_doc_refs_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id),
  CONSTRAINT fk_emp_doc_refs_employee FOREIGN KEY (tenant_id, employee_id) REFERENCES hrm.employees(tenant_id, id)
);

CREATE INDEX IF NOT EXISTS ix_emp_doc_refs_tenant_employee
  ON hrm.employee_document_refs (tenant_id, employee_id) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_emp_doc_refs_tenant_doc
  ON hrm.employee_document_refs (tenant_id, employee_id, document_id) WHERE deleted_at IS NULL;

-- 4. Idempotency Keys (US-024)
CREATE TABLE IF NOT EXISTS hrm.employee_idempotency_keys (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  idempotency_key text NOT NULL,
  actor_id uuid NOT NULL,
  request_method text NOT NULL,
  request_path text NOT NULL,
  request_hash text NOT NULL,
  response_status integer NOT NULL,
  response_body jsonb NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL DEFAULT (now() + interval '24 hours'),
  CONSTRAINT uq_emp_idempotency_key UNIQUE (tenant_id, idempotency_key, request_method, request_path),
  CONSTRAINT fk_emp_idempotency_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id)
);

CREATE INDEX IF NOT EXISTS ix_emp_idempotency_expires
  ON hrm.employee_idempotency_keys (expires_at);

-- 5. Dual-Control Change Requests (US-019, US-033, US-041, HRM01-OD-06)
CREATE TABLE IF NOT EXISTS hrm.employee_change_requests (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL DEFAULT core.current_tenant_id(),
  employee_id uuid NOT NULL,
  college_id uuid NOT NULL,
  request_type text NOT NULL,
  payload jsonb NOT NULL,
  reason_code text NOT NULL,
  reason_detail text,
  effective_date date,
  status text NOT NULL DEFAULT 'PENDING',
  requester_id uuid NOT NULL,
  approver_id uuid,
  decision_note text,
  decided_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  row_version integer NOT NULL DEFAULT 1,
  CONSTRAINT ck_emp_cr_type CHECK (request_type IN ('IDENTITY_CORRECTION', 'STATUS_TRANSITION', 'TRANSFER_PROMOTION')),
  CONSTRAINT ck_emp_cr_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
  CONSTRAINT ck_emp_cr_sod CHECK (approver_id IS NULL OR approver_id <> requester_id),
  CONSTRAINT fk_emp_cr_tenant FOREIGN KEY (tenant_id) REFERENCES core.tenants(id),
  CONSTRAINT fk_emp_cr_employee FOREIGN KEY (tenant_id, employee_id) REFERENCES hrm.employees(tenant_id, id)
);

CREATE INDEX IF NOT EXISTS ix_emp_cr_tenant_employee_status
  ON hrm.employee_change_requests (tenant_id, employee_id, status);

-- 6. Enable + FORCE ROW LEVEL SECURITY on all HRM-01 and core.person_* tables (US-004)
ALTER TABLE hrm.employees ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.employees FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.designations ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.designations FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.employee_assignments ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.employee_assignments FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.employment_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.employment_events FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.employee_document_refs ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.employee_document_refs FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.employee_idempotency_keys ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.employee_idempotency_keys FORCE ROW LEVEL SECURITY;
ALTER TABLE hrm.employee_change_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE hrm.employee_change_requests FORCE ROW LEVEL SECURITY;

ALTER TABLE core.person_contacts ENABLE ROW LEVEL SECURITY;
ALTER TABLE core.person_contacts FORCE ROW LEVEL SECURITY;
ALTER TABLE core.person_emergency_contacts ENABLE ROW LEVEL SECURITY;
ALTER TABLE core.person_emergency_contacts FORCE ROW LEVEL SECURITY;
ALTER TABLE core.person_identifiers ENABLE ROW LEVEL SECURITY;
ALTER TABLE core.person_identifiers FORCE ROW LEVEL SECURITY;
ALTER TABLE core.person_qualifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE core.person_qualifications FORCE ROW LEVEL SECURITY;
ALTER TABLE core.person_experience ENABLE ROW LEVEL SECURITY;
ALTER TABLE core.person_experience FORCE ROW LEVEL SECURITY;
ALTER TABLE core.addresses ENABLE ROW LEVEL SECURITY;
ALTER TABLE core.addresses FORCE ROW LEVEL SECURITY;

-- 7. RLS Policies for new HRM-01 tables (fail-closed on tenant_id = core.current_tenant_id())
DROP POLICY IF EXISTS emp_doc_refs_select ON hrm.employee_document_refs;
CREATE POLICY emp_doc_refs_select ON hrm.employee_document_refs FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm01.view.all'))
      OR college_id IN (SELECT unnest(iam.perm_colleges('hrm01.view.all')))
      OR employee_id IN (SELECT core.employees_in_scope('hrm01.view.all', false))
      OR employee_id = (SELECT core.current_employee_id())
    )
  );

DROP POLICY IF EXISTS emp_doc_refs_insert ON hrm.employee_document_refs;
CREATE POLICY emp_doc_refs_insert ON hrm.employee_document_refs FOR INSERT TO authenticated
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm01.write'))
      OR college_id IN (SELECT unnest(iam.perm_colleges('hrm01.write')))
      OR employee_id IN (SELECT core.employees_in_scope('hrm01.write', true))
    )
  );

DROP POLICY IF EXISTS emp_doc_refs_update ON hrm.employee_document_refs;
CREATE POLICY emp_doc_refs_update ON hrm.employee_document_refs FOR UPDATE TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm01.write'))
      OR college_id IN (SELECT unnest(iam.perm_colleges('hrm01.write')))
      OR employee_id IN (SELECT core.employees_in_scope('hrm01.write', true))
    )
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm01.write'))
      OR college_id IN (SELECT unnest(iam.perm_colleges('hrm01.write')))
      OR employee_id IN (SELECT core.employees_in_scope('hrm01.write', true))
    )
  );

DROP POLICY IF EXISTS emp_idempotency_select ON hrm.employee_idempotency_keys;
CREATE POLICY emp_idempotency_select ON hrm.employee_idempotency_keys FOR SELECT TO authenticated
  USING (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS emp_idempotency_insert ON hrm.employee_idempotency_keys;
CREATE POLICY emp_idempotency_insert ON hrm.employee_idempotency_keys FOR INSERT TO authenticated
  WITH CHECK (tenant_id = (SELECT core.current_tenant_id()));

DROP POLICY IF EXISTS emp_cr_select ON hrm.employee_change_requests;
CREATE POLICY emp_cr_select ON hrm.employee_change_requests FOR SELECT TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm01.view.all'))
      OR college_id IN (SELECT unnest(iam.perm_colleges('hrm01.view.all')))
      OR employee_id = (SELECT core.current_employee_id())
    )
  );

DROP POLICY IF EXISTS emp_cr_insert ON hrm.employee_change_requests;
CREATE POLICY emp_cr_insert ON hrm.employee_change_requests FOR INSERT TO authenticated
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm01.write'))
      OR college_id IN (SELECT unnest(iam.perm_colleges('hrm01.write')))
    )
  );

DROP POLICY IF EXISTS emp_cr_update ON hrm.employee_change_requests;
CREATE POLICY emp_cr_update ON hrm.employee_change_requests FOR UPDATE TO authenticated
  USING (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm01.manage'))
      OR college_id IN (SELECT unnest(iam.perm_colleges('hrm01.manage')))
    )
  )
  WITH CHECK (
    tenant_id = (SELECT core.current_tenant_id())
    AND (
      (SELECT iam.perm_all('hrm01.manage'))
      OR college_id IN (SELECT unnest(iam.perm_colleges('hrm01.manage')))
    )
  );

COMMIT;
