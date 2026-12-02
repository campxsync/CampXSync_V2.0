package com.campx.cadm.access;

import com.campx.cadm.access.service.Cadm03MutationService;
import com.campx.cadm.access.workflow.Cadm03WorkflowException;
import org.junit.Assert;
import org.junit.Test;

import java.sql.SQLException;

/**
 * Unit tests for CADM-03 fix-pass mutation guards:
 * - Required rejection reason validation (length bounds + secret/internal scrubbing)
 * - Stale-version / concurrent conflict detection for HTTP 409 CADM03_STATUS_CONFLICT
 */
public class Cadm03MutationGuardsTest {

    @Test
    public void validateRejectReasonAcceptsValidReason() {
        String clean = Cadm03MutationService.validateRejectReason("  Missing HOD endorsement for Fall term  ");
        Assert.assertEquals("Missing HOD endorsement for Fall term", clean);
    }

    @Test
    public void validateRejectReasonRejectsBlankOrTooShort() {
        for (String bad : new String[]{null, "", "   ", "ab"}) {
            try {
                Cadm03MutationService.validateRejectReason(bad);
                Assert.fail("Expected Cadm03WorkflowException for blank/short reason");
            } catch (Cadm03WorkflowException ex) {
                Assert.assertEquals(400, ex.getHttpStatus());
                Assert.assertEquals("CADM03_BAD_REQUEST", ex.getErrorCode());
            }
        }
    }

    @Test
    public void validateRejectReasonRejectsOverMaxLengthAndSecrets() {
        StringBuilder tooLong = new StringBuilder();
        for (int i = 0; i < 501; i++) tooLong.append('a');
        try {
            Cadm03MutationService.validateRejectReason(tooLong.toString());
            Assert.fail("Expected Cadm03WorkflowException for >500 chars");
        } catch (Cadm03WorkflowException ex) {
            Assert.assertEquals(400, ex.getHttpStatus());
            Assert.assertEquals("CADM03_BAD_REQUEST", ex.getErrorCode());
        }

        try {
            Cadm03MutationService.validateRejectReason("Rejected because Bearer eyJhbGciOiJIUzI1NiJ9.abc.def");
            Assert.fail("Expected Cadm03WorkflowException for bearer token");
        } catch (Cadm03WorkflowException ex) {
            Assert.assertEquals(400, ex.getHttpStatus());
            Assert.assertEquals("CADM03_BAD_REQUEST", ex.getErrorCode());
        }
    }

    @Test
    public void isStatusConflictDetectsWrappedSqlConflictsOnly() {
        SQLException conflict = new SQLException("CADM03_STATUS_CONFLICT");
        RuntimeException wrapped = new IllegalStateException("CADM03_STATUS_CONFLICT", conflict);
        Assert.assertTrue(Cadm03MutationService.isStatusConflict(wrapped));

        SQLException serial = new SQLException("could not serialize access", "40001");
        Assert.assertTrue(Cadm03MutationService.isStatusConflict(new IllegalStateException(serial)));

        Assert.assertFalse(Cadm03MutationService.isStatusConflict(new IllegalStateException("CADM03_OTHER_ERROR")));
    }
}
