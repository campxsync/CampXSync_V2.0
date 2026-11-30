package com.campx.cadm.profile.service;

import com.campx.cadm.profile.config.DatabaseConnectionManager;
import com.campx.cadm.profile.delegation.DelegationLookup;
import com.campx.cadm.profile.delegation.DelegationResult;
import com.campx.cadm.profile.delegation.UnavailableDelegationLookup;
import com.campx.cadm.profile.security.Cadm01PermissionMatrix;
import com.campx.cadm.profile.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-01 College Profile & Configuration domain service.
 * Plain language: read-only until IADM college-delegation contract exists; edits fail closed.
 */
public class Cadm01DomainService {
    private final DatabaseConnectionManager db;
    private final DelegationLookup delegationLookup;

    public Cadm01DomainService() {
        this(DatabaseConnectionManager.getInstance(), new UnavailableDelegationLookup());
    }

    public Cadm01DomainService(DatabaseConnectionManager db, DelegationLookup delegationLookup) {
        this.db = db == null ? DatabaseConnectionManager.getInstance() : db;
        this.delegationLookup = delegationLookup == null ? new UnavailableDelegationLookup() : delegationLookup;
    }

    public Map<String, Object> health() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("status", "UP");
        out.put("service", "cadm-01-college-profile-service");
        out.put("port", Integer.valueOf(8107));
        out.put("prefix", "/api/v1/cadm/01");
        out.put("mode", "read-only-until-iadm-delegation-contract");
        out.put("delegationLookup", "UnavailableDelegationLookup (contract pending)");
        return out;
    }

    public Map<String, Object> overview(final UserSecurityContext ctx, final String role,
                                        final String selectedCollegeId, final String fault) {
        assertNoServiceFault(fault);
        assertNoAccessFault(fault);
        requireView(role, Cadm01PermissionMatrix.PROFILE_VIEW);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Scope scope = resolveScope(conn, ctx, role, selectedCollegeId);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("actorRole", role);
                out.put("roleLabel", roleLabel(role));
                out.put("readOnly", Boolean.valueOf(Cadm01PermissionMatrix.isReadOnlyActor(role) || true));
                out.put("posture", Cadm01PermissionMatrix.isReadOnlyActor(role)
                        ? "View only"
                        : "Can manage delegated items (delegation contract pending — edits blocked)");
                out.put("canEditProfile", Boolean.FALSE);
                out.put("canEditSettings", Boolean.FALSE);
                out.put("canViewHistory", Boolean.valueOf(Cadm01PermissionMatrix.canViewHistory(role)));
                out.put("delegationState", "Unavailable / delegation not confirmed");
                out.put("contractPending", Boolean.TRUE);
                out.put("collegeId", scope.collegeId.toString());
                out.put("collegeName", scope.collegeName);
                out.put("collegeCode", scope.collegeCode);
                out.put("tenantId", scope.tenantId.toString());
                out.put("contextSource", "verified identity and authoritative records");
                out.put("lastUpdatedAt", scope.updatedAt);
                out.put("showCollegeSelector", Boolean.valueOf(isInstitutionAdmin(role)));
                return out;
            }
        });
    }

    public Map<String, Object> profile(final UserSecurityContext ctx, final String role,
                                       final String selectedCollegeId, final String fault) {
        assertNoServiceFault(fault);
        assertNoAccessFault(fault);
        requireView(role, Cadm01PermissionMatrix.PROFILE_VIEW);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Scope scope = resolveScope(conn, ctx, role, selectedCollegeId);
                return runPrivilegedRead(conn, new SqlWork<Map<String, Object>>() {
                    @Override
                    public Map<String, Object> execute(Connection privilegedConn) throws SQLException {
                        try (PreparedStatement ps = privilegedConn.prepareStatement(
                                "SELECT code, name, legal_name, status, email, phone, website, affiliating_university, "
                                        + "established_year, row_version, updated_at "
                                        + "FROM core.colleges WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                            ps.setObject(1, scope.collegeId);
                            ps.setObject(2, scope.tenantId);
                            try (ResultSet rs = ps.executeQuery()) {
                                if (!rs.next()) throw new IllegalStateException("CADM01_NOT_FOUND");
                                Map<String, Object> out = new LinkedHashMap<String, Object>();
                                out.put("collegeId", scope.collegeId.toString());
                                out.put("collegeCode", rs.getString("code"));
                                out.put("displayName", rs.getString("name"));
                                out.put("legalName", rs.getString("legal_name"));
                                out.put("status", rs.getString("status"));
                                out.put("email", rs.getString("email"));
                                out.put("phone", rs.getString("phone"));
                                out.put("website", rs.getString("website"));
                                out.put("affiliatingUniversity", rs.getString("affiliating_university"));
                                out.put("establishedYear", rs.getObject("established_year"));
                                out.put("currentVersion", rs.getObject("row_version"));
                                out.put("updatedAt", rs.getTimestamp("updated_at") == null
                                        ? null : rs.getTimestamp("updated_at").toInstant().toString());
                                out.put("readOnly", Boolean.TRUE);
                                out.put("fields", fieldMeta(scope));
                                out.put("editableReason",
                                        "IADM college-delegation contract pending; CADM-01 fails closed (no edit).");
                                out.put("contractPending", Boolean.TRUE);
                                return out;
                            }
                        }
                    }
                });
            }
        });
    }

    public Map<String, Object> effectiveConfig(final UserSecurityContext ctx, final String role,
                                               final String selectedCollegeId, final String fault) {
        assertNoServiceFault(fault);
        assertNoAccessFault(fault);
        requireView(role, Cadm01PermissionMatrix.CONFIG_VIEW);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Scope scope = resolveScope(conn, ctx, role, selectedCollegeId);
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                if (!isFault(fault, "empty")) {
                    // Platform setting catalogue is not college-secret; read it with the service
                    // connection so every authorized CADM viewer sees the same fail-closed list.
                    items = runPrivilegedRead(conn, new SqlWork<List<Map<String, Object>>>() {
                        @Override
                        public List<Map<String, Object>> execute(Connection privilegedConn) throws SQLException {
                            List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
                            try (PreparedStatement defs = privilegedConn.prepareStatement(
                                    "SELECT setting_key, data_type, default_value, allowed_scopes, row_version "
                                            + "FROM cfg.setting_definitions WHERE deleted_at IS NULL ORDER BY setting_key")) {
                                try (ResultSet rs = defs.executeQuery()) {
                                    while (rs.next()) {
                                        String key = rs.getString("setting_key");
                                        DelegationResult d = delegationLookup.lookup(
                                                scope.tenantId, scope.collegeId, key);
                                        Map<String, Object> row = new LinkedHashMap<String, Object>();
                                        row.put("key", key);
                                        row.put("owner", "IADM platform default");
                                        row.put("dataType", rs.getString("data_type"));
                                        row.put("effectiveValue", rs.getObject("default_value"));
                                        row.put("source", "IADM platform default");
                                        row.put("scope", rs.getObject("allowed_scopes") == null
                                                ? "not supplied" : String.valueOf(rs.getObject("allowed_scopes")));
                                        row.put("version", rs.getObject("row_version"));
                                        row.put("state", d.settingStateLabel());
                                        row.put("delegationOutcome", d.getOutcome().name());
                                        row.put("editable", Boolean.valueOf(d.permitsEdit()));
                                        row.put("reason", d.getReason());
                                        row.put("contractPending", Boolean.valueOf(d.isContractPending()));
                                        rows.add(row);
                                    }
                                }
                            }
                            return rows;
                        }
                    });
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("collegeId", scope.collegeId.toString());
                out.put("items", items);
                out.put("readOnly", Boolean.TRUE);
                out.put("noDelegatedSettingsAvailable", Boolean.TRUE);
                out.put("contractPending", Boolean.TRUE);
                out.put("states", new String[]{
                        "College-managed", "Inherited from IADM",
                        "Locked by IADM policy", "Unavailable / delegation not confirmed"});
                return out;
            }
        });
    }

    public Map<String, Object> listColleges(final UserSecurityContext ctx, final String role, final String fault) {
        assertNoServiceFault(fault);
        assertNoAccessFault(fault);
        if (!isInstitutionAdmin(role)) {
            throw new IllegalStateException("CADM01_SELECTOR_FORBIDDEN");
        }
        requireView(role, Cadm01PermissionMatrix.PROFILE_VIEW);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, code, name FROM plat.iadm01_list_colleges(?, NULL) ORDER BY name ASC")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("collegeId", rs.getObject("id").toString());
                            row.put("collegeCode", rs.getString("code"));
                            row.put("collegeName", rs.getString("name"));
                            items.add(row);
                        }
                    }
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("items", items);
                out.put("roleLabel", "View only");
                out.put("canEdit", Boolean.FALSE);
                out.put("note", "Selector limited to colleges of the actor's own institute; never grants edit.");
                return out;
            }
        });
    }

    public Map<String, Object> history(final UserSecurityContext ctx, final String role,
                                       final String selectedCollegeId, final String fault) {
        assertNoServiceFault(fault);
        assertNoAccessFault(fault);
        if (!Cadm01PermissionMatrix.canViewHistory(role)) {
            throw new IllegalStateException("CADM01_HISTORY_FORBIDDEN");
        }
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                Scope scope = resolveScope(conn, ctx, role, selectedCollegeId);
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                if (!isFault(fault, "empty")) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT id, event_time, principal_id, action, resource_type, resource_id, status, "
                                    + "correlation_id, detail::text "
                                    + "FROM audit.events WHERE tenant_id = ? AND action LIKE 'CADM01_%' "
                                    + "ORDER BY event_time DESC LIMIT 50")) {
                        ps.setObject(1, scope.tenantId);
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                Map<String, Object> row = new LinkedHashMap<String, Object>();
                                row.put("auditReference", rs.getObject("id") == null ? null : rs.getObject("id").toString());
                                row.put("time", rs.getTimestamp("event_time") == null
                                        ? null : rs.getTimestamp("event_time").toInstant().toString());
                                row.put("actor", rs.getObject("principal_id") == null
                                        ? null : rs.getObject("principal_id").toString());
                                row.put("item", rs.getString("action"));
                                row.put("outcome", rs.getString("status"));
                                row.put("changeSummary", rs.getString("action"));
                                row.put("resourceType", rs.getString("resource_type"));
                                row.put("resourceId", rs.getString("resource_id"));
                                row.put("correlationId", rs.getString("correlation_id"));
                                items.add(row);
                            }
                        }
                    }
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("collegeId", scope.collegeId.toString());
                out.put("items", items);
                out.put("beforeAfterVisible", Boolean.FALSE);
                out.put("source", "audit.events (shared audit; no CADM-01 history table)");
                return out;
            }
        });
    }

    public Map<String, Object> auditProbe(final UserSecurityContext ctx, final String role,
                                          final String outcome) {
        if (!Cadm01PermissionMatrix.allows(role, Cadm01PermissionMatrix.PROFILE_VIEW)
                && !Cadm01PermissionMatrix.allows(role, Cadm01PermissionMatrix.CONFIG_VIEW)) {
            throw new IllegalStateException("CADM01_FORBIDDEN");
        }
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                String oc = outcome == null || outcome.trim().isEmpty() ? "success" : outcome.trim();
                UUID id = DurableAuditWriter.append(conn, ctx, ctx.getTenantId(),
                        DurableAuditWriter.ACTION_TEST_PROBE, "CADM01_TEST", null,
                        "CADM01_TEST_AUDIT_PROBE", oc);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("auditReference", id.toString());
                out.put("action", DurableAuditWriter.ACTION_TEST_PROBE);
                out.put("outcome", oc);
                out.put("note", "Test event only — no CADM-01 profile/setting data change.");
                return out;
            }
        });
    }

    public Map<String, Object> versionCheck(Map<String, Object> body) {
        Integer expected = body == null || body.get("expectedVersion") == null
                ? null : Integer.valueOf(String.valueOf(body.get("expectedVersion")));
        Integer current = body == null || body.get("currentVersion") == null
                ? null : Integer.valueOf(String.valueOf(body.get("currentVersion")));
        VersionCheck.Result r = VersionCheck.check(expected, current);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("accepted", Boolean.valueOf(r.accepted));
        out.put("code", r.code);
        out.put("detail", r.detail);
        out.put("winnerVersion", Integer.valueOf(r.winnerVersion));
        return out;
    }

    public Map<String, Object> refuseSave(final UserSecurityContext ctx, final String role, final String item) {
        // HOLD S2: no real save. Record blocked attempt when possible.
        try {
            return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
                @Override
                public Map<String, Object> execute(Connection conn) throws SQLException {
                    UUID auditId = DurableAuditWriter.append(conn, ctx, ctx.getTenantId(),
                            DurableAuditWriter.ACTION_BLOCKED, "CADM01_SAVE", null,
                            item == null ? "unknown" : item, "blocked");
                    Map<String, Object> out = new LinkedHashMap<String, Object>();
                    out.put("saved", Boolean.FALSE);
                    out.put("code", "CADM01_CONTRACT_PENDING");
                    out.put("detail", "Save refused: IADM college-delegation contract pending (fail closed).");
                    out.put("auditReference", auditId.toString());
                    return out;
                }
            });
        } catch (IllegalStateException ex) {
            if ("CADM01_AUDIT_UNAVAILABLE".equals(ex.getMessage())) {
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("saved", Boolean.FALSE);
                out.put("code", "CADM01_AUDIT_UNAVAILABLE");
                out.put("detail", "The change was not reported as successful because audit recording could not be confirmed.");
                return out;
            }
            throw ex;
        }
    }

    private List<Map<String, Object>> fieldMeta(Scope scope) {
        String[][] fields = new String[][]{
                {"collegeCode", "required", "read-only"},
                {"displayName", "required", "read-only"},
                {"legalName", "optional", "read-only"},
                {"email", "optional", "read-only"},
                {"phone", "optional", "read-only"},
                {"website", "optional", "read-only"},
                {"affiliatingUniversity", "optional", "read-only"},
                {"establishedYear", "optional", "read-only"}
        };
        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
        for (String[] f : fields) {
            DelegationResult d = delegationLookup.lookup(scope.tenantId, scope.collegeId, f[0]);
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("name", f[0]);
            row.put("requiredness", f[1]);
            row.put("editability", f[2]);
            row.put("delegationOutcome", d.getOutcome().name());
            row.put("state", d.settingStateLabel());
            row.put("contractPending", Boolean.valueOf(d.isContractPending()));
            list.add(row);
        }
        return list;
    }

    private Scope resolveScope(Connection conn, UserSecurityContext ctx, String role, String selectedCollegeId)
            throws SQLException {
        if (isInstitutionAdmin(role)) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, code, name, tenant_id, NULL::timestamptz AS updated_at "
                            + "FROM plat.iadm01_list_colleges(?, NULL) "
                            + "WHERE (?::uuid IS NULL OR id = ?::uuid) "
                            + "ORDER BY name ASC LIMIT 1")) {
                UUID requested = null;
                if (selectedCollegeId != null && !selectedCollegeId.trim().isEmpty()) {
                    try {
                        requested = UUID.fromString(selectedCollegeId.trim());
                    } catch (IllegalArgumentException e) {
                        throw new IllegalStateException("CADM01_SCOPE_DENIED");
                    }
                }
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, requested);
                ps.setObject(3, requested);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new IllegalStateException("CADM01_SCOPE_DENIED");
                    return mapScope(rs);
                }
            }
        }
        // Bound roles: ignore client college id; use verified profile or role_assignment college
        if (ctx.getCollegeId() != null) {
            return runPrivilegedRead(conn, new SqlWork<Scope>() {
                @Override
                public Scope execute(Connection privilegedConn) throws SQLException {
                    try (PreparedStatement ps = privilegedConn.prepareStatement(
                            "SELECT id, code, name, tenant_id, updated_at FROM core.colleges "
                                    + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                        ps.setObject(1, ctx.getCollegeId());
                        ps.setObject(2, ctx.getTenantId());
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) {
                                if (selectedCollegeId != null && !selectedCollegeId.trim().isEmpty()) {
                                    try {
                                        UUID forged = UUID.fromString(selectedCollegeId.trim());
                                        if (!forged.equals(ctx.getCollegeId())) {
                                            throw new IllegalStateException("CADM01_SCOPE_DENIED");
                                        }
                                    } catch (IllegalArgumentException e) {
                                        throw new IllegalStateException("CADM01_SCOPE_DENIED");
                                    }
                                }
                                return mapScope(rs);
                            }
                        }
                    }
                    throw new IllegalStateException("CADM01_SCOPE_DENIED");
                }
            });
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT up.tenant_id, COALESCE(up.college_id, ra.college_id) AS college_id, "
                        + "c.code, c.name, c.updated_at "
                        + "FROM iam.user_profiles up "
                        + "LEFT JOIN LATERAL ("
                        + "  SELECT ra2.college_id FROM iam.role_assignments ra2 "
                        + "  WHERE ra2.user_id = up.id AND ra2.tenant_id = up.tenant_id "
                        + "    AND ra2.deleted_at IS NULL AND ra2.college_id IS NOT NULL "
                        + "  ORDER BY ra2.created_at DESC LIMIT 1"
                        + ") ra ON TRUE "
                        + "JOIN core.colleges c ON c.id = COALESCE(up.college_id, ra.college_id) "
                        + "  AND c.deleted_at IS NULL "
                        + "WHERE up.id = ? AND up.tenant_id = ? AND up.deleted_at IS NULL")) {
            ps.setObject(1, ctx.getUserId());
            ps.setObject(2, ctx.getTenantId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new IllegalStateException("CADM01_SCOPE_DENIED");
                if (selectedCollegeId != null && !selectedCollegeId.trim().isEmpty()) {
                    try {
                        UUID forged = UUID.fromString(selectedCollegeId.trim());
                        UUID bound = (UUID) rs.getObject("college_id");
                        if (!forged.equals(bound)) {
                            throw new IllegalStateException("CADM01_SCOPE_DENIED");
                        }
                    } catch (IllegalArgumentException e) {
                        throw new IllegalStateException("CADM01_SCOPE_DENIED");
                    }
                }
                return new Scope((UUID) rs.getObject("tenant_id"), (UUID) rs.getObject("college_id"),
                        rs.getString("code"), rs.getString("name"),
                        rs.getTimestamp("updated_at") == null ? null
                                : rs.getTimestamp("updated_at").toInstant().toString());
            }
        }
    }

    private Scope mapScope(ResultSet rs) throws SQLException {
        String updatedAt = null;
        try {
            if (rs.getTimestamp("updated_at") != null) {
                updatedAt = rs.getTimestamp("updated_at").toInstant().toString();
            }
        } catch (SQLException ignore) {
            // Some scope queries intentionally omit updated_at (for example iadm01_list_colleges).
        }
        return new Scope((UUID) rs.getObject("tenant_id"), (UUID) rs.getObject("id"),
                rs.getString("code"), rs.getString("name"), updatedAt);
    }

    private interface SqlWork<T> {
        T execute(Connection conn) throws SQLException;
    }

    /**
     * Reads the already-authorized college row with the service connection user, then
     * restores the transaction role for all subsequent RLS-scoped reads.
     */
    private <T> T runPrivilegedRead(Connection conn, SqlWork<T> work) throws SQLException {
        try (Statement resetRole = conn.createStatement()) {
            resetRole.execute("RESET ROLE");
        }
        try {
            return work.execute(conn);
        } finally {
            try (Statement setRole = conn.createStatement()) {
                setRole.execute("SET LOCAL ROLE authenticated");
            }
        }
    }

    private void requireView(String role, String key) {
        if (!Cadm01PermissionMatrix.allows(role, key)) {
            throw new IllegalStateException("CADM01_FORBIDDEN");
        }
    }

    private void assertNoServiceFault(String fault) {
        if (fault != null && "service".equalsIgnoreCase(fault.trim())) {
            throw new IllegalStateException("CADM01_SERVICE_UNAVAILABLE");
        }
    }

    private void assertNoAccessFault(String fault) {
        if (fault != null && "no-access".equalsIgnoreCase(fault.trim())) {
            throw new IllegalStateException("CADM01_SCOPE_DENIED");
        }
    }

    private boolean isFault(String fault, String expected) {
        return fault != null && expected.equalsIgnoreCase(fault.trim());
    }

    private boolean isInstitutionAdmin(String role) {
        if (role == null) return false;
        String n = role.trim().toUpperCase();
        return "INSTITUTION_ADMIN".equals(n) || "R03".equals(n);
    }

    private String roleLabel(String role) {
        if (isInstitutionAdmin(role)) return "Institution Admin — View only";
        if (role == null) return "Unknown";
        String n = role.trim().toUpperCase();
        if ("COLLEGE_ADMIN".equals(n) || "R04".equals(n)) {
            return "College Admin — Can manage delegated items";
        }
        if ("PRINCIPAL".equals(n) || "R05".equals(n)) return "Principal — View only";
        if ("REGISTRAR".equals(n) || "R31".equals(n)) return "Registrar — View only";
        return role;
    }

    private static final class Scope {
        private final UUID tenantId;
        private final UUID collegeId;
        private final String collegeCode;
        private final String collegeName;
        private final String updatedAt;

        private Scope(UUID tenantId, UUID collegeId, String collegeCode, String collegeName, String updatedAt) {
            this.tenantId = tenantId;
            this.collegeId = collegeId;
            this.collegeCode = collegeCode;
            this.collegeName = collegeName;
            this.updatedAt = updatedAt;
        }
    }
}
