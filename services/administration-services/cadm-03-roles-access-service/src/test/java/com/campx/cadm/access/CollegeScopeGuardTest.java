package com.campx.cadm.access;

import com.campx.cadm.access.security.Cadm03PermissionMatrix;
import com.campx.cadm.access.security.CollegeScopeGuard;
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
                USER, TENANT, COLLEGE, "R04", null);
        Assert.assertEquals(UUID.fromString(COLLEGE), scope.collegeId);
    }

    @Test
    public void r08HodIsRefused() {
        try {
            CollegeScopeGuard.resolve(USER, TENANT, COLLEGE, "R08", null);
            Assert.fail("expected R08 refusal");
        } catch (CollegeScopeGuard.ScopeException ex) {
            Assert.assertEquals("CADM03_R08_REFUSED", ex.getCode());
        }
        try {
            CollegeScopeGuard.resolve(USER, TENANT, COLLEGE, "HOD", null);
            Assert.fail("expected HOD refusal");
        } catch (CollegeScopeGuard.ScopeException ex) {
            Assert.assertEquals("CADM03_R08_REFUSED", ex.getCode());
        }
    }

    @Test
    public void r08HasNoPermissionKeysInOfflineMatrix() {
        Assert.assertTrue(Cadm03PermissionMatrix.keysFor("R08").isEmpty());
        Assert.assertFalse(Cadm03PermissionMatrix.canView("R08"));
    }

    @Test
    public void forgedClientCollegeIsRefused() {
        try {
            CollegeScopeGuard.resolve(USER, TENANT, COLLEGE, "R04", OTHER);
            Assert.fail("expected scope violation");
        } catch (CollegeScopeGuard.ScopeException ex) {
            Assert.assertEquals("CADM03_SCOPE_VIOLATION", ex.getCode());
        }
    }

    @Test
    public void r03IsRefused() {
        try {
            CollegeScopeGuard.resolve(USER, TENANT, COLLEGE, "R03", null);
            Assert.fail("expected R03 refuse");
        } catch (CollegeScopeGuard.ScopeException ex) {
            Assert.assertEquals("CADM03_R03_REFUSED", ex.getCode());
        }
    }
}