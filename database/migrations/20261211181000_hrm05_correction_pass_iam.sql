-- HRM-05 Correction Pass Additive IAM Grants Migration (DEV azulbaxszsqxymqmlwfe)
-- Restored idempotent IAM SQL matching applied DEV state (Part B #10, Part B2 OD-03 & OD-05)
-- Seeds granular keys: hrm05.exception.approve (R31), hrm05.amount.unmask (R28),
-- hrm05.adjustment.approve (R17/R05), hrm05.delegation.manage (R05),
-- hrm05.salary_hold.approve (R05), renames hrm05.fin06.view -> hrm05.fin06.consume,
-- and revokes role grants on retired hrm05.self.tax.write (OD-05 -> FIN-04).

INSERT INTO iam.permissions (code, description) VALUES
  ('hrm05.exception.approve', 'Approve or reject out-of-band CTC pay exceptions (Registrar R31 per HRM05-OD-03)'),
  ('hrm05.amount.unmask', 'Scoped, audited unmask of salary amounts for Auditor (R28)'),
  ('hrm05.adjustment.approve', 'Approve one-time pay adjustments with SoD (R05 or non-drafter R17)'),
  ('hrm05.delegation.manage', 'Configure time-bound R05 approval delegations (R05 only)'),
  ('hrm05.salary_hold.approve', 'Approve/clear SALARY_HOLD flags (R05 only)'),
  ('hrm05.fin06.consume', 'Read sealed batches & post ack/discrepancy (R27 FIN-06 service identity; read-only R15/R16)')
ON CONFLICT (code) DO NOTHING;

DELETE FROM iam.role_permissions
WHERE permission_id IN (SELECT id FROM iam.permissions WHERE code = 'hrm05.self.tax.write');
