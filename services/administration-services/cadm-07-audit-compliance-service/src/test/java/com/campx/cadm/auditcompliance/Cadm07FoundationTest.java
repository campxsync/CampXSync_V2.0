package com.campx.cadm.auditcompliance;

import com.campx.cadm.auditcompliance.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.auditcompliance.audit.DurableAuditWriter;
import com.campx.cadm.auditcompliance.security.Cadm07PermissionMatrix;
import com.campx.cadm.auditcompliance.security.CollegeScopeGuard;
import com.campx.cadm.auditcompliance.security.UserSecurityContext;
import org.junit.After;
import org.junit.Test;

import java.sql.SQLException;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm07FoundationTest {

    @After
    public void cleanup() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        DurableAuditWriter.resetFaults();
    }

    @Test
    public void allowlistDefaultsEmptyAndDeniesEveryone() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("");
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
            assertEquals("CADM07_SCOPE_VIOLATION", ex.getErrorCode());
        }

        try {
            CollegeScopeGuard.resolve(u, t, null, "R04", null, null);
            fail("Expected missing college denial");
        } catch (CollegeScopeGuard.ScopeException ex) {
            assertEquals("CADM07_SCOPE_DENIED", ex.getErrorCode());
        }
    }

    @Test
    public void permissionMatrixMatchesHeldOwnerDecisions() {
        assertTrue(Cadm07PermissionMatrix.allows("R04", Cadm07PermissionMatrix.HISTORY_VIEW_ALL));
        assertTrue(Cadm07PermissionMatrix.allows("R04", Cadm07PermissionMatrix.SEARCH));
        assertTrue(Cadm07PermissionMatrix.allows("R05", Cadm07PermissionMatrix.VIEW));
        assertFalse(Cadm07PermissionMatrix.allows("R05", Cadm07PermissionMatrix.SEARCH));
        assertFalse(Cadm07PermissionMatrix.allows("R05", Cadm07PermissionMatrix.CHECKLIST_VIEW));
        assertFalse(Cadm07PermissionMatrix.allows("R05", Cadm07PermissionMatrix.HISTORY_VIEW_OWN));
        assertFalse(Cadm07PermissionMatrix.allows("R05", Cadm07PermissionMatrix.HISTORY_VIEW_ALL));
        assertTrue(Cadm07PermissionMatrix.allows("R31", Cadm07PermissionMatrix.HISTORY_VIEW_ALL));
        assertTrue(Cadm07PermissionMatrix.allows("R10", Cadm07PermissionMatrix.HISTORY_VIEW_OWN));
        assertFalse(Cadm07PermissionMatrix.allows("R10", Cadm07PermissionMatrix.SEARCH));
        assertFalse(Cadm07PermissionMatrix.allows("R03", Cadm07PermissionMatrix.VIEW));
        assertFalse(Cadm07PermissionMatrix.allows("R28", Cadm07PermissionMatrix.VIEW));
        assertFalse(Cadm07PermissionMatrix.allows("R36", Cadm07PermissionMatrix.VIEW));
    }

    @Test(expected = DurableAuditWriter.AuditUnavailableException.class)
    public void auditFailsClosedWhenUnavailable() throws SQLException {
        DurableAuditWriter.setAuditUnavailableFault(true);
        UserSecurityContext ctx = new UserSecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        DurableAuditWriter.append(null, ctx, ctx.getTenantId(), DurableAuditWriter.ACTION_ACCESS_DENIED, null, "SUCCESS", "test");
    }
}