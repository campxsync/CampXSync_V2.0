package com.campx.academic.timetable.security;

import com.campx.academic.timetable.config.DatabaseConnectionManager;
import com.campx.academic.timetable.exception.TimetableForbiddenException;
import com.campx.academic.timetable.exception.TimetableUnauthorizedException;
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
 * with bound 'request.jwt.claims' for ACD-05 Timetable Management Service.
 */
public class UserSecurityContext {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(UserSecurityContext.class);

    private final UUID userId;
    private final UUID tenantId;
    private final UUID collegeId;
    private final UUID departmentId;
    private final String role;
    private final boolean platformScope;

    public static final String DEFAULT_SYSTEM_USER_ID = "00000000-0000-0000-0000-000000000001";

    public UserSecurityContext(UUID userId, UUID tenantId) {
        this(userId, tenantId, null, null, "authenticated", false);
    }

    public UserSecurityContext(UUID userId, UUID tenantId, UUID collegeId, UUID departmentId, String role, boolean platformScope) {
        if (userId == null) {
            throw new TimetableUnauthorizedException("Missing or null authenticated user ID");
        }
        if (tenantId == null && !platformScope) {
            throw new TimetableForbiddenException("Missing or null authenticated tenant ID");
        }
        this.userId = userId;
        this.tenantId = tenantId;
        this.collegeId = collegeId;
        this.departmentId = departmentId;
        this.role = role != null ? role : "authenticated";
        this.platformScope = platformScope;
    }

    public UUID getUserId() { return userId; }
    public UUID getTenantId() { return tenantId; }
    public UUID getCollegeId() { return collegeId; }
    public UUID getDepartmentId() { return departmentId; }
    public String getRole() { return role; }
    public boolean isPlatformScope() { return platformScope; }

    /** Returns a copy with CADM-04-resolved department scope bound (never from client input). */
    public UserSecurityContext withDepartment(UUID resolvedDepartmentId) {
        return new UserSecurityContext(userId, tenantId, collegeId, resolvedDepartmentId, role, platformScope);
    }

    public static UserSecurityContext fromHeaders(String userIdHeader, String tenantIdHeader, String collegeIdHeader, String roleHeader) {
        if (userIdHeader == null || userIdHeader.trim().isEmpty()) {
            throw new TimetableUnauthorizedException("Missing required authenticated user ID (X-User-Id)");
        }

        UUID userUuid;
        try {
            userUuid = UUID.fromString(userIdHeader.trim());
        } catch (IllegalArgumentException e) {
            throw new TimetableUnauthorizedException("Invalid X-User-Id format: " + userIdHeader);
        }

        if (tenantIdHeader == null || tenantIdHeader.trim().isEmpty()) {
            throw new TimetableForbiddenException("Missing required X-Tenant-Id header for timetable operations");
        }

        UUID tenantUuid;
        try {
            tenantUuid = UUID.fromString(tenantIdHeader.trim());
        } catch (IllegalArgumentException e) {
            throw new TimetableForbiddenException("Invalid X-Tenant-Id format: " + tenantIdHeader);
        }

        UUID collegeUuid = null;
        if (collegeIdHeader != null && !collegeIdHeader.trim().isEmpty()) {
            try {
                collegeUuid = UUID.fromString(collegeIdHeader.trim());
            } catch (IllegalArgumentException ignored) {}
        }

        String role = roleHeader != null && !roleHeader.trim().isEmpty() ? roleHeader.trim() : "authenticated";
        return new UserSecurityContext(userUuid, tenantUuid, collegeUuid, null, role, tenantUuid == null);
    }

    public boolean hasPermission(Connection conn, String permissionCode) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT iam.has_permission(?)")) {
            ps.setString(1, permissionCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    /** G-R04-02: {@code adm09.*} must never authorize timetable writes. */
    public static void rejectAdm09Bypass(String permissionCode) {
        if (permissionCode != null && permissionCode.trim().toLowerCase().startsWith("adm09.")) {
            throw new TimetableForbiddenException(
                    "CADM-09 adm09.* must not authorize academic timetable writes; rejected: " + permissionCode.trim());
        }
    }

    public void requireScheduleView(Connection conn) throws SQLException {
        if (hasPermission(conn, "acd09.view")
                || hasPermission(conn, "acd09.view.all")
                || hasPermission(conn, "acd09.view.own")
                || hasPermission(conn, "acd09.write")
                || hasPermission(conn, "acd09.manage")
                || hasPermission(conn, "acd09.review")) {
            return;
        }
        throw new TimetableForbiddenException("Missing or denied permission: acd09.view");
    }

    /**
     * Scheduling/modification requires {@code acd09.write|manage}.
     * Decision 6 temporary R04 deviation allows COLLEGE_ADMIN when keys absent.
     * Never accepts {@code adm09.*}.
     */
    public void requireScheduleWrite(Connection conn) throws SQLException {
        if ("FACULTY".equalsIgnoreCase(role) || "R10".equalsIgnoreCase(role)) {
            throw new TimetableForbiddenException("Faculty (R10) timetable writes are denied in this release (US-063)");
        }
        if (hasPermission(conn, "acd09.write")
                || hasPermission(conn, "acd09.manage")
                || hasPermission(conn, "acd09.write.own")) {
            return;
        }
        // Prove adm09 cannot satisfy this gate even if granted (G-R04-02 unchanged).
        if (hasPermission(conn, "adm09.write") || hasPermission(conn, "adm09.manage")) {
            rejectAdm09Bypass("adm09.write");
        }
        // ACD-G-R04-01 cutover: Decision-6 temporary R04 COLLEGE_ADMIN write deviation retired.
        throw new TimetableForbiddenException("Missing or denied permission: acd09.write");
    }

    /** Faculty allocation on {@code acd.section_faculty} requires {@code acd05.*}. */
    public void requireFacultyAllocationWrite(Connection conn) throws SQLException {
        if (hasPermission(conn, "acd05.write")
                || hasPermission(conn, "acd05.manage")
                || hasPermission(conn, "acd05.write.own")) {
            return;
        }
        // ACD-G-R04-01 cutover: Decision-6 temporary R04 faculty-allocation write deviation retired.
        throw new TimetableForbiddenException("Missing or denied permission: acd05.write");
    }

    /** Publishing a timetable requires {@code acd09.approve} (Principal R05 only in V1). Never accepts {@code adm09.*}. */
    public void requirePublishPermission(Connection conn) throws SQLException {
        if ("FACULTY".equalsIgnoreCase(role) || "R10".equalsIgnoreCase(role)) {
            throw new TimetableForbiddenException("Faculty (R10) timetable publish is denied in this release (US-063)");
        }
        if (hasPermission(conn, "acd09.approve")) {
            return;
        }
        if (hasPermission(conn, "adm09.approve") || hasPermission(conn, "adm09.manage") || hasPermission(conn, "adm09.write")) {
            rejectAdm09Bypass("adm09.approve");
        }
        throw new TimetableForbiddenException("Missing or denied publish permission: acd09.approve");
    }

    /** Resolves college_id from trusted context, or falls back to single active college for the tenant in PostgreSQL. */
    public UUID resolveEffectiveCollegeId(Connection conn) throws SQLException {
        if (collegeId != null) {
            return collegeId;
        }
        if (tenantId == null) {
            throw new TimetableForbiddenException("Missing tenant context for college resolution");
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL LIMIT 2")) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new TimetableForbiddenException("No active college found for tenant");
                }
                UUID found = (UUID) rs.getObject(1);
                if (rs.next()) {
                    throw new TimetableForbiddenException("Multiple colleges exist for tenant; X-College-Id header is required");
                }
                return found;
            }
        }
    }

    /**
     * Applies the in-transaction least-privilege role switch and claims binding:
     * 1. {@code SET LOCAL ROLE authenticated}
     * 2. {@code SELECT set_config('request.jwt.claims', ..., true)}
     *
     * @param conn Open active database connection.
     * @throws SQLException If database role switch or claims setting fails.
     */
    public void applyClaimsAndRole(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("SET LOCAL ROLE authenticated");
        }

        String safeRole = role != null ? role.trim() : "authenticated";
        String collegeField = collegeId != null ? ",\"college_id\":\"" + collegeId + "\"" : "";
        String claimsJson;
        if (tenantId != null) {
            claimsJson = String.format(
                    "{\"sub\":\"%s\",\"role\":\"authenticated\",\"tenant_id\":\"%s\",\"user_role\":\"%s\"%s,\"app_metadata\":{\"tenant_id\":\"%s\"},\"acd_resource_type\":\"TIMETABLE\"}",
                    userId, tenantId, safeRole, collegeField, tenantId
            );
        } else {
            claimsJson = String.format(
                    "{\"sub\":\"%s\",\"role\":\"authenticated\",\"user_role\":\"%s\"%s,\"acd_resource_type\":\"TIMETABLE\"}",
                    userId, safeRole, collegeField
            );
        }

        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', ?, true)")) {
            ps.setString(1, claimsJson);
            ps.execute();
        }
    }

    @FunctionalInterface
    public interface TransactionCallback<T> {
        T execute(Connection conn) throws SQLException;
    }

    /**
     * Executes a unit of work within a database transaction, applying authenticated
     * claims and least-privilege role, and ensuring complete role and claims reset
     * before returning the connection to the pool.
     */
    public <T> T executeInTransaction(DatabaseConnectionManager connectionManager, TransactionCallback<T> action) {
        if (connectionManager == null) {
            throw new IllegalArgumentException("DatabaseConnectionManager cannot be null");
        }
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
                try (Statement stmt = conn.createStatement()) {
                    stmt.execute("RESET ROLE");
                } catch (SQLException ignored) {}
                try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', '', false)")) {
                    ps.execute();
                } catch (SQLException ignored) {}
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException ignored) {}
            }
        } catch (SQLException e) {
            throw new RuntimeException("Database connection error: " + e.getMessage(), e);
        }
    }
}
