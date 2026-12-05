package com.campx.academic.subject.repository;

import com.campx.academic.subject.config.DatabaseConfig;
import com.campx.academic.subject.config.DatabaseConnectionManager;
import com.campx.academic.subject.model.SubjectModels.*;
import com.campx.academic.subject.security.UserSecurityContext;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Live PostgreSQL persistence for ACD-03 subject master and satellite tables.
 * Gated by {@code -Dcampx.approve.acd04.write=true}.
 * Provisions a tenant-scoped Academic Admin (acd04.write) — COLLEGE_ADMIN is view-only on ACD.
 */
public class LivePostgresSubjectPersistenceTest {

    public static final String APPROVAL_TOKEN = "APPROVE-ACD04-LIVE-PERSISTENCE-TEST";
    public static final String APPROVED_DEV_REF = "azulbaxszsqxymqmlwfe";
    public static final UUID TEST_TENANT_ID = UUID.fromString("a0000000-0000-0000-0000-000000000001");

    private static HikariDataSource dataSource;
    private static DatabaseConnectionManager connectionManager;

    @BeforeClass
    public static void setUp() {
        dataSource = createDevDataSource();
        if (dataSource != null) {
            connectionManager = new DatabaseConnectionManager(dataSource);
        }
    }

    @AfterClass
    public static void tearDown() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
        DatabaseConnectionManager.resetInstance();
    }

    private static HikariDataSource createDevDataSource() {
        DatabaseConfig config = DatabaseConfig.load();
        if (config.getJdbcUrl() == null || config.getUsername() == null || config.getPassword() == null) {
            return null;
        }
        String jdbcUrl = config.getJdbcUrl();
        if (jdbcUrl.contains("ekspahbsbwdpraaqfqui") || jdbcUrl.contains("kpwdvvcschankgggitnj")) {
            return null;
        }
        if (!jdbcUrl.contains(APPROVED_DEV_REF) && !jdbcUrl.contains("azulbaxszsqxymqmlwfe")) {
            String host = System.getenv("SUPABASE_PROJECT_REF");
            if (host != null && !APPROVED_DEV_REF.equals(host)) {
                return null;
            }
        }
        if (jdbcUrl != null && !jdbcUrl.contains("prepareThreshold")) {
            jdbcUrl = jdbcUrl.contains("?") ? jdbcUrl + "&prepareThreshold=0" : jdbcUrl + "?prepareThreshold=0";
        }
        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(jdbcUrl);
        hikari.setUsername(config.getUsername());
        hikari.setPassword(config.getPassword());
        hikari.setDriverClassName("org.postgresql.Driver");
        hikari.setMaximumPoolSize(2);
        hikari.setPoolName("Live-Subject-Persistence-Pool");
        return new HikariDataSource(hikari);
    }

    @Test
    public void liveSubjectVersionPrerequisiteEquivalenceReadBackAndRollback() throws Exception {
        boolean isApproved = Boolean.getBoolean("campx.approve.acd04.write")
                || APPROVAL_TOKEN.equals(System.getProperty("campx.approval.token"));

        if (!isApproved) {
            System.out.println("=== LIVE SUBJECT PERSISTENCE TEST GATED ===");
            System.out.println("Target ref: " + APPROVED_DEV_REF);
            System.out.println("Authorize with -Dcampx.approve.acd04.write=true");
            return;
        }

        assertNotNull("Database must be configured for live test", connectionManager);

        UUID tenantId = TEST_TENANT_ID;
        List<UUID> createdSubjectIds = new ArrayList<>();
        List<UUID> createdUserIds = new ArrayList<>();
        List<UUID> createdRoleAssignmentIds = new ArrayList<>();
        List<UUID> createdDeptIds = new ArrayList<>();

        try (Connection seedConn = dataSource.getConnection()) {
            try (Statement stmt = seedConn.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT current_database()")) {
                assertTrue(rs.next());
                System.out.println("Live DB: " + rs.getString(1));
            }

            UUID collegeId = resolveCollegeId(seedConn, tenantId);
            UUID deptId = provisionDepartment(seedConn, tenantId, collegeId, createdDeptIds);
            UUID academicAdminUserId = UUID.randomUUID();
            provisionAcademicAdmin(seedConn, tenantId, collegeId, academicAdminUserId,
                    createdUserIds, createdRoleAssignmentIds);

            UserSecurityContext ctx = new UserSecurityContext(academicAdminUserId, tenantId, "ACADEMIC_ADMIN");
            PostgresSubjectRepository subjectRepository = new PostgresSubjectRepository(connectionManager);
            PostgresSubjectSatelliteRepository satelliteRepository = new PostgresSubjectSatelliteRepository(connectionManager);

            String codeSuffix = Integer.toHexString((int) (System.nanoTime() & 0xfffffff));
            Subject subjectA = new Subject();
            subjectA.setSubjectCode("LIVE-SUB-A-" + codeSuffix);
            subjectA.setName("Live Subject A");
            subjectA.setCredits(3);
            subjectA.setContactHours(45);
            subjectA.setSubjectType("THEORY");
            subjectA.setStatus(SubjectStatus.ACTIVE);
            subjectA.setTenantId(tenantId.toString());
            subjectA.setDepartmentId(deptId.toString());

            Subject subjectB = new Subject();
            subjectB.setSubjectCode("LIVE-SUB-B-" + codeSuffix);
            subjectB.setName("Live Subject B");
            subjectB.setCredits(3);
            subjectB.setContactHours(45);
            subjectB.setSubjectType("THEORY");
            subjectB.setStatus(SubjectStatus.ACTIVE);
            subjectB.setTenantId(tenantId.toString());
            subjectB.setDepartmentId(deptId.toString());

            // Privileged fixture seed for master rows (pool role); satellites under Academic Admin RLS
            UUID idA = provisionSubject(seedConn, tenantId, deptId, subjectA.getSubjectCode(), subjectA.getName(), createdSubjectIds);
            UUID idB = provisionSubject(seedConn, tenantId, deptId, subjectB.getSubjectCode(), subjectB.getName(), createdSubjectIds);
            subjectA.setId(idA.toString());
            subjectB.setId(idB.toString());

            SubjectVersion draft = new SubjectVersion();
            draft.setChangeSummary("Live draft");
            draft.setCredits(4);
            draft.setContactHours(60);
            SubjectVersion version = satelliteRepository.createVersion(ctx, idA.toString(), draft);
            assertEquals(1, version.getVersionNo());

            SubjectPrerequisite prereq = new SubjectPrerequisite();
            prereq.setSubjectId(idA.toString());
            prereq.setPrerequisiteSubjectId(idB.toString());
            prereq.setRelationshipType(RelationshipType.PREREQUISITE);
            prereq.setMinimumGrade("C");
            SubjectPrerequisite savedPrereq = satelliteRepository.addPrerequisite(ctx, prereq);
            assertNotNull(savedPrereq.getId());

            SubjectEquivalence eq = new SubjectEquivalence();
            eq.setSourceSubjectId(idA.toString());
            eq.setTargetSubjectId(idB.toString());
            eq.setEquivalenceType("DIRECT_SUBSTITUTION");
            eq.setTransferMultiplier(1.0);
            SubjectEquivalence savedEq = satelliteRepository.addEquivalence(ctx, eq);
            assertNotNull(savedEq.getId());

            Subject readBack = subjectRepository.findById(ctx, idA.toString()).orElse(null);
            assertNotNull(readBack);
            assertEquals(subjectA.getSubjectCode(), readBack.getSubjectCode());

            List<SubjectVersion> versions = satelliteRepository.listVersions(ctx, idA.toString());
            assertEquals(1, versions.size());

            List<SubjectPrerequisite> prereqs = satelliteRepository.listPrerequisitesForSubject(ctx, idA.toString());
            assertEquals(1, prereqs.size());

            List<SubjectEquivalence> equivs = satelliteRepository.listEquivalences(ctx, idA.toString());
            assertFalse(equivs.isEmpty());

            UUID foreignTenant = UUID.fromString("b0000000-0000-0000-0000-000000000002");
            UserSecurityContext foreignCtx = new UserSecurityContext(academicAdminUserId, foreignTenant, "ACADEMIC_ADMIN");
            assertFalse(subjectRepository.findById(foreignCtx, idA.toString()).isPresent());
        } finally {
            cleanup(createdSubjectIds, createdRoleAssignmentIds, createdUserIds, createdDeptIds, tenantId);
        }
    }

    private void cleanup(List<UUID> subjectIds, List<UUID> roleAssignmentIds, List<UUID> userIds,
                         List<UUID> deptIds, UUID tenantId) {
        if (dataSource == null) {
            return;
        }
        try (Connection conn = dataSource.getConnection()) {
            setTenantJwt(conn, tenantId);
            for (UUID sid : subjectIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.subject_equivalencies WHERE subject_id = ? OR equivalent_subject_id = ?")) {
                    ps.setObject(1, sid);
                    ps.setObject(2, sid);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.subject_prerequisites WHERE subject_id = ? OR prerequisite_subject_id = ?")) {
                    ps.setObject(1, sid);
                    ps.setObject(2, sid);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.subject_versions WHERE subject_id = ?")) {
                    ps.setObject(1, sid);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM acd.subjects WHERE id = ?")) {
                    ps.setObject(1, sid);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
            }
            for (UUID raId : roleAssignmentIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM iam.role_assignments WHERE id = ?")) {
                    ps.setObject(1, raId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
            }
            for (UUID uid : userIds) {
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
            for (UUID dId : deptIds) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM core.departments WHERE id = ?")) {
                    ps.setObject(1, dId);
                    ps.executeUpdate();
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }

    private static void setTenantJwt(Connection conn, UUID tenantId) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("SET LOCAL ROLE authenticated");
        } catch (SQLException ignored) {
            // pool role may not support SET ROLE; continue with service role deletes
        }
        String claims = "{\"sub\":\"00000000-0000-0000-0000-000000000001\",\"role\":\"authenticated\","
                + "\"tenant_id\":\"" + tenantId + "\"}";
        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('request.jwt.claims', ?, true)")) {
            ps.setString(1, claims);
            ps.execute();
        } catch (SQLException ignored) {}
    }

    private UUID provisionSubject(Connection conn, UUID tenantId, UUID deptId, String code, String name,
                                  List<UUID> created) throws SQLException {
        UUID id = UUID.randomUUID();
        created.add(id);
        String sql = "INSERT INTO acd.subjects "
                + "(id, tenant_id, department_id, code, name, subject_type, credits, lecture_hours, status, created_at, updated_at, row_version) "
                + "VALUES (?, ?, ?, ?, ?, 'THEORY', 3.0, 45, 'ACTIVE', now(), now(), 1)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, id);
            ps.setObject(2, tenantId);
            ps.setObject(3, deptId);
            ps.setString(4, code);
            ps.setString(5, name);
            ps.executeUpdate();
        }
        return id;
    }

    private void provisionAcademicAdmin(Connection conn, UUID tenantId, UUID collegeId, UUID userId,
                                        List<UUID> createdUsers, List<UUID> createdRas) throws SQLException {
        UUID raId = UUID.randomUUID();
        createdUsers.add(userId);
        createdRas.add(raId);

        try (PreparedStatement userPs = conn.prepareStatement(
                "INSERT INTO auth.users (id, email) VALUES (?, ?) ON CONFLICT (id) DO NOTHING")) {
            userPs.setObject(1, userId);
            userPs.setString(2, "subj_admin_" + userId.toString().substring(0, 8) + "@campx.test");
            userPs.executeUpdate();
        }

        UUID roleId = resolveRoleId(conn, "ACADEMIC_ADMIN");
        try (PreparedStatement profPs = conn.prepareStatement(
                "INSERT INTO iam.user_profiles (id, tenant_id, college_id, department_id, email, full_name, status, created_at, updated_at, row_version) "
                        + "VALUES (?, ?, ?, NULL, ?, ?, 'ACTIVE', now(), now(), 1) ON CONFLICT (id) DO NOTHING")) {
            profPs.setObject(1, userId);
            profPs.setObject(2, tenantId);
            profPs.setObject(3, collegeId);
            profPs.setString(4, "subj_admin_" + userId.toString().substring(0, 8) + "@campx.test");
            profPs.setString(5, "Subject Academic Admin");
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

    private UUID provisionDepartment(Connection conn, UUID tenantId, UUID collegeId, List<UUID> created)
            throws SQLException {
        UUID id = UUID.randomUUID();
        created.add(id);
        String code = "SUB_DEPT_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        String sql = "INSERT INTO core.departments (id, tenant_id, college_id, code, name, status, created_at, updated_at, row_version) "
                + "VALUES (?, ?, ?, ?, ?, 'ACTIVE', now(), now(), 1)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, id);
            ps.setObject(2, tenantId);
            ps.setObject(3, collegeId);
            ps.setString(4, code);
            ps.setString(5, "Subject Satellite Test Dept");
            ps.executeUpdate();
        }
        return id;
    }

    private UUID resolveCollegeId(Connection conn, UUID tenantId) throws SQLException {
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
}
