package com.campx.cadm.auditcompliance.persistence;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-07 metadata persistence (workflow only — no document bytes / full audit payloads).
 */
public final class Cadm07WorkflowRepository {

    public UUID insertActivity(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID actorUserId,
            String actorRole,
            String activityCode,
            String moduleRef,
            String recordRef,
            String outcomeCode,
            UUID auditEventId,
            String controlRef) throws SQLException {
        String sql = "INSERT INTO cadm07.compliance_activity "
                + "(tenant_id, college_id, actor_user_id, actor_role_code, activity_code, "
                + "module_ref, record_ref, outcome_code, audit_event_id, control_ref) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?) RETURNING id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, actorUserId);
            ps.setString(4, actorRole);
            ps.setString(5, activityCode);
            ps.setString(6, moduleRef);
            ps.setString(7, recordRef);
            ps.setString(8, outcomeCode);
            ps.setObject(9, auditEventId);
            ps.setString(10, controlRef);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return (UUID) rs.getObject(1);
            }
        }
    }

    public List<Map<String, Object>> listActivity(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID ownActorOnly,
            Instant from,
            Instant to,
            String activityCode,
            int limit,
            int offset) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT id, actor_user_id, actor_role_code, activity_code, activity_at, "
                        + "module_ref, record_ref, outcome_code, audit_event_id, control_ref "
                        + "FROM cadm07.compliance_activity "
                        + "WHERE tenant_id = ? AND college_id = ? AND activity_at >= ? AND activity_at < ? ");
        if (ownActorOnly != null) {
            sql.append("AND actor_user_id = ? ");
        }
        if (activityCode != null && !activityCode.trim().isEmpty()) {
            sql.append("AND activity_code = ? ");
        }
        sql.append("ORDER BY activity_at DESC LIMIT ? OFFSET ?");
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int i = 1;
            ps.setObject(i++, tenantId);
            ps.setObject(i++, collegeId);
            ps.setTimestamp(i++, Timestamp.from(from));
            ps.setTimestamp(i++, Timestamp.from(to));
            if (ownActorOnly != null) {
                ps.setObject(i++, ownActorOnly);
            }
            if (activityCode != null && !activityCode.trim().isEmpty()) {
                ps.setString(i++, activityCode.trim());
            }
            ps.setInt(i++, limit);
            ps.setInt(i, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    UUID id = (UUID) rs.getObject("id");
                    row.put("activityId", id == null ? null : id.toString());
                    UUID actor = (UUID) rs.getObject("actor_user_id");
                    row.put("actorUserId", actor == null ? null : actor.toString());
                    row.put("actorRole", rs.getString("actor_role_code"));
                    row.put("activityCode", rs.getString("activity_code"));
                    Timestamp at = rs.getTimestamp("activity_at");
                    row.put("activityAt", at == null ? null : at.toInstant().toString());
                    row.put("moduleRef", rs.getString("module_ref"));
                    row.put("recordRef", rs.getString("record_ref"));
                    row.put("outcomeCode", rs.getString("outcome_code"));
                    UUID auditId = (UUID) rs.getObject("audit_event_id");
                    row.put("auditEventId", auditId == null ? null : auditId.toString());
                    row.put("controlRef", rs.getString("control_ref"));
                    items.add(row);
                }
            }
        }
        return items;
    }

    public boolean hasActiveGrant(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID userId,
            String purpose) throws SQLException {
        String sql = "SELECT 1 FROM cadm07.authority_grant "
                + "WHERE tenant_id = ? AND college_id = ? AND grantee_user_id = ? AND purpose = ? "
                + "AND revoked_at IS NULL AND valid_from <= now() "
                + "AND (valid_to IS NULL OR valid_to > now()) LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, userId);
            ps.setString(4, purpose);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public UUID insertEvidenceSubmission(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID departmentId,
            String submissionRef,
            String controlRef,
            String controlVersion,
            UUID documentId,
            UUID submitterUserId,
            String submitterRole,
            String fileName,
            String fileType,
            long fileSizeBytes) throws SQLException {
        String sql = "INSERT INTO cadm07.evidence_submission "
                + "(tenant_id, college_id, department_id, submission_ref, control_ref, control_version, "
                + "document_id, submitter_user_id, submitter_role, file_name, file_type, file_size_bytes) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            if (departmentId == null) ps.setNull(3, Types.OTHER); else ps.setObject(3, departmentId);
            ps.setString(4, submissionRef);
            ps.setString(5, controlRef);
            ps.setString(6, controlVersion);
            ps.setObject(7, documentId);
            ps.setObject(8, submitterUserId);
            ps.setString(9, submitterRole);
            ps.setString(10, fileName);
            ps.setString(11, fileType);
            ps.setLong(12, fileSizeBytes);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return (UUID) rs.getObject(1);
            }
        }
    }

    public Map<String, Object> getEvidenceSubmission(Connection conn, UUID tenantId, UUID collegeId, UUID submissionId)
            throws SQLException {
        String sql = "SELECT id, department_id, submission_ref, control_ref, control_version, document_id, "
                + "submitter_user_id, submitter_role, submitted_at, file_name, file_type, file_size_bytes, "
                + "status, locked_at, row_version "
                + "FROM cadm07.evidence_submission WHERE tenant_id = ? AND college_id = ? AND id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, submissionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return mapSubmission(rs);
            }
        }
    }

    public List<Map<String, Object>> listEvidenceSubmissions(
            Connection conn, UUID tenantId, UUID collegeId, UUID departmentFilter, int limit, int offset)
            throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT id, department_id, submission_ref, control_ref, control_version, document_id, "
                        + "submitter_user_id, submitter_role, submitted_at, file_name, file_type, file_size_bytes, "
                        + "status, locked_at, row_version "
                        + "FROM cadm07.evidence_submission WHERE tenant_id = ? AND college_id = ? ");
        if (departmentFilter != null) {
            sql.append("AND department_id = ? ");
        }
        sql.append("ORDER BY submitted_at DESC LIMIT ? OFFSET ?");
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int i = 1;
            ps.setObject(i++, tenantId);
            ps.setObject(i++, collegeId);
            if (departmentFilter != null) {
                ps.setObject(i++, departmentFilter);
            }
            ps.setInt(i++, limit);
            ps.setInt(i, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(mapSubmission(rs));
                }
            }
        }
        return items;
    }

    public void insertEvidenceReview(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID submissionId,
            UUID reviewerUserId,
            String reviewerRole,
            String decision,
            String reason) throws SQLException {
        String sql = "INSERT INTO cadm07.evidence_review "
                + "(tenant_id, college_id, submission_id, reviewer_user_id, reviewer_role, decision, reason) "
                + "VALUES (?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, submissionId);
            ps.setObject(4, reviewerUserId);
            ps.setString(5, reviewerRole);
            ps.setString(6, decision);
            ps.setString(7, reason);
            ps.executeUpdate();
        }
    }

    public boolean lockAndUpdateEvidenceStatus(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID submissionId,
            int expectedVersion,
            String newStatus,
            boolean lock) throws SQLException {
        String sql = "UPDATE cadm07.evidence_submission SET status = ?, updated_at = now(), row_version = row_version + 1"
                + (lock ? ", locked_at = now(), locked_reason = 'REVIEW_ACTION'" : "")
                + " WHERE tenant_id = ? AND college_id = ? AND id = ? AND row_version = ? "
                + "AND status IN ('SUBMITTED','IN_REVIEW','MORE_INFO_REQUIRED')";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStatus);
            ps.setObject(2, tenantId);
            ps.setObject(3, collegeId);
            ps.setObject(4, submissionId);
            ps.setInt(5, expectedVersion);
            return ps.executeUpdate() == 1;
        }
    }

    public UUID insertRemediation(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            String remediationRef,
            String controlRef,
            String controlVersion,
            UUID evidenceSubmissionId,
            String issueDescription,
            UUID createdBy,
            Instant dueAt) throws SQLException {
        String sql = "INSERT INTO cadm07.remediation "
                + "(tenant_id, college_id, remediation_ref, control_ref, control_version, "
                + "evidence_submission_id, issue_description, created_by, due_at) "
                + "VALUES (?,?,?,?,?,?,?,?,?) RETURNING id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setString(3, remediationRef);
            ps.setString(4, controlRef);
            ps.setString(5, controlVersion);
            ps.setObject(6, evidenceSubmissionId);
            ps.setString(7, issueDescription);
            ps.setObject(8, createdBy);
            if (dueAt == null) ps.setNull(9, Types.TIMESTAMP); else ps.setTimestamp(9, Timestamp.from(dueAt));
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return (UUID) rs.getObject(1);
            }
        }
    }

    public void insertRemediationTransition(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID remediationId,
            String fromStatus,
            String toStatus,
            UUID actorUserId,
            String actorRole,
            String comment) throws SQLException {
        String sql = "INSERT INTO cadm07.remediation_transition "
                + "(tenant_id, college_id, remediation_id, from_status, to_status, actor_user_id, actor_role, comment_text) "
                + "VALUES (?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, remediationId);
            ps.setString(4, fromStatus);
            ps.setString(5, toStatus);
            ps.setObject(6, actorUserId);
            ps.setString(7, actorRole);
            ps.setString(8, comment);
            ps.executeUpdate();
        }
    }

    public Map<String, Object> getRemediation(Connection conn, UUID tenantId, UUID collegeId, UUID remediationId)
            throws SQLException {
        String sql = "SELECT id, remediation_ref, control_ref, control_version, evidence_submission_id, "
                + "issue_description, assignee_user_id, created_by, status, due_at, resolution_details, "
                + "closed_by, closed_at, row_version "
                + "FROM cadm07.remediation WHERE tenant_id = ? AND college_id = ? AND id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, remediationId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return mapRemediation(rs);
            }
        }
    }

    public boolean updateRemediationStatus(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID remediationId,
            int expectedVersion,
            String newStatus,
            UUID assignee,
            String resolution,
            UUID closedBy) throws SQLException {
        String sql = "UPDATE cadm07.remediation SET status = ?, assignee_user_id = COALESCE(?, assignee_user_id), "
                + "resolution_details = COALESCE(?, resolution_details), "
                + "closed_by = ?, closed_at = CASE WHEN ? = 'CLOSED' THEN now() ELSE closed_at END, "
                + "updated_at = now(), row_version = row_version + 1 "
                + "WHERE tenant_id = ? AND college_id = ? AND id = ? AND row_version = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStatus);
            ps.setObject(2, assignee);
            ps.setString(3, resolution);
            ps.setObject(4, closedBy);
            ps.setString(5, newStatus);
            ps.setObject(6, tenantId);
            ps.setObject(7, collegeId);
            ps.setObject(8, remediationId);
            ps.setInt(9, expectedVersion);
            return ps.executeUpdate() == 1;
        }
    }

    public List<Map<String, Object>> listRemediationTransitions(
            Connection conn, UUID tenantId, UUID collegeId, UUID remediationId) throws SQLException {
        String sql = "SELECT from_status, to_status, actor_user_id, actor_role, comment_text, transitioned_at "
                + "FROM cadm07.remediation_transition "
                + "WHERE tenant_id = ? AND college_id = ? AND remediation_id = ? "
                + "ORDER BY transitioned_at ASC";
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, remediationId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("fromStatus", rs.getString("from_status"));
                    row.put("toStatus", rs.getString("to_status"));
                    UUID actor = (UUID) rs.getObject("actor_user_id");
                    row.put("actorUserId", actor == null ? null : actor.toString());
                    row.put("actorRole", rs.getString("actor_role"));
                    row.put("comment", rs.getString("comment_text"));
                    Timestamp at = rs.getTimestamp("transitioned_at");
                    row.put("transitionedAt", at == null ? null : at.toInstant().toString());
                    items.add(row);
                }
            }
        }
        return items;
    }

    public UUID insertNote(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            String noteRef,
            String investigationRef,
            String controlRef,
            UUID authorUserId,
            String authorRole,
            String body,
            UUID supersedesNoteId) throws SQLException {
        String sql = "INSERT INTO cadm07.investigation_note "
                + "(tenant_id, college_id, note_ref, investigation_ref, control_ref, "
                + "author_user_id, author_role, body, supersedes_note_id) "
                + "VALUES (?,?,?,?,?,?,?,?,?) RETURNING id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setString(3, noteRef);
            ps.setString(4, investigationRef);
            ps.setString(5, controlRef);
            ps.setObject(6, authorUserId);
            ps.setString(7, authorRole);
            ps.setString(8, body);
            ps.setObject(9, supersedesNoteId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return (UUID) rs.getObject(1);
            }
        }
    }

    public Map<String, Object> getNote(Connection conn, UUID tenantId, UUID collegeId, UUID noteId) throws SQLException {
        String sql = "SELECT id, note_ref, investigation_ref, control_ref, author_user_id, author_role, "
                + "body, status, supersedes_note_id, created_at, updated_at "
                + "FROM cadm07.investigation_note WHERE tenant_id = ? AND college_id = ? AND id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, noteId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return mapNote(rs);
            }
        }
    }

    public boolean markNoteImmutable(Connection conn, UUID tenantId, UUID collegeId, UUID noteId) throws SQLException {
        String sql = "UPDATE cadm07.investigation_note SET status = 'IMMUTABLE', updated_at = now() "
                + "WHERE tenant_id = ? AND college_id = ? AND id = ? AND status = 'OPEN'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setObject(3, noteId);
            return ps.executeUpdate() == 1;
        }
    }

    public List<Map<String, Object>> listNotes(
            Connection conn, UUID tenantId, UUID collegeId, String investigationRef, int limit, int offset)
            throws SQLException {
        String sql = "SELECT id, note_ref, investigation_ref, control_ref, author_user_id, author_role, "
                + "body, status, supersedes_note_id, created_at, updated_at "
                + "FROM cadm07.investigation_note WHERE tenant_id = ? AND college_id = ? "
                + "AND (?::text IS NULL OR investigation_ref = ?) "
                + "ORDER BY created_at DESC LIMIT ? OFFSET ?";
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            ps.setString(3, investigationRef);
            ps.setString(4, investigationRef);
            ps.setInt(5, limit);
            ps.setInt(6, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(mapNote(rs));
                }
            }
        }
        return items;
    }

    private static Map<String, Object> mapSubmission(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        UUID id = (UUID) rs.getObject("id");
        row.put("submissionId", id == null ? null : id.toString());
        UUID dept = (UUID) rs.getObject("department_id");
        row.put("departmentId", dept == null ? null : dept.toString());
        row.put("submissionRef", rs.getString("submission_ref"));
        row.put("controlRef", rs.getString("control_ref"));
        row.put("controlVersion", rs.getString("control_version"));
        UUID doc = (UUID) rs.getObject("document_id");
        row.put("documentId", doc == null ? null : doc.toString());
        UUID submitter = (UUID) rs.getObject("submitter_user_id");
        row.put("submitterUserId", submitter == null ? null : submitter.toString());
        row.put("submitterRole", rs.getString("submitter_role"));
        Timestamp submitted = rs.getTimestamp("submitted_at");
        row.put("submittedAt", submitted == null ? null : submitted.toInstant().toString());
        row.put("fileName", rs.getString("file_name"));
        row.put("fileType", rs.getString("file_type"));
        row.put("fileSizeBytes", Long.valueOf(rs.getLong("file_size_bytes")));
        row.put("status", rs.getString("status"));
        Timestamp locked = rs.getTimestamp("locked_at");
        row.put("lockedAt", locked == null ? null : locked.toInstant().toString());
        row.put("rowVersion", Integer.valueOf(rs.getInt("row_version")));
        return row;
    }

    private static Map<String, Object> mapRemediation(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        UUID id = (UUID) rs.getObject("id");
        row.put("remediationId", id == null ? null : id.toString());
        row.put("remediationRef", rs.getString("remediation_ref"));
        row.put("controlRef", rs.getString("control_ref"));
        row.put("controlVersion", rs.getString("control_version"));
        UUID evidence = (UUID) rs.getObject("evidence_submission_id");
        row.put("evidenceSubmissionId", evidence == null ? null : evidence.toString());
        row.put("issueDescription", rs.getString("issue_description"));
        UUID assignee = (UUID) rs.getObject("assignee_user_id");
        row.put("assigneeUserId", assignee == null ? null : assignee.toString());
        UUID createdBy = (UUID) rs.getObject("created_by");
        row.put("createdBy", createdBy == null ? null : createdBy.toString());
        row.put("status", rs.getString("status"));
        Timestamp due = rs.getTimestamp("due_at");
        row.put("dueAt", due == null ? null : due.toInstant().toString());
        row.put("resolutionDetails", rs.getString("resolution_details"));
        UUID closedBy = (UUID) rs.getObject("closed_by");
        row.put("closedBy", closedBy == null ? null : closedBy.toString());
        Timestamp closedAt = rs.getTimestamp("closed_at");
        row.put("closedAt", closedAt == null ? null : closedAt.toInstant().toString());
        row.put("rowVersion", Integer.valueOf(rs.getInt("row_version")));
        return row;
    }

    private static Map<String, Object> mapNote(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        UUID id = (UUID) rs.getObject("id");
        row.put("noteId", id == null ? null : id.toString());
        row.put("noteRef", rs.getString("note_ref"));
        row.put("investigationRef", rs.getString("investigation_ref"));
        row.put("controlRef", rs.getString("control_ref"));
        UUID author = (UUID) rs.getObject("author_user_id");
        row.put("authorUserId", author == null ? null : author.toString());
        row.put("authorRole", rs.getString("author_role"));
        row.put("body", rs.getString("body"));
        row.put("status", rs.getString("status"));
        UUID supersedes = (UUID) rs.getObject("supersedes_note_id");
        row.put("supersedesNoteId", supersedes == null ? null : supersedes.toString());
        Timestamp created = rs.getTimestamp("created_at");
        row.put("createdAt", created == null ? null : created.toInstant().toString());
        Timestamp updated = rs.getTimestamp("updated_at");
        row.put("updatedAt", updated == null ? null : updated.toInstant().toString());
        return row;
    }
}
