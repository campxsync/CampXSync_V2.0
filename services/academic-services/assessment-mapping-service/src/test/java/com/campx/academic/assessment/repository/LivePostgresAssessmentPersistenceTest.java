package com.campx.academic.assessment.repository;

import com.campx.academic.assessment.config.DatabaseConnectionManager;
import com.campx.academic.assessment.model.AssessmentModels.AssessmentStructure;
import com.campx.academic.assessment.security.AssessmentResourceType;
import com.campx.academic.assessment.security.UserSecurityContext;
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

/** Live PostgreSQL read-back for {@code acd.assessment_structures} on DEV. */
public class LivePostgresAssessmentPersistenceTest {

    private DatabaseConnectionManager connectionManager;
    private PostgresAssessmentRepository repository;
    private UserSecurityContext academicAdminContext;
    private UUID tenantId;
    private UUID collegeId;
    private final List<UUID> createdIds = new ArrayList<>();
    private final List<UUID> createdUserIds = new ArrayList<>();
    private final List<UUID> createdRoleAssignmentIds = new ArrayList<>();

    @Before
    public void setUp() throws Exception {
        assumeTrue(System.getenv("CAMPX_TEST_ENV") != null);
        assumeTrue(System.getenv("CAMPX_TEST_TENANT_ID") != null);
        assumeTrue(System.getenv("SUPABASE_JDBC_URL") != null);
        String jdbc = System.getenv("SUPABASE_JDBC_URL");
        String user = System.getenv("SUPABASE_USER");
        if (user == null) user = System.getenv("CAMPX_DB_USER");
        String identity = (jdbc != null ? jdbc : "") + " " + (user != null ? user : "");
        assumeTrue(identity.contains("azulbaxszsqxymqmlwfe"));
        assumeTrue(!identity.contains("ekspahbsbwdpraaqfqui"));
        assumeTrue(!identity.contains("kpwdvvcschankgggitnj"));

        tenantId = UUID.fromString(System.getenv("CAMPX_TEST_TENANT_ID").trim());
        connectionManager = DatabaseConnectionManager.getInstance();
        repository = new PostgresAssessmentRepository(connectionManager);

        try (Connection conn = connectionManager.getConnection()) {
            collegeId = resolveCollegeId(conn);
            UUID uid = UUID.randomUUID();
            provisionAcademicAdmin(conn, uid);
            academicAdminContext = new UserSecurityContext(uid, tenantId, false, "ACADEMIC_ADMIN");
        }
        System.setProperty("campx.persistence.mode", "postgres");
    }

    @After
    public void tearDown() {
        if (connectionManager == null) return;
        try (Connection conn = connectionManager.getConnection()) {
            for (UUID id : createdIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.assessment_components WHERE structure_id = ?")) {
                    ps.setObject(1, id);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.assessment_structures WHERE id = ?")) {
                    ps.setObject(1, id);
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
    public void createAndReadBackAssessment() {
        AssessmentStructure payload = new AssessmentStructure();
        payload.setAssessmentCode("WAVB-ASM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        payload.setAssessmentName("Wave B Live Assessment");
        payload.setSubjectId("a0000000-0000-0000-0000-000000000038");
        payload.setTotalMarks(100);

        AssessmentStructure created = repository.createStructure(academicAdminContext, payload);
        assertNotNull(created.getId());
        createdIds.add(UUID.fromString(created.getId()));

        Optional<AssessmentStructure> found = repository.findById(academicAdminContext, created.getId());
        assertTrue(found.isPresent());
        assertEquals(created.getAssessmentCode(), found.get().getAssessmentCode());
    }

    @Test
    public void gAuth02RejectsTimetableResourceType() throws Exception {
        try {
            academicAdminContext.requireAssessmentFamilyPermission(
                    connectionManager.getConnection(), "acd09.write", AssessmentResourceType.TIMETABLE);
            fail("TIMETABLE must be rejected");
        } catch (com.campx.academic.assessment.exception.AssessmentSecurityException e) {
            assertEquals("ACD9_WRONG_RESOURCE_TYPE", e.getErrorCode());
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
        throw new IllegalStateException("No college");
    }

    private void provisionAcademicAdmin(Connection conn, UUID userId) throws SQLException {
        createdUserIds.add(userId);
        UUID raId = UUID.randomUUID();
        createdRoleAssignmentIds.add(raId);
        try (PreparedStatement userPs = conn.prepareStatement(
                "INSERT INTO auth.users (id, email) VALUES (?, ?) ON CONFLICT (id) DO NOTHING")) {
            userPs.setObject(1, userId);
            userPs.setString(2, "asm_admin_" + userId.toString().substring(0, 8) + "@campx.test");
            userPs.executeUpdate();
        }
        UUID roleId;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM iam.roles WHERE code = 'ACADEMIC_ADMIN' LIMIT 1")) {
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new IllegalStateException("role missing");
                roleId = (UUID) rs.getObject("id");
            }
        }
        try (PreparedStatement profPs = conn.prepareStatement(
                "INSERT INTO iam.user_profiles (id, tenant_id, college_id, department_id, email, full_name, status, created_at, updated_at, row_version) "
                        + "VALUES (?, ?, ?, NULL, ?, ?, 'ACTIVE', now(), now(), 1) ON CONFLICT (id) DO NOTHING")) {
            profPs.setObject(1, userId);
            profPs.setObject(2, tenantId);
            profPs.setObject(3, collegeId);
            profPs.setString(4, "asm_admin_" + userId.toString().substring(0, 8) + "@campx.test");
            profPs.setString(5, "Assessment Academic Admin");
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
