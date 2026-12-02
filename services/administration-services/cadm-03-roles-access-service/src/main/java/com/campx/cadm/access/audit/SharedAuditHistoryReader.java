package com.campx.cadm.access.audit;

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
 * College-scoped read of shared {@code audit.events} for {@code CADM03_%} actions (US-039).
 */
public final class SharedAuditHistoryReader {

    public static final String HISTORY_SELECT_SQL =
            "SELECT id, event_time, principal_id, action, resource_type, resource_id, status, "
                    + "correlation_id, detail::text "
                    + "FROM audit.events "
                    + "WHERE tenant_id = ? AND action LIKE 'CADM03_%' "
                    + "AND (college_id = ? OR detail->>'collegeId' = ?) ";

    private SharedAuditHistoryReader() {
    }

    public static List<Map<String, Object>> listForCollege(Connection conn, UUID tenantId, UUID collegeId,
                                                           String actionPrefix, int limit)
            throws SQLException {
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        if (conn == null || tenantId == null || collegeId == null) {
            return items;
        }
        String collegeRef = collegeId.toString();
        int max = limit <= 0 || limit > 200 ? 100 : limit;
        String sql = HISTORY_SELECT_SQL;
        if (actionPrefix != null && !actionPrefix.trim().isEmpty()) {
            sql += "AND action LIKE ? ";
        }
        sql += "ORDER BY event_time DESC LIMIT ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            int i = 1;
            ps.setObject(i++, tenantId);
            ps.setObject(i++, collegeId);
            ps.setString(i++, collegeRef);
            if (actionPrefix != null && !actionPrefix.trim().isEmpty()) {
                ps.setString(i++, actionPrefix.trim().toUpperCase(Locale.ROOT) + "%");
            }
            ps.setInt(i, max);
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
        row.put("action", action);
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
        if ("UNKNOWN".equals(d) || "UNCONFIRMED".equals(d)) {
            return "unconfirmed";
        }
        if ("SUCCESS".equals(s)) {
            return "confirmed";
        }
        return "unconfirmed";
    }

    public static String summarize(String action, String fieldNames, String phase) {
        String a = action == null ? "" : action;
        if (a.contains("BLOCKED")) return "Action blocked";
        if (a.contains("REQUEST")) return "Role request (" + safeFields(fieldNames) + ")";
        if (a.contains("ASSIGN")) return "Assignment " + (phase == null ? "" : phase);
        return a.isEmpty() ? "CADM-03 audit event" : a;
    }

    private static String safeFields(String fieldNames) {
        if (fieldNames == null || fieldNames.trim().isEmpty()) return "refs only";
        return fieldNames.trim();
    }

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