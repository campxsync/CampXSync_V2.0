-- Rollback CADM-03 plat EXECUTE lockdown (DEV only). Restores prior authenticated execute (not recommended).

GRANT EXECUTE ON FUNCTION plat.cadm03_assign_role(uuid, text, uuid, uuid, uuid, timestamptz, timestamptz, text)
  TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION plat.cadm03_revoke_role(uuid, uuid, uuid)
  TO authenticated, service_role;

GRANT DELETE ON ALL TABLES IN SCHEMA cadm03 TO authenticated;
