package com.campx.academic.analytics.security;

import com.campx.academic.analytics.exception.AnalyticsExceptions.AnalyticsForbiddenException;
import com.campx.academic.analytics.exception.AnalyticsExceptions.AnalyticsUnauthorizedException;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

/**
 * Trusted identity + RLS claims for ACD-10 Monitoring & Analytics.
 * Canonical permission family: {@code acd10.*} (G-AUTH-01). Export is fail-closed separately (G-EXP-01).
 */
public class UserSecurityContext {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(UserSecurityContext.class);

    private final UUID userId;
    private final UUID tenantId;
    private final boolean platformScope;
    private final String userRole;
    private final String departmentId;

    public UserSecurityContext(UUID userId, UUID tenantId, String role, String departmentId) {
        this(userId, tenantId, isPlatformRole(role), role, departmentId);
    }

    public UserSecurityContext(UUID userId, UUID tenantId, String role) {
        this(userId, tenantId, isPlatformRole(role), role, null);
    }

    private static boolean isPlatformRole(String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase();
        return "PLATFORM_ADMIN".equals(r) || "SUPER_ADMIN".equals(r);
    }

    public UserSecurityContext(UUID userId, UUID tenantId, boolean platformScope, String userRole, String departmentId) {
        if (userId == null && !platformScope) {
            // Allow null userId only for legacy in-memory unit fixtures; postgres path requires UUID.
        }
        if (tenantId == null && !platformScope) {
            throw new IllegalArgumentException("Missing or null authenticated tenant ID");
        }
        this.userId = userId;
        this.tenantId = tenantId;
        this.platformScope = platformScope;
        this.userRole = (userRole != null && !userRole.trim().isEmpty()) ? userRole.trim() : null;
        this.departmentId = departmentId;
    }

    public UUID getUserId() { return userId; }
    public UUID getTenantId() { return tenantId; }
    public boolean isPlatformScope() { return platformScope; }
    public String getRole() { return userRole != null ? userRole.toUpperCase() : "ANONYMOUS"; }
    public String getUserRole() { return userRole; }
    public String getDepartmentId() { return departmentId; }

    public boolean isCollegeAdmin() {
        String role = getRole();
        return "COLLEGE_ADMIN".equals(role) || "ACADEMIC_ADMIN".equals(role);
    }

    public boolean isHod() {
        String role = getRole();
        return "HOD".equals(role) || "HEAD_OF_DEPARTMENT".equals(role) || "DEPARTMENT_HEAD".equals(role);
    }

    public boolean isFaculty() {
        return "FACULTY".equals(getRole());
    }

    public boolean isPlatformAdmin() {
        return "PLATFORM_ADMIN".equals(getRole()) || "SUPER_ADMIN".equals(getRole());
    }

    public static UserSecurityContext fromHeaders(String userIdHeader, String tenantIdHeader, String userRoleHeader) {
        return fromHeaders(userIdHeader, tenantIdHeader, userRoleHeader, null);
    }

    public static UserSecurityContext fromHeaders(String userIdHeader, String tenantIdHeader,
                                                  String userRoleHeader, String departmentIdHeader) {
        if (userIdHeader == null || userIdHeader.trim().isEmpty()) {
            throw new AnalyticsUnauthorizedException("Missing required authenticated user ID (X-User-Id)");
        }
        UUID userUuid;
        try {
            userUuid = UUID.fromString(userIdHeader.trim());
        } catch (IllegalArgumentException e) {
            throw new AnalyticsUnauthorizedException("Invalid authenticated user ID: must be a UUID");
        }
        if (tenantIdHeader == null || tenantIdHeader.trim().isEmpty()) {
            throw new AnalyticsUnauthorizedException("Missing required tenant ID (X-Tenant-Id)");
        }
        UUID tenantUuid;
        try {
            tenantUuid = UUID.fromString(tenantIdHeader.trim());
        } catch (IllegalArgumentException e) {
            throw new AnalyticsUnauthorizedException("Invalid tenant ID: must be a UUID");
        }
        return new UserSecurityContext(userUuid, tenantUuid, false, userRoleHeader, departmentIdHeader);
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
            throw new AnalyticsForbiddenException(
                    "Missing or denied permission: " + permissionCode,
                    "ACD10_ANALYTICS_FORBIDDEN");
        }
    }

    public void requireAcD10Permission(Connection conn, String permissionCode) throws SQLException {
        if (permissionCode == null || permissionCode.trim().isEmpty()) {
            throw new AnalyticsForbiddenException(
                    "Analytics require acd10.* permission keys; rejected: null",
                    "ACD10_WRONG_PERMISSION_FAMILY");
        }
        String normalized = permissionCode.trim();
        if (!normalized.startsWith("acd10.")) {
            throw new AnalyticsForbiddenException(
                    "Analytics require acd10.* permission keys; rejected: " + normalized,
                    "ACD10_WRONG_PERMISSION_FAMILY");
        }
        requirePermission(conn, normalized);
    }

    public void applyClaimsAndRole(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("SET LOCAL ROLE authenticated");
        }
        StringBuilder claims = new StringBuilder();
        claims.append("{\"sub\":\"").append(userId != null ? userId : UUID.randomUUID()).append("\"");
        if (tenantId != null) {
            claims.append(",\"role\":\"authenticated\",\"tenant_id\":\"").append(tenantId).append("\"");
            claims.append(",\"app_metadata\":{\"tenant_id\":\"").append(tenantId).append("\"}");
        } else {
            claims.append(",\"role\":\"authenticated\"");
        }
        if (userRole != null) {
            claims.append(",\"user_role\":\"").append(escapeJson(userRole)).append("\"");
        }
        claims.append("}");
        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', ?, true)")) {
            ps.setString(1, claims.toString());
            ps.execute();
        }
        if (tenantId != null) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claim.tenant_id', ?, true)")) {
                ps.setString(1, tenantId.toString());
                ps.execute();
            }
        }
        if (userId != null) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claim.sub', ?, true)")) {
                ps.setString(1, userId.toString());
                ps.execute();
            }
        }
        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claim.role', ?, true)")) {
            ps.setString(1, "authenticated");
            ps.execute();
        }
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
