package com.campx.cadm.access;

import com.campx.cadm.access.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.access.workflow.Cadm03DelegationGuards;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class Cadm03DelegationGuardsTest {

    @After
    public void tearDown() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
    }

    @Test
    public void fixedValidityIsNinetyDays() {
        Assert.assertEquals(90, Cadm03DelegationGuards.FIXED_VALIDITY_DAYS);
    }

    @Test
    public void issueSubsetRejectsCeilingRole() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R10,R04");
        Cadm03DelegationGuards.Refusal r = Cadm03DelegationGuards.checkIssueRoleSubset(
                Arrays.asList("R04", "R10"));
        Assert.assertNotNull(r);
        Assert.assertEquals(com.campx.cadm.access.workflow.Cadm03RequestGuards.CEILING, r.code);
    }

    @Test
    public void noRedelegateRefusedForRegistrar() {
        Cadm03DelegationGuards.Refusal r = Cadm03DelegationGuards.checkNoRedelegate(false);
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03DelegationGuards.DELEGATION_REDELEGATE, r.code);
    }

    @Test
    public void expiredDelegationRefused() {
        Map<String, Object> d = new LinkedHashMap<String, Object>();
        d.put("status", "ACTIVE");
        d.put("validFrom", "2020-01-01 00:00:00");
        d.put("validTo", "2020-04-01 00:00:00");
        d.put("roleSubset", Arrays.asList("R10"));
        Cadm03DelegationGuards.Refusal r = Cadm03DelegationGuards.checkRegistrarAuthority(
                d, "R10", System.currentTimeMillis());
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03DelegationGuards.DELEGATION_EXPIRED, r.code);
    }

    @Test
    public void revokedDelegationRefused() {
        Map<String, Object> d = new LinkedHashMap<String, Object>();
        d.put("status", "REVOKED");
        d.put("validFrom", "2099-01-01 00:00:00");
        d.put("validTo", "2099-04-01 00:00:00");
        d.put("roleSubset", Arrays.asList("R10"));
        Cadm03DelegationGuards.Refusal r = Cadm03DelegationGuards.checkRegistrarAuthority(
                d, "R10", System.currentTimeMillis());
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03DelegationGuards.DELEGATION_REVOKED, r.code);
    }

    @Test
    public void roleOutsideDelegationSubsetRefused() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R10,R33");
        Map<String, Object> d = new LinkedHashMap<String, Object>();
        d.put("status", "ACTIVE");
        d.put("validFrom", "2020-01-01T00:00:00Z");
        d.put("validTo", "2099-04-01T00:00:00Z");
        d.put("roleSubset", Arrays.asList("R10"));
        Cadm03DelegationGuards.Refusal r = Cadm03DelegationGuards.checkRegistrarAuthority(
                d, "R33", System.currentTimeMillis());
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03DelegationGuards.DELEGATION_ROLE_DENY, r.code);
    }

    @Test
    public void registrarRevokeOwnDelegationAssignmentOnly() {
        UUID actor = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Cadm03DelegationGuards.Refusal r = Cadm03DelegationGuards.checkRegistrarRevokeAssignment(
                actor, other, UUID.randomUUID(), actor);
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03DelegationGuards.DELEGATION_REVOKE_SCOPE, r.code);
    }
}