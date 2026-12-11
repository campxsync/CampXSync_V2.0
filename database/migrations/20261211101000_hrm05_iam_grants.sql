-- HRM-05 Payroll Fixation Service — Additive V1.1 14-Key IAM Grants & R27 SERVICE_CLIENT Role Template
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. Preserves all 8 legacy hrm05.* keys untouched.
-- Enforces D-RBAC-M12 & HRM05-OD-09: R04 (COLLEGE_ADMIN) & R08 (HOD) receive ONLY hrm05.self.read & hrm05.self.tax.write (0 admin grants).

BEGIN;

-- 1. Seed 14 additive V1.1 hrm05.* permission keys
INSERT INTO iam.permissions (code, module, resource, action, description)
VALUES
  ('hrm05.catalog.manage',  'hrm05', 'catalog',   'manage',  'Create/version/deactivate pay components, grades, templates, statutory slabs, increment policies, tax windows'),
  ('hrm05.catalog.read',    'hrm05', 'catalog',   'read',    'Read pay components, grades, templates, statutory slabs'),
  ('hrm05.fixation.write',  'hrm05', 'fixation',  'write',   'Draft, edit, preview, withdraw/cancel fixations, adjustments, bulk drafts, opening balances'),
  ('hrm05.fixation.review', 'hrm05', 'fixation',  'review',  'Stage-1 HR Manager review/verification before Principal approval'),
  ('hrm05.fixation.approve','hrm05', 'fixation',  'approve', 'Stage-2 Principal approval/rejection, pay-band exceptions, pre-seal reversal, SALARY_HOLD sign-off'),
  ('hrm05.fixation.read',   'hrm05', 'fixation',  'read',    'Read employee fixations and history within tenant/campus scope'),
  ('hrm05.statutory.write', 'hrm05', 'statutory', 'write',   'Manage effective-dated statutory profiles & verify/reject tax declarations'),
  ('hrm05.batch.manage',    'hrm05', 'batch',     'manage',  'Create, consolidate, seal, and pre-ack reopen monthly/supplementary batches'),
  ('hrm05.fin06.consume',   'hrm05', 'fin06',     'consume', 'Read sealed batches & post ack/discrepancy (R27 FIN-06 service identity; read-only R15/R16)'),
  ('hrm05.analytics.read',  'hrm05', 'analytics', 'read',    'Read k-anonymized grade/department compensation aggregates'),
  ('hrm05.audit.read',      'hrm05', 'audit',     'read',    'Read Shared Audit & fixation approval history (amounts masked by default)'),
  ('hrm05.f4.unmask',       'hrm05', 'f4',        'unmask',  'Audited reveal of masked F4 (UAN/ESIC) identifiers'),
  ('hrm05.self.read',       'hrm05', 'self',      'read',    'View own approved fixation, history, fixation letter, statutory profile'),
  ('hrm05.self.tax.write',  'hrm05', 'self.tax',  'write',   'Submit/update own annual tax declaration within active window')
ON CONFLICT (code) DO NOTHING;

-- 2. Add additive R27 SERVICE_CLIENT role template (for FIN-06 / HRM-08 service identities)
INSERT INTO iam.role_templates (code, name, catalogue_id, kind, scope_note)
VALUES ('SERVICE_CLIENT', 'Service / API Client', 'R27', 'service', 'Authenticated inter-service client (FIN-06 / HRM-08) with named owner & 90-day key expiry')
ON CONFLICT (code) DO NOTHING;

-- 3. Seed SERVICE_CLIENT role per active tenant (idempotent)
INSERT INTO iam.roles (tenant_id, code, name, description, is_system, status)
SELECT t.id, 'SERVICE_CLIENT', 'Service / API Client', 'R27 inter-service client role (FIN-06 / HRM-08)', true, 'ACTIVE'
FROM core.tenants t
WHERE t.deleted_at IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM iam.roles r WHERE r.tenant_id = t.id AND r.code = 'SERVICE_CLIENT' AND r.deleted_at IS NULL
  );

-- 4. Grant V1.1 permissions in iam.role_template_permissions
INSERT INTO iam.role_template_permissions (role_code, permission_code)
VALUES
  -- R17 HR_MANAGER
  ('HR_MANAGER', 'hrm05.catalog.manage'),
  ('HR_MANAGER', 'hrm05.catalog.read'),
  ('HR_MANAGER', 'hrm05.fixation.write'),
  ('HR_MANAGER', 'hrm05.fixation.review'),
  ('HR_MANAGER', 'hrm05.fixation.read'),
  ('HR_MANAGER', 'hrm05.statutory.write'),
  ('HR_MANAGER', 'hrm05.batch.manage'),
  ('HR_MANAGER', 'hrm05.analytics.read'),
  ('HR_MANAGER', 'hrm05.audit.read'),
  ('HR_MANAGER', 'hrm05.f4.unmask'),
  ('HR_MANAGER', 'hrm05.self.read'),
  ('HR_MANAGER', 'hrm05.self.tax.write'),
  -- R18 HR_OFFICER
  ('HR_OFFICER', 'hrm05.catalog.read'),
  ('HR_OFFICER', 'hrm05.fixation.write'),
  ('HR_OFFICER', 'hrm05.fixation.read'),
  ('HR_OFFICER', 'hrm05.statutory.write'),
  ('HR_OFFICER', 'hrm05.self.read'),
  ('HR_OFFICER', 'hrm05.self.tax.write'),
  -- R05 PRINCIPAL
  ('PRINCIPAL', 'hrm05.catalog.read'),
  ('PRINCIPAL', 'hrm05.fixation.approve'),
  ('PRINCIPAL', 'hrm05.fixation.read'),
  ('PRINCIPAL', 'hrm05.self.read'),
  ('PRINCIPAL', 'hrm05.self.tax.write'),
  -- R27 SERVICE_CLIENT (FIN-06 / HRM-08)
  ('SERVICE_CLIENT', 'hrm05.catalog.read'),
  ('SERVICE_CLIENT', 'hrm05.fin06.consume'),
  ('SERVICE_CLIENT', 'hrm05.analytics.read'),
  -- R28 AUDITOR
  ('AUDITOR', 'hrm05.audit.read'),
  ('AUDITOR', 'hrm05.f4.unmask'),
  ('AUDITOR', 'hrm05.self.read'),
  ('AUDITOR', 'hrm05.self.tax.write'),
  -- R15 FINANCE_MANAGER & R16 ACCOUNTANT (read-only handoff view + own self-service)
  ('FINANCE_MANAGER', 'hrm05.fin06.consume'),
  ('FINANCE_MANAGER', 'hrm05.self.read'),
  ('FINANCE_MANAGER', 'hrm05.self.tax.write'),
  ('ACCOUNTANT', 'hrm05.fin06.consume'),
  ('ACCOUNTANT', 'hrm05.self.read'),
  ('ACCOUNTANT', 'hrm05.self.tax.write'),
  -- Employee-linked self-service roles (incl. R04 COLLEGE_ADMIN & R08 HOD own-record ONLY per HRM05-OD-09; 0 admin grants)
  ('COLLEGE_ADMIN', 'hrm05.self.read'),
  ('COLLEGE_ADMIN', 'hrm05.self.tax.write'),
  ('HOD', 'hrm05.self.read'),
  ('HOD', 'hrm05.self.tax.write'),
  ('FACULTY', 'hrm05.self.read'),
  ('FACULTY', 'hrm05.self.tax.write'),
  ('DEAN', 'hrm05.self.read'),
  ('DEAN', 'hrm05.self.tax.write'),
  ('PROGRAM_COORDINATOR', 'hrm05.self.read'),
  ('PROGRAM_COORDINATOR', 'hrm05.self.tax.write'),
  ('REGISTRAR', 'hrm05.self.read'),
  ('REGISTRAR', 'hrm05.self.tax.write'),
  ('EMPLOYEE', 'hrm05.self.read'),
  ('EMPLOYEE', 'hrm05.self.tax.write'),
  ('VICE_PRINCIPAL', 'hrm05.self.read'),
  ('VICE_PRINCIPAL', 'hrm05.self.tax.write')
ON CONFLICT DO NOTHING;

-- 5. Propagate to iam.role_permissions across all active tenants
INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.role_template_permissions rtp ON rtp.role_code = r.code AND rtp.deleted_at IS NULL
JOIN iam.permissions p ON p.code = rtp.permission_code AND p.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND p.code IN (
    'hrm05.catalog.manage','hrm05.catalog.read','hrm05.fixation.write','hrm05.fixation.review',
    'hrm05.fixation.approve','hrm05.fixation.read','hrm05.statutory.write','hrm05.batch.manage',
    'hrm05.fin06.consume','hrm05.analytics.read','hrm05.audit.read','hrm05.f4.unmask',
    'hrm05.self.read','hrm05.self.tax.write'
  )
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

COMMIT;
