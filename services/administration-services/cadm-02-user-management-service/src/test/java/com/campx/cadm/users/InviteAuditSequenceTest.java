package com.campx.cadm.users;

import com.campx.cadm.users.audit.AuditPort;
import com.campx.cadm.users.audit.DurableAuditWriter;
import com.campx.cadm.users.audit.ExternalAuthCallGate;
import com.campx.cadm.users.audit.InviteAuditSequence;
import com.campx.cadm.users.security.UserSecurityContext;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.sql.Connection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class InviteAuditSequenceTest {

    private ExternalAuthCallGate.RecordingStub auth;
    private UserSecurityContext ctx;

    @Before
    public void setUp() {
        DurableAuditWriter.resetFaults();
        auth = new ExternalAuthCallGate.RecordingStub();
        ctx = new UserSecurityContext(
                UUID.fromString("70a8ffae-b5ad-4c61-a401-16f220893df4"),
                UUID.fromString("a0000000-0000-0000-0000-000000000001"),
                UUID.fromString("a0000000-0000-0000-0000-000000000002"));
    }

    @After
    public void tearDown() {
        DurableAuditWriter.resetFaults();
    }

    @Test
    public void successWritesIntentOutcomeAndCallsAuth() {
        final UUID intent = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        final UUID outcome = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        AuditPort port = new AuditPort() {
            @Override
            public UUID writeIntent(Connection conn, UserSecurityContext c, UUID tenantId,
                                    String entityId, String idempotencyRef, String fieldNamesCsv) {
                return intent;
            }

            @Override
            public UUID writeOutcome(Connection conn, UserSecurityContext c, UUID tenantId,
                                     String entityId, String idempotencyRef, String fieldNamesCsv,
                                     String outcomeLabel) {
                return outcome;
            }
        };
        AtomicBoolean profileWrote = new AtomicBoolean(false);
        InviteAuditSequence sequence = new InviteAuditSequence(port, auth);
        Map<String, Object> out = sequence.run(
                null, ctx, ctx.getTenantId(), "11111111-1111-1111-1111-111111111111", "idem-ok",
                new InviteAuditSequence.ProfileWriteStep() {
                    @Override
                    public void execute(Connection conn) {
                        profileWrote.set(true);
                    }
                });
        Assert.assertEquals(Boolean.TRUE, out.get("success"));
        Assert.assertEquals(Boolean.TRUE, out.get("authCalled"));
        Assert.assertEquals(1, auth.getCallCount());
        Assert.assertEquals("idem-ok", auth.getLastIdempotencyRef());
        Assert.assertTrue(profileWrote.get());
        Assert.assertEquals(intent.toString(), out.get("intentAuditId"));
        Assert.assertEquals(outcome.toString(), out.get("outcomeAuditId"));
    }

    @Test
    public void intentUnavailableBlocksExternalAuthAndProfileWrite() {
        AuditPort port = new AuditPort() {
            @Override
            public UUID writeIntent(Connection conn, UserSecurityContext c, UUID tenantId,
                                    String entityId, String idempotencyRef, String fieldNamesCsv) {
                throw new DurableAuditWriter.AuditUnavailableException("CADM02_AUDIT_UNAVAILABLE");
            }

            @Override
            public UUID writeOutcome(Connection conn, UserSecurityContext c, UUID tenantId,
                                     String entityId, String idempotencyRef, String fieldNamesCsv,
                                     String outcome) {
                Assert.fail("outcome must not run");
                return null;
            }
        };
        AtomicBoolean profileWrote = new AtomicBoolean(false);
        InviteAuditSequence sequence = new InviteAuditSequence(port, auth);
        Map<String, Object> out = sequence.run(
                null, ctx, ctx.getTenantId(), "entity", "idem-intent-fail",
                new InviteAuditSequence.ProfileWriteStep() {
                    @Override
                    public void execute(Connection conn) {
                        profileWrote.set(true);
                    }
                });
        Assert.assertEquals(Boolean.FALSE, out.get("success"));
        Assert.assertEquals("CADM02_AUDIT_UNAVAILABLE", out.get("errorCode"));
        Assert.assertEquals(Boolean.FALSE, out.get("authCalled"));
        Assert.assertEquals(0, auth.getCallCount());
        Assert.assertFalse(profileWrote.get());
    }

    @Test
    public void outcomeUnconfirmedDoesNotReportSuccessEvenIfAuthRan() {
        AtomicInteger outcomeCalls = new AtomicInteger();
        AuditPort port = new AuditPort() {
            @Override
            public UUID writeIntent(Connection conn, UserSecurityContext c, UUID tenantId,
                                    String entityId, String idempotencyRef, String fieldNamesCsv) {
                return UUID.randomUUID();
            }

            @Override
            public UUID writeOutcome(Connection conn, UserSecurityContext c, UUID tenantId,
                                     String entityId, String idempotencyRef, String fieldNamesCsv,
                                     String outcome) {
                outcomeCalls.incrementAndGet();
                throw new DurableAuditWriter.AuditUnconfirmedException("CADM02_AUDIT_OUTCOME_UNCONFIRMED");
            }
        };
        InviteAuditSequence sequence = new InviteAuditSequence(port, auth);
        Map<String, Object> out = sequence.run(
                null, ctx, ctx.getTenantId(), "entity", "idem-outcome-fail", null);
        Assert.assertEquals(Boolean.FALSE, out.get("success"));
        Assert.assertEquals(Boolean.TRUE, out.get("authCalled"));
        Assert.assertEquals(1, auth.getCallCount());
        Assert.assertEquals(1, outcomeCalls.get());
        Assert.assertEquals("CADM02_AUDIT_OUTCOME_UNCONFIRMED", out.get("errorCode"));
        Assert.assertEquals("The result could not be confirmed", out.get("detail"));
    }

    @Test
    public void auditConstantsAvoidPersonalValuesAndUseCadm02ActionNames() {
        Assert.assertEquals("fullName,email,accountCategory,status", InviteAuditSequence.FIELD_NAMES);
        Assert.assertFalse(InviteAuditSequence.FIELD_NAMES.contains("@"));
        Assert.assertEquals("CADM02_INVITE_INTENT", DurableAuditWriter.ACTION_INVITE_INTENT);
        Assert.assertEquals("CADM02_INVITE_OUTCOME", DurableAuditWriter.ACTION_INVITE_OUTCOME);
    }
}
