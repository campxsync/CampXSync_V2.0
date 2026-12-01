package com.campx.cadm.users;

import com.campx.cadm.users.security.CollegeScopeGuard;
import org.junit.Assert;
import org.junit.Test;

import java.util.UUID;

public class CollegeScopeGuardTest {
    private static final String USER = "11111111-1111-1111-1111-111111111111";
    private static final String TENANT = "22222222-2222-2222-2222-222222222222";
    private static final String COLLEGE = "33333333-3333-3333-3333-333333333333";
    private static final String OTHER = "44444444-4444-4444-4444-444444444444";

    @Test
    public void usesVerifiedCollegeOnly() {
        CollegeScopeGuard.Scope scope = CollegeScopeGuard.resolve(
                USER, TENANT, COLLEGE, "R04", null, true);
        Assert.assertEquals(UUID.fromString(COLLEGE), scope.collegeId);
        Assert.assertEquals(UUID.fromString(TENANT), scope.tenantId);
        Assert.assertEquals(UUID.fromString(USER), scope.userId);
    }

    @Test
    public void forgedClientCollegeIsRefused() {
        try {
            CollegeScopeGuard.resolve(USER, TENANT, COLLEGE, "R04", OTHER, true);
            Assert.fail("expected scope violation");
        } catch (CollegeScopeGuard.ScopeException ex) {
            Assert.assertEquals("CADM02_SCOPE_VIOLATION", ex.getCode());
        }
    }

    @Test
    public void matchingClientCollegeIsHarmless() {
        CollegeScopeGuard.Scope scope = CollegeScopeGuard.resolve(
                USER, TENANT, COLLEGE, "COLLEGE_ADMIN", COLLEGE, true);
        Assert.assertEquals(UUID.fromString(COLLEGE), scope.collegeId);
    }

    @Test
    public void r03IsAlwaysRefusedForCadm02() {
        try {
            CollegeScopeGuard.resolve(USER, TENANT, COLLEGE, "R03", null, true);
            Assert.fail("expected R03 refuse after handover");
        } catch (CollegeScopeGuard.ScopeException ex) {
            Assert.assertEquals("CADM02_R03_REFUSED", ex.getCode());
        }
        try {
            CollegeScopeGuard.resolve(USER, TENANT, COLLEGE, "INSTITUTION_ADMIN", null, false);
            Assert.fail("expected R03 refuse before handover");
        } catch (CollegeScopeGuard.ScopeException ex) {
            Assert.assertEquals("CADM02_R03_REFUSED", ex.getCode());
        }
    }

    @Test
    public void missingVerifiedCollegeIsDenied() {
        try {
            CollegeScopeGuard.resolve(USER, TENANT, null, "R04", null, true);
            Assert.fail("expected scope denied");
        } catch (CollegeScopeGuard.ScopeException ex) {
            Assert.assertEquals("CADM02_SCOPE_DENIED", ex.getCode());
        }
    }
}
