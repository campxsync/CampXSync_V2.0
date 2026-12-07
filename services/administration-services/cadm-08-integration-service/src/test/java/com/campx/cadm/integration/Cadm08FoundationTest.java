package com.campx.cadm.integration;

import com.campx.cadm.integration.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.integration.audit.DurableAuditWriter;
import com.campx.cadm.integration.security.Cadm08PermissionMatrix;
import com.campx.cadm.integration.security.CollegeScopeGuard;
import com.campx.cadm.integration.security.UserSecurityContext;
import org.junit.After;
import org.junit.Test;

import java.sql.SQLException;
import java.util.UUID;

import static org.junit.Assert.*;

/** S0 foundation: allowlist empty-default, trusted college scope, RBAC matrix (US-001..US-010). */
public class Cadm08FoundationTest {

    @After
    public void cleanup() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        DurableAuditWriter.resetFaults();
    }

    @Test
    public void us004_allowlistDefaultsEmptyAndDeniesEveryone() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        System.clearProperty(FirstReleaseAllowlist.PROP_ALLOWLIST);
        assertTrue(FirstReleaseAllowlist.isAllowlistEmpty());
        assertFalse(FirstReleaseAllowlist.isAllowed("R04"));
        assertFalse(FirstReleaseAllowlist.isAllowed("R05"));
        assertFalse(FirstReleaseAllowlist.isAllowed("R31"));
    }

    @Test
    public void us005_trustedScopeRejectsClientWideningAndMissingClaims() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R31");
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
            assertTrue(ex.getErrorCode().contains("SCOPE"));
        }

        try {
            CollegeScopeGuard.resolve(u, t, null, "R04", null, null);
            fail("Expected missing college denial");
        } catch (CollegeScopeGuard.ScopeException ex) {
            assertTrue(ex.getErrorCode().contains("SCOPE"));
        }
    }

    @Test
    public void us003_permissionMatrixMatchesEligibleRolesOnly() {
        assertTrue(Cadm08PermissionMatrix.allows("R04", Cadm08PermissionMatrix.MANAGE));
        assertTrue(Cadm08PermissionMatrix.allows("R04", Cadm08PermissionMatrix.IMPORT));
        assertTrue(Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.VIEW));
        assertTrue("Prompt 7 Option A: Principal (R05) holds cadm08.import",
                Cadm08PermissionMatrix.allows("R05", Cadm08PermissionMatrix.IMPORT));
        assertTrue(Cadm08PermissionMatrix.allows("R31", Cadm08PermissionMatrix.IMPORT));
        assertFalse(Cadm08PermissionMatrix.allows("R08", Cadm08PermissionMatrix.VIEW));
        assertFalse(Cadm08PermissionMatrix.allows("R03", Cadm08PermissionMatrix.VIEW));
        assertFalse(Cadm08PermissionMatrix.allows("R28", Cadm08PermissionMatrix.VIEW));
        assertFalse(Cadm08PermissionMatrix.allows("R27", Cadm08PermissionMatrix.VIEW));
    }

    @Test
    public void us008_apiClientHeld_notOnAllowlistVocabulary() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R31,R27");
        assertFalse("API Client (R27) must not enter effective V1 allowlist",
                FirstReleaseAllowlist.isAllowed("R27"));
    }

    @Test(expected = DurableAuditWriter.AuditUnavailableException.class)
    public void us049_auditFailsClosedWhenUnavailable() throws SQLException {
        DurableAuditWriter.setAuditUnavailableFault(true);
        UserSecurityContext ctx = new UserSecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        DurableAuditWriter.append(null, ctx, ctx.getTenantId(), DurableAuditWriter.ACTION_OVERVIEW, null, "SUCCESS", "test");
    }
}
