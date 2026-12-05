package com.campx.academic.course.repository;

import com.campx.academic.course.config.DatabaseConnectionManager;
import com.campx.academic.course.config.TestEnvironmentGuard;
import com.campx.academic.course.model.CourseModels.Course;
import com.campx.academic.course.model.CourseModels.CourseAttendancePolicy;
import com.campx.academic.course.model.CourseModels.CourseBatchOffering;
import com.campx.academic.course.model.CourseModels.CourseCatalogItem;
import com.campx.academic.course.model.CourseModels.CourseDocument;
import com.campx.academic.course.model.CourseModels.CourseEvaluationPolicy;
import com.campx.academic.course.model.CourseModels.CoursePrerequisite;
import com.campx.academic.course.model.CourseModels.CourseVersion;
import com.campx.academic.course.security.UserSecurityContext;
import com.campx.academic.course.service.CourseDomainService;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeNotNull;

/**
 * Live PostgreSQL read-back for {@code acd.course_versions} and {@code acd.course_prerequisites}.
 * Uses Academic Admin (acd03.write/manage) — COLLEGE_ADMIN is view-only on ACD under V1.1.
 * Skips unless {@code CAMPX_TEST_ENV} and {@code CAMPX_TEST_TENANT_ID} are configured.
 */
public class LivePostgresCourseSatellitePersistenceTest {

    private DatabaseConnectionManager connectionManager;
    private PostgresCourseSatelliteRepository satelliteRepository;
    private UserSecurityContext academicAdminContext;

    private UUID tenantId;
    private UUID collegeId;
    private final List<UUID> createdCourseIds = new ArrayList<>();
    private final List<UUID> createdUserIds = new ArrayList<>();
    private final List<UUID> createdRoleAssignmentIds = new ArrayList<>();
    private final List<UUID> createdDeptIds = new ArrayList<>();
    private final List<UUID> createdOfferingIds = new ArrayList<>();
    private UUID deptId;
    private String previousPersistenceMode;

    @Before
    public void setUp() throws Exception {
        connectionManager = DatabaseConnectionManager.getInstance();
        tenantId = TestEnvironmentGuard.verifySafeStagingTenant(connectionManager);
        satelliteRepository = new PostgresCourseSatelliteRepository(connectionManager);

        try (Connection conn = connectionManager.getConnection()) {
            collegeId = resolveCollegeId(conn);
            deptId = provisionDepartment(conn, "SAT_DEPT_" + randomSuffix(), "Satellite Test Dept");

            UUID academicAdminUserId = UUID.randomUUID();
            provisionAcademicAdmin(conn, academicAdminUserId);
            academicAdminContext = new UserSecurityContext(academicAdminUserId, tenantId, false, "ACADEMIC_ADMIN");
        }
        previousPersistenceMode = System.getProperty("campx.persistence.mode");
        System.setProperty("campx.persistence.mode", "postgres");
    }

    @After
    public void tearDown() {
        if (connectionManager == null) {
            return;
        }
        try (Connection conn = connectionManager.getConnection()) {
            TestEnvironmentGuard.setTenantJwtContext(conn, tenantId);
            for (UUID offeringId : createdOfferingIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.course_offerings WHERE id = ?")) {
                    ps.setObject(1, offeringId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
            }
            for (UUID courseId : createdCourseIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.course_prerequisites WHERE course_id = ? OR prerequisite_course_id = ?")) {
                    ps.setObject(1, courseId);
                    ps.setObject(2, courseId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.course_versions WHERE course_id = ?")) {
                    ps.setObject(1, courseId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.courses WHERE id = ?")) {
                    ps.setObject(1, courseId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
            }
            for (UUID raId : createdRoleAssignmentIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM iam.role_assignments WHERE id = ?")) {
                    ps.setObject(1, raId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
            }
            for (UUID uid : createdUserIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM iam.user_profiles WHERE id = ?")) {
                    ps.setObject(1, uid);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM auth.users WHERE id = ?")) {
                    ps.setObject(1, uid);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
            }
            for (UUID dId : createdDeptIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM core.departments WHERE id = ?")) {
                    ps.setObject(1, dId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
        createdCourseIds.clear();
        createdOfferingIds.clear();
        createdRoleAssignmentIds.clear();
        createdUserIds.clear();
        createdDeptIds.clear();
        if (previousPersistenceMode == null) {
            System.clearProperty("campx.persistence.mode");
        } else {
            System.setProperty("campx.persistence.mode", previousPersistenceMode);
        }
    }

    private UUID provisionCourse(String codeSuffix) throws SQLException {
        UUID id = UUID.randomUUID();
        createdCourseIds.add(id);
        String code = "TEST_SAT_" + codeSuffix + "_" + randomSuffix();
        try (Connection conn = connectionManager.getConnection()) {
            // Privileged fixture seed (pool role); authorization under test uses Academic Admin
            String sql = "INSERT INTO acd.courses "
                    + "(id, tenant_id, department_id, code, name, description, level, credits, status, created_at, updated_at, row_version) "
                    + "VALUES (?, ?, ?, ?, ?, ?, '100', 3.0, 'DRAFT', now(), now(), 1)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, id);
                ps.setObject(2, tenantId);
                ps.setObject(3, deptId);
                ps.setString(4, code);
                ps.setString(5, "Satellite persistence " + codeSuffix);
                ps.setString(6, "Live satellite persistence test course");
                ps.executeUpdate();
            }
        }
        return id;
    }

    @Test
    public void createCourseThenVersionAndPrerequisiteReadBack() throws Exception {
        UUID targetId = provisionCourse("MAIN");
        UUID prereqId = provisionCourse("PRE");

        CourseVersion version = new CourseVersion();
        version.setCourseId(targetId.toString());
        version.setTenantId(tenantId.toString());
        version.setVersionNo(1);
        version.setStatus("DRAFT");
        version.setChangeSummary("Initial syllabus snapshot");
        version.setEffectiveFrom(System.currentTimeMillis());
        version.setSnapshotJson("{\"courseCode\":\"SAT\"}");
        version.setChecksum("CHK-LIVE-1");

        CourseVersion persistedVersion = satelliteRepository.insertVersion(academicAdminContext, version);
        assertNotNull(persistedVersion.getId());

        CoursePrerequisite cp = new CoursePrerequisite();
        cp.setCourseId(targetId.toString());
        cp.setPrerequisiteCourseId(prereqId.toString());
        cp.setTenantId(tenantId.toString());
        cp.setRelationshipType("MANDATORY");
        cp.setMinimumGrade("C");

        CoursePrerequisite persistedPrereq = satelliteRepository.insertPrerequisite(academicAdminContext, cp);
        assertNotNull(persistedPrereq.getId());

        List<CourseVersion> versions = satelliteRepository.listVersionsByCourse(academicAdminContext, targetId.toString());
        assertEquals(1, versions.size());
        assertEquals(1, versions.get(0).getVersionNo());
        assertEquals("Initial syllabus snapshot", versions.get(0).getChangeSummary());

        List<CoursePrerequisite> prerequisites =
                satelliteRepository.listPrerequisitesByCourse(academicAdminContext, targetId.toString());
        assertEquals(1, prerequisites.size());
        assertEquals(prereqId.toString(), prerequisites.get(0).getPrerequisiteCourseId());
        assertEquals("MANDATORY", prerequisites.get(0).getRelationshipType());
    }

    @Test
    public void metadataPoliciesDocumentsCatalogAndOfferingReadBack() throws Exception {
        UUID courseId = provisionCourse("META");

        CourseAttendancePolicy attendance = new CourseAttendancePolicy();
        attendance.setCourseId(courseId.toString());
        attendance.setMinAttendancePercent(80.0);
        satelliteRepository.saveAttendancePolicy(academicAdminContext, attendance);

        CourseEvaluationPolicy evaluation = new CourseEvaluationPolicy();
        evaluation.setCourseId(courseId.toString());
        evaluation.setInternalWeightage(30.0);
        evaluation.setExternalWeightage(70.0);
        evaluation.setTotalCredits(3.0);
        satelliteRepository.saveEvaluationPolicy(academicAdminContext, evaluation);

        CourseDocument document = new CourseDocument();
        document.setCourseId(courseId.toString());
        document.setDocType("SYLLABUS");
        document.setTitle("Live Syllabus");
        document.setFileUrl("s3://campx-docs/courses/" + courseId + "/syllabus.pdf");
        CourseDocument savedDoc = satelliteRepository.addCourseDocument(academicAdminContext, document);
        assertNotNull(savedDoc.getId());

        Optional<CourseAttendancePolicy> attRead = satelliteRepository.getAttendancePolicy(academicAdminContext,
                courseId.toString());
        assertTrue(attRead.isPresent());
        assertEquals(80.0, attRead.get().getMinAttendancePercent(), 0.001);

        Optional<CourseEvaluationPolicy> evalRead = satelliteRepository.getEvaluationPolicy(academicAdminContext,
                courseId.toString());
        assertTrue(evalRead.isPresent());
        assertEquals(30.0, evalRead.get().getInternalWeightage(), 0.001);

        List<CourseDocument> docs = satelliteRepository.listCourseDocuments(academicAdminContext, courseId.toString());
        assertEquals(1, docs.size());
        assertEquals("Live Syllabus", docs.get(0).getTitle());

        try (Connection conn = connectionManager.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE acd.courses SET status = 'ACTIVE', updated_at = now() WHERE id = ?")) {
                ps.setObject(1, courseId);
                ps.executeUpdate();
            }
        }

        PostgresCourseRepository courseRepository = new PostgresCourseRepository(connectionManager);
        List<Course> activeCourses = courseRepository.listCourses(academicAdminContext, null);
        boolean activeListed = false;
        for (Course listed : activeCourses) {
            if (courseId.toString().equals(listed.getId()) && "ACTIVE".equalsIgnoreCase(listed.getStatus())) {
                activeListed = true;
                break;
            }
        }
        assertTrue("ACTIVE course must appear in repository list for catalog projection", activeListed);

        CourseDomainService domainService = new CourseDomainService(courseRepository, satelliteRepository);
        List<CourseCatalogItem> catalog = domainService.getPublishedCatalog(academicAdminContext);
        boolean inCatalog = false;
        for (CourseCatalogItem item : catalog) {
            if (courseId.toString().equals(item.getCourseId())) {
                inCatalog = true;
                break;
            }
        }
        assertTrue("Published catalog must include ACTIVE course", inCatalog);

        UUID termId = resolveCalendarTermId();
        assumeNotNull("No acd.calendar_terms row for tenant; skipping offering persistence assertion", termId);
        CourseBatchOffering offering = new CourseBatchOffering();
        offering.setCourseId(courseId.toString());
        offering.setTerm(termId.toString());
        offering.setStatus("UPCOMING");
        CourseBatchOffering persistedOffering = satelliteRepository.insertOffering(
                academicAdminContext, collegeId, offering);
        createdOfferingIds.add(UUID.fromString(persistedOffering.getId()));
        assertEquals("UPCOMING", persistedOffering.getStatus());

        List<CourseBatchOffering> offerings = satelliteRepository.listOfferingsByCourse(
                academicAdminContext, courseId.toString());
        assertEquals(1, offerings.size());
        assertEquals("UPCOMING", offerings.get(0).getStatus());
    }

    private UUID resolveCalendarTermId() throws SQLException {
        try (Connection conn = connectionManager.getConnection()) {
            String sql = "SELECT id FROM acd.calendar_terms WHERE tenant_id = ? AND deleted_at IS NULL "
                    + "ORDER BY created_at ASC LIMIT 1";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, tenantId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return (UUID) rs.getObject("id");
                    }
                }
            }
        }
        return null;
    }

    private void provisionAcademicAdmin(Connection conn, UUID userId) throws SQLException {
        UUID raId = UUID.randomUUID();
        createdRoleAssignmentIds.add(raId);
        createdUserIds.add(userId);

        try (PreparedStatement userPs = conn.prepareStatement(
                "INSERT INTO auth.users (id, email) VALUES (?, ?) ON CONFLICT (id) DO NOTHING")) {
            userPs.setObject(1, userId);
            userPs.setString(2, "sat_admin_" + userId.toString().substring(0, 8) + "@campx.test");
            userPs.executeUpdate();
        }

        UUID roleId = resolveRoleId(conn, "ACADEMIC_ADMIN");
        try (PreparedStatement profPs = conn.prepareStatement(
                "INSERT INTO iam.user_profiles (id, tenant_id, college_id, department_id, email, full_name, status, created_at, updated_at, row_version) "
                        + "VALUES (?, ?, ?, NULL, ?, ?, 'ACTIVE', now(), now(), 1) ON CONFLICT (id) DO NOTHING")) {
            profPs.setObject(1, userId);
            profPs.setObject(2, tenantId);
            profPs.setObject(3, collegeId);
            profPs.setString(4, "sat_admin_" + userId.toString().substring(0, 8) + "@campx.test");
            profPs.setString(5, "Satellite Academic Admin");
            profPs.executeUpdate();
        }

        try (PreparedStatement raPs = conn.prepareStatement(
                "INSERT INTO iam.role_assignments (id, tenant_id, user_id, role_id, college_id, department_id, created_at, updated_at, row_version) "
                        + "VALUES (?, ?, ?, ?, ?, NULL, now(), now(), 1)")) {
            raPs.setObject(1, raId);
            raPs.setObject(2, tenantId);
            raPs.setObject(3, userId);
            raPs.setObject(4, roleId);
            raPs.setObject(5, collegeId);
            raPs.executeUpdate();
        }
    }

    private UUID provisionDepartment(Connection conn, String code, String name) throws SQLException {
        UUID id = UUID.randomUUID();
        createdDeptIds.add(id);
        String sql = "INSERT INTO core.departments (id, tenant_id, college_id, code, name, status, created_at, updated_at, row_version) "
                + "VALUES (?, ?, ?, ?, ?, 'ACTIVE', now(), now(), 1)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, id);
            ps.setObject(2, tenantId);
            ps.setObject(3, collegeId);
            ps.setString(4, code);
            ps.setString(5, name);
            ps.executeUpdate();
        }
        return id;
    }

    private UUID resolveCollegeId(Connection conn) throws SQLException {
        String sql = "SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY created_at ASC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return (UUID) rs.getObject("id");
                }
            }
        }
        throw new IllegalStateException("No college found in tenant " + tenantId);
    }

    private UUID resolveRoleId(Connection conn, String roleCode) throws SQLException {
        String sql = "SELECT id FROM iam.roles WHERE code = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, roleCode);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return (UUID) rs.getObject("id");
                }
            }
        }
        throw new IllegalStateException("Role code not found in iam.roles: " + roleCode);
    }

    private static String randomSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }
}
