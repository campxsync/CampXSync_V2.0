package com.campx.academic.course.repository;

import com.campx.academic.course.config.DatabaseConnectionManager;
import com.campx.academic.course.config.TestEnvironmentGuard;
import com.campx.academic.course.security.UserSecurityContext;
import org.junit.Before;
import org.junit.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

/**
 * Live PostgreSQL tests for HOD department-scope derivation (D-02 Option 1).
 * Uses the DEV synthetic HOD seed (D-04) when present; otherwise skips cleanly.
 * Plain language: Head of Department (HOD / R08) headed departments via head_employee_id.
 */
public class PostgresHodDepartmentScopeTest {

    private static final UUID COLLEGE_ID = UUID.fromString("a0000000-0000-0000-0000-000000000002");
    private static final UUID HOD_PROFILE = UUID.fromString("c08a0000-0000-4000-8000-000000000008");
    private static final UUID DEPT_OWN = UUID.fromString("c08a0000-0000-4000-8000-0000000000d1");

    private DatabaseConnectionManager connectionManager;
    private PostgresCourseRepository repository;
    private UUID tenantId;
    private boolean seedPresent;

    @Before
    public void setUp() throws Exception {
        connectionManager = DatabaseConnectionManager.getInstance();
        tenantId = TestEnvironmentGuard.verifySafeStagingTenant(connectionManager);
        repository = new PostgresCourseRepository(connectionManager);
        seedPresent = false;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT 1 FROM core.departments d "
                             + "INNER JOIN hrm.employees e ON e.id = d.head_employee_id AND e.deleted_at IS NULL "
                             + "INNER JOIN iam.user_profiles up ON up.person_id = e.person_id AND up.deleted_at IS NULL "
                             + "WHERE d.id = ? AND up.id = ? AND d.deleted_at IS NULL")) {
            ps.setObject(1, DEPT_OWN);
            ps.setObject(2, HOD_PROFILE);
            try (ResultSet rs = ps.executeQuery()) {
                seedPresent = rs.next();
            }
        } catch (Exception e) {
            seedPresent = false;
        }
    }

    @Test
    public void headWithMatchingPersonReturnsDepartmentId() {
        assumeTrue("D-04 synthetic HOD seed required", seedPresent);
        UserSecurityContext ctx = new UserSecurityContext(HOD_PROFILE, tenantId);
        List<UUID> ids = repository.listHodDepartmentIds(ctx, COLLEGE_ID);
        assertTrue(ids.contains(DEPT_OWN));
    }

    @Test
    public void noHeadReturnsEmpty() {
        assumeTrue("D-04 synthetic HOD seed required", seedPresent);
        UserSecurityContext ctx = new UserSecurityContext(UUID.randomUUID(), tenantId);
        assertTrue(repository.listHodDepartmentIds(ctx, COLLEGE_ID).isEmpty());
    }

    @Test
    public void otherTenantOrCollegeReturnsEmpty() {
        assumeTrue("D-04 synthetic HOD seed required", seedPresent);
        UserSecurityContext otherTenant = new UserSecurityContext(HOD_PROFILE, UUID.randomUUID());
        assertTrue(repository.listHodDepartmentIds(otherTenant, COLLEGE_ID).isEmpty());
        UserSecurityContext okTenant = new UserSecurityContext(HOD_PROFILE, tenantId);
        assertTrue(repository.listHodDepartmentIds(okTenant, UUID.randomUUID()).isEmpty());
    }

    @Test
    public void matchingHeadDoesNotLeakWrongCollege() {
        assumeTrue("D-04 synthetic HOD seed required", seedPresent);
        UserSecurityContext ctx = new UserSecurityContext(HOD_PROFILE, tenantId);
        List<UUID> ids = repository.listHodDepartmentIds(ctx, COLLEGE_ID);
        assertEquals(1, ids.size());
        assertEquals(DEPT_OWN, ids.get(0));
    }

    @Test
    public void strangerProfileSeesEmptyEvenWhenSeedExists() {
        assumeTrue("D-04 synthetic HOD seed required", seedPresent);
        // Stable profile that is not head of CADM02_HOD_CS
        UUID stranger = UUID.fromString("c08a0000-0000-4000-8000-0000000000e2");
        UserSecurityContext ctx = new UserSecurityContext(stranger, tenantId);
        assertTrue(repository.listHodDepartmentIds(ctx, COLLEGE_ID).isEmpty());
    }
}
