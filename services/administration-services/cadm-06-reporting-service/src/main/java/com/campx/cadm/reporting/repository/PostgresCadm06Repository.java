package com.campx.cadm.reporting.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * PostgreSQL repository for {@code cadm06.college_report_settings} and {@code cadm06.report_run_history}.
 * Never touches any other domain's schema (US-027).
 */
public class PostgresCadm06Repository implements Cadm06Repository {

    @Override
    public UUID insertRunStarted(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID departmentId,
            String reportCode,
            String definitionVersion,
            UUID actorUserId,
            String actorRole,
            String scopeType,
            String correlationId) throws SQLException {
        String sql = "INSERT INTO cadm06.report_run_history "
                + "(tenant_id, college_id, department_id, report_code, definition_version, "
                + "actor_user_id, actor_role, scope_type, run_state, correlation_id) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'STARTED', ?) RETURNING id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, departmentId);
            ps.setString(4, reportCode);
            ps.setString(5, definitionVersion);
            ps.setObject(6, actorUserId);
            ps.setString(7, actorRole);
            ps.setString(8, scopeType);
            ps.setString(9, correlationId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return (UUID) rs.getObject(1);
                }
                throw new SQLException("Failed to insert cadm06.report_run_history");
            }
        }
    }

    @Override
    public void updateRunOutcome(
            Connection conn,
            UUID runId,
            String runState,
            String sourceStatus,
            Integer rowCount,
            long durationMs,
            String errorCode) throws SQLException {
        String sql = "UPDATE cadm06.report_run_history "
                + "SET run_state = ?, source_status = ?, row_count = ?, duration_ms = ?, "
                + "error_code = ?, completed_at = now() "
                + "WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, runState);
            ps.setString(2, sourceStatus);
            if (rowCount == null) ps.setNull(3, java.sql.Types.INTEGER);
            else ps.setInt(3, rowCount.intValue());
            ps.setLong(4, durationMs);
            ps.setString(5, errorCode);
            ps.setObject(6, runId);
            ps.executeUpdate();
        }
    }

    @Override
    public List<Map<String, Object>> listRunHistory(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID ownActorUserIdOrNull,
            boolean departmentScopedOnly,
            String reportCodeFilter,
            String runStateFilter,
            int limit,
            int offset) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT id, college_id, department_id, report_code, definition_version, "
                        + "actor_user_id, actor_role, scope_type, run_state, source_status, "
                        + "row_count, duration_ms, correlation_id, error_code, started_at, completed_at "
                        + "FROM cadm06.report_run_history WHERE tenant_id = ? AND college_id = ?");
        List<Object> params = new ArrayList<Object>();
        params.add(tenantId);
        params.add(collegeId);
        if (ownActorUserIdOrNull != null) {
            sql.append(" AND actor_user_id = ?");
            params.add(ownActorUserIdOrNull);
        }
        if (departmentScopedOnly) {
            sql.append(" AND scope_type = 'DEPARTMENT'");
        }
        if (reportCodeFilter != null && !reportCodeFilter.trim().isEmpty()) {
            sql.append(" AND report_code = ?");
            params.add(reportCodeFilter.trim());
        }
        if (runStateFilter != null && !runStateFilter.trim().isEmpty()) {
            sql.append(" AND run_state = ?");
            params.add(runStateFilter.trim().toUpperCase());
        }
        sql.append(" ORDER BY started_at DESC LIMIT ? OFFSET ?");
        params.add(Integer.valueOf(limit));
        params.add(Integer.valueOf(offset));

        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<String, Object>();
                    m.put("id", String.valueOf(rs.getObject("id")));
                    m.put("collegeId", String.valueOf(rs.getObject("college_id")));
                    Object dept = rs.getObject("department_id");
                    m.put("departmentId", dept == null ? null : String.valueOf(dept));
                    m.put("reportCode", rs.getString("report_code"));
                    m.put("definitionVersion", rs.getString("definition_version"));
                    m.put("actorUserId", String.valueOf(rs.getObject("actor_user_id")));
                    m.put("actorRole", rs.getString("actor_role"));
                    m.put("scopeType", rs.getString("scope_type"));
                    m.put("runState", rs.getString("run_state"));
                    m.put("sourceStatus", rs.getString("source_status"));
                    int rc = rs.getInt("row_count");
                    m.put("rowCount", rs.wasNull() ? null : Integer.valueOf(rc));
                    long dur = rs.getLong("duration_ms");
                    m.put("durationMs", rs.wasNull() ? null : Long.valueOf(dur));
                    m.put("correlationId", rs.getString("correlation_id"));
                    m.put("errorCode", rs.getString("error_code"));
                    m.put("startedAt", rs.getString("started_at"));
                    m.put("completedAt", rs.getString("completed_at"));
                    rows.add(m);
                }
            }
        }
        return rows;
    }

    @Override
    public List<Map<String, Object>> listCollegeSettings(
            Connection conn,
            UUID tenantId,
            UUID collegeId) throws SQLException {
        String sql = "SELECT report_code, enabled, card_position, updated_by_user_id, updated_at "
                + "FROM cadm06.college_report_settings WHERE tenant_id = ? AND college_id = ? "
                + "ORDER BY card_position ASC, report_code ASC";
        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<String, Object>();
                    m.put("reportCode", rs.getString("report_code"));
                    m.put("enabled", Boolean.valueOf(rs.getBoolean("enabled")));
                    m.put("cardPosition", Integer.valueOf(rs.getInt("card_position")));
                    Object upd = rs.getObject("updated_by_user_id");
                    m.put("updatedByUserId", upd == null ? null : String.valueOf(upd));
                    m.put("updatedAt", rs.getString("updated_at"));
                    rows.add(m);
                }
            }
        }
        return rows;
    }

    @Override
    public void upsertCollegeSetting(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            String reportCode,
            boolean enabled,
            int cardPosition,
            UUID updatedByUserId) throws SQLException {
        String sql = "INSERT INTO cadm06.college_report_settings "
                + "(tenant_id, college_id, report_code, enabled, card_position, updated_by_user_id) "
                + "VALUES (?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT (tenant_id, college_id, report_code) DO UPDATE SET "
                + "enabled = EXCLUDED.enabled, card_position = EXCLUDED.card_position, "
                + "updated_by_user_id = EXCLUDED.updated_by_user_id, updated_at = now()";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setString(3, reportCode);
            ps.setBoolean(4, enabled);
            ps.setInt(5, cardPosition);
            ps.setObject(6, updatedByUserId);
            ps.executeUpdate();
        }
    }

    @Override
    public void resetArrangement(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID updatedByUserId) throws SQLException {
        String sql = "UPDATE cadm06.college_report_settings "
                + "SET card_position = 0, updated_by_user_id = ?, updated_at = now() "
                + "WHERE tenant_id = ? AND college_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, updatedByUserId);
            ps.setObject(2, tenantId);
            ps.setObject(3, collegeId);
            ps.executeUpdate();
        }
    }
}
