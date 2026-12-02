package com.campx.cadm.access.audit;

import com.campx.cadm.access.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * CADM-03 shared audit via {@code audit.log_event} (fail-closed).
 */
public final class DurableAuditWriter {

    public static final String ACTION_PROBE = "CADM03_AUDIT_PROBE";
    public static final String ACTION_BLOCKED = "CADM03_ACTION_BLOCKED";
    public static final String ACTION_READ = "CADM03_READ";
    public static final String ENTITY_TYPE = "CADM03_ROLES_ACCESS";

    private static volatile boolean auditDisabledForTests = false;
    private static volatile boolean auditUnavailableFault = false;

    private DurableAuditWriter() {
    }

    public static void setAuditDisabledForTests(boolean disabled) {
        auditDisabledForTests = disabled;
    }

    public static void setAuditUnavailableFault(boolean unavailable) {
        auditUnavailableFault = unavailable;
    }

    public static void resetFaults() {
        auditDisabledForTests = false;
        auditUnavailableFault = false;
    }

    public static UUID writeBlocked(Connection conn, UserSecurityContext ctx, UUID tenantId,
                                    String entityId, String operationRef, String fieldNamesCsv)
            throws SQLException {
        return append(conn, ctx, tenantId, ACTION_BLOCKED, entityId, "blocked",
                operationRef, fieldNamesCsv, "DENIED");
    }

    public static UUID append(Connection conn, UserSecurityContext ctx, UUID tenantId,
                              String action, String entityId, String phase,
                              String idempotencyRef, String fieldNamesCsv, String outcome)
            throws SQLException {
        if (auditDisabledForTests || auditUnavailableFault) {
            throw new AuditUnavailableException("CADM03_AUDIT_UNAVAILABLE");
        }
        if (conn == null) {
            throw new AuditUnavailableException("CADM03_AUDIT_UNAVAILABLE");
        }
        String payload = "{"
                + "\"phase\":\"" + escape(phase) + "\","
                + "\"outcome\":\"" + escape(outcome) + "\","
                + "\"idempotencyRef\":\"" + escape(idempotencyRef) + "\","
                + "\"fieldNames\":\"" + escape(fieldNamesCsv) + "\","
                + "\"actorId\":\"" + safe(ctx != null ? ctx.getUserId() : null) + "\","
                + "\"collegeId\":\"" + safe(ctx != null ? ctx.getCollegeId() : null) + "\","
                + "\"entityRef\":\"" + escape(entityId) + "\""
                + "}";
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT audit.log_event(?, ?, ?, ?, ?, ?, 'INFO', NULL, ?::jsonb, NULL)")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, ctx != null ? ctx.getUserId() : null);
            ps.setString(3, action == null ? ACTION_PROBE : action);
            ps.setString(4, ENTITY_TYPE);
            UUID resourceUuid = parseUuidOrNull(entityId);
            ps.setObject(5, resourceUuid);
            ps.setString(6, mapStatus(outcome));
            ps.setString(7, payload);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getObject(1) == null) {
                    throw new AuditUnconfirmedException("CADM03_AUDIT_OUTCOME_UNCONFIRMED");
                }
                return (UUID) rs.getObject(1);
            }
        } catch (AuditUnavailableException ex) {
            throw ex;
        } catch (AuditUnconfirmedException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw new AuditUnavailableException("CADM03_AUDIT_UNAVAILABLE", ex);
        }
    }

    private static String mapStatus(String outcome) {
        if (outcome == null) return "SUCCESS";
        if ("DENIED".equalsIgnoreCase(outcome) || "blocked".equalsIgnoreCase(outcome)) return "DENIED";
        return "SUCCESS";
    }

    private static UUID parseUuidOrNull(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String safe(UUID id) {
        return id == null ? "" : id.toString();
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    public static final class AuditUnavailableException extends IllegalStateException {
        public AuditUnavailableException(String message) {
            super(message);
        }

        public AuditUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static final class AuditUnconfirmedException extends IllegalStateException {
        public AuditUnconfirmedException(String message) {
            super(message);
        }
    }
}