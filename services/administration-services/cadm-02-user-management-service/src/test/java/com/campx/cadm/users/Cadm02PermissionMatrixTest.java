package com.campx.cadm.users;

import com.campx.cadm.users.security.Cadm02PermissionMatrix;
import org.junit.Assert;
import org.junit.Test;

public class Cadm02PermissionMatrixTest {

    @Test
    public void r04GetsManageViewAndHistory() {
        Assert.assertTrue(Cadm02PermissionMatrix.canManage("R04"));
        Assert.assertTrue(Cadm02PermissionMatrix.canView("COLLEGE_ADMIN"));
        Assert.assertTrue(Cadm02PermissionMatrix.canViewHistory("R04"));
    }

    @Test
    public void viewOnlyRolesCannotManageOrSeeHistory() {
        Assert.assertTrue(Cadm02PermissionMatrix.canView("R05"));
        Assert.assertTrue(Cadm02PermissionMatrix.canView("R08"));
        Assert.assertTrue(Cadm02PermissionMatrix.canView("R31"));
        Assert.assertFalse(Cadm02PermissionMatrix.canManage("R05"));
        Assert.assertFalse(Cadm02PermissionMatrix.canViewHistory("R05"));
        Assert.assertFalse(Cadm02PermissionMatrix.canViewHistory("R08"));
        Assert.assertFalse(Cadm02PermissionMatrix.canViewHistory("R31"));
        Assert.assertTrue(Cadm02PermissionMatrix.isLimitedViewActor("R08"));
    }

    @Test
    public void r03AndR28HaveNoKeys() {
        Assert.assertFalse(Cadm02PermissionMatrix.canView("R03"));
        Assert.assertFalse(Cadm02PermissionMatrix.canManage("R03"));
        Assert.assertFalse(Cadm02PermissionMatrix.canViewHistory("R03"));
        Assert.assertFalse(Cadm02PermissionMatrix.canView("R28"));
        Assert.assertTrue(Cadm02PermissionMatrix.keysFor("R28").isEmpty());
    }

    @Test
    public void noWildcardAndExactKeyNames() {
        Assert.assertTrue(Cadm02PermissionMatrix.allKeys().contains("cadm02.users.view"));
        Assert.assertTrue(Cadm02PermissionMatrix.allKeys().contains("cadm02.users.manage"));
        Assert.assertTrue(Cadm02PermissionMatrix.allKeys().contains("cadm02.history.view"));
        Assert.assertEquals(3, Cadm02PermissionMatrix.allKeys().size());
        Assert.assertFalse(Cadm02PermissionMatrix.allows("R04", "*"));
        Assert.assertFalse(Cadm02PermissionMatrix.allows("R04", "cadm02.*"));
    }
}
