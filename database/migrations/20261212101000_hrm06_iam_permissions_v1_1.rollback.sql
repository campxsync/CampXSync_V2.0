-- Rollback for 20261212101000_hrm06_iam_permissions_v1_1.sql
BEGIN;
DELETE FROM iam.role_permissions
WHERE permission_id IN (
  SELECT id FROM iam.permissions
  WHERE code IN (
    'hrm06.config.manage','hrm06.requisition.request','hrm06.requisition.approve',
    'hrm06.posting.manage','hrm06.ats.manage','hrm06.ats.review',
    'hrm06.interview.schedule','hrm06.interview.evaluate','hrm06.offer.write',
    'hrm06.offer.approve','hrm06.onboarding.manage','hrm06.onboarding.task.complete',
    'hrm06.onboarding.handoff','hrm06.readiness.read','hrm06.analytics.read',
    'hrm06.audit.read','hrm06.candidate.self'
  )
);

DELETE FROM iam.role_template_permissions
WHERE permission_code IN (
  'hrm06.config.manage','hrm06.requisition.request','hrm06.requisition.approve',
  'hrm06.posting.manage','hrm06.ats.manage','hrm06.ats.review',
  'hrm06.interview.schedule','hrm06.interview.evaluate','hrm06.offer.write',
  'hrm06.offer.approve','hrm06.onboarding.manage','hrm06.onboarding.task.complete',
  'hrm06.onboarding.handoff','hrm06.readiness.read','hrm06.analytics.read',
  'hrm06.audit.read','hrm06.candidate.self'
);

DELETE FROM iam.permissions
WHERE code IN (
  'hrm06.config.manage','hrm06.requisition.request','hrm06.requisition.approve',
  'hrm06.posting.manage','hrm06.ats.manage','hrm06.ats.review',
  'hrm06.interview.schedule','hrm06.interview.evaluate','hrm06.offer.write',
  'hrm06.offer.approve','hrm06.onboarding.manage','hrm06.onboarding.task.complete',
  'hrm06.onboarding.handoff','hrm06.readiness.read','hrm06.analytics.read',
  'hrm06.audit.read','hrm06.candidate.self'
);

DELETE FROM iam.roles WHERE code = 'CANDIDATE';
DELETE FROM iam.role_templates WHERE code = 'CANDIDATE' AND catalogue_id = 'R40';
COMMIT;
