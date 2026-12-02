-- CADM-03 CHANGES security: plat.cadm03_* callable only by service_role (CADM-03 JDBC path).
-- authenticated must NOT have EXECUTE. Table grants on cadm03 remain; FORCE RLS still gates rows.
-- Target: DEV azulbaxszsqxymqmlwfe only.

REVOKE ALL ON FUNCTION plat.cadm03_assign_role(uuid, text, uuid, uuid, uuid, timestamptz, timestamptz, text)
  FROM PUBLIC, authenticated, anon;

REVOKE ALL ON FUNCTION plat.cadm03_revoke_role(uuid, uuid, uuid)
  FROM PUBLIC, authenticated, anon;

GRANT EXECUTE ON FUNCTION plat.cadm03_assign_role(uuid, text, uuid, uuid, uuid, timestamptz, timestamptz, text)
  TO service_role;

GRANT EXECUTE ON FUNCTION plat.cadm03_revoke_role(uuid, uuid, uuid)
  TO service_role;

-- Document: cadm03 schema table grants for authenticated stay SELECT/INSERT/UPDATE only;
-- FORCE RLS remains on every cadm03 table (no DELETE grant).
REVOKE DELETE ON ALL TABLES IN SCHEMA cadm03 FROM authenticated;
