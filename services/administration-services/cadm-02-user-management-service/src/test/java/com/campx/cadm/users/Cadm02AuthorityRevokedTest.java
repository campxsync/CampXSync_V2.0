package com.campx.cadm.users;

import com.campx.cadm.users.security.Cadm02AuthorityRevokedException;
import com.campx.cadm.users.security.Cadm02DevFaults;
import com.campx.cadm.users.security.Cadm02PermissionDeniedException;
import com.campx.cadm.users.security.Cadm02PermissionMatrix;
import com.campx.cadm.users.security.CollegeScopeGuard;
import com.campx.cadm.users.service.Cadm02DomainService;
import org.junit.Assert;
import org.junit.Test;

import java.util.UUID;

/** CADM-02-US-032 — manage grant missing at mutation time is authority revoked. */
public class Cadm02AuthorityRevokedTest {

    private static final UUID USER = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID TENANT = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID COLLEGE = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    @Test
    public void manageActorMissingLiveGrantIsAuthorityRevoked() {
        Cadm02DomainService service = new Cadm02DomainService() {
            @Override
            public void requireDbPermission(CollegeScopeGuard.Scope scope, String permissionCode) {
                throw new Cadm02PermissionDeniedException(permissionCode);
            }
        };
        CollegeScopeGuard.Scope r04 = new CollegeScopeGuard.Scope(USER, TENANT, COLLEGE, "R04");
        try {
            service.requireManagePermission(r04, "invite.create");
            Assert.fail("expected authority revoked");
        } catch (Cadm02AuthorityRevokedException revoked) {
            Assert.assertEquals(Cadm02AuthorityRevokedException.ERROR_CODE, revoked.getErrorCode());
            Assert.assertEquals(Cadm02DevFaults.COPY_REVOKED, revoked.getSafeDetail());
            Assert.assertEquals("invite.create", service.getLastBlockedOperationRef());
        }
    }

    @Test
    public void readOnlyActorStillGenericForbiddenNotRevoked() {
        Cadm02DomainService service = new Cadm02DomainService();
        CollegeScopeGuard.Scope r31 = new CollegeScopeGuard.Scope(USER, TENANT, COLLEGE, "R31");
        try {
            service.requireManagePermission(r31, "invite.create");
            Assert.fail("expected refuse");
        } catch (Cadm02AuthorityRevokedException unexpected) {
            Assert.fail("read-only must not use revoked code: " + unexpected.getErrorCode());
        } catch (Cadm02PermissionDeniedException denied) {
            Assert.assertEquals(Cadm02PermissionMatrix.USERS_MANAGE, denied.getPermissionCode());
            Assert.assertEquals(Cadm02PermissionDeniedException.ERROR_CODE, denied.getErrorCode());
        }
    }

    @Test
    public void devFaultRevokedUsesPanel8Copy() {
        Cadm02DevFaults.FaultError hard = Cadm02DevFaults.hardError("revoked");
        Assert.assertNotNull(hard);
        Assert.assertEquals(403, hard.status);
        Assert.assertEquals(Cadm02AuthorityRevokedException.ERROR_CODE, hard.errorCode);
        Assert.assertEquals(Cadm02DevFaults.COPY_REVOKED, hard.detail);
    }
}
