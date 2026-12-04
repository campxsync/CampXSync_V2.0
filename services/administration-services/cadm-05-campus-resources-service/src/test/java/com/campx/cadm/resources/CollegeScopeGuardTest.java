package com.campx.cadm.resources;

import com.campx.cadm.resources.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.resources.security.CollegeScopeGuard;
import org.junit.After;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class CollegeScopeGuardTest {

    private static final String USER_ID = UUID.randomUUID().toString();
    private static final String TENANT_ID = UUID.randomUUID().toString();
    private static final String COLLEGE_ID = UUID.randomUUID().toString();

    @After
    public void cleanup() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
    }

    @Test
    public void emptyAllowlistDeniesCollegeAdmin() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("");
        try {
            CollegeScopeGuard.resolve(USER_ID, TENANT_ID, COLLEGE_ID, "R04", null);
            fail("Expected empty allowlist to deny R04");
        } catch (CollegeScopeGuard.ScopeException ex) {
            assertEquals("CADM05_ALLOWLIST_EMPTY", ex.getErrorCode());
        }
    }

    @Test
    public void allowlistedRolesResolveCollegeScope() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        String[] roles = new String[]{"R04", "R05", "R08", "R31", "COLLEGE_ADMIN", "PRINCIPAL", "HOD", "REGISTRAR"};
        for (String role : roles) {
            CollegeScopeGuard.Scope scope = CollegeScopeGuard.resolve(USER_ID, TENANT_ID, COLLEGE_ID, role, COLLEGE_ID);
            assertEquals(COLLEGE_ID, scope.collegeId.toString());
            assertTrue(scope.roleCode.startsWith("R"));
        }
    }

    @Test
    public void allNineDeniedRolesAreRefusedEvenWhenListed() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31,R03,R28,R07,R10,R24,R34,R35,R38,R39");
        String[] denied = new String[]{"R03", "R28", "R07", "R10", "R24", "R34", "R35", "R38", "R39"};
        for (String role : denied) {
            try {
                CollegeScopeGuard.resolve(USER_ID, TENANT_ID, COLLEGE_ID, role, null);
                fail("Expected denied role " + role + " to be refused");
            } catch (CollegeScopeGuard.ScopeException ex) {
                assertTrue(ex.getErrorCode().startsWith("CADM05_"));
            }
        }
    }

    @Test
    public void forgedCrossCollegeIdIsRejected() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04");
        try {
            CollegeScopeGuard.resolve(USER_ID, TENANT_ID, COLLEGE_ID, "R04", UUID.randomUUID().toString());
            fail("Expected cross-college claim to be rejected");
        } catch (CollegeScopeGuard.ScopeException ex) {
            assertEquals("CADM05_SCOPE_VIOLATION", ex.getErrorCode());
        }
    }

    @Test
    public void missingTenantOrCollegeFailsClosed() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04");
        try {
            CollegeScopeGuard.resolve(USER_ID, TENANT_ID, null, "R04", null);
            fail("Expected missing collegeId to fail closed");
        } catch (CollegeScopeGuard.ScopeException ex) {
            assertEquals("CADM05_SCOPE_DENIED", ex.getErrorCode());
        }
    }
}
