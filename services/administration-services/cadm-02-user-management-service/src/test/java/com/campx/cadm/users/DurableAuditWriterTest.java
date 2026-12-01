package com.campx.cadm.users;

import com.campx.cadm.users.audit.DurableAuditWriter;
import com.campx.cadm.users.security.UserSecurityContext;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.util.UUID;

public class DurableAuditWriterTest {

    @After
    public void reset() {
        DurableAuditWriter.resetFaults();
    }

    @Test
    public void unavailableFaultRefusesIntent() throws Exception {
        DurableAuditWriter.setAuditUnavailableFault(true);
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.fromString("70a8ffae-b5ad-4c61-a401-16f220893df4"),
                UUID.fromString("a0000000-0000-0000-0000-000000000001"));
        try {
            DurableAuditWriter.writeIntent(null, ctx, ctx.getTenantId(),
                    UUID.randomUUID().toString(), "idem", "fullName,email");
            Assert.fail("expected unavailable");
        } catch (DurableAuditWriter.AuditUnavailableException ex) {
            Assert.assertEquals("CADM02_AUDIT_UNAVAILABLE", ex.getMessage());
        }
    }

    @Test
    public void outcomeUnconfirmedFaultRefusesBeforeConnection() throws Exception {
        DurableAuditWriter.setOutcomeUnconfirmedFault(true);
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.fromString("70a8ffae-b5ad-4c61-a401-16f220893df4"),
                UUID.fromString("a0000000-0000-0000-0000-000000000001"));
        try {
            DurableAuditWriter.writeOutcome(null, ctx, ctx.getTenantId(),
                    UUID.randomUUID().toString(), "idem", "fullName,email", "SUCCESS");
            Assert.fail("expected unconfirmed");
        } catch (DurableAuditWriter.AuditUnconfirmedException ex) {
            Assert.assertEquals("CADM02_AUDIT_OUTCOME_UNCONFIRMED", ex.getMessage());
        }
    }
}
