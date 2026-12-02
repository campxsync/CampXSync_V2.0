-- CADM-03 B1 — link assignment requests to Registrar delegations (additive only)
ALTER TABLE cadm03.assignment_requests
  ADD COLUMN IF NOT EXISTS delegation_id uuid NULL
    REFERENCES cadm03.delegations(id);

CREATE INDEX IF NOT EXISTS idx_cadm03_requests_delegation
  ON cadm03.assignment_requests (delegation_id)
  WHERE delegation_id IS NOT NULL;