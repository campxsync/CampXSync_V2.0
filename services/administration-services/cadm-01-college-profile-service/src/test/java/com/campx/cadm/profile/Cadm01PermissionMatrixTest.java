package com.campx.cadm.profile;

import com.campx.cadm.profile.security.Cadm01PermissionMatrix;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * CADM-01-US-005 permission vocabulary.
 * Plain language: who may hold which CADM-01 keys.
 */
public class Cadm01PermissionMatrixTest {

    @Test
    public void collegeAdminHoldsManageAndHistory() {
        assertTrue(Cadm01PermissionMatrix.allows("COLLEGE_ADMIN", Cadm01PermissionMatrix.PROFILE_MANAGE));
        assertTrue(Cadm01PermissionMatrix.allows("R04", Cadm01PermissionMatrix.HISTORY_VIEW));
        assertTrue(Cadm01PermissionMatrix.allows("COLLEGE_ADMIN", Cadm01PermissionMatrix.CONFIG_MANAGE));
    }

    @Test
    public void principalRegistrarInstitutionAdminViewOnly() {
        assertTrue(Cadm01PermissionMatrix.allows("PRINCIPAL", Cadm01PermissionMatrix.PROFILE_VIEW));
        assertFalse(Cadm01PermissionMatrix.allows("PRINCIPAL", Cadm01PermissionMatrix.PROFILE_MANAGE));
        assertFalse(Cadm01PermissionMatrix.allows("R05", Cadm01PermissionMatrix.HISTORY_VIEW));

        assertTrue(Cadm01PermissionMatrix.allows("REGISTRAR", Cadm01PermissionMatrix.CONFIG_VIEW));
        assertFalse(Cadm01PermissionMatrix.allows("R31", Cadm01PermissionMatrix.CONFIG_MANAGE));
        assertFalse(Cadm01PermissionMatrix.canViewHistory("REGISTRAR"));

        assertTrue(Cadm01PermissionMatrix.allows("INSTITUTION_ADMIN", Cadm01PermissionMatrix.PROFILE_VIEW));
        assertFalse(Cadm01PermissionMatrix.allows("R03", Cadm01PermissionMatrix.HISTORY_VIEW));
        assertTrue(Cadm01PermissionMatrix.isReadOnlyActor("R03"));
    }

    @Test
    public void auditorAndUnrelatedHaveNoKeys() {
        assertFalse(Cadm01PermissionMatrix.allows("AUDITOR", Cadm01PermissionMatrix.PROFILE_VIEW));
        assertFalse(Cadm01PermissionMatrix.allows("R28", Cadm01PermissionMatrix.CONFIG_VIEW));
        assertFalse(Cadm01PermissionMatrix.allows("STUDENT", Cadm01PermissionMatrix.PROFILE_VIEW));
        assertFalse(Cadm01PermissionMatrix.allows("FACULTY", Cadm01PermissionMatrix.CONFIG_VIEW));
    }
}
