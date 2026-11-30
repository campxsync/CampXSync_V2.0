package com.campx.cadm.profile.service;

import com.campx.cadm.profile.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * CADM-01-US-008 shared audit via audit.log_event (same transaction, fail closed).
 * Plain language: no second audit store; item + outcome only (no before/after until owner decides).
 */
public final class DurableAuditWriter {

    public static final String ACTION_TEST_PROBE = "CADM01_TEST_AUDIT_PROBE";
    public static final String ACTION_BLOCKED = "CADM01_ACTION_BLOCKED";
    public static final String ACTION_FAILED = "CADM01_ACTION_FAILED";
    public static final String ACTION_PROFILE_UPDATED = "CADM01_PROFILE_UPDATED";

    private static volatile boolean auditDisabledForTests = false;
    private static volatile boolean auditUnavailableFault = false;

    private DurableAuditWriter() {
    }

    public static void setAuditDisabledForTests(boolean disabled) {
        auditDisabledForTests = disabled;
    }

    /** DEV fault switch: audit unavailable means no success message (US-029). */
    public static void setAuditUnavailableFault(boolean unavailable) {
        auditUnavailableFault = unavailable;
    }

    public static UUID append(Connection conn, UserSecurityContext ctx, UUID tenantId,
                              String action, String entityType, String entityId,
                              String item, String outcome) throws SQLException {
        return append(conn, ctx, tenantId, action, entityType, entityId, item, outcome, null, null);
    }

    public static UUID append(Connection conn, UserSecurityContext ctx, UUID tenantId,
                              String action, String entityType, String entityId,
                              String item, String outcome,
                              String beforeValue, String afterValue) throws SQLException {
        if (auditDisabledForTests || auditUnavailableFault) {
            throw new IllegalStateException("CADM01_AUDIT_UNAVAILABLE");
        }
        if (conn == null) {
            throw new IllegalStateException("CADM01_AUDIT_UNAVAILABLE");
        }
        String payload = "{\"item\":\"" + escape(item)
                + "\",\"outcome\":\"" + escape(outcome)
                + "\",\"actor\":\"" + safe(ctx != null ? ctx.getUserId() : null)
                + "\",\"collegeOrEntity\":\"" + escape(entityId) + "\""
                + ",\"beforeValue\":\"" + escape(beforeValue)
                + "\",\"afterValue\":\"" + escape(afterValue) + "\"}";
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT audit.log_event(?, ?, ?, ?, ?, ?, 'INFO', NULL, ?::jsonb, NULL)")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, ctx != null ? ctx.getUserId() : null);
            ps.setString(3, action == null ? ACTION_TEST_PROBE : action);
            ps.setString(4, entityType);
            UUID resourceUuid = null;
            if (entityId != null && !entityId.trim().isEmpty()) {
                try {
                    resourceUuid = UUID.fromString(entityId.trim());
                } catch (IllegalArgumentException ignored) {
                    resourceUuid = null;
                }
            }
            ps.setObject(5, resourceUuid);
            String status = "SUCCESS";
            if ("blocked".equalsIgnoreCase(outcome) || "DENIED".equalsIgnoreCase(outcome)) {
                status = "DENIED";
            } else if ("failed".equalsIgnoreCase(outcome) || "FAILED".equalsIgnoreCase(outcome)) {
                status = "FAILED";
            }
            ps.setString(6, status);
            ps.setString(7, payload);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getObject(1) == null) {
                    throw new IllegalStateException("CADM01_AUDIT_UNAVAILABLE");
                }
                return (UUID) rs.getObject(1);
            }
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw new IllegalStateException("CADM01_AUDIT_UNAVAILABLE");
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
