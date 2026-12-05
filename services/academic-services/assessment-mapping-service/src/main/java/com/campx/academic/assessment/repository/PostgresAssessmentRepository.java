package com.campx.academic.assessment.repository;

import com.campx.academic.assessment.config.DatabaseConnectionManager;
import com.campx.academic.assessment.exception.AssessmentNotFoundException;
import com.campx.academic.assessment.exception.AssessmentSecurityException;
import com.campx.academic.assessment.exception.AssessmentValidationException;
import com.campx.academic.assessment.model.AssessmentModels.AssessmentComponent;
import com.campx.academic.assessment.model.AssessmentModels.AssessmentStatus;
import com.campx.academic.assessment.model.AssessmentModels.AssessmentStructure;
import com.campx.academic.assessment.model.AssessmentModels.ComponentType;
import com.campx.academic.assessment.security.UserSecurityContext;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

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
 * PostgreSQL persistence for {@code acd.assessment_structures} and {@code acd.assessment_components}.
 * DEV CHECK allows status DRAFT | ACTIVE | RETIRED only — domain REVIEW/APPROVED/PUBLISHED map to ACTIVE.
 * Rubrics / CO-PO tables are not present on DEV; deferred (no invented columns).
 */
public class PostgresAssessmentRepository implements AssessmentRepository {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(PostgresAssessmentRepository.class);
    private final DatabaseConnectionManager connectionManager;

    public PostgresAssessmentRepository() {
        this(DatabaseConnectionManager.getInstance());
    }

    public PostgresAssessmentRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @Override
    public AssessmentStructure createStructure(UserSecurityContext context, AssessmentStructure structure) {
        if (context == null || context.getTenantId() == null) {
            throw AssessmentSecurityException.unauthorized("Missing required security context: tenantId");
        }
        if (structure == null) {
            throw new AssessmentValidationException("Assessment structure payload cannot be null");
        }
        if (structure.getAssessmentCode() == null || structure.getAssessmentCode().trim().isEmpty()) {
            throw new AssessmentValidationException("assessmentCode is required");
        }
        if (structure.getAssessmentName() == null || structure.getAssessmentName().trim().isEmpty()) {
            throw new AssessmentValidationException("assessmentName is required");
        }

        final String code = structure.getAssessmentCode().trim().toUpperCase(Locale.ROOT);
        final String name = structure.getAssessmentName().trim();
        final UUID structureId = parseOrRandom(structure.getId());
        final UUID subjectId = parseOptionalUuid(structure.getSubjectId());
        final UUID curriculumVersionId = parseOptionalUuid(structure.getCurriculumId());
        final double totalMarks = structure.getTotalMarks() > 0 ? structure.getTotalMarks() : 100.0;
        // Domain model has no dedicated passMarks; persist null unless callers stash a positive totalWeightage sentinel
        final Double passMarks = null;

        return context.executeInTransaction(connectionManager, conn -> {
            context.requireAssessmentFamilyPermission(conn, "acd09.write");

            String sql = "INSERT INTO acd.assessment_structures "
                    + "(id, tenant_id, subject_id, curriculum_version_id, code, name, total_marks, pass_marks, "
                    + "status, created_at, updated_at, created_by, updated_by, row_version) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', now(), now(), ?, ?, 1) "
                    + "RETURNING id, tenant_id, subject_id, curriculum_version_id, code, name, total_marks, "
                    + "pass_marks, status, created_at, updated_at, row_version";

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, structureId);
                ps.setObject(2, context.getTenantId());
                if (subjectId != null) ps.setObject(3, subjectId); else ps.setNull(3, Types.OTHER);
                if (curriculumVersionId != null) ps.setObject(4, curriculumVersionId); else ps.setNull(4, Types.OTHER);
                ps.setString(5, code);
                ps.setString(6, name);
                ps.setDouble(7, totalMarks);
                if (passMarks != null) ps.setDouble(8, passMarks); else ps.setNull(8, Types.NUMERIC);
                ps.setObject(9, context.getUserId());
                ps.setObject(10, context.getUserId());

                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new RuntimeException("Assessment insert returned no row");
                    logger.info("Created assessment structure {} code={}", structureId, code);
                    return mapStructure(rs);
                }
            }
        });
    }

    @Override
    public Optional<AssessmentStructure> findById(UserSecurityContext context, String structureId) {
        UUID id = parseUuid(structureId, "structureId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireAssessmentFamilyPermission(conn, "acd09.view");
            String sql = "SELECT id, tenant_id, subject_id, curriculum_version_id, code, name, total_marks, "
                    + "pass_marks, status, created_at, updated_at, row_version "
                    + "FROM acd.assessment_structures WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, id);
                ps.setObject(2, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Optional.empty();
                    return Optional.of(mapStructure(rs));
                }
            }
        });
    }

    @Override
    public List<AssessmentStructure> listByTenant(UserSecurityContext context, String statusFilter, int limit) {
        int capped = limit <= 0 ? 50 : Math.min(limit, 200);
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireAssessmentFamilyPermission(conn, "acd09.view");
            StringBuilder sql = new StringBuilder(
                    "SELECT id, tenant_id, subject_id, curriculum_version_id, code, name, total_marks, "
                            + "pass_marks, status, created_at, updated_at, row_version "
                            + "FROM acd.assessment_structures WHERE tenant_id = ? AND deleted_at IS NULL ");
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
                    List<AssessmentStructure> list = new ArrayList<>();
                    while (rs.next()) list.add(mapStructure(rs));
                    return list;
                }
            }
        });
    }

    @Override
    public AssessmentStructure updateStatus(UserSecurityContext context, String structureId, String newStatus) {
        UUID id = parseUuid(structureId, "structureId");
        final String dbStatus = toDbStatus(newStatus);
        final String permission = "DRAFT".equals(dbStatus) ? "acd09.write" : "acd09.manage";

        return context.executeInTransaction(connectionManager, conn -> {
            context.requireAssessmentFamilyPermission(conn, permission);
            String sql = "UPDATE acd.assessment_structures SET status = ?, updated_at = now(), updated_by = ?, "
                    + "row_version = row_version + 1 "
                    + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL "
                    + "RETURNING id, tenant_id, subject_id, curriculum_version_id, code, name, total_marks, "
                    + "pass_marks, status, created_at, updated_at, row_version";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, dbStatus);
                ps.setObject(2, context.getUserId());
                ps.setObject(3, id);
                ps.setObject(4, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new AssessmentNotFoundException(structureId);
                    return mapStructure(rs);
                }
            }
        });
    }

    @Override
    public AssessmentComponent addComponent(UserSecurityContext context, String structureId,
                                            AssessmentComponent component) {
        UUID sid = parseUuid(structureId, "structureId");
        if (component == null || component.getComponentCode() == null) {
            throw new AssessmentValidationException("componentCode is required");
        }
        final UUID componentId = parseOrRandom(component.getId());
        final String code = component.getComponentCode().trim().toUpperCase(Locale.ROOT);
        final String name = component.getComponentName() != null ? component.getComponentName().trim() : code;
        final String type = component.getComponentType() != null
                ? component.getComponentType().name() : "TEST";
        final double maxMarks = component.getMaxMarks() > 0 ? component.getMaxMarks() : 100.0;
        final double weightage = component.getWeightage();
        final short sequence = (short) Math.max(1, component.getSequenceNo());

        return context.executeInTransaction(connectionManager, conn -> {
            context.requireAssessmentFamilyPermission(conn, "acd09.write");
            String sql = "INSERT INTO acd.assessment_components "
                    + "(id, tenant_id, structure_id, code, name, component_type, is_external, max_marks, "
                    + "min_marks, weightage_pct, sequence, created_at, updated_at, created_by, updated_by, row_version) "
                    + "VALUES (?, ?, ?, ?, ?, ?, false, ?, NULL, ?, ?, now(), now(), ?, ?, 1) "
                    + "RETURNING id, structure_id, code, name, component_type, max_marks, weightage_pct, "
                    + "sequence, created_at, updated_at, row_version";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, componentId);
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, sid);
                ps.setString(4, code);
                ps.setString(5, name);
                ps.setString(6, type);
                ps.setDouble(7, maxMarks);
                if (weightage > 0) ps.setDouble(8, weightage); else ps.setNull(8, Types.NUMERIC);
                ps.setShort(9, sequence);
                ps.setObject(10, context.getUserId());
                ps.setObject(11, context.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new RuntimeException("Component insert returned no row");
                    return mapComponent(rs);
                }
            }
        });
    }

    @Override
    public List<AssessmentComponent> listComponents(UserSecurityContext context, String structureId) {
        UUID sid = parseUuid(structureId, "structureId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireAssessmentFamilyPermission(conn, "acd09.view");
            String sql = "SELECT id, structure_id, code, name, component_type, max_marks, weightage_pct, "
                    + "sequence, created_at, updated_at, row_version "
                    + "FROM acd.assessment_components WHERE structure_id = ? AND tenant_id = ? "
                    + "AND deleted_at IS NULL ORDER BY sequence";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, sid);
                ps.setObject(2, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    List<AssessmentComponent> list = new ArrayList<>();
                    while (rs.next()) list.add(mapComponent(rs));
                    return list;
                }
            }
        });
    }

    static String toDbStatus(String status) {
        if (status == null) return "DRAFT";
        String s = status.trim().toUpperCase(Locale.ROOT);
        if ("REVIEW".equals(s) || "APPROVED".equals(s) || "PUBLISHED".equals(s) || "ACTIVE".equals(s)) {
            return "ACTIVE";
        }
        if ("RETIRED".equals(s) || "CANCELLED".equals(s) || "REJECTED".equals(s)) return "RETIRED";
        return "DRAFT";
    }

    static AssessmentStatus fromDbStatus(String db) {
        if (db == null) return AssessmentStatus.DRAFT;
        String s = db.trim().toUpperCase(Locale.ROOT);
        if ("ACTIVE".equals(s)) return AssessmentStatus.PUBLISHED;
        if ("RETIRED".equals(s)) return AssessmentStatus.RETIRED;
        return AssessmentStatus.DRAFT;
    }

    private static AssessmentStructure mapStructure(ResultSet rs) throws SQLException {
        AssessmentStructure s = new AssessmentStructure();
        s.setId(rs.getString("id"));
        s.setTenantId(rs.getString("tenant_id"));
        Object subjectId = rs.getObject("subject_id");
        s.setSubjectId(subjectId != null ? subjectId.toString() : null);
        Object cv = rs.getObject("curriculum_version_id");
        s.setCurriculumId(cv != null ? cv.toString() : null);
        s.setAssessmentCode(rs.getString("code"));
        s.setAssessmentName(rs.getString("name"));
        s.setTotalMarks(rs.getDouble("total_marks"));
        double pass = rs.getDouble("pass_marks");
        if (!rs.wasNull()) s.setTotalWeightage(pass);
        s.setStatus(fromDbStatus(rs.getString("status")));
        s.setCurrentVersion(rs.getInt("row_version"));
        Timestamp cat = rs.getTimestamp("created_at");
        if (cat != null) s.setCreatedAt(cat.toInstant().toString());
        Timestamp uat = rs.getTimestamp("updated_at");
        if (uat != null) s.setUpdatedAt(uat.toInstant().toString());
        return s;
    }

    private static AssessmentComponent mapComponent(ResultSet rs) throws SQLException {
        AssessmentComponent c = new AssessmentComponent();
        c.setId(rs.getString("id"));
        c.setAssessmentId(rs.getString("structure_id"));
        c.setComponentCode(rs.getString("code"));
        c.setComponentName(rs.getString("name"));
        try {
            c.setComponentType(ComponentType.valueOf(rs.getString("component_type")));
        } catch (Exception e) {
            c.setComponentType(ComponentType.TEST);
        }
        c.setMaxMarks(rs.getDouble("max_marks"));
        double w = rs.getDouble("weightage_pct");
        if (!rs.wasNull()) c.setWeightage(w);
        c.setSequenceNo(rs.getShort("sequence"));
        c.setVersion(rs.getInt("row_version"));
        return c;
    }

    private static UUID parseOrRandom(String id) {
        if (id == null || id.trim().isEmpty()) return UUID.randomUUID();
        try { return UUID.fromString(id.trim()); } catch (IllegalArgumentException e) { return UUID.randomUUID(); }
    }

    private static UUID parseUuid(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new AssessmentValidationException(field + " is required");
        }
        try { return UUID.fromString(value.trim()); }
        catch (IllegalArgumentException e) {
            throw new AssessmentValidationException(field + " must be a UUID");
        }
    }

    private static UUID parseOptionalUuid(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        try { return UUID.fromString(value.trim()); }
        catch (IllegalArgumentException e) { return null; }
    }
}
