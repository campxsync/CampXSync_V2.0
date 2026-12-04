package com.campx.cadm.resources.audit;

import com.campx.cadm.resources.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * CADM-05 shared audit via {@code audit.log_event} (fail-closed, no CADM-05 audit table).
 * Ordinary successful reads are NOT audited (US-032); denials and write attempts ARE audited (US-007).
 */
public final class DurableAuditWriter {

    public static final String ACTION_DENIED = "CADM05_ACTION_DENIED";
    public static final String ACTION_WRITE_REFUSED = "CADM05_WRITE_REFUSED";
    public static final String ENTITY_TYPE = "CADM05_RESOURCES";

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
        public AuditUnavailableException(String message) { super(message); }
        public AuditUnavailableException(String message, Throwable cause) { super(message, cause); }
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
            throw new AuditUnavailableException("CADM05_AUDIT_UNAVAILABLE");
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
                    throw new AuditUnavailableException("CADM05_AUDIT_OUTCOME_UNCONFIRMED");
                }
                return (UUID) rs.getObject(1);
            }
        } catch (AuditUnavailableException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw new AuditUnavailableException("CADM05_AUDIT_UNAVAILABLE", ex);
        }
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
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
