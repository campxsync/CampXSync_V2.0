-- Rollback for 20261211101000_hrm05_iam_grants.sql
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. Preserves all 8 pre-existing legacy hrm05.* keys untouched.

BEGIN;

DELETE FROM iam.role_permissions
WHERE permission_id IN (
  SELECT id FROM iam.permissions
  WHERE code IN (
    'hrm05.catalog.manage','hrm05.catalog.read','hrm05.fixation.write','hrm05.fixation.review',
    'hrm05.fixation.approve','hrm05.fixation.read','hrm05.statutory.write','hrm05.batch.manage',
    'hrm05.fin06.consume','hrm05.analytics.read','hrm05.audit.read','hrm05.f4.unmask',
    'hrm05.self.read','hrm05.self.tax.write'
  )
);

DELETE FROM iam.role_template_permissions
WHERE permission_code IN (
  'hrm05.catalog.manage','hrm05.catalog.read','hrm05.fixation.write','hrm05.fixation.review',
  'hrm05.fixation.approve','hrm05.fixation.read','hrm05.statutory.write','hrm05.batch.manage',
  'hrm05.fin06.consume','hrm05.analytics.read','hrm05.audit.read','hrm05.f4.unmask',
  'hrm05.self.read','hrm05.self.tax.write'
);

DELETE FROM iam.permissions
WHERE code IN (
  'hrm05.catalog.manage','hrm05.catalog.read','hrm05.fixation.write','hrm05.fixation.review',
  'hrm05.fixation.approve','hrm05.fixation.read','hrm05.statutory.write','hrm05.batch.manage',
  'hrm05.fin06.consume','hrm05.analytics.read','hrm05.audit.read','hrm05.f4.unmask',
  'hrm05.self.read','hrm05.self.tax.write'
);

DELETE FROM iam.roles WHERE code = 'SERVICE_CLIENT' AND description LIKE 'R27 inter-service client role%';
DELETE FROM iam.role_templates WHERE code = 'SERVICE_CLIENT' AND catalogue_id = 'R27';

COMMIT;
