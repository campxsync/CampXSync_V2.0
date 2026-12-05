package com.campx.academic.subject.security;

import com.campx.academic.subject.config.DatabaseConnectionManager;
import com.campx.academic.subject.exception.SubjectForbiddenException;
import com.campx.academic.subject.exception.SubjectUnauthorizedException;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

/**
 * Handles authenticated security context extraction, UUID validation,
 * PostgreSQL transaction lifecycle, and role switching to 'authenticated'
 * with bound 'request.jwt.claims' for ACD-03 Subject Management Service.
 */
public class UserSecurityContext {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(UserSecurityContext.class);

    private final UUID userId;
    private final UUID tenantId;
    private final String userRole;
    private final boolean platformScope;

    public UserSecurityContext(UUID userId, UUID tenantId) {
        this(userId, tenantId, null, false);
    }

    public UserSecurityContext(UUID userId, UUID tenantId, String userRole) {
        this(userId, tenantId, userRole, false);
    }

    public UserSecurityContext(UUID userId, UUID tenantId, String userRole, boolean platformScope) {
        if (userId == null) {
            throw new IllegalArgumentException("Missing or null authenticated user ID");
        }
        if (tenantId == null && !platformScope) {
            throw new IllegalArgumentException("Missing or null authenticated tenant ID");
        }
        this.userId = userId;
        this.tenantId = tenantId;
        this.userRole = userRole != null && !userRole.trim().isEmpty() ? userRole.trim() : null;
        this.platformScope = platformScope;
    }

    public UUID getUserId() { return userId; }
    public UUID getTenantId() { return tenantId; }
    public String getUserRole() { return userRole; }
    public boolean isPlatformScope() { return platformScope; }

    public static UserSecurityContext fromHeaders(String userIdHeader, String tenantIdHeader) {
        return fromHeaders(userIdHeader, tenantIdHeader, null);
    }

    public static UserSecurityContext fromHeaders(String userIdHeader, String tenantIdHeader, String roleHeader) {
        if (userIdHeader == null || userIdHeader.trim().isEmpty()) {
            throw new SubjectUnauthorizedException("Missing required X-User-Id header for subject operations");
        }

        UUID userUuid;
        try {
            userUuid = UUID.fromString(userIdHeader.trim());
        } catch (IllegalArgumentException e) {
            throw new SubjectUnauthorizedException("Invalid X-User-Id format: " + userIdHeader);
        }

        if (tenantIdHeader == null || tenantIdHeader.trim().isEmpty()) {
            throw new SubjectForbiddenException("Missing required X-Tenant-Id header for subject operations");
        }

        UUID tenantUuid;
        try {
            tenantUuid = UUID.fromString(tenantIdHeader.trim());
        } catch (IllegalArgumentException e) {
            throw new SubjectForbiddenException("Invalid X-Tenant-Id format: " + tenantIdHeader);
        }

        return new UserSecurityContext(userUuid, tenantUuid, roleHeader, false);
    }

    public void applyClaimsAndRole(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("SET LOCAL ROLE authenticated");
        }

        String claimsJson;
        if (tenantId != null) {
            if (userRole != null) {
                claimsJson = String.format(
                        "{\"sub\":\"%s\",\"role\":\"authenticated\",\"tenant_id\":\"%s\",\"user_role\":\"%s\",\"app_metadata\":{\"tenant_id\":\"%s\"}}",
                        userId, tenantId, escapeJson(userRole), tenantId
                );
            } else {
                claimsJson = String.format(
                        "{\"sub\":\"%s\",\"role\":\"authenticated\",\"tenant_id\":\"%s\",\"app_metadata\":{\"tenant_id\":\"%s\"}}",
                        userId, tenantId, tenantId
                );
            }
        } else {
            claimsJson = String.format("{\"sub\":\"%s\",\"role\":\"authenticated\"}", userId);
        }

        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', ?, true)")) {
            ps.setString(1, claimsJson);
            ps.execute();
        }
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
            throw new SubjectForbiddenException("Permission denied: " + permissionCode);
        }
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
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    logger.warn("Transaction rollback encountered error: {}", rollbackEx.getMessage());
                }
                if (e instanceof RuntimeException) {
                    throw (RuntimeException) e;
                }
                throw new RuntimeException("Database operation failed: " + e.getMessage(), e);
            } finally {
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException ignored) {}
            }
        } catch (SQLException e) {
            throw new RuntimeException("Database connection error: " + e.getMessage(), e);
        }
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}