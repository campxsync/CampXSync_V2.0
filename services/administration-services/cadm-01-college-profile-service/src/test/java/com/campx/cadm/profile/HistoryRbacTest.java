package com.campx.cadm.profile;

import com.campx.cadm.profile.security.Cadm01PermissionMatrix;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * CADM-01-US-027 — history not granted to others by default.
 */
public class HistoryRbacTest {

    @Test
    public void onlyCollegeAdminViewsHistory() {
        assertTrue(Cadm01PermissionMatrix.canViewHistory("COLLEGE_ADMIN"));
        assertTrue(Cadm01PermissionMatrix.canViewHistory("R04"));
        assertFalse(Cadm01PermissionMatrix.canViewHistory("PRINCIPAL"));
        assertFalse(Cadm01PermissionMatrix.canViewHistory("R05"));
        assertFalse(Cadm01PermissionMatrix.canViewHistory("REGISTRAR"));
        assertFalse(Cadm01PermissionMatrix.canViewHistory("R31"));
        assertFalse(Cadm01PermissionMatrix.canViewHistory("INSTITUTION_ADMIN"));
        assertFalse(Cadm01PermissionMatrix.canViewHistory("R03"));
        assertFalse(Cadm01PermissionMatrix.canViewHistory("AUDITOR"));
        assertFalse(Cadm01PermissionMatrix.canViewHistory("R28"));
        assertFalse(Cadm01PermissionMatrix.canViewHistory("STUDENT"));
    }
}
