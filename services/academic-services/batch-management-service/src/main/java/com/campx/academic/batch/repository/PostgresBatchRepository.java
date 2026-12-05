package com.campx.academic.batch.repository;

import com.campx.academic.batch.config.DatabaseConnectionManager;
import com.campx.academic.batch.exception.BatchConflictException;
import com.campx.academic.batch.exception.BatchValidationException;
import com.campx.academic.batch.model.BatchModels.Batch;
import com.campx.academic.batch.model.BatchModels.BatchStatus;
import com.campx.academic.batch.security.UserSecurityContext;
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
 * PostgreSQL persistence for {@code acd.batches} (batch master) with {@code acd07.*} authorization.
 * Assignment roster remains in {@link PostgresBatchAssignmentRepository}.
 */
public class PostgresBatchRepository {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(PostgresBatchRepository.class);

    private final DatabaseConnectionManager connectionManager;

    public PostgresBatchRepository() {
        this(DatabaseConnectionManager.getInstance());
    }

    public PostgresBatchRepository(DatabaseConnectionManager connectionManager) {
        if (connectionManager == null) {
            throw new IllegalArgumentException("DatabaseConnectionManager cannot be null");
        }
        this.connectionManager = connectionManager;
    }

    public List<Batch> listByTenant(UserSecurityContext context, int limit) {
        int capped = limit <= 0 ? 50 : Math.min(limit, 200);
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireBatchView(conn);
            String sql = "SELECT id, tenant_id, college_id, program_id, curriculum_version_id, code, name, "
                    + "current_term_no, capacity, status, created_at, updated_at, row_version "
                    + "FROM acd.batches WHERE tenant_id = ? AND deleted_at IS NULL "
                    + "ORDER BY code ASC LIMIT ?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, context.getTenantId());
                ps.setInt(2, capped);
                try (ResultSet rs = ps.executeQuery()) {
                    List<Batch> out = new ArrayList<>();
                    while (rs.next()) {
                        out.add(mapRow(rs));
                    }
                    return out;
                }
            }
        });
    }

    public Optional<Batch> findById(UserSecurityContext context, UUID batchId) {
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireBatchView(conn);
            String sql = "SELECT id, tenant_id, college_id, program_id, curriculum_version_id, code, name, "
                    + "current_term_no, capacity, status, created_at, updated_at, row_version "
                    + "FROM acd.batches WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, batchId);
                ps.setObject(2, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    return Optional.of(mapRow(rs));
                }
            }
        });
    }

    public Batch create(UserSecurityContext context, Batch batch) {
        if (batch == null) {
            throw new BatchValidationException("Batch payload must not be null");
        }
        if (batch.getBatchCode() == null || batch.getBatchCode().trim().isEmpty()) {
            throw new BatchValidationException("batchCode is required");
        }
        if (batch.getName() == null || batch.getName().trim().isEmpty()) {
            throw new BatchValidationException("name is required");
        }
        if (batch.getCourseId() == null || batch.getCourseId().trim().isEmpty()) {
            throw new BatchValidationException("courseId (program_id) is required");
        }
        final UUID programId;
        try {
            programId = UUID.fromString(batch.getCourseId().trim());
        } catch (IllegalArgumentException e) {
            throw new BatchValidationException("courseId must be a UUID referencing acd.programs");
        }
        if (context.getCollegeId() == null) {
            throw new BatchValidationException("X-College-Id is required to create a batch master row");
        }
        final String code = batch.getBatchCode().trim().toUpperCase(Locale.ROOT);
        final String name = batch.getName().trim();
        final int capacity = batch.getCapacity() > 0 ? batch.getCapacity() : 0;
        final UUID batchId = parseOrRandom(batch.getId());
        final UUID curriculumVersionId = parseOptionalUuid(batch.getCurriculumId());

        return context.executeInTransaction(connectionManager, conn -> {
            context.requireBatchWrite(conn);

            // Program row is RLS-gated by acd02.view (+ college/department scope). Callers with
            // acd07.write/manage but mismatched department scope will correctly fail closed here.
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, college_id, department_id FROM acd.programs "
                            + "WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, programId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new BatchValidationException("ACD_BATCH_COURSE_INVALID",
                                "Program " + programId
                                        + " is invalid, inactive, or outside caller acd02/acd07 resource scope");
                    }
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT 1 FROM acd.batches WHERE tenant_id = ? AND college_id = ? AND lower(code) = lower(?) "
                            + "AND deleted_at IS NULL")) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, context.getCollegeId());
                ps.setString(3, code);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        throw new BatchConflictException("ACD_BATCH_CODE_DUPLICATE",
                                "Batch code already exists in this scope: " + code);
                    }
                }
            }

            String insert = "INSERT INTO acd.batches ("
                    + "id, tenant_id, college_id, program_id, curriculum_version_id, code, name, "
                    + "current_term_no, capacity, status, created_at, updated_at, created_by, updated_by, row_version"
                    + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PLANNED', now(), now(), ?, ?, 1) "
                    + "RETURNING id, tenant_id, college_id, program_id, curriculum_version_id, code, name, "
                    + "current_term_no, capacity, status, created_at, updated_at, row_version";

            try (PreparedStatement ps = conn.prepareStatement(insert)) {
                ps.setObject(1, batchId);
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, context.getCollegeId());
                ps.setObject(4, programId);
                if (curriculumVersionId != null) {
                    ps.setObject(5, curriculumVersionId);
                } else {
                    ps.setNull(5, Types.OTHER);
                }
                ps.setString(6, code);
                ps.setString(7, name);
                if (batch.getSemesterNo() > 0) {
                    ps.setShort(8, (short) batch.getSemesterNo());
                } else {
                    ps.setNull(8, Types.SMALLINT);
                }
                ps.setInt(9, capacity);
                ps.setObject(10, context.getUserId());
                ps.setObject(11, context.getUserId());

                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new RuntimeException("Batch insert returned no row");
                    }
                    Batch created = mapRow(rs);
                    logger.info("Created batch master {} code={}", created.getId(), created.getBatchCode());
                    return created;
                }
            } catch (SQLException e) {
                if ("23505".equals(e.getSQLState())) {
                    throw new BatchConflictException("ACD_BATCH_CODE_DUPLICATE",
                            "Batch code already exists in this scope: " + code);
                }
                throw e;
            }
        });
    }

    private static Batch mapRow(ResultSet rs) throws SQLException {
        Batch b = new Batch();
        b.setId(rs.getObject("id", UUID.class).toString());
        UUID tenantId = rs.getObject("tenant_id", UUID.class);
        b.setTenantId(tenantId != null ? tenantId.toString() : null);
        UUID collegeId = rs.getObject("college_id", UUID.class);
        b.setInstitutionId(collegeId != null ? collegeId.toString() : null);
        UUID programId = rs.getObject("program_id", UUID.class);
        b.setCourseId(programId != null ? programId.toString() : null);
        UUID curriculumVersionId = rs.getObject("curriculum_version_id", UUID.class);
        b.setCurriculumId(curriculumVersionId != null ? curriculumVersionId.toString() : null);
        b.setBatchCode(rs.getString("code"));
        b.setName(rs.getString("name"));
        short term = rs.getShort("current_term_no");
        if (!rs.wasNull()) {
            b.setSemesterNo(term);
        }
        int capacity = rs.getInt("capacity");
        if (!rs.wasNull()) {
            b.setCapacity(capacity);
        }
        b.setStatus(fromDbStatus(rs.getString("status")));
        b.setVersion(rs.getInt("row_version"));
        Timestamp created = rs.getTimestamp("created_at");
        if (created != null) {
            b.setCreatedAt(created.getTime());
        }
        Timestamp updated = rs.getTimestamp("updated_at");
        if (updated != null) {
            b.setUpdatedAt(updated.getTime());
        }
        return b;
    }

    private static BatchStatus fromDbStatus(String status) {
        if (status == null) {
            return BatchStatus.DRAFT;
        }
        switch (status.toUpperCase(Locale.ROOT)) {
            case "PLANNED":
                return BatchStatus.DRAFT;
            case "ACTIVE":
                return BatchStatus.ACTIVE;
            case "CLOSED":
                return BatchStatus.CLOSED;
            case "GRADUATED":
                return BatchStatus.ARCHIVED;
            default:
                try {
                    return BatchStatus.valueOf(status.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    return BatchStatus.DRAFT;
                }
        }
    }

    private static UUID parseOrRandom(String id) {
        if (id == null || id.trim().isEmpty()) {
            return UUID.randomUUID();
        }
        try {
            return UUID.fromString(id.trim());
        } catch (IllegalArgumentException e) {
            return UUID.randomUUID();
        }
    }

    private static UUID parseOptionalUuid(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
