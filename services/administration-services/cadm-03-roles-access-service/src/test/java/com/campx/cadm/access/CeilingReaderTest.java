package com.campx.cadm.access;

import com.campx.cadm.access.ceiling.CeilingReader;
import org.junit.Assert;
import org.junit.Test;

public class CeilingReaderTest {

    @Test
    public void r04ProhibitedMatchesGrantorCeilingHardList() {
        Assert.assertTrue(CeilingReader.isProhibitedAssignmentTarget("R01"));
        Assert.assertTrue(CeilingReader.isProhibitedAssignmentTarget("R04"));
        Assert.assertTrue(CeilingReader.isProhibitedAssignmentTarget("R07"));
        Assert.assertTrue(CeilingReader.isProhibitedAssignmentTarget("R27"));
        Assert.assertTrue(CeilingReader.isProhibitedAssignmentTarget("R28"));
        Assert.assertTrue(CeilingReader.isProhibitedAssignmentTarget("R37"));
        Assert.assertTrue(CeilingReader.isProhibitedAssignmentTarget("R38"));
        Assert.assertTrue(CeilingReader.isProhibitedAssignmentTarget("R41"));
        Assert.assertTrue(CeilingReader.isProhibitedAssignmentTarget("IT_MANAGER"));
        Assert.assertFalse(CeilingReader.isProhibitedAssignmentTarget("R10"));
        Assert.assertFalse(CeilingReader.isProhibitedAssignmentTarget("R08"));
    }

    @Test
    public void collegeAdminMayUseDeskButNotBeAssignmentTarget() {
        Assert.assertFalse(CeilingReader.isPlatformDeskProhibited("R04"));
        Assert.assertTrue(CeilingReader.isProhibitedAssignmentTarget("R04"));
    }

    @Test
    public void ceilingSourceDoesNotMentionV14Routes() {
        Assert.assertFalse(CeilingReader.ceilingSourceNote().toLowerCase().contains("/grants/assign"));
    }
}