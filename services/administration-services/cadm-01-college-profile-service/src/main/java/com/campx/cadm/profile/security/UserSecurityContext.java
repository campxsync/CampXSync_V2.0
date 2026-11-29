package com.campx.cadm.profile.security;

import com.campx.cadm.profile.config.DatabaseConnectionManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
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

    public UserSecurityContext(UUID userId, UUID tenantId) {
        this.userId = userId;
        this.tenantId = tenantId;
    }

    public static UserSecurityContext fromPlatformHeaders(String userIdHeader, String tenantIdHeader) {
        String effectiveUserId = userIdHeader;
        if (effectiveUserId == null || effectiveUserId.trim().isEmpty()) {
            effectiveUserId = DEFAULT_PLATFORM_ADMIN_ID;
        }
        UUID userUuid = UUID.fromString(effectiveUserId.trim());
        UUID tenantUuid = tenantIdHeader == null || tenantIdHeader.trim().isEmpty() ? null : UUID.fromString(tenantIdHeader.trim());
        return new UserSecurityContext(userUuid, tenantUuid);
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
        String claims = "{\"sub\":\"" + userId + "\",\"tenant_id\":\"" + tenantId + "\",\"user_role\":\"college_admin\"}";
        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', ?, true)")) {
            ps.setString(1, claims);
            ps.execute();
        }
    }

    public UUID getUserId() { return userId; }
    public UUID getTenantId() { return tenantId; }
}
