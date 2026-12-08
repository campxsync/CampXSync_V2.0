-- Migration: 20261207190000_cadm07_published_control_applicability_seed.sql
-- Idempotent DEV seed: college applicability for authoritative IADM-07 control SEC-CTRL-001.
-- Does not invent controls — reuses sec.controls SEC-CTRL-001 and IADM-07 demo institute IDs.
-- Target: azulbaxszsqxymqmlwfe (DEV only).

BEGIN;

-- College A (CampX Dev College of Engineering): PUBLISHED applicability
INSERT INTO sec.college_control_applicability (
  id, tenant_id, institute_id, college_id, control_id, control_version,
  publication_status, applicable_area, mandatory_optional, effective_at, due_at, published_at
)
SELECT
  'b7000005-0000-4000-8000-000000000001'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'd4000000-0000-4000-8000-000000000004'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  c.id,
  '1',
  'PUBLISHED',
  'Access Hygiene',
  'MANDATORY',
  now() - interval '7 days',
  now() + interval '90 days',
  now() - interval '7 days'
FROM sec.controls c
WHERE c.code = 'SEC-CTRL-001'
  AND NOT EXISTS (
    SELECT 1 FROM sec.college_control_applicability a
    WHERE a.tenant_id = 'a0000000-0000-0000-0000-000000000001'::uuid
      AND a.college_id = 'a0000000-0000-0000-0000-000000000002'::uuid
      AND a.control_id = c.id
      AND a.control_version = '1'
  );

-- College B (E1A Boundary College): PUBLISHED for cross-college isolation tests
INSERT INTO sec.college_control_applicability (
  id, tenant_id, institute_id, college_id, control_id, control_version,
  publication_status, applicable_area, mandatory_optional, effective_at, published_at
)
SELECT
  'b7000005-0000-4000-8000-000000000002'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  '72ecbfe3-2077-41b5-8a20-b6d3e045311b'::uuid,
  '4a5a3caf-05a5-4b18-bcde-0ea89d85a09d'::uuid,
  c.id,
  '1',
  'PUBLISHED',
  'Access Hygiene',
  'OPTIONAL',
  now() - interval '3 days',
  now() - interval '3 days'
FROM sec.controls c
WHERE c.code = 'SEC-CTRL-001'
  AND NOT EXISTS (
    SELECT 1 FROM sec.college_control_applicability a
    WHERE a.tenant_id = 'a0000000-0000-0000-0000-000000000001'::uuid
      AND a.college_id = '4a5a3caf-05a5-4b18-bcde-0ea89d85a09d'::uuid
      AND a.control_id = c.id
      AND a.control_version = '1'
  );

-- Withdrawn historical version on College A (must NOT appear in active published list)
INSERT INTO sec.college_control_applicability (
  id, tenant_id, institute_id, college_id, control_id, control_version,
  publication_status, applicable_area, mandatory_optional, effective_at,
  published_at, withdrawn_at
)
SELECT
  'b7000005-0000-4000-8000-000000000003'::uuid,
  'a0000000-0000-0000-0000-000000000001'::uuid,
  'd4000000-0000-4000-8000-000000000004'::uuid,
  'a0000000-0000-0000-0000-000000000002'::uuid,
  c.id,
  '0',
  'WITHDRAWN',
  'Access Hygiene',
  'MANDATORY',
  now() - interval '365 days',
  now() - interval '365 days',
  now() - interval '30 days'
FROM sec.controls c
WHERE c.code = 'SEC-CTRL-001'
  AND NOT EXISTS (
    SELECT 1 FROM sec.college_control_applicability a
    WHERE a.tenant_id = 'a0000000-0000-0000-0000-000000000001'::uuid
      AND a.college_id = 'a0000000-0000-0000-0000-000000000002'::uuid
      AND a.control_id = c.id
      AND a.control_version = '0'
  );

COMMIT;
