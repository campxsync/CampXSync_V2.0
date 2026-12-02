package com.campx.cadm.access;

import com.campx.cadm.access.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.access.workflow.Cadm03RequestGuards;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.util.UUID;

public class Cadm03RequestGuardsTest {

    @After
    public void tearDown() {
        System.clearProperty("campx.cadm03.allowlist");
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
    }

    @Test
    public void duplicateOpenRequestRefused() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R10");
        UUID actor = UUID.randomUUID();
        UUID subject = UUID.randomUUID();
        Cadm03RequestGuards.Refusal r = Cadm03RequestGuards.checkSubmit(actor, subject, null, "R10", true);
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03RequestGuards.DUPLICATE_OPEN, r.code);
    }

    @Test
    public void selfAssignRefused() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R10");
        UUID actor = UUID.randomUUID();
        Cadm03RequestGuards.Refusal r = Cadm03RequestGuards.checkSubmit(actor, actor, null, "R10", false);
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03RequestGuards.SELF_ASSIGN, r.code);
    }

    @Test
    public void aboveCeilingRefused() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R10");
        UUID actor = UUID.randomUUID();
        UUID subject = UUID.randomUUID();
        Cadm03RequestGuards.Refusal r = Cadm03RequestGuards.checkSubmit(actor, subject, null, "R04", false);
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03RequestGuards.CEILING, r.code);
    }

    @Test
    public void allowlistEmptyRefused() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("");
        Assert.assertTrue(FirstReleaseAllowlist.isAllowlistEmpty());
        UUID actor = UUID.randomUUID();
        UUID subject = UUID.randomUUID();
        Cadm03RequestGuards.Refusal r = Cadm03RequestGuards.checkSubmit(actor, subject, null, "R10", false);
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03RequestGuards.ALLOWLIST_EMPTY, r.code);
    }

    @Test
    public void lastCollegeAdminRevokeRefused() {
        Cadm03RequestGuards.Refusal r = Cadm03RequestGuards.checkRevokeCollegeAdmin("COLLEGE_ADMIN", 1);
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03RequestGuards.LAST_ADMIN, r.code);
    }

    @Test
    public void sodRequesterApproverDistinct() {
        UUID requester = UUID.randomUUID();
        UUID subject = UUID.randomUUID();
        Cadm03RequestGuards.Refusal r = Cadm03RequestGuards.checkApprove(requester, requester, subject);
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03RequestGuards.SOD_VIOLATION, r.code);
    }

    @Test
    public void sodApproverNotTarget() {
        UUID requester = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        Cadm03RequestGuards.Refusal r = Cadm03RequestGuards.checkApprove(approver, requester, approver);
        Assert.assertNotNull(r);
        Assert.assertEquals(Cadm03RequestGuards.SOD_VIOLATION, r.code);
    }
}