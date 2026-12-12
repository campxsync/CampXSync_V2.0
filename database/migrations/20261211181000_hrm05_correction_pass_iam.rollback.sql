-- Rollback for 20261211181000_hrm05_correction_pass_iam.sql (DEV only)
DELETE FROM iam.role_permissions
WHERE permission_id IN (
  SELECT id FROM iam.permissions
  WHERE code IN (
    'hrm05.exception.approve',
    'hrm05.amount.unmask',
    'hrm05.adjustment.approve',
    'hrm05.delegation.manage',
    'hrm05.salary_hold.approve'
  )
);
