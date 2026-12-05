-- DEV-only (azulbaxszsqxymqmlwfe) demo persona profile/role links

INSERT INTO iam.user_profiles (
  id, tenant_id, college_id, email, full_name, username, status, preferences, created_at, updated_at, row_version
) VALUES (
  'd02a0000-0000-4000-8000-000000000002'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  NULL,
  'system.admin@campx-demo.test',
  '[DEMO] System Admin (R02)',
  'system.admin@campx-demo.test',
  'ACTIVE',
  '{"campx_synthetic":true,"demo":true,"seed":"demo_personas_2026_12_05","r_code":"R02"}'::jsonb,
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  email = EXCLUDED.email,
  full_name = EXCLUDED.full_name,
  college_id = COALESCE(EXCLUDED.college_id, iam.user_profiles.college_id),
  preferences = COALESCE(iam.user_profiles.preferences, '{}'::jsonb) || EXCLUDED.preferences,
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();


INSERT INTO plat.platform_admins (
  id, user_id, full_name, role_code, status, created_at, updated_at, row_version
) VALUES (
  'd02a0000-0000-4000-8000-00000000b002'::uuid,
  'd02a0000-0000-4000-8000-000000000002'::uuid,
  '[DEMO] System Admin (R02)',
  'SYSTEM_ADMIN',
  'ACTIVE',
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  user_id = EXCLUDED.user_id,
  full_name = EXCLUDED.full_name,
  role_code = 'SYSTEM_ADMIN',
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();


INSERT INTO iam.user_profiles (
  id, tenant_id, college_id, email, full_name, username, status, preferences, created_at, updated_at, row_version
) VALUES (
  'd07a0000-0000-4000-8000-000000000007'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  'dean@campx-demo.test',
  '[DEMO] Dean (R07)',
  'dean@campx-demo.test',
  'ACTIVE',
  '{"campx_synthetic":true,"demo":true,"seed":"demo_personas_2026_12_05","r_code":"R07"}'::jsonb,
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  email = EXCLUDED.email,
  full_name = EXCLUDED.full_name,
  college_id = COALESCE(EXCLUDED.college_id, iam.user_profiles.college_id),
  preferences = COALESCE(iam.user_profiles.preferences, '{}'::jsonb) || EXCLUDED.preferences,
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();


INSERT INTO iam.role_assignments (
  id, tenant_id, user_id, role_id, college_id, valid_from, created_at, updated_at, row_version
)
SELECT
  'd07a0000-0000-4000-8000-00000000a007'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'd07a0000-0000-4000-8000-000000000007'::uuid,
  'dfdf96a6-1dd0-40ca-b56a-744f7ee1dafa'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  CURRENT_DATE,
  now(), now(), 1
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_assignments ra
  WHERE ra.user_id = 'd07a0000-0000-4000-8000-000000000007'::uuid
    AND ra.role_id = 'dfdf96a6-1dd0-40ca-b56a-744f7ee1dafa'::uuid
    AND ra.deleted_at IS NULL
);


INSERT INTO iam.user_profiles (
  id, tenant_id, college_id, email, full_name, username, status, preferences, created_at, updated_at, row_version
) VALUES (
  'd09a0000-0000-4000-8000-000000000009'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  'program.coordinator@campx-demo.test',
  '[DEMO] Program Coordinator (R09)',
  'program.coordinator@campx-demo.test',
  'ACTIVE',
  '{"campx_synthetic":true,"demo":true,"seed":"demo_personas_2026_12_05","r_code":"R09"}'::jsonb,
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  email = EXCLUDED.email,
  full_name = EXCLUDED.full_name,
  college_id = COALESCE(EXCLUDED.college_id, iam.user_profiles.college_id),
  preferences = COALESCE(iam.user_profiles.preferences, '{}'::jsonb) || EXCLUDED.preferences,
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();


INSERT INTO iam.role_assignments (
  id, tenant_id, user_id, role_id, college_id, valid_from, created_at, updated_at, row_version
)
SELECT
  'd09a0000-0000-4000-8000-00000000a009'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'd09a0000-0000-4000-8000-000000000009'::uuid,
  '2d4f6213-6fdd-46b0-837f-64bf31b9ff72'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  CURRENT_DATE,
  now(), now(), 1
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_assignments ra
  WHERE ra.user_id = 'd09a0000-0000-4000-8000-000000000009'::uuid
    AND ra.role_id = '2d4f6213-6fdd-46b0-837f-64bf31b9ff72'::uuid
    AND ra.deleted_at IS NULL
);


INSERT INTO iam.user_profiles (
  id, tenant_id, college_id, email, full_name, username, status, preferences, created_at, updated_at, row_version
) VALUES (
  'd24a0000-0000-4000-8000-000000000024'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  'facility.manager@campx-demo.test',
  '[DEMO] Facility Manager (R24)',
  'facility.manager@campx-demo.test',
  'ACTIVE',
  '{"campx_synthetic":true,"demo":true,"seed":"demo_personas_2026_12_05","r_code":"R24"}'::jsonb,
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  email = EXCLUDED.email,
  full_name = EXCLUDED.full_name,
  college_id = COALESCE(EXCLUDED.college_id, iam.user_profiles.college_id),
  preferences = COALESCE(iam.user_profiles.preferences, '{}'::jsonb) || EXCLUDED.preferences,
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();


INSERT INTO iam.role_assignments (
  id, tenant_id, user_id, role_id, college_id, valid_from, created_at, updated_at, row_version
)
SELECT
  'd24a0000-0000-4000-8000-00000000a024'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'd24a0000-0000-4000-8000-000000000024'::uuid,
  'a63be054-7977-459d-b523-f28d1729dfd1'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  CURRENT_DATE,
  now(), now(), 1
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_assignments ra
  WHERE ra.user_id = 'd24a0000-0000-4000-8000-000000000024'::uuid
    AND ra.role_id = 'a63be054-7977-459d-b523-f28d1729dfd1'::uuid
    AND ra.deleted_at IS NULL
);


INSERT INTO iam.user_profiles (
  id, tenant_id, college_id, email, full_name, username, status, preferences, created_at, updated_at, row_version
) VALUES (
  'd28a0000-0000-4000-8000-000000000028'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  'auditor@campx-demo.test',
  '[DEMO] Auditor (R28)',
  'auditor@campx-demo.test',
  'ACTIVE',
  '{"campx_synthetic":true,"demo":true,"seed":"demo_personas_2026_12_05","r_code":"R28"}'::jsonb,
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  email = EXCLUDED.email,
  full_name = EXCLUDED.full_name,
  college_id = COALESCE(EXCLUDED.college_id, iam.user_profiles.college_id),
  preferences = COALESCE(iam.user_profiles.preferences, '{}'::jsonb) || EXCLUDED.preferences,
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();


INSERT INTO iam.role_assignments (
  id, tenant_id, user_id, role_id, college_id, valid_from, created_at, updated_at, row_version
)
SELECT
  'd28a0000-0000-4000-8000-00000000a028'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'd28a0000-0000-4000-8000-000000000028'::uuid,
  '0b179665-ad1d-4a99-8384-9d8c6138334b'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  CURRENT_DATE,
  now(), now(), 1
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_assignments ra
  WHERE ra.user_id = 'd28a0000-0000-4000-8000-000000000028'::uuid
    AND ra.role_id = '0b179665-ad1d-4a99-8384-9d8c6138334b'::uuid
    AND ra.deleted_at IS NULL
);


INSERT INTO iam.user_profiles (
  id, tenant_id, college_id, email, full_name, username, status, preferences, created_at, updated_at, row_version
) VALUES (
  'd34a0000-0000-4000-8000-000000000034'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  'department.staff@campx-demo.test',
  '[DEMO] Department Staff (R34)',
  'department.staff@campx-demo.test',
  'ACTIVE',
  '{"campx_synthetic":true,"demo":true,"seed":"demo_personas_2026_12_05","r_code":"R34"}'::jsonb,
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  email = EXCLUDED.email,
  full_name = EXCLUDED.full_name,
  college_id = COALESCE(EXCLUDED.college_id, iam.user_profiles.college_id),
  preferences = COALESCE(iam.user_profiles.preferences, '{}'::jsonb) || EXCLUDED.preferences,
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();


INSERT INTO iam.role_assignments (
  id, tenant_id, user_id, role_id, college_id, valid_from, created_at, updated_at, row_version
)
SELECT
  'd34a0000-0000-4000-8000-00000000a034'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'd34a0000-0000-4000-8000-000000000034'::uuid,
  '1371e389-997e-441c-9aaf-a676efa81484'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  CURRENT_DATE,
  now(), now(), 1
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_assignments ra
  WHERE ra.user_id = 'd34a0000-0000-4000-8000-000000000034'::uuid
    AND ra.role_id = '1371e389-997e-441c-9aaf-a676efa81484'::uuid
    AND ra.deleted_at IS NULL
);


INSERT INTO iam.user_profiles (
  id, tenant_id, college_id, email, full_name, username, status, preferences, created_at, updated_at, row_version
) VALUES (
  'd35a0000-0000-4000-8000-000000000035'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  'academic.records@campx-demo.test',
  '[DEMO] Academic Records Officer (R35)',
  'academic.records@campx-demo.test',
  'ACTIVE',
  '{"campx_synthetic":true,"demo":true,"seed":"demo_personas_2026_12_05","r_code":"R35"}'::jsonb,
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  email = EXCLUDED.email,
  full_name = EXCLUDED.full_name,
  college_id = COALESCE(EXCLUDED.college_id, iam.user_profiles.college_id),
  preferences = COALESCE(iam.user_profiles.preferences, '{}'::jsonb) || EXCLUDED.preferences,
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();


INSERT INTO iam.role_assignments (
  id, tenant_id, user_id, role_id, college_id, valid_from, created_at, updated_at, row_version
)
SELECT
  'd35a0000-0000-4000-8000-00000000a035'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'd35a0000-0000-4000-8000-000000000035'::uuid,
  '73c8d434-12d4-4da3-b46a-950aaeb18384'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  CURRENT_DATE,
  now(), now(), 1
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_assignments ra
  WHERE ra.user_id = 'd35a0000-0000-4000-8000-000000000035'::uuid
    AND ra.role_id = '73c8d434-12d4-4da3-b46a-950aaeb18384'::uuid
    AND ra.deleted_at IS NULL
);


INSERT INTO iam.user_profiles (
  id, tenant_id, college_id, email, full_name, username, status, preferences, created_at, updated_at, row_version
) VALUES (
  'd38a0000-0000-4000-8000-000000000038'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  'iam.operator@campx-demo.test',
  '[DEMO] Provisioning / IAM Operator (R38)',
  'iam.operator@campx-demo.test',
  'ACTIVE',
  '{"campx_synthetic":true,"demo":true,"seed":"demo_personas_2026_12_05","r_code":"R38"}'::jsonb,
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  email = EXCLUDED.email,
  full_name = EXCLUDED.full_name,
  college_id = COALESCE(EXCLUDED.college_id, iam.user_profiles.college_id),
  preferences = COALESCE(iam.user_profiles.preferences, '{}'::jsonb) || EXCLUDED.preferences,
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();


INSERT INTO iam.role_assignments (
  id, tenant_id, user_id, role_id, college_id, valid_from, created_at, updated_at, row_version
)
SELECT
  'd38a0000-0000-4000-8000-00000000a038'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'd38a0000-0000-4000-8000-000000000038'::uuid,
  '8daef316-993d-4db9-8b4e-6ab20dcfb315'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  CURRENT_DATE,
  now(), now(), 1
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_assignments ra
  WHERE ra.user_id = 'd38a0000-0000-4000-8000-000000000038'::uuid
    AND ra.role_id = '8daef316-993d-4db9-8b4e-6ab20dcfb315'::uuid
    AND ra.deleted_at IS NULL
);


INSERT INTO iam.user_profiles (
  id, tenant_id, college_id, email, full_name, username, status, preferences, created_at, updated_at, row_version
) VALUES (
  'd39a0000-0000-4000-8000-000000000039'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  'faculty.advisor@campx-demo.test',
  '[DEMO] Faculty Advisor (R39)',
  'faculty.advisor@campx-demo.test',
  'ACTIVE',
  '{"campx_synthetic":true,"demo":true,"seed":"demo_personas_2026_12_05","r_code":"R39"}'::jsonb,
  now(), now(), 1
)
ON CONFLICT (id) DO UPDATE SET
  email = EXCLUDED.email,
  full_name = EXCLUDED.full_name,
  college_id = COALESCE(EXCLUDED.college_id, iam.user_profiles.college_id),
  preferences = COALESCE(iam.user_profiles.preferences, '{}'::jsonb) || EXCLUDED.preferences,
  status = 'ACTIVE',
  deleted_at = NULL,
  updated_at = now();


INSERT INTO iam.role_assignments (
  id, tenant_id, user_id, role_id, college_id, valid_from, created_at, updated_at, row_version
)
SELECT
  'd39a0000-0000-4000-8000-00000000a039'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'd39a0000-0000-4000-8000-000000000039'::uuid,
  'ebd689e7-eb13-474a-b682-17c576228b7b'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  CURRENT_DATE,
  now(), now(), 1
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_assignments ra
  WHERE ra.user_id = 'd39a0000-0000-4000-8000-000000000039'::uuid
    AND ra.role_id = 'ebd689e7-eb13-474a-b682-17c576228b7b'::uuid
    AND ra.deleted_at IS NULL
);

