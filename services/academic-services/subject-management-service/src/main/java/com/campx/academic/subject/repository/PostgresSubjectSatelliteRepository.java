package com.campx.academic.subject.repository;

import com.campx.academic.subject.config.DatabaseConnectionManager;
import com.campx.academic.subject.exception.DuplicatePrerequisiteException;
import com.campx.academic.subject.exception.SubjectNotFoundException;
import com.campx.academic.subject.exception.SubjectValidationException;
import com.campx.academic.subject.exception.VersionImmutableException;
import com.campx.academic.subject.model.SubjectModels.*;
import com.campx.academic.subject.security.Acd04Permissions;
import com.campx.academic.subject.security.UserSecurityContext;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.*;
import java.util.*;

/**
 * PostgreSQL persistence for {@code acd.subject_versions}, {@code acd.subject_prerequisites},
 * and {@code acd.subject_equivalencies}.
 */
public class PostgresSubjectSatelliteRepository {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(PostgresSubjectSatelliteRepository.class);

    private final DatabaseConnectionManager connectionManager;

    public PostgresSubjectSatelliteRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public SubjectVersion createVersion(UserSecurityContext context, String subjectId, SubjectVersion seed) {
        UUID subUuid = parseUuid(subjectId, "subjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.WRITE);
            ensureSubjectExists(conn, context, subUuid);
            int nextNo = maxVersionNo(conn, context.getTenantId(), subUuid) + 1;
            UUID versionId = UUID.randomUUID();
            double credits = seed.getCredits() > 0 ? seed.getCredits() : 0;
            String syllabusJson = buildVersionSyllabusJson(seed);
            String insert = "INSERT INTO acd.subject_versions " +
                    "(id, tenant_id, subject_id, version_no, credits, syllabus, status, created_at, updated_at, created_by, row_version) " +
                    "VALUES (?, ?, ?, ?, ?, ?::jsonb, 'DRAFT', now(), now(), ?, 1) " +
                    "RETURNING id, version_no, status, credits, syllabus, created_at, updated_at";
            try (PreparedStatement ps = conn.prepareStatement(insert)) {
                ps.setObject(1, versionId);
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, subUuid);
                ps.setInt(4, nextNo);
                ps.setDouble(5, credits);
                ps.setString(6, syllabusJson);
                ps.setObject(7, context.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        SubjectVersion v = mapVersionRow(rs, subjectId, context.getTenantId().toString());
                        v.setChangeSummary(seed.getChangeSummary());
                        logger.info("Created subject_versions row subject={} versionNo={}", subjectId, nextNo);
                        return v;
                    }
                }
            }
            throw new RuntimeException("Failed to create subject version");
        });
    }

    public SubjectVersion updateDraftVersion(UserSecurityContext context, String subjectId, int versionNo, SubjectVersion update) {
        UUID subUuid = parseUuid(subjectId, "subjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.WRITE);
            SubjectVersion existing = loadVersion(conn, context, subUuid, versionNo);
            if (isImmutableVersionStatus(existing.getStatus())) {
                throw new VersionImmutableException(subjectId, versionNo);
            }
            double credits = update.getCredits() > 0 ? update.getCredits() : existing.getCredits();
            SubjectVersion merged = existing;
            if (update.getAcademicYear() != null) merged.setAcademicYear(update.getAcademicYear());
            if (update.getContactHours() >= 0) merged.setContactHours(update.getContactHours());
            if (update.getSubjectType() != null) merged.setSubjectType(update.getSubjectType());
            if (update.getClassification() != null) merged.setClassification(update.getClassification());
            merged.setElective(update.isElective());
            if (update.getChangeSummary() != null) merged.setChangeSummary(update.getChangeSummary());
            merged.setCredits(credits);

            String sql = "UPDATE acd.subject_versions SET credits = ?, syllabus = COALESCE(syllabus, '{}'::jsonb) || ?::jsonb, " +
                    "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND subject_id = ? AND version_no = ? AND deleted_at IS NULL AND status = 'DRAFT'";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setDouble(1, credits);
                ps.setString(2, buildVersionSyllabusJson(merged));
                ps.setObject(3, context.getUserId());
                ps.setObject(4, context.getTenantId());
                ps.setObject(5, subUuid);
                ps.setInt(6, versionNo);
                if (ps.executeUpdate() == 0) {
                    throw new VersionImmutableException(subjectId, versionNo);
                }
            }
            return loadVersion(conn, context, subUuid, versionNo);
        });
    }

    public SubjectVersion publishVersion(UserSecurityContext context, String subjectId, int versionNo) {
        UUID subUuid = parseUuid(subjectId, "subjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.MANAGE);
            SubjectVersion target = loadVersion(conn, context, subUuid, versionNo);
            if (isImmutableVersionStatus(target.getStatus())) {
                throw new VersionImmutableException(subjectId, versionNo);
            }
            try (PreparedStatement supersede = conn.prepareStatement(
                    "UPDATE acd.subject_versions SET status = 'SUPERSEDED', updated_at = now(), updated_by = ? " +
                            "WHERE tenant_id = ? AND subject_id = ? AND status = 'ACTIVE' AND deleted_at IS NULL")) {
                supersede.setObject(1, context.getUserId());
                supersede.setObject(2, context.getTenantId());
                supersede.setObject(3, subUuid);
                supersede.executeUpdate();
            }
            try (PreparedStatement publish = conn.prepareStatement(
                    "UPDATE acd.subject_versions SET status = 'ACTIVE', effective_from = CURRENT_DATE, " +
                            "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                            "WHERE tenant_id = ? AND subject_id = ? AND version_no = ? AND deleted_at IS NULL")) {
                publish.setObject(1, context.getUserId());
                publish.setObject(2, context.getTenantId());
                publish.setObject(3, subUuid);
                publish.setInt(4, versionNo);
                if (publish.executeUpdate() == 0) {
                    throw new SubjectNotFoundException("Version not found for publish: " + versionNo);
                }
            }
            return loadVersion(conn, context, subUuid, versionNo);
        });
    }

    public List<SubjectVersion> listVersions(UserSecurityContext context, String subjectId) {
        UUID subUuid = parseUuid(subjectId, "subjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.VIEW);
            List<SubjectVersion> list = new ArrayList<>();
            String sql = "SELECT id, version_no, status, credits, syllabus, created_at, updated_at " +
                    "FROM acd.subject_versions WHERE tenant_id = ? AND subject_id = ? AND deleted_at IS NULL ORDER BY version_no ASC";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, subUuid);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapVersionRow(rs, subjectId, context.getTenantId().toString()));
                    }
                }
            }
            return list;
        });
    }

    public SubjectVersion getVersion(UserSecurityContext context, String subjectId, int versionNo) {
        UUID subUuid = parseUuid(subjectId, "subjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.VIEW);
            return loadVersion(conn, context, subUuid, versionNo);
        });
    }

    public SubjectPrerequisite addPrerequisite(UserSecurityContext context, SubjectPrerequisite req) {
        UUID subjectUuid = parseUuid(req.getSubjectId(), "subjectId");
        UUID prereqUuid = parseUuid(req.getPrerequisiteSubjectId(), "prerequisiteSubjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.WRITE);
            String relation = toDbRelation(req.getRelationshipType());
            UUID rowId = UUID.randomUUID();
            String sql = "INSERT INTO acd.subject_prerequisites " +
                    "(id, tenant_id, subject_id, prerequisite_subject_id, relation, min_grade, created_at, updated_at, created_by, row_version) " +
                    "VALUES (?, ?, ?, ?, ?, ?, now(), now(), ?, 1) RETURNING id, created_at, updated_at";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, rowId);
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, subjectUuid);
                ps.setObject(4, prereqUuid);
                ps.setString(5, relation);
                ps.setString(6, req.getMinimumGrade());
                ps.setObject(7, context.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        req.setId(rs.getString("id"));
                        Timestamp cat = rs.getTimestamp("created_at");
                        req.setCreatedAt(cat != null ? cat.getTime() : System.currentTimeMillis());
                        Timestamp uat = rs.getTimestamp("updated_at");
                        req.setUpdatedAt(uat != null ? uat.getTime() : System.currentTimeMillis());
                        req.setStatus("ACTIVE");
                        return req;
                    }
                }
            } catch (SQLException ex) {
                if ("23505".equals(ex.getSQLState())) {
                    throw new DuplicatePrerequisiteException(req.getSubjectId(), req.getPrerequisiteSubjectId());
                }
                throw ex;
            }
            throw new RuntimeException("Failed to add prerequisite");
        });
    }

    public void removePrerequisite(UserSecurityContext context, String prerequisiteRowId) {
        UUID rowUuid = parseUuid(prerequisiteRowId, "prerequisiteId");
        context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.MANAGE);
            String sql = "UPDATE acd.subject_prerequisites SET deleted_at = now(), updated_at = now(), updated_by = ? " +
                    "WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, context.getUserId());
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, rowUuid);
                if (ps.executeUpdate() == 0) {
                    throw new SubjectNotFoundException("Prerequisite relationship not found: " + prerequisiteRowId);
                }
            }
            return null;
        });
    }

    public List<SubjectPrerequisite> listPrerequisitesForSubject(UserSecurityContext context, String subjectId) {
        UUID subUuid = parseUuid(subjectId, "subjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.VIEW);
            return queryPrerequisites(conn, context, "subject_id = ?", subUuid);
        });
    }

    public List<SubjectPrerequisite> listDependents(UserSecurityContext context, String prerequisiteSubjectId) {
        UUID prereqUuid = parseUuid(prerequisiteSubjectId, "prerequisiteSubjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.VIEW);
            return queryPrerequisites(conn, context, "prerequisite_subject_id = ?", prereqUuid);
        });
    }

    public boolean wouldCreateCycle(UserSecurityContext context, String subjectId, String candidatePrereqId) {
        UUID start = parseUuid(candidatePrereqId, "prerequisiteSubjectId");
        UUID goal = parseUuid(subjectId, "subjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.VIEW);
            Set<UUID> visited = new HashSet<>();
            Deque<UUID> queue = new ArrayDeque<>();
            queue.add(start);
            visited.add(start);
            while (!queue.isEmpty()) {
                UUID current = queue.poll();
                if (current.equals(goal)) {
                    return true;
                }
                String sql = "SELECT prerequisite_subject_id FROM acd.subject_prerequisites " +
                        "WHERE tenant_id = ? AND subject_id = ? AND deleted_at IS NULL";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, context.getTenantId());
                    ps.setObject(2, current);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            UUID next = (UUID) rs.getObject(1);
                            if (next != null && visited.add(next)) {
                                queue.add(next);
                            }
                        }
                    }
                }
            }
            return false;
        });
    }

    public boolean hasActivePrerequisite(UserSecurityContext context, String subjectId, String prerequisiteSubjectId) {
        UUID subUuid = parseUuid(subjectId, "subjectId");
        UUID prereqUuid = parseUuid(prerequisiteSubjectId, "prerequisiteSubjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.VIEW);
            String sql = "SELECT 1 FROM acd.subject_prerequisites WHERE tenant_id = ? AND subject_id = ? AND prerequisite_subject_id = ? AND deleted_at IS NULL LIMIT 1";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, subUuid);
                ps.setObject(3, prereqUuid);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    public SubjectEquivalence addEquivalence(UserSecurityContext context, SubjectEquivalence eq) {
        UUID sourceUuid = parseUuid(eq.getSourceSubjectId(), "sourceSubjectId");
        UUID targetUuid = parseUuid(eq.getTargetSubjectId(), "targetSubjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.WRITE);
            UUID rowId = UUID.randomUUID();
            String sql = "INSERT INTO acd.subject_equivalencies " +
                    "(id, tenant_id, subject_id, equivalent_subject_id, valid_from, valid_to, note, created_at, updated_at, created_by, row_version) " +
                    "VALUES (?, ?, ?, ?, ?::date, ?::date, ?, now(), now(), ?, 1) RETURNING id, created_at, updated_at";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, rowId);
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, sourceUuid);
                ps.setObject(4, targetUuid);
                ps.setString(5, emptyToNull(eq.getEffectiveFrom()));
                ps.setString(6, emptyToNull(eq.getEffectiveTo()));
                ps.setString(7, buildEquivalenceNote(eq));
                ps.setObject(8, context.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        eq.setId(rs.getString("id"));
                        Timestamp cat = rs.getTimestamp("created_at");
                        eq.setCreatedAt(cat != null ? cat.getTime() : System.currentTimeMillis());
                        Timestamp uat = rs.getTimestamp("updated_at");
                        eq.setUpdatedAt(uat != null ? uat.getTime() : System.currentTimeMillis());
                        eq.setStatus("ACTIVE");
                        return eq;
                    }
                }
            }
            throw new RuntimeException("Failed to add subject equivalence");
        });
    }

    public List<SubjectEquivalence> listEquivalences(UserSecurityContext context, String subjectId) {
        UUID subUuid = parseUuid(subjectId, "subjectId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.VIEW);
            List<SubjectEquivalence> list = new ArrayList<>();
            String sql = "SELECT id, subject_id, equivalent_subject_id, valid_from, valid_to, note, created_at, updated_at " +
                    "FROM acd.subject_equivalencies WHERE tenant_id = ? AND deleted_at IS NULL AND (subject_id = ? OR equivalent_subject_id = ?)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, subUuid);
                ps.setObject(3, subUuid);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapEquivalenceRow(rs, context.getTenantId().toString()));
                    }
                }
            }
            return list;
        });
    }

    public SubjectEquivalence revokeEquivalence(UserSecurityContext context, String equivalenceId) {
        UUID rowUuid = parseUuid(equivalenceId, "equivalenceId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, Acd04Permissions.MANAGE);
            SubjectEquivalence existing = loadEquivalence(conn, context, rowUuid);
            String sql = "UPDATE acd.subject_equivalencies SET deleted_at = now(), updated_at = now(), updated_by = ?, " +
                    "note = COALESCE(note, '') || '|REVOKED' WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, context.getUserId());
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, rowUuid);
                if (ps.executeUpdate() == 0) {
                    throw new SubjectNotFoundException("Subject equivalence not found: " + equivalenceId);
                }
            }
            existing.setStatus("REVOKED");
            existing.setUpdatedAt(System.currentTimeMillis());
            return existing;
        });
    }

    private SubjectEquivalence loadEquivalence(Connection conn, UserSecurityContext context, UUID rowUuid) throws SQLException {
        String sql = "SELECT id, subject_id, equivalent_subject_id, valid_from, valid_to, note, created_at, updated_at " +
                "FROM acd.subject_equivalencies WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, context.getTenantId());
            ps.setObject(2, rowUuid);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapEquivalenceRow(rs, context.getTenantId().toString());
                }
            }
        }
        throw new SubjectNotFoundException("Subject equivalence not found: " + rowUuid);
    }

    private List<SubjectPrerequisite> queryPrerequisites(Connection conn, UserSecurityContext context, String columnClause, UUID param) throws SQLException {
        List<SubjectPrerequisite> list = new ArrayList<>();
        String sql = "SELECT id, subject_id, prerequisite_subject_id, relation, min_grade, created_at, updated_at " +
                "FROM acd.subject_prerequisites WHERE tenant_id = ? AND " + columnClause + " AND deleted_at IS NULL";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, context.getTenantId());
            ps.setObject(2, param);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapPrerequisiteRow(rs, context.getTenantId().toString()));
                }
            }
        }
        return list;
    }

    private SubjectVersion loadVersion(Connection conn, UserSecurityContext context, UUID subjectUuid, int versionNo) throws SQLException {
        String sql = "SELECT id, version_no, status, credits, syllabus, created_at, updated_at " +
                "FROM acd.subject_versions WHERE tenant_id = ? AND subject_id = ? AND version_no = ? AND deleted_at IS NULL";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, context.getTenantId());
            ps.setObject(2, subjectUuid);
            ps.setInt(3, versionNo);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapVersionRow(rs, subjectUuid.toString(), context.getTenantId().toString());
                }
            }
        }
        throw new SubjectNotFoundException("Subject version " + versionNo + " not found");
    }

    private int maxVersionNo(Connection conn, UUID tenantId, UUID subjectId) throws SQLException {
        String sql = "SELECT COALESCE(MAX(version_no), 0) FROM acd.subject_versions WHERE tenant_id = ? AND subject_id = ? AND deleted_at IS NULL";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, subjectId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return 0;
    }

    private void ensureSubjectExists(Connection conn, UserSecurityContext context, UUID subjectId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM acd.subjects WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, context.getTenantId());
            ps.setObject(2, subjectId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SubjectNotFoundException("Subject not found: " + subjectId);
                }
            }
        }
    }

    private static SubjectVersion mapVersionRow(ResultSet rs, String subjectId, String tenantId) throws SQLException {
        SubjectVersion v = new SubjectVersion();
        v.setId(rs.getString("id"));
        v.setSubjectId(subjectId);
        v.setTenantId(tenantId);
        v.setVersionNo(rs.getInt("version_no"));
        v.setStatus(fromDbVersionStatus(rs.getString("status")));
        v.setCredits(rs.getDouble("credits"));
        applySyllabusJson(v, rs.getString("syllabus"));
        Timestamp cat = rs.getTimestamp("created_at");
        v.setCreatedAt(cat != null ? cat.getTime() : System.currentTimeMillis());
        Timestamp uat = rs.getTimestamp("updated_at");
        v.setUpdatedAt(uat != null ? uat.getTime() : System.currentTimeMillis());
        return v;
    }

    private static SubjectPrerequisite mapPrerequisiteRow(ResultSet rs, String tenantId) throws SQLException {
        SubjectPrerequisite sp = new SubjectPrerequisite();
        sp.setId(rs.getString("id"));
        sp.setTenantId(tenantId);
        sp.setSubjectId(rs.getString("subject_id"));
        sp.setPrerequisiteSubjectId(rs.getString("prerequisite_subject_id"));
        sp.setRelationshipType(fromDbRelation(rs.getString("relation")));
        sp.setMinimumGrade(rs.getString("min_grade"));
        sp.setStatus("ACTIVE");
        Timestamp cat = rs.getTimestamp("created_at");
        sp.setCreatedAt(cat != null ? cat.getTime() : System.currentTimeMillis());
        Timestamp uat = rs.getTimestamp("updated_at");
        sp.setUpdatedAt(uat != null ? uat.getTime() : System.currentTimeMillis());
        return sp;
    }

    private static SubjectEquivalence mapEquivalenceRow(ResultSet rs, String tenantId) throws SQLException {
        SubjectEquivalence eq = new SubjectEquivalence();
        eq.setId(rs.getString("id"));
        eq.setTenantId(tenantId);
        eq.setSourceSubjectId(rs.getString("subject_id"));
        eq.setTargetSubjectId(rs.getString("equivalent_subject_id"));
        java.sql.Date vf = rs.getDate("valid_from");
        if (vf != null) {
            eq.setEffectiveFrom(vf.toString());
        }
        java.sql.Date vt = rs.getDate("valid_to");
        if (vt != null) {
            eq.setEffectiveTo(vt.toString());
        }
        applyEquivalenceNote(eq, rs.getString("note"));
        eq.setStatus(rs.getString("note") != null && rs.getString("note").contains("REVOKED") ? "REVOKED" : "ACTIVE");
        Timestamp cat = rs.getTimestamp("created_at");
        eq.setCreatedAt(cat != null ? cat.getTime() : System.currentTimeMillis());
        Timestamp uat = rs.getTimestamp("updated_at");
        eq.setUpdatedAt(uat != null ? uat.getTime() : System.currentTimeMillis());
        return eq;
    }

    private static VersionStatus fromDbVersionStatus(String db) {
        if (db == null) {
            return VersionStatus.DRAFT;
        }
        switch (db.toUpperCase(Locale.ROOT)) {
            case "ACTIVE":
            case "APPROVED":
                return VersionStatus.PUBLISHED;
            case "SUPERSEDED":
                return VersionStatus.SUPERSEDED;
            default:
                return VersionStatus.DRAFT;
        }
    }

    private static boolean isImmutableVersionStatus(VersionStatus status) {
        return status == VersionStatus.PUBLISHED || status == VersionStatus.SUPERSEDED || status == VersionStatus.APPROVED;
    }

    private static String toDbRelation(RelationshipType type) {
        if (type == RelationshipType.CO_REQUISITE) {
            return "COREQUISITE";
        }
        return "PREREQUISITE";
    }

    private static RelationshipType fromDbRelation(String relation) {
        if ("COREQUISITE".equalsIgnoreCase(relation)) {
            return RelationshipType.CO_REQUISITE;
        }
        return RelationshipType.PREREQUISITE;
    }

    private static String buildVersionSyllabusJson(SubjectVersion v) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        if (v.getAcademicYear() != null) {
            sb.append("\"academicYear\":\"").append(escape(v.getAcademicYear())).append("\"");
            first = false;
        }
        if (v.getContactHours() >= 0) {
            if (!first) sb.append(",");
            sb.append("\"contactHours\":").append(v.getContactHours());
            first = false;
        }
        if (v.getSubjectType() != null) {
            if (!first) sb.append(",");
            sb.append("\"subjectType\":\"").append(escape(v.getSubjectType())).append("\"");
            first = false;
        }
        if (v.getClassification() != null) {
            if (!first) sb.append(",");
            sb.append("\"classification\":\"").append(escape(v.getClassification())).append("\"");
            first = false;
        }
        if (!first) sb.append(",");
        sb.append("\"elective\":").append(v.isElective());
        if (v.getChangeSummary() != null) {
            sb.append(",\"changeSummary\":\"").append(escape(v.getChangeSummary())).append("\"");
        }
        sb.append("}");
        return sb.toString();
    }

    private static void applySyllabusJson(SubjectVersion v, String json) {
        if (json == null || json.isEmpty()) {
            return;
        }
        v.setAcademicYear(extractJsonString(json, "academicYear"));
        String contact = extractJsonValue(json, "contactHours");
        if (contact != null) {
            try {
                v.setContactHours(Double.parseDouble(contact));
            } catch (NumberFormatException ignored) {}
        }
        v.setSubjectType(extractJsonString(json, "subjectType"));
        v.setClassification(extractJsonString(json, "classification"));
        String elective = extractJsonValue(json, "elective");
        if (elective != null) {
            v.setElective(Boolean.parseBoolean(elective));
        }
        v.setChangeSummary(extractJsonString(json, "changeSummary"));
    }

    private static String buildEquivalenceNote(SubjectEquivalence eq) {
        return "{"
                + "\"equivalenceType\":\"" + escape(eq.getEquivalenceType() != null ? eq.getEquivalenceType() : "") + "\","
                + "\"minimumGrade\":\"" + escape(eq.getMinimumGrade() != null ? eq.getMinimumGrade() : "") + "\","
                + "\"transferMultiplier\":" + eq.getTransferMultiplier() + ","
                + "\"externalInstitutionName\":\"" + escape(eq.getExternalInstitutionName() != null ? eq.getExternalInstitutionName() : "") + "\","
                + "\"status\":\"ACTIVE\""
                + "}";
    }

    private static void applyEquivalenceNote(SubjectEquivalence eq, String note) {
        if (note == null || !note.startsWith("{")) {
            return;
        }
        eq.setEquivalenceType(extractJsonString(note, "equivalenceType"));
        eq.setMinimumGrade(extractJsonString(note, "minimumGrade"));
        String mult = extractJsonValue(note, "transferMultiplier");
        if (mult != null) {
            try {
                eq.setTransferMultiplier(Double.parseDouble(mult));
            } catch (NumberFormatException ignored) {}
        }
        eq.setExternalInstitutionName(extractJsonString(note, "externalInstitutionName"));
    }

    private static UUID parseUuid(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new SubjectValidationException("Invalid " + field + ": value is required");
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            throw new SubjectValidationException("Invalid " + field + " UUID: " + value);
        }
    }

    private static String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String extractJsonString(String json, String field) {
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("\"" + field + "\"\\s*:\\s*\"([^\"]*)\"");
        java.util.regex.Matcher m = p.matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private static String extractJsonValue(String json, String field) {
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("\"" + field + "\"\\s*:\\s*([^,}\\]]+)");
        java.util.regex.Matcher m = p.matcher(json);
        return m.find() ? m.group(1).trim() : null;
    }
}