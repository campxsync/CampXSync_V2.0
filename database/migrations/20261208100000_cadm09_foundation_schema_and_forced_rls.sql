-- CADM-09 Timetable Management — Foundation Schema, Period Templates, Idempotency & Forced RLS
-- Target: DEV (azulbaxszsqxymqmlwfe) ONLY. Additive & reversible (see rollback__ script).
-- Preserves all existing rows (1 timetable, 1 version, 16 entries incl. 3 soft-deleted, 0 conflicts).

BEGIN;

-- 1. Period / slot templates (owned by CADM-09; starts empty, no pre-filled periods or times)
CREATE TABLE IF NOT EXISTS acd.timetable_period_templates (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  name text NOT NULL,
  template_version integer NOT NULL DEFAULT 1,
  is_active boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid NULL,
  updated_by uuid NULL,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz NULL
);

CREATE TABLE IF NOT EXISTS acd.timetable_period_slots (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  template_id uuid NOT NULL REFERENCES acd.timetable_period_templates(id),
  slot_code text NOT NULL,
  label text NOT NULL,
  slot_order smallint NOT NULL,
  start_time time NOT NULL,
  end_time time NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid NULL,
  updated_by uuid NULL,
  row_version integer NOT NULL DEFAULT 1,
  deleted_at timestamptz NULL,
  CONSTRAINT ck_timetable_period_slots_time CHECK (end_time > start_time)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_timetable_period_slots_code
  ON acd.timetable_period_slots (template_id, slot_code)
  WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_timetable_period_templates_scope
  ON acd.timetable_period_templates (tenant_id, college_id)
  WHERE deleted_at IS NULL;

-- 2. Durable idempotency table (key scope: tenant_id, college_id, endpoint_path, idempotency_key; no invented expiry)
CREATE TABLE IF NOT EXISTS acd.timetable_idempotency_keys (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id uuid NOT NULL,
  college_id uuid NOT NULL,
  idempotency_key text NOT NULL,
  http_method text NOT NULL,
  endpoint_path text NOT NULL,
  request_hash text NOT NULL,
  response_status integer NOT NULL,
  response_body jsonb NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by uuid NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_timetable_idempotency_scope
  ON acd.timetable_idempotency_keys (tenant_id, college_id, endpoint_path, idempotency_key);

-- 3. Harden existing acd.timetable_versions
ALTER TABLE acd.timetable_versions
  ADD COLUMN IF NOT EXISTS college_id uuid NULL,
  ADD COLUMN IF NOT EXISTS published_by uuid NULL,
  ADD COLUMN IF NOT EXISTS superseded_at timestamptz NULL,
  ADD COLUMN IF NOT EXISTS superseded_by_version_id uuid NULL REFERENCES acd.timetable_versions(id),
  ADD COLUMN IF NOT EXISTS period_template_id uuid NULL REFERENCES acd.timetable_period_templates(id),
  ADD COLUMN IF NOT EXISTS validation_summary jsonb NULL;

UPDATE acd.timetable_versions tv
SET college_id = t.college_id
FROM acd.timetables t
WHERE tv.timetable_id = t.id
  AND tv.tenant_id = t.tenant_id
  AND tv.college_id IS NULL;

ALTER TABLE acd.timetable_versions
  ALTER COLUMN college_id SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_timetable_versions_no
  ON acd.timetable_versions (timetable_id, version_no)
  WHERE deleted_at IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_timetable_versions_one_published
  ON acd.timetable_versions (timetable_id)
  WHERE status = 'PUBLISHED' AND deleted_at IS NULL;

-- 4. Harden existing acd.timetable_entries
ALTER TABLE acd.timetable_entries
  ADD COLUMN IF NOT EXISTS college_id uuid NULL,
  ADD COLUMN IF NOT EXISTS period_slot_id uuid NULL REFERENCES acd.timetable_period_slots(id),
  ADD COLUMN IF NOT EXISTS legacy_faculty_label text NULL,
  ADD COLUMN IF NOT EXISTS legacy_room_label text NULL;

UPDATE acd.timetable_entries te
SET college_id = tv.college_id
FROM acd.timetable_versions tv
WHERE te.timetable_version_id = tv.id
  AND te.tenant_id = tv.tenant_id
  AND te.college_id IS NULL;

ALTER TABLE acd.timetable_entries
  ALTER COLUMN college_id SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_timetable_entries_grid
  ON acd.timetable_entries (timetable_version_id, day_of_week, start_time)
  WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_timetable_entries_scope
  ON acd.timetable_entries (tenant_id, college_id, timetable_version_id);

-- 5. Harden existing acd.timetable_conflicts
ALTER TABLE acd.timetable_conflicts
  ADD COLUMN IF NOT EXISTS college_id uuid NULL;

UPDATE acd.timetable_conflicts tc
SET college_id = tv.college_id
FROM acd.timetable_versions tv
WHERE tc.timetable_version_id = tv.id
  AND tc.tenant_id = tv.tenant_id
  AND tc.college_id IS NULL;

ALTER TABLE acd.timetable_conflicts
  ALTER COLUMN college_id SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_timetables_context_lookup
  ON acd.timetables (tenant_id, college_id, term_id, batch_id)
  WHERE deleted_at IS NULL;

-- 6. Grants for authenticated role on new tables
GRANT SELECT, INSERT, UPDATE, DELETE ON acd.timetable_period_templates TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON acd.timetable_period_slots TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON acd.timetable_idempotency_keys TO authenticated;

-- 7. Forced Row-Level Security (FORCE RLS) on all 7 timetable tables
ALTER TABLE acd.timetables ENABLE ROW LEVEL SECURITY;
ALTER TABLE acd.timetables FORCE ROW LEVEL SECURITY;

ALTER TABLE acd.timetable_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE acd.timetable_versions FORCE ROW LEVEL SECURITY;

ALTER TABLE acd.timetable_entries ENABLE ROW LEVEL SECURITY;
ALTER TABLE acd.timetable_entries FORCE ROW LEVEL SECURITY;

ALTER TABLE acd.timetable_conflicts ENABLE ROW LEVEL SECURITY;
ALTER TABLE acd.timetable_conflicts FORCE ROW LEVEL SECURITY;

ALTER TABLE acd.timetable_period_templates ENABLE ROW LEVEL SECURITY;
ALTER TABLE acd.timetable_period_templates FORCE ROW LEVEL SECURITY;

ALTER TABLE acd.timetable_period_slots ENABLE ROW LEVEL SECURITY;
ALTER TABLE acd.timetable_period_slots FORCE ROW LEVEL SECURITY;

ALTER TABLE acd.timetable_idempotency_keys ENABLE ROW LEVEL SECURITY;
ALTER TABLE acd.timetable_idempotency_keys FORCE ROW LEVEL SECURITY;

-- 8. Narrow read policy on acd.timetable_entries for ACD-06 Attendance (direct SQL JOIN compatibility)
DROP POLICY IF EXISTS timetable_entries_acd06_attendance_select ON acd.timetable_entries;
CREATE POLICY timetable_entries_acd06_attendance_select
  ON acd.timetable_entries
  FOR SELECT
  TO authenticated
  USING (
    tenant_id = core.current_tenant_id()
    AND (iam.has_permission('acd08.view') OR iam.has_permission('acd08.write'))
  );

-- 9. Restrictive college isolation policy on existing 4 tables when college_id claim is present
DROP POLICY IF EXISTS timetables_college_isolation ON acd.timetables;
CREATE POLICY timetables_college_isolation
  ON acd.timetables AS RESTRICTIVE
  FOR ALL TO authenticated
  USING (
    coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
    OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
  )
  WITH CHECK (
    coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
    OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
  );

DROP POLICY IF EXISTS timetable_versions_college_isolation ON acd.timetable_versions;
CREATE POLICY timetable_versions_college_isolation
  ON acd.timetable_versions AS RESTRICTIVE
  FOR ALL TO authenticated
  USING (
    coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
    OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
  )
  WITH CHECK (
    coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
    OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
  );

DROP POLICY IF EXISTS timetable_entries_college_isolation ON acd.timetable_entries;
CREATE POLICY timetable_entries_college_isolation
  ON acd.timetable_entries AS RESTRICTIVE
  FOR ALL TO authenticated
  USING (
    coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
    OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
  )
  WITH CHECK (
    coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
    OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
  );

DROP POLICY IF EXISTS timetable_conflicts_college_isolation ON acd.timetable_conflicts;
CREATE POLICY timetable_conflicts_college_isolation
  ON acd.timetable_conflicts AS RESTRICTIVE
  FOR ALL TO authenticated
  USING (
    coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
    OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
  )
  WITH CHECK (
    coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
    OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
  );

-- 10. Tenant + college isolation policies on new tables
DROP POLICY IF EXISTS timetable_period_templates_iso ON acd.timetable_period_templates;
CREATE POLICY timetable_period_templates_iso
  ON acd.timetable_period_templates
  FOR ALL TO authenticated
  USING (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND (
      coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
      OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
    )
  )
  WITH CHECK (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND (
      coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
      OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
    )
  );

DROP POLICY IF EXISTS timetable_period_slots_iso ON acd.timetable_period_slots;
CREATE POLICY timetable_period_slots_iso
  ON acd.timetable_period_slots
  FOR ALL TO authenticated
  USING (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND (
      coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
      OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
    )
  )
  WITH CHECK (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND (
      coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
      OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
    )
  );

DROP POLICY IF EXISTS timetable_idempotency_keys_iso ON acd.timetable_idempotency_keys;
CREATE POLICY timetable_idempotency_keys_iso
  ON acd.timetable_idempotency_keys
  FOR ALL TO authenticated
  USING (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND (
      coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
      OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
    )
  )
  WITH CHECK (
    tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
    AND (
      coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
      OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
    )
  );

COMMIT;
