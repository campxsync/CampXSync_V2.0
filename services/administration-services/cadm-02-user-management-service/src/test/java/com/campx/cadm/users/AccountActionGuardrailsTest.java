package com.campx.cadm.users;

import com.campx.cadm.users.model.UserProfileRecord;
import com.campx.cadm.users.security.AccountActionGuardrails;
import com.campx.cadm.users.security.CollegeScopeGuard;
import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;

public class AccountActionGuardrailsTest {

    private static final UUID ACTOR = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID TARGET = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID TENANT = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID COLLEGE = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
    private static final UUID OTHER = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");

    private static CollegeScopeGuard.Scope actor() {
        return new CollegeScopeGuard.Scope(ACTOR, TENANT, COLLEGE, "R04");
    }

    private static UserProfileRecord profile(UUID id, UUID collegeId) {
        return new UserProfileRecord(id, TENANT, collegeId, null, null,
                "t@test.local", "Target", "target", "ACTIVE", 1);
    }

    @Test
    public void refusesSelf() {
        AccountActionGuardrails.Refusal r = AccountActionGuardrails.evaluate(
                actor(), profile(ACTOR, COLLEGE), Collections.<String>emptyList(), 2);
        Assert.assertEquals(AccountActionGuardrails.SELF, r.errorCode);
    }

    @Test
    public void refusesOtherCollege() {
        AccountActionGuardrails.Refusal r = AccountActionGuardrails.evaluate(
                actor(), profile(TARGET, OTHER), Collections.<String>emptyList(), 2);
        Assert.assertEquals(AccountActionGuardrails.OTHER_COLLEGE, r.errorCode);
    }

    @Test
    public void refusesCeilingRole() {
        AccountActionGuardrails.Refusal r = AccountActionGuardrails.evaluate(
                actor(), profile(TARGET, COLLEGE), Arrays.asList("R03"), 2);
        Assert.assertEquals(AccountActionGuardrails.CEILING, r.errorCode);
    }

    @Test
    public void refusesPeerCollegeAdminByDefault() {
        AccountActionGuardrails.Refusal r = AccountActionGuardrails.evaluate(
                actor(), profile(TARGET, COLLEGE), Arrays.asList("R04"), 3);
        Assert.assertEquals(AccountActionGuardrails.PEER_ADMIN, r.errorCode);
    }

    @Test
    public void refusesLastCollegeAdmin() {
        AccountActionGuardrails.Refusal r = AccountActionGuardrails.evaluate(
                actor(), profile(TARGET, COLLEGE), Arrays.asList("COLLEGE_ADMIN"), 1);
        Assert.assertEquals(AccountActionGuardrails.LAST_ADMIN, r.errorCode);
    }

    @Test
    public void allowsNonAdminTarget() {
        AccountActionGuardrails.Refusal r = AccountActionGuardrails.evaluate(
                actor(), profile(TARGET, COLLEGE), Arrays.asList("FACULTY"), 2);
        Assert.assertNull(r);
    }
}
