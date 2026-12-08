package com.campx.cadm.auditcompliance.audit;

import com.campx.cadm.auditcompliance.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * CADM-07 shared audit via {@code audit.log_event} (fail-closed; no cadm07 audit table).
 */
public final class DurableAuditWriter {

    public static final String ACTION_ACCESS_DENIED = "CADM07_ACCESS_DENIED";
    public static final String ACTION_SEARCH = "CADM07_SEARCH";
    public static final String ACTION_CHECKLIST_VIEW = "CADM07_CHECKLIST_VIEW";
    public static final String ACTION_CROSS_COLLEGE_DENIED = "CADM07_CROSS_COLLEGE_DENIED";
    public static final String ACTION_EVIDENCE_DENIED = "CADM07_EVIDENCE_DENIED";
    public static final String ACTION_EVIDENCE_SUBMIT = "CADM07_EVIDENCE_SUBMIT";
    public static final String ACTION_EVIDENCE_REVIEW = "CADM07_EVIDENCE_REVIEW";
    public static final String ACTION_EVIDENCE_APPROVE = "CADM07_EVIDENCE_APPROVE";
    public static final String ACTION_EVIDENCE_DOWNLOAD = "CADM07_EVIDENCE_DOWNLOAD";
    public static final String ACTION_EVIDENCE_EXPORT = "CADM07_EVIDENCE_EXPORT";
    public static final String ACTION_APPEND_ONLY_DENIED = "CADM07_APPEND_ONLY_DENIED";
    public static final String ACTION_DEPARTMENT_DENIED = "CADM07_DEPARTMENT_SCOPE_DENIED";
    public static final String ACTION_HISTORY_DENIED = "CADM07_HISTORY_DENIED";
    public static final String ACTION_HISTORY_VIEW = "CADM07_HISTORY_VIEW";
    public static final String ACTION_EXPORT_DENIED = "CADM07_EXPORT_DENIED";
    public static final String ACTION_REMEDIATION = "CADM07_REMEDIATION";
    public static final String ACTION_NOTES = "CADM07_NOTES";
    public static final String ACTION_AUTHORITY = "CADM07_AUTHORITY_GRANT";
    public static final String ENTITY_TYPE = "CADM07_AUDIT_COMPLIANCE";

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
            throw new AuditUnavailableException("CADM07_AUDIT_UNAVAILABLE");
        }
        String payload = "{"
                + "\"outcome\":\"" + escape(outcome) + "\","
                + "\"actorId\":\"" + safe(ctx != null ? ctx.getUserId() : null) + "\","
                + "\"collegeId\":\"" + safe(ctx != null ? ctx.getCollegeId() : null) + "\","
                + "\"entityRef\":\"" + escape(entityRef) + "\","
                + "\"note\":\"" + escape(summaryNote) + "\""
                + "}";
        UUID collegeId = ctx != null ? ctx.getCollegeId() : null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT audit.log_event(?, ?, ?, ?, ?, ?, 'INFO', NULL, ?::jsonb, ?)")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, ctx != null ? ctx.getUserId() : null);
            ps.setString(3, action == null ? ACTION_ACCESS_DENIED : action);
            ps.setString(4, ENTITY_TYPE);
            ps.setObject(5, parseUuidOrNull(entityRef));
            ps.setString(6, "DENIED".equalsIgnoreCase(outcome) ? "DENIED" : "SUCCESS");
            ps.setString(7, payload);
            ps.setObject(8, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getObject(1) == null) {
                    throw new AuditUnavailableException("CADM07_AUDIT_OUTCOME_UNCONFIRMED");
                }
                return (UUID) rs.getObject(1);
            }
        } catch (AuditUnavailableException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw new AuditUnavailableException("CADM07_AUDIT_UNAVAILABLE", ex);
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