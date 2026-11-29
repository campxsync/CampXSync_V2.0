package com.campx.cadm.profile;

import com.campx.cadm.profile.security.UserSecurityContext;
import com.campx.cadm.profile.service.DurableAuditWriter;
import org.junit.After;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

/**
 * CADM-01-US-008 shared audit fail-closed unit path.
 * Live write uses audit.log_event; unavailable flag proves refuse.
 */
public class DurableAuditWriterTest {

    @After
    public void reset() {
        DurableAuditWriter.setAuditDisabledForTests(false);
    }

    @Test
    public void auditUnavailableRefuses() throws Exception {
        DurableAuditWriter.setAuditDisabledForTests(true);
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.fromString("70a8ffae-b5ad-4c61-a401-16f220893df4"),
                UUID.fromString("a0000000-0000-0000-0000-000000000001"));
        try {
            DurableAuditWriter.append(null, ctx, ctx.getTenantId(),
                    DurableAuditWriter.ACTION_TEST_PROBE, "CADM01_TEST", null, "probe", "success");
            fail("expected CADM01_AUDIT_UNAVAILABLE");
        } catch (IllegalStateException ex) {
            assertEquals("CADM01_AUDIT_UNAVAILABLE", ex.getMessage());
        }
    }
}
