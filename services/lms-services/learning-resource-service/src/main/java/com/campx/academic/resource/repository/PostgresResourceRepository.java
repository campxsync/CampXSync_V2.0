package com.campx.academic.resource.repository;

import com.campx.academic.resource.config.DatabaseConnectionManager;
import com.campx.academic.resource.exception.ResourceNotFoundException;
import com.campx.academic.resource.exception.ResourceSecurityException;
import com.campx.academic.resource.exception.ResourceValidationException;
import com.campx.academic.resource.model.ResourceModels.CreateResourceRequest;
import com.campx.academic.resource.model.ResourceModels.LearningResource;
import com.campx.academic.resource.model.ResourceModels.ResourceStatus;
import com.campx.academic.resource.model.ResourceModels.ResourceType;
import com.campx.academic.resource.security.UserSecurityContext;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * PostgreSQL persistence for {@code lms.resources} (DEV).
 * Domain statuses and resource types map to DB CHECK constraints only.
 */
public class PostgresResourceRepository implements ResourceRepository {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(PostgresResourceRepository.class);
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private final DatabaseConnectionManager connectionManager;

    public PostgresResourceRepository() {
        this(DatabaseConnectionManager.getInstance());
    }

    public PostgresResourceRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @Override
    public LearningResource create(UserSecurityContext context, CreateResourceRequest req) {
        if (context == null || context.getTenantId() == null) {
            throw ResourceSecurityException.unauthorized("Missing required security context: tenantId");
        }
        if (req == null) {
            throw new ResourceValidationException("Resource payload cannot be null");
        }
        if (req.title == null || req.title.trim().isEmpty()) {
            throw new ResourceValidationException("title is required");
        }

        UUID documentId = resolveDocumentId(req);
        String externalUrl = resolveExternalUrl(req);
        if (documentId == null && (externalUrl == null || externalUrl.trim().isEmpty())) {
            throw new ResourceValidationException(
                    "Either document_id or external_url is required (documentId UUID or externalUrl / http storage ref)");
        }

        final String title = req.title.trim();
        final String dbResourceType = toDbResourceType(req.resourceType);
        final UUID resourceId = UUID.randomUUID();
        final UUID collegeId = parseOptionalUuid(req.campusId != null ? req.campusId : req.institutionId);
        final String metadataJson = buildMetadataJson(req);

        return context.executeInTransaction(connectionManager, conn -> {
            context.requireLms07Permission(conn, "lms07.write");

            String sql = "INSERT INTO lms.resources "
                    + "(id, tenant_id, college_id, title, description, resource_type, document_id, external_url, "
                    + "status, metadata, created_at, updated_at, created_by, updated_by, row_version) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?::jsonb, now(), now(), ?, ?, 1) "
                    + "RETURNING id, tenant_id, college_id, owner_employee_id, title, description, resource_type, "
                    + "document_id, external_url, status, metadata, created_at, updated_at, created_by, updated_by, row_version";

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, resourceId);
                ps.setObject(2, context.getTenantId());
                if (collegeId != null) ps.setObject(3, collegeId); else ps.setNull(3, Types.OTHER);
                ps.setString(4, title);
                ps.setString(5, req.description);
                ps.setString(6, dbResourceType);
                if (documentId != null) ps.setObject(7, documentId); else ps.setNull(7, Types.OTHER);
                if (externalUrl != null && !externalUrl.trim().isEmpty()) {
                    ps.setString(8, externalUrl.trim());
                } else {
                    ps.setNull(8, Types.VARCHAR);
                }
                ps.setString(9, metadataJson);
                ps.setObject(10, context.getUserId());
                ps.setObject(11, context.getUserId());

                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new RuntimeException("Resource insert returned no row");
                    logger.info("Created lms.resources row {}", resourceId);
                    return mapResource(rs);
                }
            }
        });
    }

    @Override
    public Optional<LearningResource> findById(UserSecurityContext context, String resourceId) {
        UUID id = parseUuid(resourceId, "resourceId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireLms07Permission(conn, "lms07.view");
            String sql = "SELECT id, tenant_id, college_id, owner_employee_id, title, description, resource_type, "
                    + "document_id, external_url, status, metadata, created_at, updated_at, created_by, updated_by, row_version "
                    + "FROM lms.resources WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, id);
                ps.setObject(2, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Optional.empty();
                    return Optional.of(mapResource(rs));
                }
            }
        });
    }

    @Override
    public List<LearningResource> listByTenant(UserSecurityContext context, String statusFilter, int limit) {
        int capped = limit <= 0 ? 50 : Math.min(limit, 200);
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireLms07Permission(conn, "lms07.view");
            StringBuilder sql = new StringBuilder(
                    "SELECT id, tenant_id, college_id, owner_employee_id, title, description, resource_type, "
                            + "document_id, external_url, status, metadata, created_at, updated_at, created_by, updated_by, row_version "
                            + "FROM lms.resources WHERE tenant_id = ? AND deleted_at IS NULL ");
            if (statusFilter != null && !statusFilter.trim().isEmpty()) {
                sql.append("AND status = ? ");
            }
            sql.append("ORDER BY updated_at DESC LIMIT ?");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                int idx = 1;
                ps.setObject(idx++, context.getTenantId());
                if (statusFilter != null && !statusFilter.trim().isEmpty()) {
                    ps.setString(idx++, toDbStatus(statusFilter.trim()));
                }
                ps.setInt(idx, capped);
                try (ResultSet rs = ps.executeQuery()) {
                    List<LearningResource> list = new ArrayList<>();
                    while (rs.next()) list.add(mapResource(rs));
                    return list;
                }
            }
        });
    }

    @Override
    public LearningResource updateStatus(UserSecurityContext context, String resourceId, String newStatus) {
        UUID id = parseUuid(resourceId, "resourceId");
        final String dbStatus = toDbStatus(newStatus);
        final String permission = "DRAFT".equals(dbStatus) ? "lms07.write" : "lms07.manage";

        return context.executeInTransaction(connectionManager, conn -> {
            context.requireLms07Permission(conn, permission);
            String sql = "UPDATE lms.resources SET status = ?, updated_at = now(), updated_by = ?, "
                    + "row_version = row_version + 1 "
                    + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL "
                    + "RETURNING id, tenant_id, college_id, owner_employee_id, title, description, resource_type, "
                    + "document_id, external_url, status, metadata, created_at, updated_at, created_by, updated_by, row_version";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, dbStatus);
                ps.setObject(2, context.getUserId());
                ps.setObject(3, id);
                ps.setObject(4, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new ResourceNotFoundException("Learning resource not found: " + resourceId);
                    return mapResource(rs);
                }
            }
        });
    }

    @Override
    public LearningResource softArchive(UserSecurityContext context, String resourceId) {
        UUID id = parseUuid(resourceId, "resourceId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireLms07Permission(conn, "lms07.manage");
            String sql = "UPDATE lms.resources SET status = 'ARCHIVED', updated_at = now(), updated_by = ?, "
                    + "row_version = row_version + 1 "
                    + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL "
                    + "RETURNING id, tenant_id, college_id, owner_employee_id, title, description, resource_type, "
                    + "document_id, external_url, status, metadata, created_at, updated_at, created_by, updated_by, row_version";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, context.getUserId());
                ps.setObject(2, id);
                ps.setObject(3, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new ResourceNotFoundException("Learning resource not found: " + resourceId);
                    return mapResource(rs);
                }
            }
        });
    }

    static String toDbStatus(String status) {
        if (status == null) return "DRAFT";
        String s = status.trim().toUpperCase(Locale.ROOT);
        if ("PUBLISHED".equals(s)) return "PUBLISHED";
        if ("ARCHIVED".equals(s) || "RETIRED".equals(s) || "CANCELLED".equals(s) || "REJECTED".equals(s)) {
            return "ARCHIVED";
        }
        return "DRAFT";
    }

    static ResourceStatus fromDbStatus(String db) {
        if (db == null) return ResourceStatus.DRAFT;
        String s = db.trim().toUpperCase(Locale.ROOT);
        if ("PUBLISHED".equals(s)) return ResourceStatus.PUBLISHED;
        if ("ARCHIVED".equals(s)) return ResourceStatus.ARCHIVED;
        return ResourceStatus.DRAFT;
    }

    static String toDbResourceType(String domainType) {
        if (domainType == null || domainType.trim().isEmpty()) return "FILE";
        String t = domainType.trim().toUpperCase(Locale.ROOT);
        if ("REFERENCE_LINK".equals(t) || "LINK".equals(t)) return "LINK";
        if ("VIDEO".equals(t)) return "VIDEO";
        if ("SYLLABUS".equals(t) || "SLIDES".equals(t)) return "SLIDES";
        if ("QUESTION_BANK".equals(t) || "DATASET".equals(t)) return "DATASET";
        if ("FILE".equals(t) || "BOOK".equals(t) || "PAPER".equals(t) || "EMBED".equals(t)) return t;
        return "FILE";
    }

    static ResourceType fromDbResourceType(String dbType) {
        if (dbType == null) return ResourceType.STUDY_MATERIAL;
        switch (dbType.trim().toUpperCase(Locale.ROOT)) {
            case "LINK":
                return ResourceType.REFERENCE_LINK;
            case "VIDEO":
                return ResourceType.VIDEO;
            case "SLIDES":
                return ResourceType.SYLLABUS;
            case "DATASET":
                return ResourceType.QUESTION_BANK;
            default:
                return ResourceType.STUDY_MATERIAL;
        }
    }

    private static LearningResource mapResource(ResultSet rs) throws SQLException {
        LearningResource r = new LearningResource();
        r.setId(rs.getString("id"));
        r.setTenantId(rs.getString("tenant_id"));
        Object college = rs.getObject("college_id");
        if (college != null) {
            r.setCampusId(college.toString());
            r.setInstitutionId(college.toString());
        }
        Object owner = rs.getObject("owner_employee_id");
        if (owner != null) r.setOwnerId(owner.toString());
        r.setTitle(rs.getString("title"));
        r.setDescription(rs.getString("description"));
        r.setResourceType(fromDbResourceType(rs.getString("resource_type")));
        r.setStatus(fromDbStatus(rs.getString("status")));
        r.setCurrentVersion(rs.getInt("row_version"));
        Object createdBy = rs.getObject("created_by");
        if (createdBy != null) r.setCreatedBy(createdBy.toString());
        Object updatedBy = rs.getObject("updated_by");
        if (updatedBy != null) r.setUpdatedBy(updatedBy.toString());
        Timestamp cat = rs.getTimestamp("created_at");
        if (cat != null) r.setCreatedAt(cat.toInstant().toString());
        Timestamp uat = rs.getTimestamp("updated_at");
        if (uat != null) r.setUpdatedAt(uat.toInstant().toString());

        String metadataRaw = rs.getString("metadata");
        applyMetadata(r, metadataRaw);

        if (r.getResourceCode() == null || r.getResourceCode().trim().isEmpty()) {
            r.setResourceCode("LR-" + r.getId().substring(0, 8).toUpperCase(Locale.ROOT));
        }
        if (ResourceStatus.PUBLISHED == r.getStatus()) {
            r.setPublishedVersion((long) r.getCurrentVersion());
        }
        return r;
    }

    private static void applyMetadata(LearningResource r, String metadataRaw) {
        if (metadataRaw == null || metadataRaw.trim().isEmpty()) return;
        Map<String, String> fields = parseSimpleMetadata(metadataRaw);
        if (fields.containsKey("resourceCode")) r.setResourceCode(fields.get("resourceCode"));
        if (fields.containsKey("subjectId")) r.setSubjectId(fields.get("subjectId"));
        if (fields.containsKey("courseId")) r.setCourseId(fields.get("courseId"));
        if (fields.containsKey("curriculumId")) r.setCurriculumId(fields.get("curriculumId"));
        if (fields.containsKey("departmentId")) r.setDepartmentId(fields.get("departmentId"));
    }

    private static Map<String, String> parseSimpleMetadata(String json) {
        Map<String, String> map = new LinkedHashMap<>();
        Pattern p = Pattern.compile("\"([a-zA-Z_]+)\"\\s*:\\s*\"([^\"]*)\"");
        java.util.regex.Matcher m = p.matcher(json);
        while (m.find()) {
            map.put(m.group(1), m.group(2));
        }
        return map;
    }

    private static String buildMetadataJson(CreateResourceRequest req) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        first = appendMeta(sb, first, "resourceCode", req.resourceCode);
        first = appendMeta(sb, first, "subjectId", req.subjectId);
        first = appendMeta(sb, first, "courseId", req.courseId);
        first = appendMeta(sb, first, "curriculumId", req.curriculumId);
        first = appendMeta(sb, first, "departmentId", req.departmentId);
        sb.append("}");
        return sb.toString();
    }

    private static boolean appendMeta(StringBuilder sb, boolean first, String key, String value) {
        if (value == null || value.trim().isEmpty()) return first;
        if (!first) sb.append(",");
        sb.append("\"").append(key).append("\":\"").append(escapeJson(value.trim())).append("\"");
        return false;
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static UUID resolveDocumentId(CreateResourceRequest req) {
        if (req.storageObjectRef != null && UUID_PATTERN.matcher(req.storageObjectRef.trim()).matches()) {
            return UUID.fromString(req.storageObjectRef.trim());
        }
        return null;
    }

    private static String resolveExternalUrl(CreateResourceRequest req) {
        if (req.storageObjectRef != null) {
            String ref = req.storageObjectRef.trim();
            if (ref.startsWith("http://") || ref.startsWith("https://")) return ref;
        }
        return null;
    }

    private static UUID parseUuid(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new ResourceValidationException(field + " is required");
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            throw new ResourceValidationException(field + " must be a UUID");
        }
    }

    private static UUID parseOptionalUuid(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}