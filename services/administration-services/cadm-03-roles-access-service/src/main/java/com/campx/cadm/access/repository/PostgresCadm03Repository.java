package com.campx.cadm.access.repository;

import com.campx.cadm.access.security.UserSecurityContext;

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
 * Reads CADM-03 workflow tables ({@code assignment_requests}, {@code status_history}, {@code delegations}).
 * No role catalogue table — catalogue is ceiling/allowlist derived in the domain service.
 */
public class PostgresCadm03Repository {

    public List<Map<String, Object>> listAssignments(UserSecurityContext ctx, Connection conn, UUID collegeId)
            throws SQLException {
        String sql = "SELECT id, subject_user_id, requester_user_id, target_role_code, status, "
                + "department_id, scope_type, valid_from, valid_to, college_id, approval_required, created_at "
                + "FROM cadm03.assignment_requests WHERE college_id = ? "
                + "ORDER BY created_at DESC NULLS LAST LIMIT 200";
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(mapRequestRow(rs));
                }
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return items;
            throw ex;
        }
        return items;
    }

    public Map<String, Object> getAssignment(UserSecurityContext ctx, Connection conn, UUID collegeId, UUID requestId)
            throws SQLException {
        String sql = "SELECT id, subject_user_id, requester_user_id, target_role_code, status, "
                + "department_id, scope_type, valid_from, valid_to, college_id, approval_required, "
                + "reason, row_version, created_at, updated_at "
                + "FROM cadm03.assignment_requests WHERE college_id = ? AND id = ? LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, collegeId);
            ps.setObject(2, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Map<String, Object> item = mapRequestRow(rs);
                item.put("reason", rs.getString("reason"));
                item.put("rowVersion", Integer.valueOf(rs.getInt("row_version")));
                item.put("updatedAt", rs.getString("updated_at"));
                item.put("history", listHistory(conn, requestId));
                return item;
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return null;
            throw ex;
        }
    }

    public Map<String, Object> effectiveAccess(UserSecurityContext ctx, Connection conn, UUID collegeId, UUID subjectUserId)
            throws SQLException {
        List<Map<String, Object>> active = new ArrayList<Map<String, Object>>();
        List<Map<String, Object>> pending = new ArrayList<Map<String, Object>>();
        String sql = "SELECT id, target_role_code, status, valid_from, valid_to, department_id, scope_type "
                + "FROM cadm03.assignment_requests WHERE college_id = ? AND subject_user_id = ? "
                + "AND status IN ('ACTIVE','SUBMITTED','VALIDATED','AWAITING_APPROVAL','APPROVED','APPLYING','UNCONFIRMED') "
                + "ORDER BY created_at DESC LIMIT 200";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, collegeId);
            ps.setObject(2, subjectUserId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("id", rs.getString("id"));
                    row.put("roleCode", rs.getString("target_role_code"));
                    row.put("status", rs.getString("status"));
                    row.put("validFrom", rs.getString("valid_from"));
                    row.put("validTo", rs.getString("valid_to"));
                    Object dept = rs.getObject("department_id");
                    row.put("departmentId", dept == null ? null : dept.toString());
                    row.put("scopeType", rs.getString("scope_type"));
                    String status = rs.getString("status");
                    if ("ACTIVE".equals(status)) {
                        row.put("takesEffectAtNextSignInRefresh", Boolean.TRUE);
                        row.put("wording", "Assigned — takes effect at next sign-in/refresh");
                        active.add(row);
                    } else {
                        pending.add(row);
                    }
                }
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) {
                return emptyEffective(collegeId, subjectUserId, false);
            }
            throw ex;
        }
        Map<String, Object> out = emptyEffective(collegeId, subjectUserId, true);
        out.put("activeAssignments", active);
        out.put("pendingRequests", pending);
        out.put("authorizationNote",
                "This view explains but never decides authorization; shared IAM remains authoritative.");
        return out;
    }

    public Map<String, Object> statusCounts(UserSecurityContext ctx, Connection conn, UUID collegeId)
            throws SQLException {
        Map<String, Object> counts = new LinkedHashMap<String, Object>();
        counts.put("SUBMITTED", Integer.valueOf(0));
        counts.put("AWAITING_APPROVAL", Integer.valueOf(0));
        counts.put("ACTIVE", Integer.valueOf(0));
        counts.put("PENDING", Integer.valueOf(0));
        String sql = "SELECT status, COUNT(*) AS c FROM cadm03.assignment_requests "
                + "WHERE college_id = ? GROUP BY status";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                int pending = 0;
                while (rs.next()) {
                    String status = rs.getString("status");
                    int c = rs.getInt("c");
                    counts.put(status, Integer.valueOf(c));
                    if (!"ACTIVE".equals(status) && !"REJECTED".equals(status)
                            && !"CANCELLED".equals(status) && !"REVOKED".equals(status)
                            && !"EXPIRED".equals(status)) {
                        pending += c;
                    }
                }
                counts.put("PENDING", Integer.valueOf(pending));
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return counts;
            throw ex;
        }
        return counts;
    }

    private List<Map<String, Object>> listHistory(Connection conn, UUID requestId) throws SQLException {
        List<Map<String, Object>> history = new ArrayList<Map<String, Object>>();
        String sql = "SELECT id, from_status, to_status, actor_user_id, note, created_at "
                + "FROM cadm03.status_history WHERE request_id = ? ORDER BY created_at ASC LIMIT 100";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("id", rs.getString("id"));
                    row.put("fromStatus", rs.getString("from_status"));
                    row.put("toStatus", rs.getString("to_status"));
                    Object actor = rs.getObject("actor_user_id");
                    row.put("actorUserId", actor == null ? null : actor.toString());
                    row.put("note", rs.getString("note"));
                    row.put("createdAt", rs.getString("created_at"));
                    history.add(row);
                }
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return history;
            throw ex;
        }
        return history;
    }

    private static Map<String, Object> emptyEffective(UUID collegeId, UUID subjectUserId, boolean schemaReady) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("subjectUserId", subjectUserId.toString());
        out.put("collegeId", collegeId.toString());
        out.put("activeAssignments", new ArrayList<Map<String, Object>>());
        out.put("pendingRequests", new ArrayList<Map<String, Object>>());
        out.put("schemaReady", Boolean.valueOf(schemaReady));
        out.put("takesEffectWording", "Assigned — takes effect at next sign-in/refresh");
        return out;
    }

    private static Map<String, Object> mapRequestRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        row.put("id", rs.getString("id"));
        row.put("subjectUserId", rs.getString("subject_user_id"));
        row.put("requesterUserId", rs.getString("requester_user_id"));
        row.put("roleCode", rs.getString("target_role_code"));
        row.put("status", rs.getString("status"));
        Object dept = rs.getObject("department_id");
        row.put("departmentId", dept == null ? null : dept.toString());
        row.put("scopeType", rs.getString("scope_type"));
        row.put("validFrom", rs.getString("valid_from"));
        row.put("validTo", rs.getString("valid_to"));
        Object cid = rs.getObject("college_id");
        row.put("collegeId", cid == null ? null : cid.toString());
        row.put("approvalRequired", Boolean.valueOf(rs.getBoolean("approval_required")));
        try {
            row.put("createdAt", rs.getString("created_at"));
        } catch (SQLException ignored) {
            // optional on some selects
        }
        String status = rs.getString("status");
        row.put("isPending", Boolean.valueOf(!"ACTIVE".equals(status) && !"REVOKED".equals(status)
                && !"REJECTED".equals(status) && !"CANCELLED".equals(status) && !"EXPIRED".equals(status)));
        row.put("isActive", Boolean.valueOf("ACTIVE".equals(status)));
        if ("ACTIVE".equals(status)) {
            row.put("wording", "Assigned — takes effect at next sign-in/refresh");
        }
        return row;
    }

    private static boolean isMissingRelation(SQLException ex) {
        String state = ex.getSQLState();
        if ("42P01".equals(state)) return true;
        String msg = ex.getMessage();
        return msg != null && msg.toLowerCase().contains("does not exist");
    }
}
