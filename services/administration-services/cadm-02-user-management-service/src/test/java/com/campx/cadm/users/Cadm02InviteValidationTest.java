package com.campx.cadm.users;

import com.campx.cadm.users.security.Cadm02PermissionDeniedException;
import com.campx.cadm.users.security.CollegeScopeGuard;
import com.campx.cadm.users.service.Cadm02DomainService;
import org.junit.Assert;
import org.junit.Test;

import java.util.UUID;

public class Cadm02InviteValidationTest {

    private static final UUID USER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID TENANT = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID COLLEGE = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Test
    public void inviteValidationRejectsMissingFields() {
        Cadm02DomainService service = new Cadm02DomainService();
        CollegeScopeGuard.Scope r04 = new CollegeScopeGuard.Scope(USER, TENANT, COLLEGE, "R04");
        try {
            service.inviteUser(r04, "", "a@b.co", "staff", "idem-1");
            Assert.fail("expected validation");
        } catch (IllegalArgumentException ex) {
            Assert.assertTrue(ex.getMessage().contains("fullName"));
        }
        try {
            service.inviteUser(r04, "Name", "bad", "staff", "idem-2");
            Assert.fail("expected validation");
        } catch (IllegalArgumentException ex) {
            Assert.assertTrue(ex.getMessage().contains("email"));
        }
        try {
            service.inviteUser(r04, "Name", "a@b.co", "student", "idem-3");
            Assert.fail("expected validation");
        } catch (IllegalArgumentException ex) {
            Assert.assertTrue(ex.getMessage().contains("accountCategory"));
        }
    }

    @Test
    public void inviteRefusedForReadOnlyActor() {
        Cadm02DomainService service = new Cadm02DomainService();
        CollegeScopeGuard.Scope r31 = new CollegeScopeGuard.Scope(USER, TENANT, COLLEGE, "R31");
        try {
            service.inviteUser(r31, "Name", "a@b.co", "staff", "idem-ro");
            Assert.fail("expected refuse");
        } catch (Cadm02PermissionDeniedException ex) {
            Assert.assertEquals("invite.create", service.getLastBlockedOperationRef());
        }
    }
}
