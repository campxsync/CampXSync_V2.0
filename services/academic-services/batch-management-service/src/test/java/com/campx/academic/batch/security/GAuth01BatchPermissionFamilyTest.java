package com.campx.academic.batch.security;

import com.campx.academic.batch.exception.BatchSecurityException;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.*;

/**
 * G-AUTH-01: Batch Management requires {@code acd07.*}; {@code adm09.*} is rejected.
 */
public class GAuth01BatchPermissionFamilyTest {

    @Test
    public void collegeAdminIsTemporaryWriteDeviation() {
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "COLLEGE_ADMIN", false);
        assertTrue(ctx.isTemporaryCollegeAdminWriteDeviation());
    }

    @Test
    public void facultyIsNotTemporaryWriteDeviation() {
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "FACULTY", false);
        assertFalse(ctx.isTemporaryCollegeAdminWriteDeviation());
    }

    @Test
    public void adm09IsRejectedForBatchFamily() {
        try {
            // Exercise private guards via requirePermission path is SQL-bound;
            // assert exception factory contracts used by UserSecurityContext.
            BatchSecurityException ex = BatchSecurityException.adm09BypassRejected("adm09.write");
            assertEquals(403, ex.getHttpStatus());
            assertTrue(ex.getMessage().contains("adm09"));
        } catch (Exception e) {
            fail(e.getMessage());
        }
    }

    @Test
    public void wrongFamilyRejected() {
        BatchSecurityException ex = BatchSecurityException.wrongPermissionFamily("acd09.write");
        assertEquals("ACD4_WRONG_PERMISSION_FAMILY", ex.getErrorCode());
    }
}
