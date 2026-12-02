package com.campx.cadm.access;

import com.campx.cadm.access.allowlist.FirstReleaseAllowlist;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

public class FirstReleaseAllowlistTest {

    @After
    public void tearDown() {
        System.clearProperty("campx.cadm03.allowlist");
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
    }

    @Test
    public void defaultAllowlistIsEmpty() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("");
        Assert.assertTrue(FirstReleaseAllowlist.isAllowlistEmpty());
        Assert.assertTrue(FirstReleaseAllowlist.effectiveAllowlist().isEmpty());
        Assert.assertFalse(FirstReleaseAllowlist.wouldPermitAssignment("R10"));
    }

    @Test
    public void configuredAllowlistIntersectsCeiling() {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R10,R04,R27");
        Assert.assertFalse(FirstReleaseAllowlist.isAllowlistEmpty());
        Assert.assertEquals(1, FirstReleaseAllowlist.effectiveAllowlist().size());
        Assert.assertTrue(FirstReleaseAllowlist.effectiveAllowlist().contains("R10"));
        Assert.assertFalse(FirstReleaseAllowlist.wouldPermitAssignment("R04"));
        Assert.assertTrue(FirstReleaseAllowlist.wouldPermitAssignment("R10"));
    }
}