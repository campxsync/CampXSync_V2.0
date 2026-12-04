package com.campx.cadm.reporting;

import com.campx.cadm.reporting.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.reporting.audit.DurableAuditWriter;
import com.campx.cadm.reporting.security.Cadm06PermissionMatrix;
import com.campx.cadm.reporting.security.CollegeScopeGuard;
import com.campx.cadm.reporting.security.UserSecurityContext;
import org.junit.After;
import org.junit.Test;

import java.sql.SQLException;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm06FoundationTest {

    @After
    public void cleanup() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        DurableAuditWriter.resetFaults();
    }

    @Test
    public void allowlistDefaultsEmptyAndDeniesEveryone() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        System.clearProperty(FirstReleaseAllowlist.PROP_ALLOWLIST);
        assertTrue(FirstReleaseAllowlist.isAllowlistEmpty());
        assertFalse(FirstReleaseAllowlist.isAllowed("R04"));
        assertFalse(FirstReleaseAllowlist.isAllowed("R05"));
    }

    @Test
    public void trustedScopeRejectsClientWideningAndMissingClaims() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();
        String otherC = UUID.randomUUID().toString();

        CollegeScopeGuard.Scope scope = CollegeScopeGuard.resolve(u, t, c, "R04", null, null);
        assertEquals(UUID.fromString(c), scope.collegeId);

        try {
            CollegeScopeGuard.resolve(u, t, c, "R04", otherC, null);
            fail("Expected cross-college violation");
        } catch (CollegeScopeGuard.ScopeException ex) {
            assertEquals("CADM06_SCOPE_VIOLATION", ex.getErrorCode());
        }

        try {
            CollegeScopeGuard.resolve(u, t, null, "R04", null, null);
            fail("Expected missing college denial");
        } catch (CollegeScopeGuard.ScopeException ex) {
            assertEquals("CADM06_SCOPE_DENIED", ex.getErrorCode());
        }
    }

    @Test
    public void permissionMatrixMatchesRbacV3Row() {
        assertTrue(Cadm06PermissionMatrix.allows("R04", Cadm06PermissionMatrix.MANAGE_COLLEGE_SETTINGS));
        assertTrue(Cadm06PermissionMatrix.allows("R04", Cadm06PermissionMatrix.EXPORT));
        assertTrue(Cadm06PermissionMatrix.allows("R05", Cadm06PermissionMatrix.VIEW));
        assertTrue(Cadm06PermissionMatrix.allows("R05", Cadm06PermissionMatrix.EXPORT));
        assertFalse(Cadm06PermissionMatrix.allows("R05", Cadm06PermissionMatrix.MANAGE_COLLEGE_SETTINGS));
        assertFalse(Cadm06PermissionMatrix.allows("R03", Cadm06PermissionMatrix.VIEW));
        assertFalse(Cadm06PermissionMatrix.allows("R28", Cadm06PermissionMatrix.VIEW));
    }

    @Test(expected = DurableAuditWriter.AuditUnavailableException.class)
    public void auditFailsClosedWhenUnavailable() throws SQLException {
        DurableAuditWriter.setAuditUnavailableFault(true);
        UserSecurityContext ctx = new UserSecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        DurableAuditWriter.append(null, ctx, ctx.getTenantId(), DurableAuditWriter.ACTION_REPORT_RUN, null, "SUCCESS", "test");
    }
}
