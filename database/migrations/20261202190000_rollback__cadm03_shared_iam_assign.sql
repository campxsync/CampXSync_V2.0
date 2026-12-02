-- Rollback: CADM-03 shared IAM assign/revoke (DEV only).

BEGIN;

DROP INDEX IF EXISTS cadm03.uq_cadm03_open_request_scope;

ALTER TABLE cadm03.assignment_requests DROP COLUMN IF EXISTS iam_assignment_id;

DROP FUNCTION IF EXISTS plat.cadm03_revoke_role(uuid, uuid, uuid);
DROP FUNCTION IF EXISTS plat.cadm03_assign_role(uuid, text, uuid, uuid, uuid, timestamptz, timestamptz, text);
DROP FUNCTION IF EXISTS cadm03.is_prohibited_cadm03_target(text);
DROP FUNCTION IF EXISTS cadm03.normalize_release_role(text);

DROP TABLE IF EXISTS cadm03.release_allowlist;

COMMIT;