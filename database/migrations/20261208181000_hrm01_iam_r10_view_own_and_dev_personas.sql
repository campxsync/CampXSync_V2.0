-- HRM-01 IAM Additive Grant (hrm01.view.own for R10 FACULTY) & Synthetic DEV Personas (R17, R18)
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY.

BEGIN;

-- 1. Grant hrm01.view.own to FACULTY (R10) in role_template_permissions & role_permissions
INSERT INTO iam.role_template_permissions (role_code, permission_code)
VALUES ('FACULTY', 'hrm01.view.own')
ON CONFLICT DO NOTHING;

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
CROSS JOIN iam.permissions p
WHERE r.code = 'FACULTY'
  AND r.deleted_at IS NULL
  AND p.code = 'hrm01.view.own'
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.tenant_id = r.tenant_id AND rp.role_id = r.id AND rp.permission_id = p.id
  );

-- 2. Seed synthetic DEV personas for HR_MANAGER (R17) and HR_OFFICER (R18) in the primary DEV tenant
-- Uses the tenant of existing DEV hrm.employees rows
WITH dev_ctx AS (
  SELECT tenant_id, college_id, department_id
  FROM hrm.employees
  WHERE deleted_at IS NULL
  ORDER BY created_at ASC
  LIMIT 1
),
ins_p17 AS (
  INSERT INTO core.persons (id, tenant_id, first_name, last_name, display_name, primary_email, status)
  SELECT '11111111-1111-4111-8111-000000000117'::uuid, tenant_id, 'Synth', 'HR Manager', 'SYNTH-HRM01 HR Manager', 'synth.hrm01.r17@demo.campxsync.test', 'ACTIVE'
  FROM dev_ctx
  ON CONFLICT (id) DO NOTHING
  RETURNING id, tenant_id
),
ins_p18 AS (
  INSERT INTO core.persons (id, tenant_id, first_name, last_name, display_name, primary_email, status)
  SELECT '11111111-1111-4111-8111-000000000118'::uuid, tenant_id, 'Synth', 'HR Officer', 'SYNTH-HRM01 HR Officer', 'synth.hrm01.r18@demo.campxsync.test', 'ACTIVE'
  FROM dev_ctx
  ON CONFLICT (id) DO NOTHING
  RETURNING id, tenant_id
),
ins_u17 AS (
  INSERT INTO iam.user_profiles (id, tenant_id, person_id, college_id, email, full_name, status)
  SELECT '22222222-2222-4222-8222-000000000117'::uuid, tenant_id, '11111111-1111-4111-8111-000000000117'::uuid, college_id, 'synth.hrm01.r17@demo.campxsync.test', 'SYNTH-HRM01 HR Manager', 'ACTIVE'
  FROM dev_ctx
  ON CONFLICT (id) DO NOTHING
),
ins_u18 AS (
  INSERT INTO iam.user_profiles (id, tenant_id, person_id, college_id, email, full_name, status)
  SELECT '22222222-2222-4222-8222-000000000118'::uuid, tenant_id, '11111111-1111-4111-8111-000000000118'::uuid, college_id, 'synth.hrm01.r18@demo.campxsync.test', 'SYNTH-HRM01 HR Officer', 'ACTIVE'
  FROM dev_ctx
  ON CONFLICT (id) DO NOTHING
),
ins_ra17 AS (
  INSERT INTO iam.role_assignments (tenant_id, user_id, role_id, college_id)
  SELECT d.tenant_id, '22222222-2222-4222-8222-000000000117'::uuid, r.id, d.college_id
  FROM dev_ctx d
  JOIN iam.roles r ON r.tenant_id = d.tenant_id AND r.code = 'HR_MANAGER' AND r.deleted_at IS NULL
  WHERE NOT EXISTS (
    SELECT 1 FROM iam.role_assignments ra
    WHERE ra.tenant_id = d.tenant_id AND ra.user_id = '22222222-2222-4222-8222-000000000117'::uuid AND ra.role_id = r.id AND ra.deleted_at IS NULL
  )
),
ins_ra18 AS (
  INSERT INTO iam.role_assignments (tenant_id, user_id, role_id, college_id)
  SELECT d.tenant_id, '22222222-2222-4222-8222-000000000118'::uuid, r.id, d.college_id
  FROM dev_ctx d
  JOIN iam.roles r ON r.tenant_id = d.tenant_id AND r.code = 'HR_OFFICER' AND r.deleted_at IS NULL
  WHERE NOT EXISTS (
    SELECT 1 FROM iam.role_assignments ra
    WHERE ra.tenant_id = d.tenant_id AND ra.user_id = '22222222-2222-4222-8222-000000000118'::uuid AND ra.role_id = r.id AND ra.deleted_at IS NULL
  )
)
INSERT INTO hrm.employees (id, tenant_id, person_id, college_id, department_id, employee_no, employment_type, staff_category, status)
SELECT '33333333-3333-4333-8333-000000000117'::uuid, tenant_id, '11111111-1111-4111-8111-000000000117'::uuid, college_id, department_id, 'SYNTH-HRM01-R17', 'PERMANENT', 'ADMIN', 'ACTIVE'
FROM dev_ctx
ON CONFLICT (id) DO NOTHING;

WITH dev_ctx AS (
  SELECT tenant_id, college_id, department_id
  FROM hrm.employees
  WHERE deleted_at IS NULL AND employee_no NOT LIKE 'SYNTH-%'
  ORDER BY created_at ASC
  LIMIT 1
)
INSERT INTO hrm.employees (id, tenant_id, person_id, college_id, department_id, employee_no, employment_type, staff_category, status)
SELECT '33333333-3333-4333-8333-000000000118'::uuid, tenant_id, '11111111-1111-4111-8111-000000000118'::uuid, college_id, department_id, 'SYNTH-HRM01-R18', 'PERMANENT', 'ADMIN', 'ACTIVE'
FROM dev_ctx
ON CONFLICT (id) DO NOTHING;

COMMIT;
