package com.campx.cadm.access;

import com.campx.cadm.access.audit.DurableAuditWriter;
import com.campx.cadm.access.security.UserSecurityContext;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.util.UUID;

public class DurableAuditWriterTest {

    @After
    public void tearDown() {
        DurableAuditWriter.resetFaults();
    }

    @Test
    public void auditUnavailableFaultFailsClosed() throws Exception {
        DurableAuditWriter.setAuditUnavailableFault(true);
        UserSecurityContext ctx = new UserSecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        try {
            DurableAuditWriter.append(null, ctx, UUID.randomUUID(), "CADM03_PROBE", "e", "t", "r", "f", "SUCCESS");
            Assert.fail("expected fail-closed");
        } catch (DurableAuditWriter.AuditUnavailableException ex) {
            Assert.assertTrue(ex.getMessage().contains("CADM03_AUDIT_UNAVAILABLE"));
        }
    }
}