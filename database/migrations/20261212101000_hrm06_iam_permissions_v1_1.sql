-- HRM-06 Recruitment & Onboarding Service — Additive V1.1 17-Key IAM Grants & CANDIDATE (R40) Role Template
-- Target: DEV Supabase (azulbaxszsqxymqmlwfe) ONLY. Preserves all 11 legacy keys & legacy R30 GUEST untouched.
-- Gate G1 Approved: G1-2 & G1-3.

BEGIN;

-- 1. Seed 17 additive V1.1 hrm06.* permission keys (idempotent)
INSERT INTO iam.permissions (code, module, resource, action, description)
SELECT v.code, v.module, v.resource, v.action, v.description
FROM (VALUES
  ('hrm06.config.manage',            'hrm06', 'config',            'manage',   'Configure interview rubrics, offer templates, onboarding checklists, reason codes, form schemas'),
  ('hrm06.requisition.request',      'hrm06', 'requisition',       'request',  'Submit staffing requisitions (R08 HOD dept-scoped, R18, R17)'),
  ('hrm06.requisition.approve',      'hrm06', 'requisition',       'approve',  'Approve or reject staffing requisitions (R05 Principal)'),
  ('hrm06.posting.manage',           'hrm06', 'posting',           'manage',   'Publish, pause, and close INTERNAL/EXTERNAL/BOTH job postings'),
  ('hrm06.ats.manage',               'hrm06', 'ats',               'manage',   'Manage ATS pipeline, bulk shortlist/reject, walk-in import, merit ranking, candidate merge'),
  ('hrm06.ats.review',               'hrm06', 'ats',               'review',   'Department-scoped screening and shortlisting (R08 HOD)'),
  ('hrm06.interview.schedule',       'hrm06', 'interview',         'schedule', 'Schedule, reschedule, cancel interviews and issue external panelist tokens'),
  ('hrm06.interview.evaluate',       'hrm06', 'interview',         'evaluate', 'Submit mandatory COI declarations and blind interview scorecards for assigned rounds'),
  ('hrm06.offer.write',              'hrm06', 'offer',             'write',    'Draft, revise, and release approved job offers with atomic vacancy reservation'),
  ('hrm06.offer.approve',            'hrm06', 'offer',             'approve',  'Approve, reject, or withdraw offers under SoD (R05, or R06/R31 fallback when R05 was panelist)'),
  ('hrm06.onboarding.manage',        'hrm06', 'onboarding',        'manage',   'Verify pre-joining documents, record BGV status, manage onboarding cases'),
  ('hrm06.onboarding.task.complete', 'hrm06', 'onboarding.task',   'complete', 'Complete assigned campus readiness tasks (IT/Library/Facilities/HR)'),
  ('hrm06.onboarding.handoff',       'hrm06', 'onboarding',        'handoff',  'Confirm Day-1 join and trigger HRM-01 + HRM-05 handoffs (R17 HR Manager only)'),
  ('hrm06.readiness.read',           'hrm06', 'readiness',         'read',     'Read-only R2 campus onboarding readiness (R04 College Admin per D-RBAC-M12, HR, Principal)'),
  ('hrm06.analytics.read',           'hrm06', 'analytics',         'read',     'Consume anonymized recruitment funnel analytics and outbox relay (R27 HRM-08, R17)'),
  ('hrm06.audit.read',               'hrm06', 'audit',             'read',     'Read-only compliance trail, scorecards, approvals, and handoff logs with R4 masked (R28, R17)'),
  ('hrm06.candidate.self',           'hrm06', 'candidate',         'self',     'Self-service job applications, status tracking, offer acceptance, and joining form (CANDIDATE / internal)')
) AS v(code, module, resource, action, description)
WHERE NOT EXISTS (SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL);

-- 2. Add additive CANDIDATE role template (catalogue_id = R40, preserving legacy R30 GUEST untouched per G1-3)
INSERT INTO iam.role_templates (code, name, catalogue_id, kind, scope_note)
SELECT 'CANDIDATE', 'Recruitment Candidate', 'R40', 'candidate', 'External job applicant authenticated via Supabase Auth OTP (HRM-06 self-service; R30 alias accepted in HRM-06/Gateway)'
WHERE NOT EXISTS (SELECT 1 FROM iam.role_templates rt WHERE rt.code = 'CANDIDATE' AND rt.deleted_at IS NULL);

-- 3. Seed CANDIDATE role per active tenant (idempotent)
INSERT INTO iam.roles (tenant_id, code, name, description, is_system, status)
SELECT t.id, 'CANDIDATE', 'Recruitment Candidate', 'HRM-06 external candidate self-service role (R40 / R30 alias)', true, 'ACTIVE'
FROM core.tenants t
WHERE t.deleted_at IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM iam.roles r WHERE r.tenant_id = t.id AND r.code = 'CANDIDATE' AND r.deleted_at IS NULL
  );

-- 4. Grant V1.1 permissions in iam.role_template_permissions (idempotent)
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT v.role_code, v.permission_code
FROM (VALUES
  ('HR_MANAGER', 'hrm06.config.manage'),
  ('HR_MANAGER', 'hrm06.requisition.request'),
  ('HR_MANAGER', 'hrm06.posting.manage'),
  ('HR_MANAGER', 'hrm06.ats.manage'),
  ('HR_MANAGER', 'hrm06.interview.schedule'),
  ('HR_MANAGER', 'hrm06.offer.write'),
  ('HR_MANAGER', 'hrm06.onboarding.manage'),
  ('HR_MANAGER', 'hrm06.onboarding.task.complete'),
  ('HR_MANAGER', 'hrm06.onboarding.handoff'),
  ('HR_MANAGER', 'hrm06.readiness.read'),
  ('HR_MANAGER', 'hrm06.analytics.read'),
  ('HR_MANAGER', 'hrm06.audit.read'),
  ('HR_MANAGER', 'hrm06.candidate.self'),
  ('HR_OFFICER', 'hrm06.requisition.request'),
  ('HR_OFFICER', 'hrm06.posting.manage'),
  ('HR_OFFICER', 'hrm06.ats.manage'),
  ('HR_OFFICER', 'hrm06.interview.schedule'),
  ('HR_OFFICER', 'hrm06.offer.write'),
  ('HR_OFFICER', 'hrm06.onboarding.manage'),
  ('HR_OFFICER', 'hrm06.onboarding.task.complete'),
  ('HR_OFFICER', 'hrm06.readiness.read'),
  ('HR_OFFICER', 'hrm06.candidate.self'),
  ('PRINCIPAL', 'hrm06.requisition.approve'),
  ('PRINCIPAL', 'hrm06.offer.approve'),
  ('PRINCIPAL', 'hrm06.readiness.read'),
  ('PRINCIPAL', 'hrm06.candidate.self'),
  ('VICE_PRINCIPAL', 'hrm06.offer.approve'),
  ('VICE_PRINCIPAL', 'hrm06.candidate.self'),
  ('REGISTRAR', 'hrm06.offer.approve'),
  ('REGISTRAR', 'hrm06.candidate.self'),
  ('HOD', 'hrm06.requisition.request'),
  ('HOD', 'hrm06.ats.review'),
  ('HOD', 'hrm06.interview.evaluate'),
  ('HOD', 'hrm06.candidate.self'),
  ('FACULTY', 'hrm06.interview.evaluate'),
  ('FACULTY', 'hrm06.candidate.self'),
  ('COLLEGE_ADMIN', 'hrm06.readiness.read'),
  ('AUDITOR', 'hrm06.audit.read'),
  ('SERVICE_CLIENT', 'hrm06.analytics.read'),
  ('LIBRARIAN', 'hrm06.onboarding.task.complete'),
  ('LIBRARIAN', 'hrm06.candidate.self'),
  ('FACILITY_MANAGER', 'hrm06.onboarding.task.complete'),
  ('FACILITY_MANAGER', 'hrm06.candidate.self'),
  ('IAM_OPERATOR', 'hrm06.onboarding.task.complete'),
  ('IAM_OPERATOR', 'hrm06.candidate.self'),
  ('CANDIDATE', 'hrm06.candidate.self'),
  ('DEAN', 'hrm06.candidate.self'),
  ('PROGRAM_COORDINATOR', 'hrm06.candidate.self'),
  ('EMPLOYEE', 'hrm06.candidate.self')
) AS v(role_code, permission_code)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = v.role_code AND rtp.permission_code = v.permission_code AND rtp.deleted_at IS NULL
);

-- 5. Propagate to iam.role_permissions across all active tenants
INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.role_template_permissions rtp ON rtp.role_code = r.code AND rtp.deleted_at IS NULL
JOIN iam.permissions p ON p.code = rtp.permission_code AND p.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND p.code IN (
    'hrm06.config.manage','hrm06.requisition.request','hrm06.requisition.approve',
    'hrm06.posting.manage','hrm06.ats.manage','hrm06.ats.review',
    'hrm06.interview.schedule','hrm06.interview.evaluate','hrm06.offer.write',
    'hrm06.offer.approve','hrm06.onboarding.manage','hrm06.onboarding.task.complete',
    'hrm06.onboarding.handoff','hrm06.readiness.read','hrm06.analytics.read',
    'hrm06.audit.read','hrm06.candidate.self'
  )
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

COMMIT;
