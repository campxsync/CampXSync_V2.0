-- Rollback: 20261207180000_cadm07_held_foundations.sql (DEV only)
BEGIN;

DROP FUNCTION IF EXISTS sec.get_published_control_for_college(uuid, uuid, uuid);
DROP FUNCTION IF EXISTS sec.list_published_controls_for_college(uuid, uuid, int, int);
DROP TABLE IF EXISTS sec.college_control_applicability;

DROP FUNCTION IF EXISTS audit.get_event_for_college(uuid, uuid, uuid);
DROP FUNCTION IF EXISTS audit.search_events_for_college(uuid, uuid, timestamptz, timestamptz, uuid, text, text, uuid, text, int, int);

DROP TABLE IF EXISTS cadm07.investigation_note;
DROP TABLE IF EXISTS cadm07.remediation_transition;
DROP TABLE IF EXISTS cadm07.remediation;
DROP TABLE IF EXISTS cadm07.evidence_review;
DROP TABLE IF EXISTS cadm07.evidence_submission;
DROP TABLE IF EXISTS cadm07.compliance_activity;
DROP TABLE IF EXISTS cadm07.authority_grant;
DROP SCHEMA IF EXISTS cadm07;

DELETE FROM iam.role_permissions rp
USING iam.permissions p
WHERE rp.permission_id = p.id AND p.code LIKE 'cadm07.%'
  AND p.code NOT IN (
    'cadm07.view', 'cadm07.search', 'cadm07.checklist.view',
    'cadm07.history.view-all', 'cadm07.history.view-own'
  );

DELETE FROM iam.role_template_permissions
WHERE permission_code LIKE 'cadm07.%'
  AND permission_code NOT IN (
    'cadm07.view', 'cadm07.search', 'cadm07.checklist.view',
    'cadm07.history.view-all', 'cadm07.history.view-own'
  );

DELETE FROM iam.permissions
WHERE code LIKE 'cadm07.%'
  AND code NOT IN (
    'cadm07.view', 'cadm07.search', 'cadm07.checklist.view',
    'cadm07.history.view-all', 'cadm07.history.view-own'
  )
  AND deleted_at IS NULL;

COMMIT;
