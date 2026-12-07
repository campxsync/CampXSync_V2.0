package com.campx.cadm.integration.repository;

import com.campx.cadm.integration.config.DatabaseConnectionManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class PostgresCadm08Repository implements Cadm08Repository {

    public PostgresCadm08Repository(DatabaseConnectionManager db) {
        // db retained for symmetry; connections are passed per-call via UserSecurityContext
    }

    @Override
    public boolean hasPermission(Connection conn, String permissionCode) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT iam.has_permission(?)")) {
            ps.setString(1, permissionCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    @Override
    public void insertOperationHistory(
            Connection conn,
            UUID operationId,
            UUID tenantId,
            UUID collegeId,
            UUID actorUserId,
            String actorRole,
            String operationKind,
            String contractCode,
            String outcome,
            String correlationId,
            String errorCode) throws SQLException {
        String sql = "INSERT INTO cadm08.operation_history "
                + "(id, tenant_id, college_id, actor_user_id, actor_role, operation_kind, contract_code, "
                + "outcome, correlation_id, error_code) VALUES (?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, operationId);
            ps.setObject(2, tenantId);
            ps.setObject(3, collegeId);
            ps.setObject(4, actorUserId);
            ps.setString(5, actorRole);
            ps.setString(6, operationKind);
            ps.setString(7, contractCode);
            ps.setString(8, outcome);
            ps.setString(9, correlationId);
            ps.setString(10, errorCode);
            ps.executeUpdate();
        }
    }

    @Override
    public List<Map<String, Object>> listOperationHistory(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID ownActorUserIdOrNull,
            int limit,
            int offset) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT id, actor_user_id, actor_role, operation_kind, contract_code, outcome, "
                        + "correlation_id, error_code, started_at, completed_at "
                        + "FROM cadm08.operation_history WHERE tenant_id = ? AND college_id = ? ");
        if (ownActorUserIdOrNull != null) {
            sql.append("AND actor_user_id = ? ");
        }
        sql.append("ORDER BY started_at DESC LIMIT ? OFFSET ?");
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int i = 1;
            ps.setObject(i++, tenantId);
            ps.setObject(i++, collegeId);
            if (ownActorUserIdOrNull != null) {
                ps.setObject(i++, ownActorUserIdOrNull);
            }
            ps.setInt(i++, limit);
            ps.setInt(i, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    UUID id = (UUID) rs.getObject("id");
                    row.put("operationId", id == null ? null : id.toString());
                    UUID actor = (UUID) rs.getObject("actor_user_id");
                    row.put("actorUserId", actor == null ? null : actor.toString());
                    row.put("actorRole", rs.getString("actor_role"));
                    row.put("operationKind", rs.getString("operation_kind"));
                    row.put("contractCode", rs.getString("contract_code"));
                    row.put("outcome", rs.getString("outcome"));
                    row.put("correlationId", rs.getString("correlation_id"));
                    row.put("errorCode", rs.getString("error_code"));
                    Timestamp started = rs.getTimestamp("started_at");
                    row.put("startedAt", started == null ? null : started.toInstant().toString());
                    Timestamp completed = rs.getTimestamp("completed_at");
                    row.put("completedAt", completed == null ? null : completed.toInstant().toString());
                    items.add(row);
                }
            }
        }
        return items;
    }
}
