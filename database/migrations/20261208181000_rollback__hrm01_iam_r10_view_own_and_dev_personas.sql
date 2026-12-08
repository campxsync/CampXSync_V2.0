-- Rollback for 20261208181000_hrm01_iam_r10_view_own_and_dev_personas.sql
BEGIN;

DELETE FROM hrm.employees WHERE id IN ('33333333-3333-4333-8333-000000000117'::uuid, '33333333-3333-4333-8333-000000000118'::uuid);
DELETE FROM iam.role_assignments WHERE user_id IN ('22222222-2222-4222-8222-000000000117'::uuid, '22222222-2222-4222-8222-000000000118'::uuid);
DELETE FROM iam.user_profiles WHERE id IN ('22222222-2222-4222-8222-000000000117'::uuid, '22222222-2222-4222-8222-000000000118'::uuid);
DELETE FROM core.persons WHERE id IN ('11111111-1111-4111-8111-000000000117'::uuid, '11111111-1111-4111-8111-000000000118'::uuid);

DELETE FROM iam.role_permissions rp
USING iam.roles r, iam.permissions p
WHERE rp.role_id = r.id AND rp.permission_id = p.id
  AND r.code = 'FACULTY' AND p.code = 'hrm01.view.own';

DELETE FROM iam.role_template_permissions
WHERE role_code = 'FACULTY' AND permission_code = 'hrm01.view.own';

COMMIT;
