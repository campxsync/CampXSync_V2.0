package com.campx.cadm.users.audit;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-02-US-030 — read college-scoped CADM02_* rows from shared {@code audit.events}.
 * Returns references and field names only (DEFAULT: no personal before/after values).
 */
public final class SharedAuditHistoryReader {

    private SharedAuditHistoryReader() {
    }

    public static List<Map<String, Object>> listForCollege(Connection conn, UUID tenantId, UUID collegeId)
            throws SQLException {
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        if (conn == null || tenantId == null || collegeId == null) {
            return items;
        }
        String collegeRef = collegeId.toString();
        try (PreparedStatement ps = conn.prepareStatement(DurableAuditWriter.HISTORY_SELECT_SQL)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setString(3, collegeRef);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(mapRow(rs));
                }
            }
        }
        return items;
    }

    static Map<String, Object> mapRow(ResultSet rs) throws SQLException {
        String action = rs.getString("action");
        String status = rs.getString("status");
        String detail = rs.getString("detail");
        String phase = extractJsonField(detail, "phase");
        String detailOutcome = extractJsonField(detail, "outcome");
        String fieldNames = extractJsonField(detail, "fieldNames");
        String entityRef = extractJsonField(detail, "entityRef");
        if (entityRef == null || entityRef.isEmpty()) {
            Object resourceId = rs.getObject("resource_id");
            entityRef = resourceId == null ? null : resourceId.toString();
        }

        Map<String, Object> row = new LinkedHashMap<String, Object>();
        Object id = rs.getObject("id");
        row.put("auditReference", id == null ? null : id.toString());
        row.put("time", rs.getTimestamp("event_time") == null
                ? null : rs.getTimestamp("event_time").toInstant().toString());
        Object actor = rs.getObject("principal_id");
        row.put("actor", actor == null ? null : actor.toString());
        row.put("item", action);
        row.put("summary", summarize(action, fieldNames, phase));
        row.put("outcome", normalizeOutcome(status, detailOutcome, phase));
        row.put("fieldNames", fieldNames == null || fieldNames.isEmpty() ? null : fieldNames);
        row.put("entityRef", entityRef);
        row.put("phase", phase);
        row.put("resourceType", rs.getString("resource_type"));
        row.put("valuesRevealed", Boolean.FALSE);
        return row;
    }

    public static String normalizeOutcome(String status, String detailOutcome, String phase) {
        String s = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        String d = detailOutcome == null ? "" : detailOutcome.trim().toUpperCase(Locale.ROOT);
        if ("DENIED".equals(s) || "BLOCKED".equals(d) || "DENIED".equals(d)) {
            return "blocked";
        }
        if ("FAILED".equals(s) || "FAILED".equals(d)) {
            return "failed";
        }
        if ("PENDING".equals(d) || "intent".equalsIgnoreCase(phase)) {
            if ("SUCCESS".equals(s) && "PENDING".equals(d)) {
                return "unconfirmed";
            }
        }
        if ("UNKNOWN".equals(d) || "UNCONFIRMED".equals(d)) {
            return "unconfirmed";
        }
        if ("SUCCESS".equals(s) && ("SUCCESS".equals(d) || d.isEmpty())) {
            return "confirmed";
        }
        if ("SUCCESS".equals(s)) {
            return "confirmed";
        }
        return "unconfirmed";
    }

    public static String summarize(String action, String fieldNames, String phase) {
        String a = action == null ? "" : action;
        if (a.contains("BLOCKED")) {
            return "Action blocked";
        }
        if (a.contains("PROFILE_EDIT")) {
            return "intent".equalsIgnoreCase(phase)
                    ? "Profile edit intent (" + safeFields(fieldNames) + ")"
                    : "Profile edit outcome (" + safeFields(fieldNames) + ")";
        }
        if (a.contains("INVITE")) {
            return "intent".equalsIgnoreCase(phase)
                    ? "Invite intent (" + safeFields(fieldNames) + ")"
                    : "Invite outcome (" + safeFields(fieldNames) + ")";
        }
        return a.isEmpty() ? "CADM-02 audit event" : a;
    }

    private static String safeFields(String fieldNames) {
        if (fieldNames == null || fieldNames.trim().isEmpty()) {
            return "refs only";
        }
        return fieldNames.trim();
    }

    /** Minimal JSON string field extractor — field names / refs only. */
    static String extractJsonField(String json, String field) {
        if (json == null || field == null) return null;
        String needle = "\"" + field + "\"";
        int i = json.indexOf(needle);
        if (i < 0) return null;
        int colon = json.indexOf(':', i + needle.length());
        if (colon < 0) return null;
        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) start++;
        if (start >= json.length()) return null;
        if (json.charAt(start) == '"') {
            int end = start + 1;
            StringBuilder sb = new StringBuilder();
            while (end < json.length()) {
                char c = json.charAt(end);
                if (c == '\\' && end + 1 < json.length()) {
                    sb.append(json.charAt(end + 1));
                    end += 2;
                    continue;
                }
                if (c == '"') break;
                sb.append(c);
                end++;
            }
            return sb.toString();
        }
        int end = start;
        while (end < json.length() && ",}]".indexOf(json.charAt(end)) < 0) end++;
        return json.substring(start, end).trim();
    }
}
