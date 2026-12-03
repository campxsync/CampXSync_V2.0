package com.campx.cadm.directory.repository;

import com.campx.cadm.directory.audit.DurableAuditWriter;
import com.campx.cadm.directory.config.DatabaseConnectionManager;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.cadm.directory.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * PostgreSQL repository for CADM-04 workflow records (cadm04.* schema with FORCE RLS).
 */
public class PostgresCadm04Repository {

    public static final Set<String> VALID_FINDING_TYPES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "PERSON_WITHOUT_ACCOUNT", "ACCOUNT_WITHOUT_PERSON", "PERSON_ACCOUNT_MISMATCH", "UNCERTAIN_MATCH",
            "POSSIBLE_DUPLICATE_STUDENT", "POSSIBLE_DUPLICATE_FACULTY", "MISSING_REQUIRED_FIELD",
            "CONFLICTING_SOURCE_VALUES", "STALE_OR_UNAVAILABLE_SOURCE", "UNRESOLVED_DEPARTMENT_CAMPUS_REF",
            "REJECTED_CORRECTION"
    )));

    public static final Set<String> VALID_STATUSES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "OPEN", "UNDER_REVIEW", "ROUTED", "RESOLVED", "DISMISSED"
    )));

    private final DatabaseConnectionManager db;

    public PostgresCadm04Repository(DatabaseConnectionManager db) {
        this.db = db;
    }

    public static boolean isValidTransition(String from, String to) {
        if (from == null || to == null || !VALID_STATUSES.contains(to)) return false;
        if ("OPEN".equals(from)) return "UNDER_REVIEW".equals(to) || "ROUTED".equals(to) || "DISMISSED".equals(to);
        if ("UNDER_REVIEW".equals(from)) return "ROUTED".equals(to) || "RESOLVED".equals(to) || "DISMISSED".equals(to);
        if ("ROUTED".equals(from)) return "RESOLVED".equals(to) || "DISMISSED".equals(to);
        return false;
    }

    public Map<String, Object> createFinding(
            final CollegeScopeGuard.Scope scope,
            final UUID departmentId,
            final String subjectType,
            final String subjectRefId,
            final String subjectDisplayLabel,
            final String findingType,
            final String confidence,
            final String summary) {
        final UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                UUID auditId = DurableAuditWriter.append(conn, ctx, scope.tenantId,
                        DurableAuditWriter.ACTION_FINDING, subjectRefId, "SUCCESS",
                        "create_finding type=" + findingType);
                UUID id = UUID.randomUUID();
                String sql = "INSERT INTO cadm04.directory_findings "
                        + "(id, tenant_id, college_id, department_id, subject_type, subject_ref_id, "
                        + "subject_display_label, finding_type, confidence, status, summary, created_by_user_id, created_by_role, audit_event_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, ?)";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, id);
                    ps.setObject(2, scope.tenantId);
                    ps.setObject(3, scope.collegeId);
                    ps.setObject(4, departmentId);
                    ps.setString(5, subjectType);
                    ps.setString(6, subjectRefId);
                    ps.setString(7, subjectDisplayLabel == null ? "" : subjectDisplayLabel);
                    ps.setString(8, findingType);
                    ps.setString(9, confidence == null ? "REVIEW_ONLY" : confidence);
                    ps.setString(10, summary == null ? "" : summary);
                    ps.setObject(11, scope.userId);
                    ps.setString(12, scope.roleCode);
                    ps.setObject(13, auditId);
                    ps.executeUpdate();
                }
                insertHistory(conn, scope, "FINDING", id, subjectRefId, null, "OPEN", summary, auditId);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", id.toString());
                out.put("status", "OPEN");
                out.put("findingType", findingType);
                out.put("autoMergePerformed", Boolean.FALSE);
                out.put("auditEventId", auditId.toString());
                return out;
            }
        });
    }

    public List<Map<String, Object>> listFindings(final CollegeScopeGuard.Scope scope, final String statusFilter) {
        final UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> execute(Connection conn) throws SQLException {
                StringBuilder sql = new StringBuilder(
                        "SELECT id, department_id, subject_type, subject_ref_id, subject_display_label, finding_type, "
                        + "confidence, status, routed_to, routing_mode, summary, dismiss_reason, created_by_role, created_at "
                        + "FROM cadm04.directory_findings WHERE tenant_id = ? AND college_id = ? ");
                if (statusFilter != null && !statusFilter.trim().isEmpty()) {
                    sql.append("AND status = ? ");
                }
                sql.append("ORDER BY created_at DESC LIMIT 100");
                List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                    ps.setObject(1, scope.tenantId);
                    ps.setObject(2, scope.collegeId);
                    if (statusFilter != null && !statusFilter.trim().isEmpty()) {
                        ps.setString(3, statusFilter.trim().toUpperCase());
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("id", rs.getString("id"));
                            m.put("departmentId", rs.getString("department_id"));
                            m.put("subjectType", rs.getString("subject_type"));
                            m.put("subjectRefId", rs.getString("subject_ref_id"));
                            m.put("subjectDisplayLabel", rs.getString("subject_display_label"));
                            m.put("findingType", rs.getString("finding_type"));
                            m.put("confidence", rs.getString("confidence"));
                            m.put("status", rs.getString("status"));
                            m.put("routedTo", rs.getString("routed_to"));
                            m.put("routingMode", rs.getString("routing_mode"));
                            m.put("summary", rs.getString("summary"));
                            m.put("dismissReason", rs.getString("dismiss_reason"));
                            m.put("createdByRole", rs.getString("created_by_role"));
                            m.put("createdAt", String.valueOf(rs.getTimestamp("created_at")));
                            rows.add(m);
                        }
                    }
                }
                return rows;
            }
        });
    }

    public Map<String, Object> transitionFinding(
            final CollegeScopeGuard.Scope scope,
            final UUID findingId,
            final String nextStatus,
            final String routedTo,
            final String dismissReason) {
        final UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                String currentStatus = null;
                String subjectRefId = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT status, subject_ref_id FROM cadm04.directory_findings WHERE id = ? AND tenant_id = ? AND college_id = ?")) {
                    ps.setObject(1, findingId);
                    ps.setObject(2, scope.tenantId);
                    ps.setObject(3, scope.collegeId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            currentStatus = rs.getString("status");
                            subjectRefId = rs.getString("subject_ref_id");
                        }
                    }
                }
                if (currentStatus == null) {
                    throw new IllegalArgumentException("CADM04_NOT_FOUND:Finding not found in this college.");
                }
                if (!isValidTransition(currentStatus, nextStatus)) {
                    throw new IllegalStateException("CADM04_INVALID_TRANSITION:Cannot transition from " + currentStatus + " to " + nextStatus);
                }
                if ("DISMISSED".equals(nextStatus) && (dismissReason == null || dismissReason.trim().isEmpty())) {
                    throw new IllegalArgumentException("CADM04_DISMISS_REASON_REQUIRED:Dismissing a finding requires a reason.");
                }
                String routingMode = "ROUTED".equals(nextStatus) ? "MANUAL_REFERRAL_NOT_SUBMITTED" : null;
                UUID auditId = DurableAuditWriter.append(conn, ctx, scope.tenantId,
                        DurableAuditWriter.ACTION_FINDING, findingId.toString(), "SUCCESS",
                        "transition " + currentStatus + "->" + nextStatus);
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE cadm04.directory_findings SET status = ?, routed_to = COALESCE(?, routed_to), "
                        + "routing_mode = COALESCE(?, routing_mode), dismiss_reason = COALESCE(?, dismiss_reason), "
                        + "updated_by_user_id = ?, audit_event_id = ?, updated_at = now() "
                        + "WHERE id = ? AND tenant_id = ? AND college_id = ?")) {
                    ps.setString(1, nextStatus);
                    ps.setString(2, routedTo);
                    ps.setString(3, routingMode);
                    ps.setString(4, dismissReason);
                    ps.setObject(5, scope.userId);
                    ps.setObject(6, auditId);
                    ps.setObject(7, findingId);
                    ps.setObject(8, scope.tenantId);
                    ps.setObject(9, scope.collegeId);
                    ps.executeUpdate();
                }
                insertHistory(conn, scope, "FINDING", findingId, subjectRefId, currentStatus, nextStatus,
                        dismissReason != null ? dismissReason : routedTo, auditId);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", findingId.toString());
                out.put("fromStatus", currentStatus);
                out.put("status", nextStatus);
                out.put("routingMode", routingMode);
                out.put("auditEventId", auditId.toString());
                return out;
            }
        });
    }

    public Map<String, Object> createCorrectionReferral(
            final CollegeScopeGuard.Scope scope,
            final UUID departmentId,
            final String subjectType,
            final String sourceRecordRef,
            final String sourceOwner,
            final String fieldCategory,
            final String reason,
            final String evidenceRef) {
        final UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                UUID auditId = DurableAuditWriter.append(conn, ctx, scope.tenantId,
                        DurableAuditWriter.ACTION_REFERRAL, sourceRecordRef, "SUCCESS",
                        "correction_referral owner=" + sourceOwner);
                UUID id = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO cadm04.correction_referrals "
                        + "(id, tenant_id, college_id, department_id, subject_type, source_record_ref, source_owner, "
                        + "field_category, reason, evidence_ref, status, requested_by_user_id, requested_by_role, audit_event_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'REFERRAL_RECORDED', ?, ?, ?)")) {
                    ps.setObject(1, id);
                    ps.setObject(2, scope.tenantId);
                    ps.setObject(3, scope.collegeId);
                    ps.setObject(4, departmentId);
                    ps.setString(5, subjectType);
                    ps.setString(6, sourceRecordRef);
                    ps.setString(7, sourceOwner);
                    ps.setString(8, fieldCategory);
                    ps.setString(9, reason);
                    ps.setString(10, evidenceRef);
                    ps.setObject(11, scope.userId);
                    ps.setString(12, scope.roleCode);
                    ps.setObject(13, auditId);
                    ps.executeUpdate();
                }
                insertHistory(conn, scope, "CORRECTION_REFERRAL", id, sourceRecordRef, null, "REFERRAL_RECORDED",
                        "Guided handoff recorded; not submitted to source intake (CO-03).", auditId);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", id.toString());
                out.put("status", "REFERRAL_RECORDED");
                out.put("sourceOwner", sourceOwner);
                out.put("submittedToSource", Boolean.FALSE);
                out.put("note", "Referral recorded locally as guided handoff. Source-side intake is HELD (CO-03).");
                out.put("auditEventId", auditId.toString());
                return out;
            }
        });
    }

    public List<Map<String, Object>> listCorrectionReferrals(final CollegeScopeGuard.Scope scope) {
        final UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> execute(Connection conn) throws SQLException {
                List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, subject_type, source_record_ref, source_owner, field_category, reason, status, requested_by_role, created_at "
                        + "FROM cadm04.correction_referrals WHERE tenant_id = ? AND college_id = ? ORDER BY created_at DESC LIMIT 100")) {
                    ps.setObject(1, scope.tenantId);
                    ps.setObject(2, scope.collegeId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("id", rs.getString("id"));
                            m.put("subjectType", rs.getString("subject_type"));
                            m.put("sourceRecordRef", rs.getString("source_record_ref"));
                            m.put("sourceOwner", rs.getString("source_owner"));
                            m.put("fieldCategory", rs.getString("field_category"));
                            m.put("reason", rs.getString("reason"));
                            m.put("status", rs.getString("status"));
                            m.put("requestedByRole", rs.getString("requested_by_role"));
                            m.put("createdAt", String.valueOf(rs.getTimestamp("created_at")));
                            rows.add(m);
                        }
                    }
                }
                return rows;
            }
        });
    }

    public Map<String, Object> createLinkRequest(
            final CollegeScopeGuard.Scope scope,
            final UUID departmentId,
            final String subjectType,
            final String personRecordRef,
            final String targetAccountRef,
            final String reason) {
        final UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                UUID auditId = DurableAuditWriter.append(conn, ctx, scope.tenantId,
                        DurableAuditWriter.ACTION_LINK_REQUEST, personRecordRef, "SUCCESS",
                        "create_link_request");
                UUID id = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO cadm04.account_link_requests "
                        + "(id, tenant_id, college_id, department_id, subject_type, person_record_ref, target_account_ref, reason, status, requested_by_user_id, audit_event_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING_REVIEW', ?, ?)")) {
                    ps.setObject(1, id);
                    ps.setObject(2, scope.tenantId);
                    ps.setObject(3, scope.collegeId);
                    ps.setObject(4, departmentId);
                    ps.setString(5, subjectType);
                    ps.setString(6, personRecordRef);
                    ps.setString(7, targetAccountRef);
                    ps.setString(8, reason);
                    ps.setObject(9, scope.userId);
                    ps.setObject(10, auditId);
                    ps.executeUpdate();
                }
                insertHistory(conn, scope, "LINK_REQUEST", id, personRecordRef, null, "PENDING_REVIEW", reason, auditId);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", id.toString());
                out.put("status", "PENDING_REVIEW");
                out.put("requestedByUserId", scope.userId.toString());
                out.put("auditEventId", auditId.toString());
                return out;
            }
        });
    }

    public List<Map<String, Object>> listLinkRequests(final CollegeScopeGuard.Scope scope) {
        final UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> execute(Connection conn) throws SQLException {
                List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, subject_type, person_record_ref, target_account_ref, reason, status, "
                        + "requested_by_user_id, reviewed_by_user_id, review_note, created_at "
                        + "FROM cadm04.account_link_requests WHERE tenant_id = ? AND college_id = ? ORDER BY created_at DESC LIMIT 100")) {
                    ps.setObject(1, scope.tenantId);
                    ps.setObject(2, scope.collegeId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("id", rs.getString("id"));
                            m.put("subjectType", rs.getString("subject_type"));
                            m.put("personRecordRef", rs.getString("person_record_ref"));
                            m.put("targetAccountRef", rs.getString("target_account_ref"));
                            m.put("reason", rs.getString("reason"));
                            m.put("status", rs.getString("status"));
                            m.put("requestedByUserId", rs.getString("requested_by_user_id"));
                            m.put("reviewedByUserId", rs.getString("reviewed_by_user_id"));
                            m.put("reviewNote", rs.getString("review_note"));
                            m.put("createdAt", String.valueOf(rs.getTimestamp("created_at")));
                            rows.add(m);
                        }
                    }
                }
                return rows;
            }
        });
    }

    public Map<String, Object> reviewLinkRequest(
            final CollegeScopeGuard.Scope scope,
            final UUID requestId,
            final String decisionStatus,
            final String reviewNote) {
        final UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
            @Override
            public Map<String, Object> execute(Connection conn) throws SQLException {
                String currentStatus = null;
                String requesterId = null;
                String personRef = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT status, requested_by_user_id, person_record_ref FROM cadm04.account_link_requests "
                        + "WHERE id = ? AND tenant_id = ? AND college_id = ?")) {
                    ps.setObject(1, requestId);
                    ps.setObject(2, scope.tenantId);
                    ps.setObject(3, scope.collegeId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            currentStatus = rs.getString("status");
                            requesterId = rs.getString("requested_by_user_id");
                            personRef = rs.getString("person_record_ref");
                        }
                    }
                }
                if (currentStatus == null) {
                    throw new IllegalArgumentException("CADM04_NOT_FOUND:Account link request not found.");
                }
                if (scope.userId.toString().equalsIgnoreCase(requesterId)) {
                    DurableAuditWriter.append(conn, ctx, scope.tenantId,
                            DurableAuditWriter.ACTION_DENIED, requestId.toString(), "DENIED",
                            "sod_self_approval_refused");
                    throw new SecurityException("CADM04_SOD_VIOLATION:Requester cannot approve or review their own account link request.");
                }
                UUID auditId = DurableAuditWriter.append(conn, ctx, scope.tenantId,
                        DurableAuditWriter.ACTION_LINK_REQUEST, requestId.toString(), "SUCCESS",
                        "review_link_request status=" + decisionStatus);
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE cadm04.account_link_requests SET status = ?, reviewed_by_user_id = ?, review_note = ?, "
                        + "audit_event_id = ?, updated_at = now() WHERE id = ? AND tenant_id = ? AND college_id = ?")) {
                    ps.setString(1, decisionStatus);
                    ps.setObject(2, scope.userId);
                    ps.setString(3, reviewNote == null ? "" : reviewNote);
                    ps.setObject(4, auditId);
                    ps.setObject(5, requestId);
                    ps.setObject(6, scope.tenantId);
                    ps.setObject(7, scope.collegeId);
                    ps.executeUpdate();
                }
                insertHistory(conn, scope, "LINK_REQUEST", requestId, personRef, currentStatus, decisionStatus, reviewNote, auditId);
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", requestId.toString());
                out.put("status", decisionStatus);
                out.put("reviewedByUserId", scope.userId.toString());
                out.put("auditEventId", auditId.toString());
                return out;
            }
        });
    }

    public List<Map<String, Object>> listPersonHistory(final CollegeScopeGuard.Scope scope, final String subjectRefId) {
        final UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> execute(Connection conn) throws SQLException {
                StringBuilder sql = new StringBuilder(
                        "SELECT id, entity_kind, entity_id, subject_ref_id, from_status, to_status, actor_user_id, note, audit_event_id, created_at "
                        + "FROM cadm04.finding_history WHERE tenant_id = ? AND college_id = ? ");
                if (subjectRefId != null && !subjectRefId.trim().isEmpty()) {
                    sql.append("AND subject_ref_id = ? ");
                }
                sql.append("ORDER BY created_at DESC LIMIT 100");
                List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                    ps.setObject(1, scope.tenantId);
                    ps.setObject(2, scope.collegeId);
                    if (subjectRefId != null && !subjectRefId.trim().isEmpty()) {
                        ps.setString(3, subjectRefId.trim());
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("id", rs.getString("id"));
                            m.put("entityKind", rs.getString("entity_kind"));
                            m.put("entityId", rs.getString("entity_id"));
                            m.put("subjectRefId", rs.getString("subject_ref_id"));
                            m.put("fromStatus", rs.getString("from_status"));
                            m.put("toStatus", rs.getString("to_status"));
                            m.put("actorUserId", rs.getString("actor_user_id"));
                            m.put("note", rs.getString("note"));
                            m.put("auditEventId", rs.getString("audit_event_id"));
                            m.put("createdAt", String.valueOf(rs.getTimestamp("created_at")));
                            rows.add(m);
                        }
                    }
                }
                return rows;
            }
        });
    }

    private static void insertHistory(
            Connection conn,
            CollegeScopeGuard.Scope scope,
            String entityKind,
            UUID entityId,
            String subjectRefId,
            String fromStatus,
            String toStatus,
            String note,
            UUID auditId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO cadm04.finding_history "
                + "(tenant_id, college_id, entity_kind, entity_id, subject_ref_id, from_status, to_status, actor_user_id, note, audit_event_id) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setObject(1, scope.tenantId);
            ps.setObject(2, scope.collegeId);
            ps.setString(3, entityKind);
            ps.setObject(4, entityId);
            ps.setString(5, subjectRefId == null ? "" : subjectRefId);
            ps.setString(6, fromStatus);
            ps.setString(7, toStatus);
            ps.setObject(8, scope.userId);
            ps.setString(9, note);
            ps.setObject(10, auditId);
            ps.executeUpdate();
        }
    }
}
