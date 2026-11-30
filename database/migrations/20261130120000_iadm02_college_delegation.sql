-- Migration: 20261130120000_iadm02_college_delegation.sql
-- Plain language: IADM-02 college-setting delegation extension (US-034/035/045).
-- Additive only in existing cfg schema. DEV only (azulbaxszsqxymqmlwfe).
-- Rollback: 20261130120000_rollback__iadm02_college_delegation.sql
-- Does NOT: touch FORCE RLS on core.colleges; change existing cfg.* key rows; invent wildcards.

BEGIN;

-- -------------------------------------------------------------------------
-- 0. Before-hash anchors (existing cfg keys/grants — prove unchanged after)
-- -------------------------------------------------------------------------
-- perm_hash (cfg.% descriptions): a98d2b6281a84016bc8d715cf81c0321
-- grant_hash (role_permissions for cfg.%): 7b5ff7ed4f300748537f0073d818bd0c

-- -------------------------------------------------------------------------
-- 1. Additive permission keys (cfg.* pattern; no iadm02 prefix; no wildcards)
-- -------------------------------------------------------------------------
INSERT INTO iam.permissions (code, module, resource, action, description)
SELECT v.code, v.module, v.resource, v.action, v.description
FROM (VALUES
  ('cfg.delegation.view', 'cfg', 'delegation', 'view',
   'View college-setting delegations (IADM-02)'),
  ('cfg.delegation.grant', 'cfg', 'delegation', 'grant',
   'Grant or renew a college-setting delegation (IADM-02)'),
  ('cfg.delegation.revoke', 'cfg', 'delegation', 'revoke',
   'Revoke a college-setting delegation (IADM-02)'),
  ('cfg.delegation.catalogue', 'cfg', 'delegation', 'catalogue',
   'Maintain the delegable catalogue (IADM-02; R01 Super Admin)')
) AS v(code, module, resource, action, description)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.permissions p WHERE p.code = v.code AND p.deleted_at IS NULL
);

-- R03 Institution Admin: view/grant/revoke (own institute enforced in Java + RLS)
-- R28 Auditor: view only
-- R01 Super Admin: plat.platform_admins — no role_permissions row required
-- R04: no keys
INSERT INTO iam.role_template_permissions (role_code, permission_code)
SELECT v.role_code, v.permission_code
FROM (VALUES
  ('INSTITUTION_ADMIN', 'cfg.delegation.view'),
  ('INSTITUTION_ADMIN', 'cfg.delegation.grant'),
  ('INSTITUTION_ADMIN', 'cfg.delegation.revoke'),
  ('AUDITOR', 'cfg.delegation.view')
) AS v(role_code, permission_code)
WHERE NOT EXISTS (
  SELECT 1 FROM iam.role_template_permissions rtp
  WHERE rtp.role_code = v.role_code
    AND rtp.permission_code = v.permission_code
    AND rtp.deleted_at IS NULL
);

INSERT INTO iam.role_permissions (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM iam.roles r
JOIN iam.permissions p ON p.deleted_at IS NULL
WHERE r.deleted_at IS NULL
  AND (
    (r.code = 'INSTITUTION_ADMIN' AND p.code IN (
      'cfg.delegation.view', 'cfg.delegation.grant', 'cfg.delegation.revoke'))
    OR (r.code = 'AUDITOR' AND p.code = 'cfg.delegation.view')
  )
  AND NOT EXISTS (
    SELECT 1 FROM iam.role_permissions rp
    WHERE rp.role_id = r.id AND rp.permission_id = p.id AND rp.tenant_id = r.tenant_id
  );

-- -------------------------------------------------------------------------
-- 2. Lock marker on setting definitions (US-035 DEFAULT — additive)
-- -------------------------------------------------------------------------
ALTER TABLE cfg.setting_definitions
  ADD COLUMN IF NOT EXISTS locked_against_college_change boolean NOT NULL DEFAULT false;

COMMENT ON COLUMN cfg.setting_definitions.locked_against_college_change IS
  'IADM-02-US-035: when true, Locked by IADM policy — never delegable; college cannot change.';

UPDATE cfg.setting_definitions
SET locked_against_college_change = true,
    updated_at = now()
WHERE deleted_at IS NULL
  AND (
    setting_key IN ('security.session_timeout_min', 'iam.delegation.max_validity_days')
    OR setting_key LIKE 'billing.%'
  );

-- -------------------------------------------------------------------------
-- 3. Delegable catalogue (US-035) — owner-approved profile fields only
-- -------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS cfg.delegable_catalogue (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  item_key text NOT NULL,
  label text NOT NULL,
  kind text NOT NULL,
  validation_rule text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz,
  CONSTRAINT ck_delegable_catalogue_kind CHECK (kind IN ('SETTING', 'PROFILE_FIELD')),
  CONSTRAINT ck_delegable_catalogue_item_key_no_wildcard CHECK (
    item_key !~ '[*%]'
    AND lower(item_key) NOT IN ('*', 'all', 'all_settings', 'any')
  )
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_delegable_catalogue_item_key
  ON cfg.delegable_catalogue (item_key)
  WHERE deleted_at IS NULL;

COMMENT ON TABLE cfg.delegable_catalogue IS
  'IADM-02-US-035: items that may ever be delegated to a college. Off-catalogue = not delegated.';

INSERT INTO cfg.delegable_catalogue (item_key, label, kind, validation_rule)
SELECT v.item_key, v.label, v.kind, v.validation_rule
FROM (VALUES
  ('website', 'College public website', 'PROFILE_FIELD',
   'Optional URL; max 500 characters; must be http(s) when non-empty'),
  ('email', 'College contact email', 'PROFILE_FIELD',
   'Optional email; max 254 characters; valid email form when non-empty'),
  ('phone', 'College contact phone', 'PROFILE_FIELD',
   'Optional phone; max 40 characters; digits and common phone symbols when non-empty')
) AS v(item_key, label, kind, validation_rule)
WHERE NOT EXISTS (
  SELECT 1 FROM cfg.delegable_catalogue c
  WHERE c.item_key = v.item_key AND c.deleted_at IS NULL
);

-- -------------------------------------------------------------------------
-- 4. Delegation records (US-034) — one college, one item, no wildcards
-- -------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS cfg.college_delegations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  item_key text NOT NULL,
  granted_by uuid NOT NULL,
  granted_at timestamptz NOT NULL DEFAULT now(),
  valid_from timestamptz NOT NULL DEFAULT now(),
  valid_until timestamptz NOT NULL,
  status text NOT NULL DEFAULT 'ACTIVE',
  reason text NOT NULL,
  renewed_from_id uuid NULL,
  revoked_at timestamptz NULL,
  revoked_by uuid NULL,
  revoke_reason text NULL,
  correlation_id text NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid DEFAULT auth.uid(),
  updated_by uuid,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz,
  CONSTRAINT ck_college_delegations_status CHECK (status IN ('ACTIVE', 'REVOKED')),
  CONSTRAINT ck_college_delegations_item_key_no_wildcard CHECK (
    item_key !~ '[*%]'
    AND lower(item_key) NOT IN ('*', 'all', 'all_settings', 'any')
  ),
  CONSTRAINT ck_college_delegations_valid_window CHECK (valid_until > valid_from),
  CONSTRAINT ck_college_delegations_revoke_reason CHECK (
    status = 'ACTIVE'
    OR (status = 'REVOKED' AND revoke_reason IS NOT NULL AND length(trim(revoke_reason)) > 0)
  ),
  CONSTRAINT fk_college_delegations_renewed_from
    FOREIGN KEY (renewed_from_id) REFERENCES cfg.college_delegations (id)
);

-- At most one ACTIVE row per college+item (database, not only code)
CREATE UNIQUE INDEX IF NOT EXISTS uq_college_delegations_active_item
  ON cfg.college_delegations (tenant_id, college_id, item_key)
  WHERE deleted_at IS NULL AND status = 'ACTIVE';

CREATE INDEX IF NOT EXISTS ix_college_delegations_tenant_status
  ON cfg.college_delegations (tenant_id, status)
  WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS ix_college_delegations_college
  ON cfg.college_delegations (college_id)
  WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS ix_college_delegations_valid_until
  ON cfg.college_delegations (valid_until)
  WHERE deleted_at IS NULL AND status = 'ACTIVE';

COMMENT ON TABLE cfg.college_delegations IS
  'IADM-02-US-034: one college + one catalogue item; fixed validity; revoke keeps the row.';

-- -------------------------------------------------------------------------
-- 5. RLS + FORCE on new tables; institute boundary for R03
-- -------------------------------------------------------------------------
ALTER TABLE cfg.delegable_catalogue ENABLE ROW LEVEL SECURITY;
ALTER TABLE cfg.delegable_catalogue FORCE ROW LEVEL SECURITY;
ALTER TABLE cfg.college_delegations ENABLE ROW LEVEL SECURITY;
ALTER TABLE cfg.college_delegations FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS delegable_catalogue_select ON cfg.delegable_catalogue;
CREATE POLICY delegable_catalogue_select ON cfg.delegable_catalogue
  FOR SELECT TO authenticated
  USING (
    (SELECT iam.is_platform_admin())
    OR (SELECT iam.has_permission('cfg.delegation.view'))
    OR (SELECT iam.has_permission('cfg.delegation.grant'))
    OR (SELECT iam.has_permission('cfg.delegation.catalogue'))
    OR (SELECT iam.has_permission('cfg.consumer.read'))
    OR (SELECT iam.has_permission('cfg.catalog.view'))
  );

DROP POLICY IF EXISTS delegable_catalogue_write ON cfg.delegable_catalogue;
CREATE POLICY delegable_catalogue_write ON cfg.delegable_catalogue
  FOR ALL TO authenticated
  USING (
    (SELECT iam.is_platform_admin())
    OR (SELECT iam.has_permission('cfg.delegation.catalogue'))
  )
  WITH CHECK (
    (SELECT iam.is_platform_admin())
    OR (SELECT iam.has_permission('cfg.delegation.catalogue'))
  );

DROP POLICY IF EXISTS college_delegations_select ON cfg.college_delegations;
CREATE POLICY college_delegations_select ON cfg.college_delegations
  FOR SELECT TO authenticated
  USING (
    (SELECT iam.is_platform_admin())
    OR (
      tenant_id = (SELECT core.current_tenant_id())
      AND (
        (SELECT iam.has_permission('cfg.delegation.view'))
        OR (SELECT iam.has_permission('cfg.delegation.grant'))
        OR (SELECT iam.has_permission('cfg.delegation.revoke'))
        OR (SELECT iam.has_permission('cfg.consumer.read'))
      )
    )
  );

DROP POLICY IF EXISTS college_delegations_insert ON cfg.college_delegations;
CREATE POLICY college_delegations_insert ON cfg.college_delegations
  FOR INSERT TO authenticated
  WITH CHECK (
    (SELECT iam.is_platform_admin())
    OR (
      tenant_id = (SELECT core.current_tenant_id())
      AND (SELECT iam.has_permission('cfg.delegation.grant'))
      AND EXISTS (
        SELECT 1 FROM core.colleges c
        WHERE c.id = college_id
          AND c.tenant_id = tenant_id
          AND c.deleted_at IS NULL
      )
    )
  );

DROP POLICY IF EXISTS college_delegations_update ON cfg.college_delegations;
CREATE POLICY college_delegations_update ON cfg.college_delegations
  FOR UPDATE TO authenticated
  USING (
    (SELECT iam.is_platform_admin())
    OR (
      tenant_id = (SELECT core.current_tenant_id())
      AND (
        (SELECT iam.has_permission('cfg.delegation.grant'))
        OR (SELECT iam.has_permission('cfg.delegation.revoke'))
      )
    )
  )
  WITH CHECK (
    (SELECT iam.is_platform_admin())
    OR (
      tenant_id = (SELECT core.current_tenant_id())
      AND (
        (SELECT iam.has_permission('cfg.delegation.grant'))
        OR (SELECT iam.has_permission('cfg.delegation.revoke'))
      )
      AND EXISTS (
        SELECT 1 FROM core.colleges c
        WHERE c.id = college_id
          AND c.tenant_id = tenant_id
          AND c.deleted_at IS NULL
      )
    )
  );

GRANT SELECT, INSERT, UPDATE ON cfg.delegable_catalogue TO authenticated;
GRANT SELECT, INSERT, UPDATE ON cfg.college_delegations TO authenticated;
GRANT ALL ON cfg.delegable_catalogue TO service_role;
GRANT ALL ON cfg.college_delegations TO service_role;

COMMIT;
