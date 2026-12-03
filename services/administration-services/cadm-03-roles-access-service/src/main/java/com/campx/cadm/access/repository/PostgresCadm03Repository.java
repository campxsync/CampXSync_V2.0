package com.campx.cadm.access.repository;

import com.campx.cadm.access.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Reads CADM-03 workflow tables ({@code assignment_requests}, {@code status_history}, {@code delegations}).
 * No role catalogue table — catalogue is ceiling/allowlist derived in the domain service.
 */
public class PostgresCadm03Repository {

    public boolean isSubjectSignInActive(Connection conn, UUID tenantId, UUID collegeId, UUID subjectUserId)
            throws SQLException {
        if (subjectUserId == null) return false;
        return withServiceRole(conn, new SqlCallable<Boolean>() {
            @Override
            public Boolean call() throws SQLException {
                String sql = "SELECT 1 FROM iam.user_profiles up "
                        + "WHERE up.id = ? AND (? IS NULL OR up.tenant_id = ?) AND up.deleted_at IS NULL "
                        + "AND upper(coalesce(up.status, '')) = 'ACTIVE' "
                        + "AND NOT (coalesce(up.preferences->>'cadm02Invite', 'false') = 'true' AND up.last_seen_at IS NULL) "
                        + "LIMIT 1";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, subjectUserId);
                    if (tenantId == null) {
                        ps.setNull(2, Types.OTHER);
                        ps.setNull(3, Types.OTHER);
                    } else {
                        ps.setObject(2, tenantId);
                        ps.setObject(3, tenantId);
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        return Boolean.valueOf(rs.next());
                    }
                } catch (SQLException ex) {
                    if (isMissingRelation(ex)) return Boolean.FALSE;
                    throw ex;
                }
            }
        });
    }

    public boolean isSubjectInCollege(Connection conn, UUID tenantId, UUID collegeId, UUID subjectUserId)
            throws SQLException {
        if (subjectUserId == null) return false;
        // Read under service_role: authenticated RLS on iam.user_profiles can hide peers from Registrar.
        return withServiceRole(conn, new SqlCallable<Boolean>() {
            @Override
            public Boolean call() throws SQLException {
                String sql = "SELECT 1 FROM iam.user_profiles up WHERE up.id = ? AND up.tenant_id = ? "
                        + "AND up.deleted_at IS NULL AND ("
                        + "  up.college_id = ? "
                        + "  OR EXISTS ("
                        + "    SELECT 1 FROM iam.role_assignments ra "
                        + "    WHERE ra.user_id = up.id AND ra.tenant_id = up.tenant_id "
                        + "      AND ra.college_id = ? AND ra.deleted_at IS NULL"
                        + "  )"
                        + ") LIMIT 1";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, subjectUserId);
                    ps.setObject(2, tenantId);
                    ps.setObject(3, collegeId);
                    ps.setObject(4, collegeId);
                    try (ResultSet rs = ps.executeQuery()) {
                        return Boolean.valueOf(rs.next());
                    }
                }
            }
        });
    }

    public List<Map<String, Object>> listAssignments(UserSecurityContext ctx, Connection conn, UUID collegeId)
            throws SQLException {
        return listAssignmentsFiltered(conn, collegeId, null, null, null);
    }

    public List<Map<String, Object>> listAssignmentsFiltered(Connection conn, UUID collegeId,
                                                             String statusFilter, String roleFilter,
                                                             Boolean expiredOnly)
            throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT id, subject_user_id, requester_user_id, target_role_code, status, "
                + "department_id, scope_type, valid_from, valid_to, college_id, approval_required, created_at "
                + "FROM cadm03.assignment_requests WHERE college_id = ? ");
        List<Object> params = new ArrayList<Object>();
        params.add(collegeId);
        if (statusFilter != null && !statusFilter.trim().isEmpty()) {
            String normalizedFilter = statusFilter.trim().toUpperCase(Locale.ROOT);
            if ("EXPIRED".equals(normalizedFilter)) {
                sql.append("AND (upper(status) = 'EXPIRED' OR (upper(status) = 'ACTIVE' AND valid_to IS NOT NULL AND valid_to::date < CURRENT_DATE)) ");
            } else if ("ACTIVE".equals(normalizedFilter)) {
                sql.append("AND upper(status) = 'ACTIVE' AND (valid_to IS NULL OR valid_to::date >= CURRENT_DATE) ");
            } else {
                sql.append("AND upper(status) = ? ");
                params.add(normalizedFilter);
            }
        }
        if (roleFilter != null && !roleFilter.trim().isEmpty()) {
            sql.append("AND upper(target_role_code) = ? ");
            params.add(normalizeRole(roleFilter));
        }
        if (expiredOnly != null && expiredOnly.booleanValue()) {
            sql.append("AND valid_to IS NOT NULL AND valid_to::date < CURRENT_DATE ");
        }
        sql.append("ORDER BY created_at DESC NULLS LAST LIMIT 200");
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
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
                + "reason, row_version, iam_assignment_id, delegation_id, created_at, updated_at "
                + "FROM cadm03.assignment_requests WHERE college_id = ? AND id = ? LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, collegeId);
            ps.setObject(2, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Map<String, Object> item = mapRequestRow(rs);
                item.put("reason", rs.getString("reason"));
                item.put("rowVersion", Integer.valueOf(rs.getInt("row_version")));
                try {
                    Object iam = rs.getObject("iam_assignment_id");
                    item.put("iamAssignmentId", iam == null ? null : iam.toString());
                } catch (SQLException ignored) {
                    item.put("iamAssignmentId", null);
                }
                try {
                    Object del = rs.getObject("delegation_id");
                    item.put("delegationId", del == null ? null : del.toString());
                } catch (SQLException ignored) {
                    item.put("delegationId", null);
                }
                item.put("updatedAt", rs.getString("updated_at"));
                Map<String, Object> decision = getLatestDecision(conn, requestId);
                item.put("decision", decision);
                item.put("decisionReason", decision == null ? null : decision.get("reason"));
                UUID subjectId = UUID.fromString(String.valueOf(item.get("subjectUserId")));
                boolean targetActive = ctx != null
                        ? isSubjectSignInActive(conn, ctx.getTenantId(), collegeId, subjectId)
                        : true;
                item.put("targetAccountActive", Boolean.valueOf(targetActive));
                if ("ACTIVE".equals(item.get("status")) && !targetActive) {
                    item.put("wording", "Recorded — waits for account activation. No effective access until activated.");
                }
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
        boolean targetActive = isSubjectSignInActive(conn, ctx != null ? ctx.getTenantId() : null, collegeId, subjectUserId);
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
                    String vf = rs.getString("valid_from");
                    String vt = rs.getString("valid_to");
                    if ("ACTIVE".equals(status)) {
                        if (isPastValidTo(vt)) {
                            // Expired assignments grant no access and are excluded from activeAssignments.
                            row.put("status", "EXPIRED");
                            row.put("rawStatus", "ACTIVE");
                            row.put("isExpired", Boolean.TRUE);
                            row.put("takesEffectAtNextSignInRefresh", Boolean.FALSE);
                            row.put("wording", "Expired — validity window ended; grants no access.");
                        } else if (isBeforeValidFrom(vf)) {
                            row.put("takesEffectAtNextSignInRefresh", Boolean.FALSE);
                            row.put("wording", "Scheduled — validity window has not started yet.");
                            pending.add(row);
                        } else if (targetActive) {
                            row.put("takesEffectAtNextSignInRefresh", Boolean.TRUE);
                            row.put("wording", "Assigned — takes effect at next sign-in/refresh for web pages; API gateway identity cache may lag up to about 15 seconds.");
                            active.add(row);
                        } else {
                            row.put("takesEffectAtNextSignInRefresh", Boolean.FALSE);
                            row.put("wording", "Recorded — waits for account activation. No effective access until activated.");
                            pending.add(row);
                        }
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
        out.put("targetAccountActive", Boolean.valueOf(targetActive));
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
        counts.put("EXPIRED", Integer.valueOf(0));
        counts.put("PENDING", Integer.valueOf(0));
        String sql = "SELECT CASE WHEN upper(status) = 'ACTIVE' AND valid_to IS NOT NULL AND valid_to::date < CURRENT_DATE "
                + "THEN 'EXPIRED' ELSE upper(status) END AS eff_status, COUNT(*) AS c "
                + "FROM cadm03.assignment_requests WHERE college_id = ? GROUP BY 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                int pending = 0;
                while (rs.next()) {
                    String status = rs.getString("eff_status");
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
        out.put("takesEffectWording", "Assigned — takes effect at next sign-in/refresh for web pages; API gateway identity cache may lag up to about 15 seconds.");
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
        boolean expired = "EXPIRED".equalsIgnoreCase(status)
                || ("ACTIVE".equalsIgnoreCase(status) && isPastValidTo(rs.getString("valid_to")));
        if (expired) {
            row.put("status", "EXPIRED");
            row.put("rawStatus", status);
            row.put("isExpired", Boolean.TRUE);
            row.put("isPending", Boolean.FALSE);
            row.put("isActive", Boolean.FALSE);
            row.put("wording", "Expired — validity window ended; grants no access.");
        } else {
            row.put("isExpired", Boolean.FALSE);
            row.put("isPending", Boolean.valueOf(!"ACTIVE".equals(status) && !"REVOKED".equals(status)
                    && !"REJECTED".equals(status) && !"CANCELLED".equals(status) && !"EXPIRED".equals(status)));
            row.put("isActive", Boolean.valueOf("ACTIVE".equals(status)));
            if ("ACTIVE".equals(status)) {
                row.put("wording", "Assigned — takes effect at next sign-in/refresh for web pages; API gateway identity cache may lag up to about 15 seconds.");
            }
        }
        return row;
    }

    public static boolean isPastValidTo(String validToRaw) {
        return isPastValidTo(validToRaw, LocalDate.now());
    }

    public static boolean isPastValidTo(String validToRaw, LocalDate today) {
        LocalDate d = parseLocalDate(validToRaw);
        return d != null && today != null && d.isBefore(today);
    }

    public static boolean isBeforeValidFrom(String validFromRaw) {
        return isBeforeValidFrom(validFromRaw, LocalDate.now());
    }

    public static boolean isBeforeValidFrom(String validFromRaw, LocalDate today) {
        LocalDate d = parseLocalDate(validFromRaw);
        return d != null && today != null && d.isAfter(today);
    }

    private static LocalDate parseLocalDate(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.length() < 10) return null;
        try {
            return LocalDate.parse(s.substring(0, 10));
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean isMissingRelation(SQLException ex) {
        String state = ex.getSQLState();
        if ("42P01".equals(state)) return true;
        String msg = ex.getMessage();
        return msg != null && msg.toLowerCase().contains("does not exist");
    }

    public boolean hasOpenRequest(Connection conn, UUID tenantId, UUID collegeId,
                                  UUID subjectUserId, String roleCode) throws SQLException {
        String sql = "SELECT 1 FROM cadm03.assignment_requests WHERE tenant_id = ? AND college_id = ? "
                + "AND subject_user_id = ? AND upper(target_role_code) = ? "
                + "AND status IN ('SUBMITTED','VALIDATED','AWAITING_APPROVAL','APPROVED','APPLYING','ACTIVE','UNCONFIRMED') "
                + "LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, subjectUserId);
            ps.setString(4, normalizeRole(roleCode));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return false;
            throw ex;
        }
    }

    public UUID insertRequest(Connection conn, UUID tenantId, UUID collegeId, UUID requesterId,
                              UUID subjectUserId, String roleCode, UUID departmentId, String scopeType,
                              String reason, boolean approvalRequired, String idempotencyKey, UUID delegationId)
            throws SQLException {
        return insertRequest(conn, tenantId, collegeId, requesterId, subjectUserId, roleCode, departmentId,
                scopeType, reason, approvalRequired, idempotencyKey, delegationId, null, null);
    }

    public UUID insertRequest(Connection conn, UUID tenantId, UUID collegeId, UUID requesterId,
                              UUID subjectUserId, String roleCode, UUID departmentId, String scopeType,
                              String reason, boolean approvalRequired, String idempotencyKey, UUID delegationId,
                              Timestamp validFrom, Timestamp validTo)
            throws SQLException {
        String sql = "INSERT INTO cadm03.assignment_requests ("
                + "tenant_id, college_id, requester_user_id, subject_user_id, target_role_code, "
                + "department_id, scope_type, reason, status, approval_required, idempotency_key, delegation_id, "
                + "valid_from, valid_to) "
                + "VALUES (?,?,?,?,?,?,?,?, 'SUBMITTED', ?, ?, ?, COALESCE(?, now()), ?) RETURNING id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            int i = 1;
            ps.setObject(i++, tenantId);
            ps.setObject(i++, collegeId);
            ps.setObject(i++, requesterId);
            ps.setObject(i++, subjectUserId);
            ps.setString(i++, normalizeRole(roleCode));
            if (departmentId == null) ps.setNull(i++, Types.OTHER);
            else ps.setObject(i++, departmentId);
            ps.setString(i++, scopeType == null ? "COLLEGE" : scopeType);
            ps.setString(i++, reason == null ? "" : reason);
            ps.setBoolean(i++, approvalRequired);
            if (idempotencyKey == null || idempotencyKey.trim().isEmpty()) ps.setNull(i++, Types.VARCHAR);
            else ps.setString(i++, idempotencyKey.trim());
            if (delegationId == null) ps.setNull(i++, Types.OTHER);
            else ps.setObject(i++, delegationId);
            if (validFrom == null) ps.setNull(i++, Types.TIMESTAMP);
            else ps.setTimestamp(i++, validFrom);
            if (validTo == null) ps.setNull(i, Types.TIMESTAMP);
            else ps.setTimestamp(i, validTo);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return (UUID) rs.getObject(1);
            }
        }
    }

    public Map<String, Object> loadRequest(Connection conn, UUID collegeId, UUID requestId) throws SQLException {
        return getAssignment(null, conn, collegeId, requestId);
    }

    public void transitionStatus(Connection conn, UUID requestId, String fromStatus, String toStatus,
                                 UUID actorId, String note, UUID auditEventId) throws SQLException {
        String sql = "UPDATE cadm03.assignment_requests SET status = ?, updated_at = now(), "
                + "row_version = row_version + 1 WHERE id = ?";
        if (fromStatus != null) sql += " AND status = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            int i = 1;
            ps.setString(i++, toStatus);
            ps.setObject(i++, requestId);
            if (fromStatus != null) ps.setString(i, fromStatus);
            int n = ps.executeUpdate();
            if (n != 1) {
                throw new SQLException("CADM03_STATUS_CONFLICT");
            }
        }
        insertHistory(conn, null, null, requestId, fromStatus, toStatus, actorId, note, auditEventId);
    }

    public void setIamAssignmentId(Connection conn, UUID requestId, UUID iamAssignmentId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE cadm03.assignment_requests SET iam_assignment_id = ?, updated_at = now() WHERE id = ?")) {
            ps.setObject(1, iamAssignmentId);
            ps.setObject(2, requestId);
            ps.executeUpdate();
        }
    }

    public Map<String, Object> getLatestDecision(Connection conn, UUID requestId) throws SQLException {
        String sql = "SELECT id, decider_user_id, decision, reason, audit_event_id, created_at "
                + "FROM cadm03.assignment_decisions WHERE request_id = ? ORDER BY created_at DESC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", rs.getString("id"));
                Object decider = rs.getObject("decider_user_id");
                out.put("deciderUserId", decider == null ? null : decider.toString());
                out.put("decision", rs.getString("decision"));
                out.put("reason", rs.getString("reason"));
                Object ae = rs.getObject("audit_event_id");
                out.put("auditEventId", ae == null ? null : ae.toString());
                out.put("createdAt", rs.getString("created_at"));
                return out;
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return null;
            throw ex;
        }
    }

    public void insertDecision(Connection conn, UUID tenantId, UUID collegeId, UUID requestId,
                               UUID deciderId, String decision, String reason, UUID auditEventId)
            throws SQLException {
        String sql = "INSERT INTO cadm03.assignment_decisions "
                + "(tenant_id, college_id, request_id, decider_user_id, decision, reason, audit_event_id) "
                + "VALUES (?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, requestId);
            ps.setObject(4, deciderId);
            ps.setString(5, decision);
            ps.setString(6, reason == null ? "" : reason);
            ps.setObject(7, auditEventId);
            ps.executeUpdate();
        }
    }

    /**
     * Invokes shared IAM assign under {@code service_role} only — {@code authenticated} has no EXECUTE
     * on {@code plat.cadm03_*}. JWT claims remain set for SECURITY DEFINER checks inside the function.
     */
    public UUID callAssignRole(Connection conn, UUID subjectUserId, String roleCode, UUID tenantId,
                               UUID collegeId, UUID departmentId, Timestamp validFrom, Timestamp validTo,
                               String idempotencyKey) throws SQLException {
        return withServiceRole(conn, new SqlCallable<UUID>() {
            @Override
            public UUID call() throws SQLException {
                String sql = "SELECT plat.cadm03_assign_role(?, ?, ?, ?, ?, ?, ?, ?)";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, subjectUserId);
                    ps.setString(2, roleCode);
                    ps.setObject(3, tenantId);
                    ps.setObject(4, collegeId);
                    if (departmentId == null) ps.setNull(5, Types.OTHER);
                    else ps.setObject(5, departmentId);
                    ps.setTimestamp(6, validFrom);
                    if (validTo == null) ps.setNull(7, Types.TIMESTAMP);
                    else ps.setTimestamp(7, validTo);
                    if (idempotencyKey == null || idempotencyKey.isEmpty()) ps.setNull(8, Types.VARCHAR);
                    else ps.setString(8, idempotencyKey);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        return (UUID) rs.getObject(1);
                    }
                }
            }
        });
    }

    public boolean callRevokeRole(Connection conn, UUID iamAssignmentId, UUID tenantId, UUID collegeId)
            throws SQLException {
        return withServiceRole(conn, new SqlCallable<Boolean>() {
            @Override
            public Boolean call() throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement("SELECT plat.cadm03_revoke_role(?, ?, ?)")) {
                    ps.setObject(1, iamAssignmentId);
                    ps.setObject(2, tenantId);
                    ps.setObject(3, collegeId);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        return Boolean.valueOf(rs.getBoolean(1));
                    }
                }
            }
        });
    }

    private interface SqlCallable<T> {
        T call() throws SQLException;
    }

    private static <T> T withServiceRole(Connection conn, SqlCallable<T> work) throws SQLException {
        try (java.sql.Statement st = conn.createStatement()) {
            st.execute("SET LOCAL ROLE service_role");
        }
        try {
            return work.call();
        } finally {
            try (java.sql.Statement st = conn.createStatement()) {
                st.execute("SET LOCAL ROLE authenticated");
            }
        }
    }

    public int countActiveCollegeAdmins(Connection conn, UUID tenantId, UUID collegeId) throws SQLException {
        String sql = "SELECT count(*)::int FROM iam.role_assignments ra "
                + "JOIN iam.roles r ON r.id = ra.role_id AND r.deleted_at IS NULL "
                + "WHERE ra.tenant_id = ? AND ra.college_id = ? AND ra.deleted_at IS NULL "
                + "AND upper(r.code) IN ('COLLEGE_ADMIN','R04')";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public UUID findByIdempotencyKey(Connection conn, String key) throws SQLException {
        if (key == null || key.trim().isEmpty()) return null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM cadm03.assignment_requests WHERE idempotency_key = ? LIMIT 1")) {
            ps.setString(1, key.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return (UUID) rs.getObject(1);
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return null;
            throw ex;
        }
    }

    private void insertHistory(Connection conn, UUID tenantId, UUID collegeId, UUID requestId,
                               String fromStatus, String toStatus, UUID actorId, String note, UUID auditEventId)
            throws SQLException {
        String sql = "INSERT INTO cadm03.status_history (tenant_id, college_id, request_id, "
                + "from_status, to_status, actor_user_id, note, audit_event_id) "
                + "SELECT ar.tenant_id, ar.college_id, ar.id, ?, ?, ?, ?, ? "
                + "FROM cadm03.assignment_requests ar WHERE ar.id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, fromStatus);
            ps.setString(2, toStatus);
            if (actorId == null) ps.setNull(3, Types.OTHER);
            else ps.setObject(3, actorId);
            ps.setString(4, note);
            ps.setObject(5, auditEventId);
            ps.setObject(6, requestId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return;
            throw ex;
        }
    }

    private static String normalizeRole(String roleCode) {
        return roleCode == null ? "" : roleCode.trim().toUpperCase(Locale.ROOT);
    }

    public UUID insertDelegation(Connection conn, UUID tenantId, UUID collegeId, UUID issuerUserId,
                                 UUID delegateUserId, String roleSubsetJson, Timestamp validFrom,
                                 Timestamp validTo, String correlationId, UUID auditEventId)
            throws SQLException {
        String sql = "INSERT INTO cadm03.delegations (tenant_id, college_id, issuer_user_id, delegate_user_id, "
                + "role_subset, status, valid_from, valid_to, correlation_id, audit_event_id) "
                + "VALUES (?,?,?,?,?::jsonb,'ACTIVE',?,?,?,?) RETURNING id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            int i = 1;
            ps.setObject(i++, tenantId);
            ps.setObject(i++, collegeId);
            ps.setObject(i++, issuerUserId);
            ps.setObject(i++, delegateUserId);
            ps.setString(i++, roleSubsetJson);
            ps.setTimestamp(i++, validFrom);
            ps.setTimestamp(i++, validTo);
            ps.setString(i++, correlationId == null ? "" : correlationId);
            ps.setObject(i, auditEventId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return (UUID) rs.getObject(1);
            }
        }
    }

    public boolean hasActiveDelegationForDelegate(Connection conn, UUID tenantId, UUID collegeId, UUID delegateId)
            throws SQLException {
        String sql = "SELECT 1 FROM cadm03.delegations WHERE tenant_id = ? AND college_id = ? "
                + "AND delegate_user_id = ? AND status = 'ACTIVE' AND valid_to > now() LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, delegateId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return false;
            throw ex;
        }
    }

    public Map<String, Object> findActiveDelegationForDelegate(Connection conn, UUID tenantId, UUID collegeId,
                                                               UUID delegateId) throws SQLException {
        String sql = "SELECT id, issuer_user_id, delegate_user_id, role_subset, status, valid_from, valid_to "
                + "FROM cadm03.delegations WHERE tenant_id = ? AND college_id = ? AND delegate_user_id = ? "
                + "AND status = 'ACTIVE' AND valid_to > now() AND valid_from <= now() "
                + "ORDER BY valid_from DESC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, delegateId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return mapDelegationRow(rs);
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return null;
            throw ex;
        }
    }

    public Map<String, Object> loadDelegation(Connection conn, UUID collegeId, UUID delegationId)
            throws SQLException {
        String sql = "SELECT id, tenant_id, college_id, issuer_user_id, delegate_user_id, role_subset, status, "
                + "valid_from, valid_to, revoked_at, revoked_by, created_at, updated_at "
                + "FROM cadm03.delegations WHERE college_id = ? AND id = ? LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, collegeId);
            ps.setObject(2, delegationId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Map<String, Object> row = mapDelegationRow(rs);
                row.put("tenantId", rs.getString("tenant_id"));
                row.put("collegeId", rs.getString("college_id"));
                row.put("revokedAt", rs.getString("revoked_at"));
                Object rb = rs.getObject("revoked_by");
                row.put("revokedBy", rb == null ? null : rb.toString());
                row.put("createdAt", rs.getString("created_at"));
                row.put("updatedAt", rs.getString("updated_at"));
                return row;
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return null;
            throw ex;
        }
    }

    public List<Map<String, Object>> listDelegations(Connection conn, UUID collegeId, UUID delegateFilter)
            throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT id, issuer_user_id, delegate_user_id, role_subset, status, valid_from, valid_to, "
                + "revoked_at, created_at FROM cadm03.delegations WHERE college_id = ? ");
        if (delegateFilter != null) {
            sql.append("AND delegate_user_id = ? ");
        }
        sql.append("ORDER BY created_at DESC LIMIT 100");
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            ps.setObject(1, collegeId);
            if (delegateFilter != null) ps.setObject(2, delegateFilter);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = mapDelegationRow(rs);
                    row.put("revokedAt", rs.getString("revoked_at"));
                    row.put("createdAt", rs.getString("created_at"));
                    items.add(row);
                }
            }
        } catch (SQLException ex) {
            if (isMissingRelation(ex)) return items;
            throw ex;
        }
        return items;
    }

    public void revokeDelegation(Connection conn, UUID delegationId, UUID revokedBy, UUID auditEventId)
            throws SQLException {
        String sql = "UPDATE cadm03.delegations SET status = 'REVOKED', revoked_at = now(), revoked_by = ?, "
                + "updated_at = now() WHERE id = ? AND status = 'ACTIVE'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, revokedBy);
            ps.setObject(2, delegationId);
            int n = ps.executeUpdate();
            if (n != 1) {
                throw new SQLException("CADM03_DELEGATION_STATUS_CONFLICT");
            }
        }
    }

    private static Map<String, Object> mapDelegationRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        row.put("id", rs.getString("id"));
        row.put("issuerUserId", rs.getString("issuer_user_id"));
        row.put("delegateUserId", rs.getString("delegate_user_id"));
        row.put("roleSubset", parseRoleSubset(rs.getString("role_subset")));
        row.put("status", rs.getString("status"));
        row.put("validFrom", rs.getString("valid_from"));
        row.put("validTo", rs.getString("valid_to"));
        return row;
    }

    private static List<String> parseRoleSubset(String json) {
        List<String> roles = new ArrayList<String>();
        if (json == null || json.trim().isEmpty()) return roles;
        String s = json.trim();
        if (s.startsWith("[")) {
            String inner = s.substring(1, s.length() - 1);
            for (String part : inner.split(",")) {
                String t = part.trim().replaceAll("^\"|\"$", "");
                if (!t.isEmpty()) roles.add(t.toUpperCase(Locale.ROOT));
            }
        }
        return roles;
    }
}
