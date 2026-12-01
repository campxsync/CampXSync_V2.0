package com.campx.cadm.users;

import com.campx.cadm.users.security.Cadm02PermissionDeniedException;
import com.campx.cadm.users.security.Cadm02PermissionMatrix;
import com.campx.cadm.users.security.CollegeScopeGuard;
import com.campx.cadm.users.service.Cadm02DomainService;
import org.junit.Assert;
import org.junit.Test;

import java.util.UUID;

public class Cadm02ReadOnlyAccessTest {

    private static final UUID USER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID TENANT = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID COLLEGE = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Test
    public void readOnlyActorsHaveNoManageKey() {
        Assert.assertTrue(Cadm02PermissionMatrix.isReadOnlyActor("R05"));
        Assert.assertTrue(Cadm02PermissionMatrix.isReadOnlyActor("R31"));
        Assert.assertTrue(Cadm02PermissionMatrix.isReadOnlyActor("REGISTRAR"));
        Assert.assertTrue(Cadm02PermissionMatrix.isLimitedViewActor("R08"));
        Assert.assertFalse(Cadm02PermissionMatrix.canManage("R05"));
        Assert.assertFalse(Cadm02PermissionMatrix.canManage("R31"));
        Assert.assertFalse(Cadm02PermissionMatrix.canManage("R08"));
        Assert.assertFalse(Cadm02PermissionMatrix.canView("R03"));
        Assert.assertFalse(Cadm02PermissionMatrix.canView("R28"));
        Assert.assertTrue(Cadm02PermissionMatrix.canManage("R04"));
    }

    @Test
    public void requireManagePermissionRefusesReadOnlyAndRecordsBlockedRef() {
        Cadm02DomainService service = new Cadm02DomainService();
        CollegeScopeGuard.Scope r31 = new CollegeScopeGuard.Scope(USER, TENANT, COLLEGE, "R31");
        try {
            service.requireManagePermission(r31, "invite.audit-sequence");
            Assert.fail("expected refuse");
        } catch (Cadm02PermissionDeniedException denied) {
            Assert.assertEquals(Cadm02PermissionMatrix.USERS_MANAGE, denied.getPermissionCode());
            Assert.assertEquals("invite.audit-sequence", service.getLastBlockedOperationRef());
        }
        CollegeScopeGuard.Scope r08 = new CollegeScopeGuard.Scope(USER, TENANT, COLLEGE, "R08");
        try {
            service.requireManagePermission(r08, "deactivate");
            Assert.fail("expected refuse");
        } catch (Cadm02PermissionDeniedException denied) {
            Assert.assertEquals("deactivate", service.getLastBlockedOperationRef());
        }
    }

    @Test
    public void r03IsRefusedAtScope() {
        try {
            CollegeScopeGuard.resolve(
                    USER.toString(), TENANT.toString(), COLLEGE.toString(), "R03", null, true);
            Assert.fail("expected R03 refuse");
        } catch (CollegeScopeGuard.ScopeException ex) {
            Assert.assertEquals("CADM02_R03_REFUSED", ex.getCode());
        }
    }
}
