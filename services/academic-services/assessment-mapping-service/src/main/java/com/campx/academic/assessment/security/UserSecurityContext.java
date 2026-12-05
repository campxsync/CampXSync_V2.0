package com.campx.academic.assessment.security;

import com.campx.academic.assessment.config.DatabaseConnectionManager;
import com.campx.academic.assessment.exception.AssessmentSecurityException;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

/**
 * Trusted identity + RLS claims for ACD-09.
 * G-AUTH-02: {@code acd09.*} + {@link AssessmentResourceType#ASSESSMENT}.
 */
public class UserSecurityContext {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(UserSecurityContext.class);
    public static final AssessmentResourceType BOUND_RESOURCE_TYPE = AssessmentResourceType.ASSESSMENT;

    private final UUID userId;
    private final UUID tenantId;
    private final boolean platformScope;
    private final String userRole;

    public UserSecurityContext(UUID userId, UUID tenantId, boolean platformScope, String userRole) {
        if (userId == null) throw new IllegalArgumentException("Missing or null authenticated user ID");
        if (tenantId == null && !platformScope) {
            throw new IllegalArgumentException("Missing or null authenticated tenant ID");
        }
        this.userId = userId;
        this.tenantId = tenantId;
        this.platformScope = platformScope;
        this.userRole = (userRole != null && !userRole.trim().isEmpty()) ? userRole.trim() : null;
    }

    public UUID getUserId() { return userId; }
    public UUID getTenantId() { return tenantId; }
    public boolean isPlatformScope() { return platformScope; }
    public String getUserRole() { return userRole; }

    public static UserSecurityContext fromHeaders(String userIdHeader, String tenantIdHeader, String userRoleHeader) {
        if (userIdHeader == null || userIdHeader.trim().isEmpty()) {
            throw AssessmentSecurityException.unauthorized("Missing required authenticated user ID (X-User-Id)");
        }
        UUID userUuid;
        try {
            userUuid = UUID.fromString(userIdHeader.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid authenticated user ID: must be a UUID");
        }
        if (tenantIdHeader == null || tenantIdHeader.trim().isEmpty()) {
            throw AssessmentSecurityException.unauthorized("Missing required tenant ID (X-Tenant-Id)");
        }
        UUID tenantUuid;
        try {
            tenantUuid = UUID.fromString(tenantIdHeader.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid tenant ID: must be a UUID");
        }
        return new UserSecurityContext(userUuid, tenantUuid, false, userRoleHeader);
    }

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
            throw AssessmentSecurityException.permissionDenied(permissionCode);
        }
    }

    public void requireAssessmentFamilyPermission(Connection conn, String permissionCode) throws SQLException {
        requireAssessmentFamilyPermission(conn, permissionCode, BOUND_RESOURCE_TYPE);
    }

    public void requireAssessmentFamilyPermission(Connection conn, String permissionCode,
                                                  AssessmentResourceType resourceType) throws SQLException {
        if (permissionCode == null || permissionCode.trim().isEmpty()) {
            throw AssessmentSecurityException.wrongPermissionFamily("null");
        }
        String normalized = permissionCode.trim();
        if (!normalized.startsWith("acd09.")) {
            throw AssessmentSecurityException.wrongPermissionFamily(normalized);
        }
        if (resourceType == null || resourceType != AssessmentResourceType.ASSESSMENT) {
            throw AssessmentSecurityException.wrongResourceType(
                    resourceType == null ? "null" : resourceType.name());
        }
        requirePermission(conn, normalized);
    }

    public void applyClaimsAndRole(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("SET LOCAL ROLE authenticated");
        }
        StringBuilder claims = new StringBuilder();
        claims.append("{\"sub\":\"").append(userId).append("\"");
        if (tenantId != null) {
            claims.append(",\"role\":\"authenticated\",\"tenant_id\":\"").append(tenantId).append("\"");
            claims.append(",\"app_metadata\":{\"tenant_id\":\"").append(tenantId).append("\"}");
        } else {
            claims.append(",\"role\":\"authenticated\"");
        }
        if (userRole != null) {
            claims.append(",\"user_role\":\"").append(escapeJson(userRole)).append("\"");
        }
        claims.append(",\"acd_resource_type\":\"ASSESSMENT\"}");
        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', ?, true)")) {
            ps.setString(1, claims.toString());
            ps.execute();
        }
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    @FunctionalInterface
    public interface TransactionCallback<T> {
        T execute(Connection conn) throws SQLException;
    }

    public <T> T executeInTransaction(DatabaseConnectionManager connectionManager, TransactionCallback<T> action) {
        try (Connection conn = connectionManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                applyClaimsAndRole(conn);
                T result = action.execute(conn);
                conn.commit();
                return result;
            } catch (Exception e) {
                try { conn.rollback(); } catch (SQLException ignored) {}
                if (e instanceof RuntimeException) throw (RuntimeException) e;
                throw new RuntimeException("Database operation failed: " + e.getMessage(), e);
            } finally {
                try { conn.setAutoCommit(true); } catch (SQLException ignored) {}
            }
        } catch (SQLException e) {
            throw new RuntimeException("Database connection error: " + e.getMessage(), e);
        }
    }
}
