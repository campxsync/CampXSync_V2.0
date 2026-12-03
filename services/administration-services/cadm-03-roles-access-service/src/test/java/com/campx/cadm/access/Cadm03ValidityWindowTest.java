package com.campx.cadm.access;

import com.campx.cadm.access.repository.PostgresCadm03Repository;
import com.campx.cadm.access.security.CollegeScopeGuard;
import com.campx.cadm.access.service.Cadm03MutationService;
import com.campx.cadm.access.workflow.Cadm03WorkflowException;
import org.junit.Assert;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

/**
 * CADM-03 US-033 unit tests for assignment validity-window checks.
 */
public class Cadm03ValidityWindowTest {

    @Test
    public void pastValidToIsMarkedExpiredWithoutMutation() {
        LocalDate today = LocalDate.of(2026, 12, 3);
        Assert.assertTrue(PostgresCadm03Repository.isPastValidTo("2026-12-02", today));
        Assert.assertTrue(PostgresCadm03Repository.isPastValidTo("2026-12-02T23:59:59Z", today));
        Assert.assertFalse(PostgresCadm03Repository.isPastValidTo("2026-12-03", today));
        Assert.assertFalse(PostgresCadm03Repository.isPastValidTo("2026-12-10", today));
        Assert.assertFalse(PostgresCadm03Repository.isPastValidTo(null, today));
    }

    @Test
    public void futureValidFromIsDetectedAsNotYetActive() {
        LocalDate today = LocalDate.of(2026, 12, 3);
        Assert.assertTrue(PostgresCadm03Repository.isBeforeValidFrom("2026-12-04", today));
        Assert.assertFalse(PostgresCadm03Repository.isBeforeValidFrom("2026-12-03", today));
        Assert.assertFalse(PostgresCadm03Repository.isBeforeValidFrom("2026-12-01", today));
        Assert.assertFalse(PostgresCadm03Repository.isBeforeValidFrom(null, today));
    }

    @Test
    public void submitRejectsValidToBeforeValidFrom() {
        Cadm03MutationService service = new Cadm03MutationService(null, new PostgresCadm03Repository());
        CollegeScopeGuard.Scope scope = new CollegeScopeGuard.Scope(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "COLLEGE_ADMIN");
        String json = "{\"subjectUserId\":\"" + UUID.randomUUID() + "\","
                + "\"roleCode\":\"REGISTRAR\","
                + "\"validFrom\":\"2026-12-10\","
                + "\"validTo\":\"2026-12-05\"}";
        try {
            service.submit(scope, json.getBytes(StandardCharsets.UTF_8), "trace-us033");
            Assert.fail("Expected Cadm03WorkflowException for validTo < validFrom");
        } catch (Cadm03WorkflowException ex) {
            Assert.assertEquals(400, ex.getHttpStatus());
            Assert.assertEquals("CADM03_BAD_REQUEST", ex.getErrorCode());
        }
    }
}
