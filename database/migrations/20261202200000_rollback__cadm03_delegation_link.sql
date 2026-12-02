DROP INDEX IF EXISTS cadm03.idx_cadm03_requests_delegation;

ALTER TABLE cadm03.assignment_requests
  DROP COLUMN IF EXISTS delegation_id;