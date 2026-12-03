package com.campx.cadm.directory;

import com.campx.cadm.directory.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import org.junit.After;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.*;

public class CollegeScopeGuardTest {

    private final String userId = UUID.randomUUID().toString();
    private final String tenantId = UUID.randomUUID().toString();
    private final String collegeId = UUID.randomUUID().toString();

    @After
    public void cleanup() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
    }

    @Test
    public void emptyAllowlistDeniesAllowlistedRoles() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("");
        try {
            CollegeScopeGuard.resolve(userId, tenantId, collegeId, "COLLEGE_ADMIN", null);
            fail("Expected empty allowlist to deny");
        } catch (CollegeScopeGuard.ScopeException ex) {
            assertEquals("CADM04_ALLOWLIST_EMPTY", ex.getErrorCode());
        }
    }

    @Test
    public void refusesInstitutionAdminAndAuditorAndOutOfAllowlistRoles() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R10,R31");
        String[] denied = {"R03", "INSTITUTION_ADMIN", "R28", "AUDITOR", "R07", "DEAN", "R34", "R35", "R38", "R39"};
        for (String role : denied) {
            try {
                CollegeScopeGuard.resolve(userId, tenantId, collegeId, role, null);
                fail("Expected role " + role + " to be refused");
            } catch (CollegeScopeGuard.ScopeException expected) {
                assertNotNull(expected.getErrorCode());
            }
        }
    }

    @Test
    public void rejectsForgedClientCollegeId() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R10,R31");
        String otherCollege = UUID.randomUUID().toString();
        try {
            CollegeScopeGuard.resolve(userId, tenantId, collegeId, "R04", otherCollege);
            fail("Expected forged collegeId to be rejected");
        } catch (CollegeScopeGuard.ScopeException ex) {
            assertEquals("CADM04_SCOPE_VIOLATION", ex.getErrorCode());
        }
    }

    @Test
    public void acceptsVerifiedCollegeAndV1AllowlistRole() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R10,R31");
        CollegeScopeGuard.Scope scope = CollegeScopeGuard.resolve(userId, tenantId, collegeId, "REGISTRAR", collegeId);
        assertEquals("R31", scope.roleCode);
        assertEquals(UUID.fromString(collegeId), scope.collegeId);
    }
}
