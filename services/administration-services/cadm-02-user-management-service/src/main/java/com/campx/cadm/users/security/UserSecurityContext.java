package com.campx.cadm.users.security;

import com.campx.cadm.users.config.DatabaseConnectionManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

public class UserSecurityContext {
    public interface TransactionCallback<T> {
        T execute(Connection conn) throws SQLException;
    }

    public static final String DEFAULT_PLATFORM_ADMIN_ID = "00000000-0000-0000-0000-000000000001";

    private final UUID userId;
    private final UUID tenantId;
    private final UUID collegeId;

    public UserSecurityContext(UUID userId, UUID tenantId) {
        this(userId, tenantId, null);
    }

    public UserSecurityContext(UUID userId, UUID tenantId, UUID collegeId) {
        this.userId = userId;
        this.tenantId = tenantId;
        this.collegeId = collegeId;
    }

    public static UserSecurityContext fromPlatformHeaders(String userIdHeader, String tenantIdHeader, String collegeIdHeader) {
        String effectiveUserId = userIdHeader;
        if (effectiveUserId == null || effectiveUserId.trim().isEmpty()) {
            effectiveUserId = DEFAULT_PLATFORM_ADMIN_ID;
        }
        UUID userUuid = UUID.fromString(effectiveUserId.trim());
        UUID tenantUuid = tenantIdHeader == null || tenantIdHeader.trim().isEmpty() ? null : UUID.fromString(tenantIdHeader.trim());
        UUID collegeUuid = collegeIdHeader == null || collegeIdHeader.trim().isEmpty() ? null : UUID.fromString(collegeIdHeader.trim());
        return new UserSecurityContext(userUuid, tenantUuid, collegeUuid);
    }

    public <T> T executeInTransaction(DatabaseConnectionManager db, TransactionCallback<T> callback) {
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                applyClaimsAndRole(conn);
                T out = callback.execute(conn);
                conn.commit();
                return out;
            } catch (SQLException ex) {
                conn.rollback();
                throw new IllegalStateException(ex.getMessage(), ex);
            } catch (RuntimeException ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException(ex.getMessage(), ex);
        }
    }

    public void applyClaimsAndRole(Connection conn) throws SQLException {
        try (Statement role = conn.createStatement()) {
            role.execute("SET LOCAL ROLE authenticated");
        }
        String claims = "{\"sub\":\"" + userId + "\",\"tenant_id\":\"" + tenantId + "\",\"user_role\":\"college_admin\""
                + (collegeId == null ? "" : ",\"college_id\":\"" + collegeId + "\"") + "}";
        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', ?, true)")) {
            ps.setString(1, claims);
            ps.execute();
        }
    }

    /**
     * Authoritative runtime check — {@code iam.has_permission} → {@code iam.grant_scopes}
     * → {@code iam.role_assignments} + {@code iam.role_permissions}. Never trust role-name matrices.
     */
    public boolean hasPermission(Connection conn, String permissionCode) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT iam.has_permission(?)")) {
            ps.setString(1, permissionCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    public void requirePermission(Connection conn, String permissionCode) throws SQLException {
        if (!hasPermission(conn, permissionCode)) {
            throw new Cadm02PermissionDeniedException(permissionCode);
        }
    }

    public UUID getUserId() { return userId; }
    public UUID getTenantId() { return tenantId; }
    public UUID getCollegeId() { return collegeId; }
}
