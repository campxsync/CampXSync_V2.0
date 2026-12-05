package com.campx.academic.curriculum.repository;

import com.campx.academic.curriculum.config.DatabaseConnectionManager;
import com.campx.academic.curriculum.model.CurriculumModels.Curriculum;
import com.campx.academic.curriculum.security.ResourceType;
import com.campx.academic.curriculum.security.UserSecurityContext;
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
import static org.junit.Assume.assumeTrue;

/**
 * Live PostgreSQL read-back for {@code acd.curricula} / versions on DEV azulbaxszsqxymqmlwfe.
 * Skips unless CAMPX_TEST_ENV and JDBC env are configured.
 */
public class LivePostgresCurriculumPersistenceTest {

    private DatabaseConnectionManager connectionManager;
    private PostgresCurriculumRepository repository;
    private UserSecurityContext academicAdminContext;
    private UUID tenantId;
    private UUID collegeId;
    private UUID programId;
    private final List<UUID> createdCurriculumIds = new ArrayList<>();
    private final List<UUID> createdUserIds = new ArrayList<>();
    private final List<UUID> createdRoleAssignmentIds = new ArrayList<>();

    @Before
    public void setUp() throws Exception {
        assumeTrue("CAMPX_TEST_ENV required", System.getenv("CAMPX_TEST_ENV") != null);
        assumeTrue("CAMPX_TEST_TENANT_ID required", System.getenv("CAMPX_TEST_TENANT_ID") != null);
        assumeTrue("SUPABASE_JDBC_URL required", System.getenv("SUPABASE_JDBC_URL") != null);

        String jdbc = System.getenv("SUPABASE_JDBC_URL");
        String user = System.getenv("SUPABASE_USER");
        if (user == null) user = System.getenv("CAMPX_DB_USER");
        String identity = (jdbc != null ? jdbc : "") + " " + (user != null ? user : "");
        assumeTrue("DEV project only", identity.contains("azulbaxszsqxymqmlwfe"));
        assumeTrue("Not production", !identity.contains("ekspahbsbwdpraaqfqui"));
        assumeTrue("Not legacy staging", !identity.contains("kpwdvvcschankgggitnj"));

        tenantId = UUID.fromString(System.getenv("CAMPX_TEST_TENANT_ID").trim());
        connectionManager = DatabaseConnectionManager.getInstance();
        repository = new PostgresCurriculumRepository(connectionManager);

        try (Connection conn = connectionManager.getConnection()) {
            collegeId = resolveCollegeId(conn);
            programId = resolveProgramId(conn);
            UUID academicAdminUserId = UUID.randomUUID();
            provisionAcademicAdmin(conn, academicAdminUserId);
            academicAdminContext = new UserSecurityContext(academicAdminUserId, tenantId, false, "ACADEMIC_ADMIN");
        }
        System.setProperty("campx.persistence.mode", "postgres");
    }

    @After
    public void tearDown() {
        if (connectionManager == null) return;
        try (Connection conn = connectionManager.getConnection()) {
            setServiceRole(conn);
            for (UUID cid : createdCurriculumIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.curriculum_subjects WHERE curriculum_version_id IN "
                                + "(SELECT id FROM acd.curriculum_versions WHERE curriculum_id = ?)")) {
                    ps.setObject(1, cid);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.curriculum_versions WHERE curriculum_id = ?")) {
                    ps.setObject(1, cid);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.curricula WHERE id = ?")) {
                    ps.setObject(1, cid);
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
        } catch (Exception ignored) {}
    }

    @Test
    public void createAndReadBackCurriculum() {
        Curriculum payload = new Curriculum();
        payload.setCourseId(programId.toString());
        payload.setName("Wave B Live Curriculum");
        payload.setAcademicPattern("WAVB-CUR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());

        Curriculum created = repository.createCurriculum(academicAdminContext, payload);
        assertNotNull(created.getId());
        createdCurriculumIds.add(UUID.fromString(created.getId()));
        assertEquals(com.campx.academic.curriculum.model.CurriculumModels.CurriculumStatus.DRAFT, created.getStatus());

        Optional<Curriculum> found = repository.findById(academicAdminContext, created.getId());
        assertTrue(found.isPresent());
        assertEquals(created.getId(), found.get().getId());
        assertEquals(programId.toString(), found.get().getCourseId());
    }

    @Test
    public void gAuth02RejectsCourseResourceType() throws Exception {
        try {
            academicAdminContext.requireCurriculumFamilyPermission(
                    connectionManager.getConnection(), "acd03.write", ResourceType.COURSE);
            fail("COURSE resource type must be rejected");
        } catch (com.campx.academic.curriculum.exception.CurriculumSecurityException e) {
            assertEquals("ACD2_WRONG_RESOURCE_TYPE", e.getErrorCode());
        }
    }

    private void setServiceRole(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', ?, true)")) {
            ps.setString(1, "{\"role\":\"service_role\",\"tenant_id\":\"" + tenantId + "\"}");
            ps.execute();
        }
    }

    private UUID resolveCollegeId(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY created_at ASC LIMIT 1")) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return (UUID) rs.getObject("id");
            }
        }
        throw new IllegalStateException("No college for tenant");
    }

    private UUID resolveProgramId(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM acd.programs WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY created_at ASC LIMIT 1")) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return (UUID) rs.getObject("id");
            }
        }
        throw new IllegalStateException("No program for tenant");
    }

    private void provisionAcademicAdmin(Connection conn, UUID userId) throws SQLException {
        createdUserIds.add(userId);
        UUID raId = UUID.randomUUID();
        createdRoleAssignmentIds.add(raId);

        try (PreparedStatement userPs = conn.prepareStatement(
                "INSERT INTO auth.users (id, email) VALUES (?, ?) ON CONFLICT (id) DO NOTHING")) {
            userPs.setObject(1, userId);
            userPs.setString(2, "curr_admin_" + userId.toString().substring(0, 8) + "@campx.test");
            userPs.executeUpdate();
        }

        UUID roleId;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM iam.roles WHERE code = 'ACADEMIC_ADMIN' LIMIT 1")) {
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new IllegalStateException("ACADEMIC_ADMIN role missing");
                roleId = (UUID) rs.getObject("id");
            }
        }

        try (PreparedStatement profPs = conn.prepareStatement(
                "INSERT INTO iam.user_profiles (id, tenant_id, college_id, department_id, email, full_name, status, created_at, updated_at, row_version) "
                        + "VALUES (?, ?, ?, NULL, ?, ?, 'ACTIVE', now(), now(), 1) ON CONFLICT (id) DO NOTHING")) {
            profPs.setObject(1, userId);
            profPs.setObject(2, tenantId);
            profPs.setObject(3, collegeId);
            profPs.setString(4, "curr_admin_" + userId.toString().substring(0, 8) + "@campx.test");
            profPs.setString(5, "Curriculum Academic Admin");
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
}
