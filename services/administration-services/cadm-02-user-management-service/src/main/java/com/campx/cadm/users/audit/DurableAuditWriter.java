package com.campx.cadm.users.audit;

import com.campx.cadm.users.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * CADM-02-US-012 shared audit via {@code audit.log_event} (no second store).
 * Payload holds references and field names only — never emails, tokens or secrets.
 */
public final class DurableAuditWriter {

    public static final String ACTION_INVITE_INTENT = "CADM02_INVITE_INTENT";
    public static final String ACTION_INVITE_OUTCOME = "CADM02_INVITE_OUTCOME";
    public static final String ACTION_PROFILE_EDIT_INTENT = "CADM02_PROFILE_EDIT_INTENT";
    public static final String ACTION_PROFILE_EDIT_OUTCOME = "CADM02_PROFILE_EDIT_OUTCOME";
    public static final String ACTION_LIFECYCLE_INTENT = "CADM02_LIFECYCLE_INTENT";
    public static final String ACTION_LIFECYCLE_OUTCOME = "CADM02_LIFECYCLE_OUTCOME";
    public static final String ACTION_BLOCKED = "CADM02_ACTION_BLOCKED";
    public static final String ACTION_PROBE = "CADM02_AUDIT_PROBE";

    public static final String ENTITY_TYPE = "CADM02_USER_ADMIN";

    /** Shared-audit read for S08 — college scope via detail.collegeId (column often null). */
    public static final String HISTORY_SELECT_SQL =
            "SELECT id, event_time, principal_id, action, resource_type, resource_id, status, "
                    + "correlation_id, detail::text "
                    + "FROM audit.events "
                    + "WHERE tenant_id = ? AND action LIKE 'CADM02_%' "
                    + "AND ("
                    + "  college_id = ? OR detail->>'collegeId' = ?"
                    + ") "
                    + "ORDER BY event_time DESC LIMIT 100";

    private static volatile boolean auditDisabledForTests = false;
    private static volatile boolean auditUnavailableFault = false;
    private static volatile boolean outcomeUnconfirmedFault = false;

    private DurableAuditWriter() {
    }

    public static void setAuditDisabledForTests(boolean disabled) {
        auditDisabledForTests = disabled;
    }

    public static void setAuditUnavailableFault(boolean unavailable) {
        auditUnavailableFault = unavailable;
    }

    /** Simulates outcome write returning null / unconfirmed (US-012). */
    public static void setOutcomeUnconfirmedFault(boolean unconfirmed) {
        outcomeUnconfirmedFault = unconfirmed;
    }

    public static void resetFaults() {
        auditDisabledForTests = false;
        auditUnavailableFault = false;
        outcomeUnconfirmedFault = false;
    }

    public static UUID writeIntent(Connection conn, UserSecurityContext ctx, UUID tenantId,
                                   String entityId, String idempotencyRef, String fieldNamesCsv)
            throws SQLException {
        return writeIntent(conn, ctx, tenantId, ACTION_INVITE_INTENT, entityId, idempotencyRef, fieldNamesCsv);
    }

    public static UUID writeIntent(Connection conn, UserSecurityContext ctx, UUID tenantId,
                                   String action, String entityId, String idempotencyRef, String fieldNamesCsv)
            throws SQLException {
        return append(conn, ctx, tenantId, action == null ? ACTION_INVITE_INTENT : action, entityId, "intent",
                idempotencyRef, fieldNamesCsv, "PENDING");
    }

    public static UUID writeOutcome(Connection conn, UserSecurityContext ctx, UUID tenantId,
                                    String entityId, String idempotencyRef, String fieldNamesCsv,
                                    String outcome) throws SQLException {
        return writeOutcome(conn, ctx, tenantId, ACTION_INVITE_OUTCOME, entityId, idempotencyRef, fieldNamesCsv, outcome);
    }

    public static UUID writeOutcome(Connection conn, UserSecurityContext ctx, UUID tenantId,
                                    String action, String entityId, String idempotencyRef, String fieldNamesCsv,
                                    String outcome) throws SQLException {
        if (outcomeUnconfirmedFault) {
            throw new AuditUnconfirmedException("CADM02_AUDIT_OUTCOME_UNCONFIRMED");
        }
        String statusOutcome = outcome == null ? "UNKNOWN" : outcome;
        return append(conn, ctx, tenantId, action == null ? ACTION_INVITE_OUTCOME : action, entityId, "outcome",
                idempotencyRef, fieldNamesCsv, statusOutcome);
    }

    public static UUID writeProfileEditIntent(Connection conn, UserSecurityContext ctx, UUID tenantId,
                                              String entityId, String idempotencyRef, String fieldNamesCsv)
            throws SQLException {
        return writeIntent(conn, ctx, tenantId, ACTION_PROFILE_EDIT_INTENT, entityId, idempotencyRef, fieldNamesCsv);
    }

    public static UUID writeProfileEditOutcome(Connection conn, UserSecurityContext ctx, UUID tenantId,
                                               String entityId, String idempotencyRef, String fieldNamesCsv,
                                               String outcome) throws SQLException {
        return writeOutcome(conn, ctx, tenantId, ACTION_PROFILE_EDIT_OUTCOME, entityId, idempotencyRef,
                fieldNamesCsv, outcome);
    }

    /** US-018 — write refused; references only (operation name, actor, college). */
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
            throw new AuditUnavailableException("CADM02_AUDIT_UNAVAILABLE");
        }
        if (conn == null) {
            throw new AuditUnavailableException("CADM02_AUDIT_UNAVAILABLE");
        }
        // References + field names only — no personal values.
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
            String status = mapStatus(outcome);
            ps.setString(6, status);
            ps.setString(7, payload);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getObject(1) == null) {
                    throw new AuditUnconfirmedException("CADM02_AUDIT_OUTCOME_UNCONFIRMED");
                }
                return (UUID) rs.getObject(1);
            }
        } catch (AuditUnavailableException ex) {
            throw ex;
        } catch (AuditUnconfirmedException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw new AuditUnavailableException("CADM02_AUDIT_UNAVAILABLE", ex);
        }
    }

    private static String mapStatus(String outcome) {
        if (outcome == null) return "SUCCESS";
        if ("blocked".equalsIgnoreCase(outcome) || "DENIED".equalsIgnoreCase(outcome)) return "DENIED";
        if ("failed".equalsIgnoreCase(outcome) || "FAILED".equalsIgnoreCase(outcome)) return "FAILED";
        if ("PENDING".equalsIgnoreCase(outcome)) return "SUCCESS"; // intent recorded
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
