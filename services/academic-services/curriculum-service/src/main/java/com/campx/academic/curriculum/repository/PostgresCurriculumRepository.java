package com.campx.academic.curriculum.repository;

import com.campx.academic.curriculum.config.DatabaseConnectionManager;
import com.campx.academic.curriculum.exception.CurriculumNotFoundException;
import com.campx.academic.curriculum.exception.CurriculumSecurityException;
import com.campx.academic.curriculum.exception.CurriculumValidationException;
import com.campx.academic.curriculum.model.CurriculumModels.Curriculum;
import com.campx.academic.curriculum.model.CurriculumModels.CurriculumStatus;
import com.campx.academic.curriculum.model.CurriculumModels.CurriculumSubject;
import com.campx.academic.curriculum.model.CurriculumModels.CurriculumVersion;
import com.campx.academic.curriculum.model.CurriculumModels.VersionStatus;
import com.campx.academic.curriculum.security.UserSecurityContext;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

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
 * PostgreSQL persistence for {@code acd.curricula}, {@code acd.curriculum_versions},
 * {@code acd.curriculum_subjects}. Maps domain {@code courseId} to DB {@code program_id}
 * (approved DEV schema uses program_id; Course Management remains a separate aggregate).
 */
public class PostgresCurriculumRepository implements CurriculumRepository {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(PostgresCurriculumRepository.class);

    private final DatabaseConnectionManager connectionManager;

    public PostgresCurriculumRepository() {
        this(DatabaseConnectionManager.getInstance());
    }

    public PostgresCurriculumRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @Override
    public Curriculum createCurriculum(UserSecurityContext context, Curriculum curriculum) {
        if (context == null || context.getTenantId() == null) {
            throw CurriculumSecurityException.unauthorized("Missing required security context: tenantId");
        }
        if (curriculum == null) {
            throw new CurriculumValidationException("Curriculum payload cannot be null");
        }
        String code = curriculum.getName() != null ? deriveCode(curriculum) : null;
        if (curriculum.getCourseId() == null || curriculum.getCourseId().trim().isEmpty()) {
            throw new CurriculumValidationException("Mandatory field programId (courseId alias) is required");
        }
        if (code == null || code.trim().isEmpty()) {
            throw new CurriculumValidationException("Mandatory field code/name is required");
        }

        final UUID programId;
        try {
            programId = UUID.fromString(curriculum.getCourseId().trim());
        } catch (IllegalArgumentException e) {
            throw new CurriculumValidationException("programId must be a UUID referencing acd.programs");
        }

        final String finalCode = code.trim().toUpperCase(Locale.ROOT);
        final String finalName = curriculum.getName() != null ? curriculum.getName().trim() : finalCode;
        final UUID curriculumId = parseOrRandom(curriculum.getId());
        final Integer regulationYear = parseRegulationYear(curriculum.getRegulation());

        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCurriculumFamilyPermission(conn, "acd03.write");

            // Validate program exists in tenant scope
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id FROM acd.programs WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, context.getTenantId());
                ps.setObject(2, programId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new CurriculumValidationException(
                                "Program '" + programId + "' not found for tenant");
                    }
                }
            }

            String insert = "INSERT INTO acd.curricula "
                    + "(id, tenant_id, program_id, code, name, regulation_year, status, "
                    + "created_at, updated_at, created_by, updated_by, row_version) "
                    + "VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', now(), now(), ?, ?, 1) "
                    + "RETURNING id, status, created_at, updated_at, row_version";

            try (PreparedStatement ps = conn.prepareStatement(insert)) {
                ps.setObject(1, curriculumId);
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, programId);
                ps.setString(4, finalCode);
                ps.setString(5, finalName);
                if (regulationYear != null) {
                    ps.setInt(6, regulationYear);
                } else {
                    ps.setNull(6, Types.SMALLINT);
                }
                ps.setObject(7, context.getUserId());
                ps.setObject(8, context.getUserId());

                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new RuntimeException("Curriculum insert returned no row");
                    }
                    Curriculum created = mapCurriculum(rs, programId, finalCode, finalName, context.getTenantId());
                    // Seed version 1 — effective_from is NOT NULL on DEV
                    insertVersion(conn, context, created.getId(), 1, "DRAFT",
                            Date.valueOf(java.time.LocalDate.now()), null, 0.0);
                    created.setCurrentVersion(1);
                    created.setStatus(CurriculumStatus.DRAFT);
                    logger.info("Created curriculum {} for program {}", created.getId(), programId);
                    return created;
                }
            }
        });
    }

    @Override
    public Optional<Curriculum> findById(UserSecurityContext context, String curriculumId) {
        UUID id = parseUuid(curriculumId, "curriculumId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCurriculumFamilyPermission(conn, "acd03.view");
            String sql = "SELECT id, tenant_id, program_id, code, name, regulation_year, status, "
                    + "created_at, updated_at, row_version FROM acd.curricula "
                    + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, id);
                ps.setObject(2, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    return Optional.of(mapCurriculumRow(rs));
                }
            }
        });
    }

    @Override
    public List<Curriculum> listByTenant(UserSecurityContext context, String statusFilter, int limit) {
        int capped = limit <= 0 ? 50 : Math.min(limit, 200);
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCurriculumFamilyPermission(conn, "acd03.view");
            StringBuilder sql = new StringBuilder(
                    "SELECT id, tenant_id, program_id, code, name, regulation_year, status, "
                            + "created_at, updated_at, row_version FROM acd.curricula "
                            + "WHERE tenant_id = ? AND deleted_at IS NULL ");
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
                    List<Curriculum> list = new ArrayList<>();
                    while (rs.next()) {
                        list.add(mapCurriculumRow(rs));
                    }
                    return list;
                }
            }
        });
    }

    @Override
    public Curriculum updateStatus(UserSecurityContext context, String curriculumId, String newStatus) {
        UUID id = parseUuid(curriculumId, "curriculumId");
        String dbStatus = toDbStatus(newStatus);
        String permission = requiresApprove(dbStatus) ? "acd03.manage" : "acd03.write";

        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCurriculumFamilyPermission(conn, permission);
            String sql = "UPDATE acd.curricula SET status = ?, updated_at = now(), updated_by = ?, "
                    + "row_version = row_version + 1 "
                    + "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL "
                    + "RETURNING id, tenant_id, program_id, code, name, regulation_year, status, "
                    + "created_at, updated_at, row_version";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, dbStatus);
                ps.setObject(2, context.getUserId());
                ps.setObject(3, id);
                ps.setObject(4, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new CurriculumNotFoundException(curriculumId);
                    }
                    return mapCurriculumRow(rs);
                }
            }
        });
    }

    @Override
    public CurriculumVersion createVersion(UserSecurityContext context, String curriculumId,
                                           CurriculumVersion version) {
        UUID currId = parseUuid(curriculumId, "curriculumId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCurriculumFamilyPermission(conn, "acd03.write");

            int nextNo = 1;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COALESCE(MAX(version_no), 0) + 1 AS next_no FROM acd.curriculum_versions "
                            + "WHERE curriculum_id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, currId);
                ps.setObject(2, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        nextNo = rs.getInt("next_no");
                    }
                }
            }

            Date from = parseDate(version != null ? version.getEffectiveFrom() : null);
            if (from == null) {
                from = Date.valueOf(java.time.LocalDate.now());
            }
            Date to = parseDate(version != null ? version.getEffectiveTo() : null);
            double credits = version != null ? version.getTotalCredits() : 0.0;

            CurriculumVersion created = insertVersion(conn, context, currId.toString(), nextNo, "DRAFT",
                    from, to, credits);
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.curricula SET updated_at = now(), updated_by = ?, row_version = row_version + 1 "
                            + "WHERE id = ? AND tenant_id = ?")) {
                ps.setObject(1, context.getUserId());
                ps.setObject(2, currId);
                ps.setObject(3, context.getTenantId());
                ps.executeUpdate();
            }
            return created;
        });
    }

    @Override
    public List<CurriculumVersion> listVersions(UserSecurityContext context, String curriculumId) {
        UUID currId = parseUuid(curriculumId, "curriculumId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCurriculumFamilyPermission(conn, "acd03.view");
            String sql = "SELECT id, curriculum_id, tenant_id, version_no, status, total_credits, "
                    + "effective_from, effective_to, created_at, updated_at, row_version "
                    + "FROM acd.curriculum_versions WHERE curriculum_id = ? AND tenant_id = ? "
                    + "AND deleted_at IS NULL ORDER BY version_no ASC";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, currId);
                ps.setObject(2, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    List<CurriculumVersion> list = new ArrayList<>();
                    while (rs.next()) {
                        list.add(mapVersion(rs));
                    }
                    return list;
                }
            }
        });
    }

    @Override
    public CurriculumSubject addSubject(UserSecurityContext context, String versionId,
                                        CurriculumSubject subject) {
        UUID verId = parseUuid(versionId, "versionId");
        if (subject == null || subject.getSubjectId() == null) {
            throw new CurriculumValidationException("subjectId is required");
        }
        UUID subjectId;
        try {
            subjectId = UUID.fromString(subject.getSubjectId().trim());
        } catch (IllegalArgumentException e) {
            throw new CurriculumValidationException("subjectId must be a UUID");
        }

        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCurriculumFamilyPermission(conn, "acd03.write");

            UUID mappingId = parseOrRandom(subject.getId());
            String category = subject.getSubjectType() != null ? subject.getSubjectType() : "CORE";
            short termNo = (short) Math.max(1, subject.getSemesterNo());
            short displayOrder = (short) Math.max(0, subject.getSubjectOrder());

            String sql = "INSERT INTO acd.curriculum_subjects "
                    + "(id, tenant_id, curriculum_version_id, subject_id, term_no, category, "
                    + "elective_group, credits, display_order, created_at, updated_at, created_by, "
                    + "updated_by, row_version) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, now(), now(), ?, ?, 1) "
                    + "RETURNING id, subject_id, term_no, category, credits, display_order, "
                    + "created_at, updated_at, row_version";

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, mappingId);
                ps.setObject(2, context.getTenantId());
                ps.setObject(3, verId);
                ps.setObject(4, subjectId);
                ps.setShort(5, termNo);
                ps.setString(6, category);
                ps.setString(7, subject.getElectiveGroupId());
                ps.setDouble(8, subject.getCredits());
                ps.setShort(9, displayOrder);
                ps.setObject(10, context.getUserId());
                ps.setObject(11, context.getUserId());

                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new RuntimeException("Subject mapping insert returned no row");
                    }
                    return mapSubject(rs, versionId);
                }
            }
        });
    }

    @Override
    public List<CurriculumSubject> listSubjects(UserSecurityContext context, String versionId) {
        UUID verId = parseUuid(versionId, "versionId");
        return context.executeInTransaction(connectionManager, conn -> {
            context.requireCurriculumFamilyPermission(conn, "acd03.view");
            String sql = "SELECT id, subject_id, term_no, category, credits, display_order, "
                    + "elective_group, created_at, updated_at, row_version "
                    + "FROM acd.curriculum_subjects WHERE curriculum_version_id = ? AND tenant_id = ? "
                    + "AND deleted_at IS NULL ORDER BY term_no, display_order";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, verId);
                ps.setObject(2, context.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    List<CurriculumSubject> list = new ArrayList<>();
                    while (rs.next()) {
                        list.add(mapSubject(rs, versionId));
                    }
                    return list;
                }
            }
        });
    }

    private CurriculumVersion insertVersion(java.sql.Connection conn, UserSecurityContext context,
                                            String curriculumId, int versionNo, String status,
                                            Date from, Date to, double totalCredits) throws SQLException {
        UUID verId = UUID.randomUUID();
        UUID currId = UUID.fromString(curriculumId);
        String sql = "INSERT INTO acd.curriculum_versions "
                + "(id, curriculum_id, tenant_id, version_no, status, total_credits, "
                + "effective_from, effective_to, created_at, updated_at, created_by, updated_by, row_version) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, now(), now(), ?, ?, 1) "
                + "RETURNING id, curriculum_id, tenant_id, version_no, status, total_credits, "
                + "effective_from, effective_to, created_at, updated_at, row_version";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, verId);
            ps.setObject(2, currId);
            ps.setObject(3, context.getTenantId());
            ps.setInt(4, versionNo);
            ps.setString(5, status);
            ps.setDouble(6, totalCredits);
            if (from != null) ps.setDate(7, from); else ps.setNull(7, Types.DATE);
            if (to != null) ps.setDate(8, to); else ps.setNull(8, Types.DATE);
            ps.setObject(9, context.getUserId());
            ps.setObject(10, context.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new RuntimeException("Version insert returned no row");
                }
                return mapVersion(rs);
            }
        }
    }

    private static Curriculum mapCurriculum(ResultSet rs, UUID programId, String code, String name,
                                            UUID tenantId) throws SQLException {
        Curriculum c = new Curriculum();
        c.setId(rs.getString("id"));
        c.setTenantId(tenantId.toString());
        c.setCourseId(programId.toString());
        c.setName(name);
        c.setRegulation(code);
        c.setStatus(fromDbStatus(rs.getString("status")));
        c.setCurrentVersion(1);
        c.setVersion(rs.getLong("row_version"));
        Timestamp cat = rs.getTimestamp("created_at");
        c.setCreatedAt(cat != null ? cat.getTime() : System.currentTimeMillis());
        Timestamp uat = rs.getTimestamp("updated_at");
        c.setUpdatedAt(uat != null ? uat.getTime() : System.currentTimeMillis());
        return c;
    }

    private static Curriculum mapCurriculumRow(ResultSet rs) throws SQLException {
        Curriculum c = new Curriculum();
        c.setId(rs.getString("id"));
        c.setTenantId(rs.getString("tenant_id"));
        Object programId = rs.getObject("program_id");
        c.setCourseId(programId != null ? programId.toString() : null);
        c.setName(rs.getString("name"));
        int year = rs.getInt("regulation_year");
        if (!rs.wasNull()) {
            c.setRegulation(String.valueOf(year));
        }
        c.setStatus(fromDbStatus(rs.getString("status")));
        c.setVersion(rs.getLong("row_version"));
        Timestamp cat = rs.getTimestamp("created_at");
        c.setCreatedAt(cat != null ? cat.getTime() : 0L);
        Timestamp uat = rs.getTimestamp("updated_at");
        c.setUpdatedAt(uat != null ? uat.getTime() : 0L);
        // code stored separately — use regulation field for year; name holds name;
        // expose code via academicPattern temporarily for list API
        c.setAcademicPattern(rs.getString("code"));
        return c;
    }

    private static CurriculumVersion mapVersion(ResultSet rs) throws SQLException {
        CurriculumVersion v = new CurriculumVersion();
        v.setId(rs.getString("id"));
        v.setCurriculumId(rs.getString("curriculum_id"));
        v.setTenantId(rs.getString("tenant_id"));
        v.setVersionNo(rs.getInt("version_no"));
        v.setStatus(fromDbVersionStatus(rs.getString("status")));
        v.setTotalCredits(rs.getDouble("total_credits"));
        Date from = rs.getDate("effective_from");
        if (from != null) v.setEffectiveFrom(from.toString());
        Date to = rs.getDate("effective_to");
        if (to != null) v.setEffectiveTo(to.toString());
        v.setVersion(rs.getLong("row_version"));
        Timestamp cat = rs.getTimestamp("created_at");
        v.setCreatedAt(cat != null ? cat.getTime() : 0L);
        Timestamp uat = rs.getTimestamp("updated_at");
        v.setUpdatedAt(uat != null ? uat.getTime() : 0L);
        return v;
    }

    private static CurriculumSubject mapSubject(ResultSet rs, String versionId) throws SQLException {
        CurriculumSubject s = new CurriculumSubject();
        s.setId(rs.getString("id"));
        Object sid = rs.getObject("subject_id");
        s.setSubjectId(sid != null ? sid.toString() : null);
        s.setSemesterNo(rs.getShort("term_no"));
        s.setSubjectType(rs.getString("category"));
        s.setCredits(rs.getDouble("credits"));
        s.setSubjectOrder(rs.getShort("display_order"));
        try {
            s.setElectiveGroupId(rs.getString("elective_group"));
        } catch (SQLException ignored) {
            // listSubjects includes elective_group; create RETURNING may not
        }
        s.setVersion(rs.getLong("row_version"));
        Timestamp cat = rs.getTimestamp("created_at");
        s.setCreatedAt(cat != null ? cat.getTime() : 0L);
        Timestamp uat = rs.getTimestamp("updated_at");
        s.setUpdatedAt(uat != null ? uat.getTime() : 0L);
        s.setCurriculumId(versionId);
        return s;
    }

    /** Domain REVIEW→UNDER_REVIEW, RETIRED→ARCHIVED for DB. */
    static String toDbStatus(String status) {
        if (status == null) return "DRAFT";
        String s = status.trim().toUpperCase(Locale.ROOT);
        if ("REVIEW".equals(s) || "UNDER_REVIEW".equals(s)) return "UNDER_REVIEW";
        if ("RETIRED".equals(s) || "ARCHIVED".equals(s)) return "ARCHIVED";
        if ("APPROVED".equals(s) || "PUBLISHED".equals(s) || "DRAFT".equals(s)) return s;
        return s;
    }

    static CurriculumStatus fromDbStatus(String db) {
        if (db == null) return CurriculumStatus.DRAFT;
        String s = db.trim().toUpperCase(Locale.ROOT);
        if ("UNDER_REVIEW".equals(s)) return CurriculumStatus.REVIEW;
        if ("ARCHIVED".equals(s)) return CurriculumStatus.RETIRED;
        try {
            return CurriculumStatus.valueOf(s);
        } catch (IllegalArgumentException e) {
            return CurriculumStatus.DRAFT;
        }
    }

    static VersionStatus fromDbVersionStatus(String db) {
        if (db == null) return VersionStatus.DRAFT;
        String s = db.trim().toUpperCase(Locale.ROOT);
        if ("UNDER_REVIEW".equals(s)) return VersionStatus.REVIEW;
        if ("ARCHIVED".equals(s)) return VersionStatus.RETIRED;
        try {
            return VersionStatus.valueOf(s);
        } catch (IllegalArgumentException e) {
            return VersionStatus.DRAFT;
        }
    }

    private static boolean requiresApprove(String dbStatus) {
        return "APPROVED".equals(dbStatus) || "PUBLISHED".equals(dbStatus) || "ARCHIVED".equals(dbStatus);
    }

    private static String deriveCode(Curriculum curriculum) {
        if (curriculum.getAcademicPattern() != null && curriculum.getAcademicPattern().matches("[A-Z0-9_-]{2,64}")) {
            return curriculum.getAcademicPattern();
        }
        if (curriculum.getName() != null) {
            String raw = curriculum.getName().replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
            if (raw.length() > 24) raw = raw.substring(0, 24);
            return raw.isEmpty() ? "CURR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase() : "CURR-" + raw;
        }
        return "CURR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private static Integer parseRegulationYear(String regulation) {
        if (regulation == null || regulation.trim().isEmpty()) return null;
        try {
            return Integer.parseInt(regulation.trim().replaceAll("[^0-9]", "").substring(0,
                    Math.min(4, regulation.trim().replaceAll("[^0-9]", "").length())));
        } catch (Exception e) {
            return null;
        }
    }

    private static UUID parseOrRandom(String id) {
        if (id == null || id.trim().isEmpty()) return UUID.randomUUID();
        try {
            return UUID.fromString(id.trim());
        } catch (IllegalArgumentException e) {
            return UUID.randomUUID();
        }
    }

    private static UUID parseUuid(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new CurriculumValidationException(field + " is required");
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            throw new CurriculumValidationException(field + " must be a UUID");
        }
    }

    private static Date parseDate(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        try {
            return Date.valueOf(value.trim().substring(0, Math.min(10, value.trim().length())));
        } catch (Exception e) {
            return null;
        }
    }
}
