package com.campx.academic.course.repository;

import com.campx.academic.course.config.DatabaseConnectionManager;
import com.campx.academic.course.exception.CourseSecurityException;
import com.campx.academic.course.exception.CourseValidationException;
import com.campx.academic.course.model.CourseModels.CourseAttendancePolicy;
import com.campx.academic.course.model.CourseModels.CourseBatchOffering;
import com.campx.academic.course.model.CourseModels.CourseDocument;
import com.campx.academic.course.model.CourseModels.CourseEvaluationPolicy;
import com.campx.academic.course.model.CourseModels.CoursePrerequisite;
import com.campx.academic.course.model.CourseModels.CourseVersion;
import com.campx.academic.course.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * JDBC repository for {@code acd.course_versions} and {@code acd.course_prerequisites}.
 */
public class PostgresCourseSatelliteRepository implements CourseSatelliteRepository {

    private final DatabaseConnectionManager connectionManager;

    public PostgresCourseSatelliteRepository() {
        this(DatabaseConnectionManager.getInstance());
    }

    public PostgresCourseSatelliteRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @Override
    public CourseVersion insertVersion(UserSecurityContext context, CourseVersion version) {
        requireTenantContext(context);
        UUID tenantId = context.getTenantId();
        UUID courseId = parseUuid(version.getCourseId(), "courseId");
        UUID versionId = resolveOrRandomUuid(version.getId());

        String dbStatus = toDbVersionStatus(version.getStatus());
        Date effectiveFrom = toSqlDate(version.getEffectiveFrom());
        Date effectiveTo = version.getEffectiveTo() > 0 ? toSqlDate(version.getEffectiveTo()) : null;
        String contentOutline = buildVersionContentOutline(version);

        return context.executeInTransaction(connectionManager, conn -> {
            String sql = "INSERT INTO acd.course_versions "
                    + "(id, tenant_id, course_id, version_no, effective_from, effective_to, content_outline, status, created_by, created_at, updated_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, now(), now()) "
                    + "RETURNING id, created_at, updated_at";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, versionId);
                ps.setObject(2, tenantId);
                ps.setObject(3, courseId);
                ps.setInt(4, version.getVersionNo());
                ps.setDate(5, effectiveFrom);
                if (effectiveTo != null) {
                    ps.setDate(6, effectiveTo);
                } else {
                    ps.setNull(6, Types.DATE);
                }
                ps.setString(7, contentOutline);
                ps.setString(8, dbStatus);
                ps.setObject(9, context.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalStateException("Failed to insert course version");
                    }
                    version.setId(rs.getString("id"));
                    version.setTenantId(tenantId.toString());
                    version.setCourseId(courseId.toString());
                    version.setStatus(fromDbVersionStatus(dbStatus));
                    Timestamp cat = rs.getTimestamp("created_at");
                    if (cat != null && version.getPublishedAt() == 0L) {
                        version.setEffectiveFrom(cat.getTime());
                    }
                    return version;
                }
            }
        });
    }

    @Override
    public List<CourseVersion> listVersionsByCourse(UserSecurityContext context, String courseId) {
        requireTenantContext(context);
        UUID courseUuid = parseUuid(courseId, "courseId");
        return context.executeInTransaction(connectionManager, conn -> {
            String sql = "SELECT id, tenant_id, course_id, version_no, effective_from, effective_to, content_outline, status, created_at "
                    + "FROM acd.course_versions WHERE tenant_id = ? AND course_id = ? AND deleted_at IS NULL "
                    + "ORDER BY version_no";
            List<CourseVersion> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, courseUuid);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapVersion(rs));
                    }
                }
            }
            return list;
        });
    }

    @Override
    public int maxVersionNo(UserSecurityContext context, String courseId) {
        requireTenantContext(context);
        UUID courseUuid = parseUuid(courseId, "courseId");
        return context.executeInTransaction(connectionManager, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COALESCE(MAX(version_no), 0) FROM acd.course_versions "
                            + "WHERE tenant_id = ? AND course_id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, courseUuid);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }

    @Override
    public void updateVersion(UserSecurityContext context, CourseVersion version) {
        requireTenantContext(context);
        UUID versionId = parseUuid(version.getId(), "version id");
        String dbStatus = toDbVersionStatus(version.getStatus());
        Date effectiveFrom = toSqlDate(version.getEffectiveFrom());
        Date effectiveTo = version.getEffectiveTo() > 0 ? toSqlDate(version.getEffectiveTo()) : null;
        String contentOutline = buildVersionContentOutline(version);

        context.executeInTransaction(connectionManager, conn -> {
            String sql = "UPDATE acd.course_versions SET "
                    + "effective_from = ?, effective_to = ?, content_outline = ?::jsonb, status = ?, updated_by = ?, updated_at = now() "
                    + "WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setDate(1, effectiveFrom);
                if (effectiveTo != null) {
                    ps.setDate(2, effectiveTo);
                } else {
                    ps.setNull(2, Types.DATE);
                }
                ps.setString(3, contentOutline);
                ps.setString(4, dbStatus);
                ps.setObject(5, context.getUserId());
                ps.setObject(6, context.getTenantId());
                ps.setObject(7, versionId);
                int rows = ps.executeUpdate();
                if (rows == 0) {
                    throw new CourseValidationException("Course version not found or not updatable: " + version.getId());
                }
            }
            return null;
        });
    }

    @Override
    public CoursePrerequisite insertPrerequisite(UserSecurityContext context, CoursePrerequisite prerequisite) {
        requireTenantContext(context);
        UUID tenantId = context.getTenantId();
        UUID courseId = parseUuid(prerequisite.getCourseId(), "courseId");
        UUID prereqCourseId = parseUuid(prerequisite.getPrerequisiteCourseId(), "prerequisiteCourseId");
        UUID rowId = resolveOrRandomUuid(prerequisite.getId());
        String relation = toDbRelation(prerequisite.getRelationshipType());
        String minGrade = prerequisite.getMinimumGrade();

        return context.executeInTransaction(connectionManager, conn -> {
            String sql = "INSERT INTO acd.course_prerequisites "
                    + "(id, tenant_id, course_id, prerequisite_course_id, relation, min_grade, created_by, created_at, updated_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, now(), now()) "
                    + "RETURNING id, created_at";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, rowId);
                ps.setObject(2, tenantId);
                ps.setObject(3, courseId);
                ps.setObject(4, prereqCourseId);
                ps.setString(5, relation);
                ps.setString(6, minGrade);
                ps.setObject(7, context.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalStateException("Failed to insert course prerequisite");
                    }
                    prerequisite.setId(rs.getString("id"));
                    prerequisite.setTenantId(tenantId.toString());
                    prerequisite.setCourseId(courseId.toString());
                    prerequisite.setPrerequisiteCourseId(prereqCourseId.toString());
                    prerequisite.setStatus("ACTIVE");
                    Timestamp cat = rs.getTimestamp("created_at");
                    if (cat != null) {
                        prerequisite.setCreatedAt(cat.getTime());
                    }
                    return prerequisite;
                }
            }
        });
    }

    @Override
    public List<CoursePrerequisite> listPrerequisitesByCourse(UserSecurityContext context, String courseId) {
        requireTenantContext(context);
        UUID courseUuid = parseUuid(courseId, "courseId");
        return context.executeInTransaction(connectionManager, conn -> {
            String sql = "SELECT id, tenant_id, course_id, prerequisite_course_id, relation, min_grade, created_at, created_by "
                    + "FROM acd.course_prerequisites WHERE tenant_id = ? AND course_id = ? AND deleted_at IS NULL";
            List<CoursePrerequisite> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, courseUuid);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapPrerequisite(rs));
                    }
                }
            }
            return list;
        });
    }

    @Override
    public List<CoursePrerequisite> listActivePrerequisites(UserSecurityContext context) {
        requireTenantContext(context);
        return context.executeInTransaction(connectionManager, conn -> {
            String sql = "SELECT id, tenant_id, course_id, prerequisite_course_id, relation, min_grade, created_at, created_by "
                    + "FROM acd.course_prerequisites WHERE tenant_id = ? AND deleted_at IS NULL";
            List<CoursePrerequisite> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapPrerequisite(rs));
                    }
                }
            }
            return list;
        });
    }

    @Override
    public void softDeletePrerequisite(UserSecurityContext context, String prerequisiteRowId) {
        requireTenantContext(context);
        UUID rowId = parseUuid(prerequisiteRowId, "prerequisite row id");
        context.executeInTransaction(connectionManager, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.course_prerequisites SET deleted_at = now(), updated_by = ?, updated_at = now() "
                            + "WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, context.getUserId());
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, rowId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public Optional<CoursePrerequisite> findPrerequisiteById(UserSecurityContext context, String prerequisiteRowId) {
        requireTenantContext(context);
        UUID rowId = parseUuid(prerequisiteRowId, "prerequisite row id");
        return context.executeInTransaction(connectionManager, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, tenant_id, course_id, prerequisite_course_id, relation, min_grade, created_at, created_by "
                            + "FROM acd.course_prerequisites WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, rowId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(mapPrerequisite(rs));
                    }
                }
            }
            return Optional.empty();
        });
    }

    private static void requireTenantContext(UserSecurityContext context) {
        if (context == null || context.getTenantId() == null) {
            throw CourseSecurityException.unauthorized("Missing required security context: tenantId");
        }
    }

    private static UUID parseUuid(String value, String label) {
        try {
            return UUID.fromString(value.trim());
        } catch (Exception e) {
            throw new CourseValidationException("Invalid " + label + ": must be UUID");
        }
    }

    private static UUID resolveOrRandomUuid(String value) {
        if (value == null || value.trim().isEmpty()) {
            return UUID.randomUUID();
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            return UUID.randomUUID();
        }
    }

    private static Date toSqlDate(long epochMs) {
        long ms = epochMs > 0 ? epochMs : System.currentTimeMillis();
        return new Date(ms);
    }

    private static String toDbVersionStatus(String status) {
        if (status == null) {
            return "DRAFT";
        }
        if ("EFFECTIVE".equalsIgnoreCase(status)) {
            return "ACTIVE";
        }
        if ("SUPERSEDED".equalsIgnoreCase(status)) {
            return "SUPERSEDED";
        }
        if ("APPROVED".equalsIgnoreCase(status)) {
            return "APPROVED";
        }
        return "DRAFT";
    }

    private static String fromDbVersionStatus(String dbStatus) {
        if ("ACTIVE".equalsIgnoreCase(dbStatus)) {
            return "EFFECTIVE";
        }
        return dbStatus != null ? dbStatus.toUpperCase() : "DRAFT";
    }

    private static String toDbRelation(String relationshipType) {
        if (relationshipType != null && "RECOMMENDED".equalsIgnoreCase(relationshipType)) {
            return "COREQUISITE";
        }
        return "PREREQUISITE";
    }

    private static String fromDbRelation(String relation) {
        if ("COREQUISITE".equalsIgnoreCase(relation)) {
            return "RECOMMENDED";
        }
        return "MANDATORY";
    }

    private static String buildVersionContentOutline(CourseVersion version) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"changeSummary\":\"").append(jsonEscape(nullToEmpty(version.getChangeSummary()))).append("\"");
        sb.append(",\"checksum\":\"").append(jsonEscape(nullToEmpty(version.getChecksum()))).append("\"");
        if (version.getSnapshotJson() != null && !version.getSnapshotJson().trim().isEmpty()) {
            String snap = version.getSnapshotJson().trim();
            if (snap.startsWith("{")) {
                sb.append(",\"snapshot\":").append(snap);
            } else {
                sb.append(",\"snapshot\":\"").append(jsonEscape(snap)).append("\"");
            }
        }
        if (version.getApprovedBy() != null) {
            sb.append(",\"approvedBy\":\"").append(jsonEscape(version.getApprovedBy())).append("\"");
            sb.append(",\"approvedAt\":").append(version.getApprovedAt());
        }
        if (version.getPublishedBy() != null) {
            sb.append(",\"publishedBy\":\"").append(jsonEscape(version.getPublishedBy())).append("\"");
            sb.append(",\"publishedAt\":").append(version.getPublishedAt());
        }
        return sb.append("}").toString();
    }

    private static CourseVersion mapVersion(ResultSet rs) throws SQLException {
        CourseVersion v = new CourseVersion();
        v.setId(rs.getString("id"));
        v.setTenantId(rs.getString("tenant_id"));
        v.setCourseId(rs.getString("course_id"));
        v.setVersionNo(rs.getInt("version_no"));
        v.setStatus(fromDbVersionStatus(rs.getString("status")));
        Date ef = rs.getDate("effective_from");
        if (ef != null) {
            v.setEffectiveFrom(ef.getTime());
        }
        Date et = rs.getDate("effective_to");
        if (et != null) {
            v.setEffectiveTo(et.getTime());
        }
        String outline = rs.getString("content_outline");
        applyContentOutline(v, outline);
        Timestamp cat = rs.getTimestamp("created_at");
        if (cat != null && v.getPublishedAt() == 0L) {
            v.setPublishedAt(cat.getTime());
        }
        return v;
    }

    private static void applyContentOutline(CourseVersion v, String outlineJson) {
        if (outlineJson == null || outlineJson.trim().isEmpty()) {
            return;
        }
        v.setSnapshotJson(outlineJson);
        String summary = extractJsonString(outlineJson, "changeSummary");
        if (summary != null) {
            v.setChangeSummary(summary);
        }
        String checksum = extractJsonString(outlineJson, "checksum");
        if (checksum != null) {
            v.setChecksum(checksum);
        }
        String approvedBy = extractJsonString(outlineJson, "approvedBy");
        if (approvedBy != null) {
            v.setApprovedBy(approvedBy);
        }
        String publishedBy = extractJsonString(outlineJson, "publishedBy");
        if (publishedBy != null) {
            v.setPublishedBy(publishedBy);
        }
        long publishedAt = extractJsonLong(outlineJson, "publishedAt");
        if (publishedAt > 0) {
            v.setPublishedAt(publishedAt);
        }
        int snapshotIdx = outlineJson.indexOf("\"snapshot\":");
        if (snapshotIdx >= 0) {
            int start = snapshotIdx + "\"snapshot\":".length();
            while (start < outlineJson.length() && Character.isWhitespace(outlineJson.charAt(start))) {
                start++;
            }
            if (start < outlineJson.length()) {
                char c = outlineJson.charAt(start);
                if (c == '{') {
                    int depth = 0;
                    int end = start;
                    for (; end < outlineJson.length(); end++) {
                        char ch = outlineJson.charAt(end);
                        if (ch == '{') depth++;
                        else if (ch == '}') {
                            depth--;
                            if (depth == 0) {
                                end++;
                                break;
                            }
                        }
                    }
                    v.setSnapshotJson(outlineJson.substring(start, end));
                } else if (c == '"') {
                    v.setSnapshotJson(extractJsonString(outlineJson, "snapshot"));
                }
            }
        }
    }

    private static CoursePrerequisite mapPrerequisite(ResultSet rs) throws SQLException {
        CoursePrerequisite p = new CoursePrerequisite();
        p.setId(rs.getString("id"));
        p.setTenantId(rs.getString("tenant_id"));
        p.setCourseId(rs.getString("course_id"));
        p.setPrerequisiteCourseId(rs.getString("prerequisite_course_id"));
        p.setRelationshipType(fromDbRelation(rs.getString("relation")));
        p.setMinimumGrade(rs.getString("min_grade"));
        p.setStatus("ACTIVE");
        Timestamp cat = rs.getTimestamp("created_at");
        if (cat != null) {
            p.setCreatedAt(cat.getTime());
        }
        Object createdBy = rs.getObject("created_by");
        if (createdBy != null) {
            p.setCreatedBy(createdBy.toString());
        }
        return p;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String jsonEscape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }

    private static String extractJsonString(String json, String key) {
        String needle = "\"" + key + "\":";
        int idx = json.indexOf(needle);
        if (idx < 0) {
            return null;
        }
        int start = idx + needle.length();
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        if (start >= json.length() || json.charAt(start) != '"') {
            return null;
        }
        start++; // skip opening quote
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) {
                char next = json.charAt(i + 1);
                if (next == '"' || next == '\\') {
                    sb.append(next);
                    i++;
                    continue;
                }
            }
            if (c == '"') {
                return sb.toString();
            }
            sb.append(c);
        }
        return null;
    }

    private static long extractJsonLong(String json, String key) {
        String needle = "\"" + key + "\":";
        int idx = json.indexOf(needle);
        if (idx < 0) {
            return 0L;
        }
        int start = idx + needle.length();
        int end = start;
        while (end < json.length() && (Character.isDigit(json.charAt(end)) || json.charAt(end) == '-')) {
            end++;
        }
        if (end == start) {
            return 0L;
        }
        try {
            return Long.parseLong(json.substring(start, end));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    // -------------------------------------------------------------------------
    // acd.courses.metadata — attendance / evaluation policies & documents
    // -------------------------------------------------------------------------

    @Override
    public CourseAttendancePolicy saveAttendancePolicy(UserSecurityContext context, CourseAttendancePolicy policy) {
        requireTenantContext(context);
        if (policy == null || policy.getCourseId() == null) {
            throw new CourseValidationException("Attendance policy courseId is required");
        }
        UUID courseId = parseUuid(policy.getCourseId(), "courseId");
        if (policy.getId() == null || policy.getId().trim().isEmpty()) {
            policy.setId("POL_ATT_" + courseId);
        }
        String patch = "{\"attendancePolicy\":"
                + buildAttendancePolicyJson(policy)
                + "}";
        mergeCourseMetadata(context, courseId, patch, "acd03.write");
        return policy;
    }

    @Override
    public Optional<CourseAttendancePolicy> getAttendancePolicy(UserSecurityContext context, String courseId) {
        requireTenantContext(context);
        UUID courseUuid = parseUuid(courseId, "courseId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCourseFamilyPermission(conn, "acd03.view");
            String metadata = loadMetadataJson(conn, context.getTenantId(), courseUuid);
            if (metadata == null) {
                return Optional.empty();
            }
            int idx = metadata.indexOf("\"attendancePolicy\"");
            if (idx < 0) {
                return Optional.empty();
            }
            String objectJson = extractJsonObject(metadata, "attendancePolicy");
            if (objectJson == null) {
                return Optional.empty();
            }
            CourseAttendancePolicy p = new CourseAttendancePolicy();
            p.setCourseId(courseUuid.toString());
            p.setId(extractJsonString(objectJson, "id"));
            Double min = extractJsonDouble(objectJson, "minAttendancePercent");
            if (min != null) {
                p.setMinAttendancePercent(min);
            }
            Boolean cond = extractJsonBoolean(objectJson, "condonationAllowed");
            if (cond != null) {
                p.setCondonationAllowed(cond);
            }
            Double condMax = extractJsonDouble(objectJson, "condonationMaxPercent");
            if (condMax != null) {
                p.setCondonationMaxPercent(condMax);
            }
            return Optional.of(p);
        });
    }

    @Override
    public CourseEvaluationPolicy saveEvaluationPolicy(UserSecurityContext context, CourseEvaluationPolicy policy) {
        requireTenantContext(context);
        if (policy == null || policy.getCourseId() == null) {
            throw new CourseValidationException("Evaluation policy courseId is required");
        }
        UUID courseId = parseUuid(policy.getCourseId(), "courseId");
        if (policy.getId() == null || policy.getId().trim().isEmpty()) {
            policy.setId("POL_EVAL_" + courseId);
        }
        String patch = "{\"evaluationPolicy\":"
                + buildEvaluationPolicyJson(policy)
                + "}";
        mergeCourseMetadata(context, courseId, patch, "acd03.write");
        return policy;
    }

    @Override
    public Optional<CourseEvaluationPolicy> getEvaluationPolicy(UserSecurityContext context, String courseId) {
        requireTenantContext(context);
        UUID courseUuid = parseUuid(courseId, "courseId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCourseFamilyPermission(conn, "acd03.view");
            String metadata = loadMetadataJson(conn, context.getTenantId(), courseUuid);
            if (metadata == null) {
                return Optional.empty();
            }
            String objectJson = extractJsonObject(metadata, "evaluationPolicy");
            if (objectJson == null) {
                return Optional.empty();
            }
            CourseEvaluationPolicy p = new CourseEvaluationPolicy();
            p.setCourseId(courseUuid.toString());
            p.setId(extractJsonString(objectJson, "id"));
            Double internal = extractJsonDouble(objectJson, "internalWeightage");
            if (internal != null) {
                p.setInternalWeightage(internal);
            }
            Double external = extractJsonDouble(objectJson, "externalWeightage");
            if (external != null) {
                p.setExternalWeightage(external);
            }
            Double pass = extractJsonDouble(objectJson, "passMarkPercent");
            if (pass != null) {
                p.setPassMarkPercent(pass);
            }
            Double credits = extractJsonDouble(objectJson, "totalCredits");
            if (credits != null) {
                p.setTotalCredits(credits);
            }
            return Optional.of(p);
        });
    }

    @Override
    public CourseDocument addCourseDocument(UserSecurityContext context, CourseDocument document) {
        requireTenantContext(context);
        if (document == null || document.getCourseId() == null) {
            throw new CourseValidationException("Document courseId is required");
        }
        UUID courseId = parseUuid(document.getCourseId(), "courseId");
        if (document.getId() == null || document.getId().trim().isEmpty()) {
            document.setId(UUID.randomUUID().toString());
        }
        if (document.getUploadedAt() == 0L) {
            document.setUploadedAt(System.currentTimeMillis());
        }

        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCourseFamilyPermission(conn, "acd03.write");
            String metadata = loadMetadataJson(conn, context.getTenantId(), courseId);
            List<CourseDocument> existing = parseDocumentsArray(metadata, courseId.toString());
            int maxVer = 0;
            for (CourseDocument d : existing) {
                if (d.getDocType() != null && document.getDocType() != null
                        && d.getDocType().equalsIgnoreCase(document.getDocType())) {
                    d.setCurrent(false);
                    if (d.getVersion() > maxVer) {
                        maxVer = d.getVersion();
                    }
                }
            }
            document.setVersion(maxVer + 1);
            document.setCurrent(true);
            existing.add(document);
            String patch = "{\"documents\":" + buildDocumentsArrayJson(existing) + "}";
            applyMetadataMerge(conn, context, courseId, patch);
            return document;
        });
    }

    @Override
    public List<CourseDocument> listCourseDocuments(UserSecurityContext context, String courseId) {
        requireTenantContext(context);
        UUID courseUuid = parseUuid(courseId, "courseId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCourseFamilyPermission(conn, "acd03.view");
            String metadata = loadMetadataJson(conn, context.getTenantId(), courseUuid);
            return parseDocumentsArray(metadata, courseUuid.toString());
        });
    }

    @Override
    public void softRemoveCourseDocument(UserSecurityContext context, String courseId, String documentId) {
        requireTenantContext(context);
        UUID courseUuid = parseUuid(courseId, "courseId");
        context.executeInTransaction(connectionManager, conn -> {
            context.requireCourseFamilyPermission(conn, "acd03.write");
            String metadata = loadMetadataJson(conn, context.getTenantId(), courseUuid);
            List<CourseDocument> existing = parseDocumentsArray(metadata, courseUuid.toString());
            List<CourseDocument> kept = new ArrayList<>();
            for (CourseDocument d : existing) {
                if (d.getId() != null && d.getId().equals(documentId)) {
                    continue;
                }
                kept.add(d);
            }
            String patch = "{\"documents\":" + buildDocumentsArrayJson(kept) + "}";
            applyMetadataMerge(conn, context, courseUuid, patch);
            return null;
        });
    }

    // -------------------------------------------------------------------------
    // acd.course_offerings (acd07.* authorization)
    // -------------------------------------------------------------------------

    @Override
    public CourseBatchOffering insertOffering(UserSecurityContext context, UUID collegeId, CourseBatchOffering offering) {
        requireTenantContext(context);
        if (collegeId == null) {
            throw new CourseValidationException("collegeId is required for course offerings in PostgreSQL mode");
        }
        if (offering == null || offering.getCourseId() == null) {
            throw new CourseValidationException("Offering courseId is required");
        }
        UUID courseId = parseUuid(offering.getCourseId(), "courseId");
        UUID termId = parseUuid(offering.getTerm(), "term");
        UUID offeringId = resolveOrRandomUuid(offering.getId());
        String dbStatus = toDbOfferingStatus(offering.getStatus());

        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, "acd07.write");
            String sql = "INSERT INTO acd.course_offerings "
                    + "(id, tenant_id, college_id, course_id, term_id, capacity, status, created_by, created_at, updated_at) "
                    + "VALUES (?, ?, ?, ?, ?, NULL, ?, ?, now(), now()) "
                    + "RETURNING id, status";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, offeringId);
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, collegeId);
                ps.setObject(4, courseId);
                ps.setObject(5, termId);
                ps.setString(6, dbStatus);
                ps.setObject(7, context.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalStateException("Failed to insert course offering");
                    }
                    offering.setId(rs.getString("id"));
                    offering.setCourseId(courseId.toString());
                    offering.setTerm(termId.toString());
                    offering.setStatus(fromDbOfferingStatus(rs.getString("status")));
                    return offering;
                }
            }
        });
    }

    @Override
    public Optional<CourseBatchOffering> findOfferingById(UserSecurityContext context, String offeringId) {
        requireTenantContext(context);
        UUID rowId = parseUuid(offeringId, "offeringId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, "acd07.view");
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, course_id, term_id, status FROM acd.course_offerings "
                            + "WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, rowId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(mapOffering(rs));
                    }
                }
            }
            return Optional.empty();
        });
    }

    @Override
    public List<CourseBatchOffering> listOfferingsByCourse(UserSecurityContext context, String courseId) {
        requireTenantContext(context);
        UUID courseUuid = parseUuid(courseId, "courseId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, "acd07.view");
            List<CourseBatchOffering> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, course_id, term_id, status FROM acd.course_offerings "
                            + "WHERE tenant_id = ? AND course_id = ? AND deleted_at IS NULL ORDER BY created_at")) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, courseUuid);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapOffering(rs));
                    }
                }
            }
            return list;
        });
    }

    @Override
    public CourseBatchOffering updateOfferingStatus(UserSecurityContext context, String offeringId,
                                                    String domainTargetStatus) {
        requireTenantContext(context);
        UUID rowId = parseUuid(offeringId, "offeringId");
        String targetDomain = domainTargetStatus != null ? domainTargetStatus.trim().toUpperCase(Locale.ROOT) : "";
        String dbTarget = toDbOfferingStatus(targetDomain);

        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, "acd07.write");
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.course_offerings SET status = ?, updated_by = ?, updated_at = now() "
                            + "WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
                ps.setString(1, dbTarget);
                ps.setObject(2, context.getUserId());
                ps.setObject(3, context.getTenantId());
                ps.setObject(4, rowId);
                int rows = ps.executeUpdate();
                if (rows == 0) {
                    throw new CourseValidationException("Course offering not found or not updatable: " + offeringId);
                }
            }
            Optional<CourseBatchOffering> updated = findOfferingInConnection(conn, context.getTenantId(), rowId);
            return updated.orElseThrow(() -> new CourseValidationException("Course offering update failed: " + offeringId));
        });
    }

    @Override
    public int countActiveOrUpcomingOfferingsByCourse(UserSecurityContext context, String courseId) {
        requireTenantContext(context);
        UUID courseUuid = parseUuid(courseId, "courseId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requirePermission(conn, "acd07.view");
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM acd.course_offerings "
                            + "WHERE tenant_id = ? AND course_id = ? AND deleted_at IS NULL "
                            + "AND status IN ('PLANNED', 'OPEN', 'RUNNING')")) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, courseUuid);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }

    @Override
    public Optional<UUID> resolveUserCollegeId(UserSecurityContext context) {
        requireTenantContext(context);
        return context.executeInTransaction(connectionManager, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT college_id FROM iam.user_profiles "
                            + "WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL LIMIT 1")) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, context.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        Object college = rs.getObject("college_id");
                        if (college instanceof UUID) {
                            return Optional.of((UUID) college);
                        }
                    }
                }
            }
            return Optional.empty();
        });
    }

    private void mergeCourseMetadata(UserSecurityContext context, UUID courseId, String metadataPatchJson,
                                     String writePermission) {
        context.executeInTransaction(connectionManager, conn -> {
            context.requireCourseFamilyPermission(conn, writePermission);
            applyMetadataMerge(conn, context, courseId, metadataPatchJson);
            return null;
        });
    }

    private static void applyMetadataMerge(Connection conn, UserSecurityContext context, UUID courseId,
                                           String metadataPatchJson) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE acd.courses SET metadata = COALESCE(metadata, '{}'::jsonb) || ?::jsonb, "
                        + "updated_at = now(), row_version = row_version + 1 "
                        + "WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
            ps.setString(1, metadataPatchJson);
            ps.setObject(2, context.getTenantId());
            ps.setObject(3, courseId);
            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new CourseValidationException("Course not found for metadata update: " + courseId);
            }
        }
    }

    private static String loadMetadataJson(Connection conn, UUID tenantId, UUID courseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT metadata::text FROM acd.courses WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, courseId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString(1);
                }
            }
        }
        return null;
    }

    private Optional<CourseBatchOffering> findOfferingInConnection(Connection conn, UUID tenantId, UUID offeringId)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, course_id, term_id, status FROM acd.course_offerings "
                        + "WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, offeringId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapOffering(rs));
                }
            }
        }
        return Optional.empty();
    }

    private static CourseBatchOffering mapOffering(ResultSet rs) throws SQLException {
        CourseBatchOffering o = new CourseBatchOffering();
        o.setId(rs.getString("id"));
        o.setCourseId(rs.getString("course_id"));
        UUID term = (UUID) rs.getObject("term_id");
        o.setTerm(term != null ? term.toString() : null);
        o.setStatus(fromDbOfferingStatus(rs.getString("status")));
        return o;
    }

    static String toDbOfferingStatus(String domainStatus) {
        if (domainStatus == null || domainStatus.trim().isEmpty()) {
            return "PLANNED";
        }
        switch (domainStatus.trim().toUpperCase(Locale.ROOT)) {
            case "ACTIVE":
                return "OPEN";
            case "UPCOMING":
                return "PLANNED";
            case "COMPLETED":
            case "CLOSED":
                return "COMPLETED";
            case "CANCELLED":
                return "CANCELLED";
            case "RUNNING":
                return "RUNNING";
            case "PLANNED":
            case "OPEN":
                return domainStatus.trim().toUpperCase(Locale.ROOT);
            default:
                return "PLANNED";
        }
    }

    static String fromDbOfferingStatus(String dbStatus) {
        if (dbStatus == null) {
            return "UPCOMING";
        }
        switch (dbStatus.toUpperCase(Locale.ROOT)) {
            case "OPEN":
            case "RUNNING":
                return "ACTIVE";
            case "PLANNED":
                return "UPCOMING";
            case "COMPLETED":
                return "COMPLETED";
            case "CANCELLED":
                return "CANCELLED";
            default:
                return dbStatus.toUpperCase(Locale.ROOT);
        }
    }

    private static String buildAttendancePolicyJson(CourseAttendancePolicy policy) {
        return "{"
                + "\"id\":\"" + jsonEscape(nullToEmpty(policy.getId())) + "\","
                + "\"courseId\":\"" + jsonEscape(nullToEmpty(policy.getCourseId())) + "\","
                + "\"minAttendancePercent\":" + policy.getMinAttendancePercent() + ","
                + "\"condonationAllowed\":" + policy.isCondonationAllowed() + ","
                + "\"condonationMaxPercent\":" + policy.getCondonationMaxPercent()
                + "}";
    }

    private static String buildEvaluationPolicyJson(CourseEvaluationPolicy policy) {
        return "{"
                + "\"id\":\"" + jsonEscape(nullToEmpty(policy.getId())) + "\","
                + "\"courseId\":\"" + jsonEscape(nullToEmpty(policy.getCourseId())) + "\","
                + "\"internalWeightage\":" + policy.getInternalWeightage() + ","
                + "\"externalWeightage\":" + policy.getExternalWeightage() + ","
                + "\"passMarkPercent\":" + policy.getPassMarkPercent() + ","
                + "\"totalCredits\":" + policy.getTotalCredits()
                + "}";
    }

    private static String buildDocumentsArrayJson(List<CourseDocument> documents) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < documents.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            CourseDocument d = documents.get(i);
            sb.append("{")
                    .append("\"id\":\"").append(jsonEscape(nullToEmpty(d.getId()))).append("\",")
                    .append("\"courseId\":\"").append(jsonEscape(nullToEmpty(d.getCourseId()))).append("\",")
                    .append("\"docType\":\"").append(jsonEscape(nullToEmpty(d.getDocType()))).append("\",")
                    .append("\"title\":\"").append(jsonEscape(nullToEmpty(d.getTitle()))).append("\",")
                    .append("\"fileUrl\":\"").append(jsonEscape(nullToEmpty(d.getFileUrl()))).append("\",")
                    .append("\"version\":").append(d.getVersion()).append(",")
                    .append("\"classification\":\"").append(jsonEscape(nullToEmpty(d.getClassification()))).append("\",")
                    .append("\"current\":").append(d.isCurrent()).append(",")
                    .append("\"uploadedAt\":").append(d.getUploadedAt())
                    .append("}");
        }
        sb.append("]");
        return sb.toString();
    }

    private static List<CourseDocument> parseDocumentsArray(String metadata, String courseId) {
        List<CourseDocument> list = new ArrayList<>();
        if (metadata == null || metadata.trim().isEmpty()) {
            return list;
        }
        int idx = metadata.indexOf("\"documents\"");
        if (idx < 0) {
            return list;
        }
        int open = metadata.indexOf('[', idx);
        int close = metadata.indexOf(']', open);
        if (open < 0 || close <= open) {
            return list;
        }
        String arrayBody = metadata.substring(open + 1, close);
        if (arrayBody.trim().isEmpty()) {
            return list;
        }
        int depth = 0;
        int start = -1;
        for (int i = open; i <= close; i++) {
            char c = metadata.charAt(i);
            if (c == '{') {
                if (depth == 0) {
                    start = i;
                }
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0 && start >= 0) {
                    String obj = metadata.substring(start, i + 1);
                    CourseDocument d = new CourseDocument();
                    d.setCourseId(courseId);
                    d.setId(extractJsonString(obj, "id"));
                    d.setDocType(extractJsonString(obj, "docType"));
                    d.setTitle(extractJsonString(obj, "title"));
                    d.setFileUrl(extractJsonString(obj, "fileUrl"));
                    d.setClassification(extractJsonString(obj, "classification"));
                    Double ver = extractJsonDouble(obj, "version");
                    if (ver != null) {
                        d.setVersion(ver.intValue());
                    }
                    Boolean current = extractJsonBoolean(obj, "current");
                    if (current != null) {
                        d.setCurrent(current);
                    }
                    long uploadedAt = extractJsonLong(obj, "uploadedAt");
                    if (uploadedAt > 0) {
                        d.setUploadedAt(uploadedAt);
                    }
                    if (d.getId() != null) {
                        list.add(d);
                    }
                    start = -1;
                }
            }
        }
        return list;
    }

    private static String extractJsonObject(String json, String key) {
        String needle = "\"" + key + "\":";
        int idx = json.indexOf(needle);
        if (idx < 0) {
            return null;
        }
        int start = idx + needle.length();
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        if (start >= json.length() || json.charAt(start) != '{') {
            return null;
        }
        int depth = 0;
        for (int i = start; i < json.length(); i++) {
            char ch = json.charAt(i);
            if (ch == '{') {
                depth++;
            } else if (ch == '}') {
                depth--;
                if (depth == 0) {
                    return json.substring(start, i + 1);
                }
            }
        }
        return null;
    }

    private static Double extractJsonDouble(String json, String key) {
        String needle = "\"" + key + "\":";
        int idx = json.indexOf(needle);
        if (idx < 0) {
            return null;
        }
        int start = idx + needle.length();
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        int end = start;
        while (end < json.length()) {
            char c = json.charAt(end);
            if ((c >= '0' && c <= '9') || c == '.' || c == '-') {
                end++;
            } else {
                break;
            }
        }
        if (end == start) {
            return null;
        }
        try {
            return Double.parseDouble(json.substring(start, end));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Boolean extractJsonBoolean(String json, String key) {
        String needle = "\"" + key + "\":";
        int idx = json.indexOf(needle);
        if (idx < 0) {
            return null;
        }
        int start = idx + needle.length();
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        if (json.regionMatches(start, "true", 0, 4)) {
            return true;
        }
        if (json.regionMatches(start, "false", 0, 5)) {
            return false;
        }
        return null;
    }
}