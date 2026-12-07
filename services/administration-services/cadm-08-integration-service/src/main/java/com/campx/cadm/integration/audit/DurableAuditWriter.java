package com.campx.cadm.integration.audit;

import com.campx.cadm.integration.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * CADM-08 shared audit via {@code audit.log_event} (no CADM-08 audit table; US-049).
 * Never stores payloads, secrets, or destination business records.
 */
public final class DurableAuditWriter {

    public static final String ACTION_DENIED = "CADM08_ACCESS_DENIED";
    public static final String ACTION_OVERVIEW = "CADM08_OVERVIEW";
    public static final String ACTION_CATALOGUE = "CADM08_CATALOGUE";
    public static final String ACTION_IMPORT_SUBMIT = "CADM08_IMPORT_SUBMIT";
    public static final String ACTION_COURSE_VALIDATE = "CADM08_COURSE_VALIDATE";
    public static final String ACTION_COURSE_COMMIT = "CADM08_COURSE_COMMIT";
    public static final String ACTION_EXPORT_DENIED = "CADM08_EXPORT_DENIED";
    public static final String ACTION_EXPORT_REQUEST = "CADM08_EXPORT_REQUEST";
    public static final String ACTION_CONNECTOR_TEST = "CADM08_CONNECTOR_TEST";
    public static final String ENTITY_TYPE = "CADM08_INTEGRATION";

    private static volatile boolean auditUnavailableFault = false;

    private DurableAuditWriter() {
    }

    public static void setAuditUnavailableFault(boolean unavailable) {
        auditUnavailableFault = unavailable;
    }

    public static void resetFaults() {
        auditUnavailableFault = false;
    }

    public static class AuditUnavailableException extends RuntimeException {
        public AuditUnavailableException(String message) {
            super(message);
        }

        public AuditUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static UUID append(
            Connection conn,
            UserSecurityContext ctx,
            UUID tenantId,
            String action,
            String entityRef,
            String outcome,
            String summaryNote) throws SQLException {
        if (auditUnavailableFault || conn == null) {
            throw new AuditUnavailableException("CADM08_AUDIT_UNAVAILABLE");
        }
        String payload = "{"
                + "\"outcome\":\"" + escape(outcome) + "\","
                + "\"actorId\":\"" + safe(ctx != null ? ctx.getUserId() : null) + "\","
                + "\"collegeId\":\"" + safe(ctx != null ? ctx.getCollegeId() : null) + "\","
                + "\"entityRef\":\"" + escape(entityRef) + "\","
                + "\"note\":\"" + escape(summaryNote) + "\""
                + "}";
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT audit.log_event(?, ?, ?, ?, ?, ?, 'INFO', NULL, ?::jsonb, NULL)")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, ctx != null ? ctx.getUserId() : null);
            ps.setString(3, action == null ? ACTION_DENIED : action);
            ps.setString(4, ENTITY_TYPE);
            ps.setObject(5, parseUuidOrNull(entityRef));
            ps.setString(6, "DENIED".equalsIgnoreCase(outcome) ? "DENIED" : "SUCCESS");
            ps.setString(7, payload);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getObject(1) == null) {
                    throw new AuditUnavailableException("CADM08_AUDIT_OUTCOME_UNCONFIRMED");
                }
                return (UUID) rs.getObject(1);
            }
        } catch (AuditUnavailableException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw new AuditUnavailableException("CADM08_AUDIT_UNAVAILABLE", ex);
        }
    }

    private static UUID parseUuidOrNull(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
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
}
