-- ============================================================================
-- Rollback:  20261214123000_hrm08_rbac_14_canonical_permissions.rollback.sql
-- Reverses:  20261214123000_hrm08_rbac_14_canonical_permissions.sql
-- Note:      Removes ONLY the 14 canonical hrm08.* keys added by this migration
--            and preserves the 6 pre-existing legacy hrm08.* keys untouched.
-- ============================================================================

BEGIN;

DELETE FROM iam.role_permissions
WHERE permission_id IN (
  SELECT id FROM iam.permissions
  WHERE code IN (
    'hrm08.kpi.manage',
    'hrm08.policy.manage',
    'hrm08.report_def.manage',
    'hrm08.governance.approve',
    'hrm08.dashboard.read',
    'hrm08.dashboard.read_sensitive',
    'hrm08.self.read',
    'hrm08.report.statutory',
    'hrm08.report.export',
    'hrm08.schedule.manage',
    'hrm08.sync.trigger',
    'hrm08.intelligence.consume',
    'hrm08.institutional_reporting.consume',
    'hrm08.audit.read'
  )
);

DELETE FROM iam.role_template_permissions
WHERE permission_code IN (
  'hrm08.kpi.manage',
  'hrm08.policy.manage',
  'hrm08.report_def.manage',
  'hrm08.governance.approve',
  'hrm08.dashboard.read',
  'hrm08.dashboard.read_sensitive',
  'hrm08.self.read',
  'hrm08.report.statutory',
  'hrm08.report.export',
  'hrm08.schedule.manage',
  'hrm08.sync.trigger',
  'hrm08.intelligence.consume',
  'hrm08.institutional_reporting.consume',
  'hrm08.audit.read'
);

DELETE FROM iam.permissions
WHERE code IN (
  'hrm08.kpi.manage',
  'hrm08.policy.manage',
  'hrm08.report_def.manage',
  'hrm08.governance.approve',
  'hrm08.dashboard.read',
  'hrm08.dashboard.read_sensitive',
  'hrm08.self.read',
  'hrm08.report.statutory',
  'hrm08.report.export',
  'hrm08.schedule.manage',
  'hrm08.sync.trigger',
  'hrm08.intelligence.consume',
  'hrm08.institutional_reporting.consume',
  'hrm08.audit.read'
);

COMMIT;
