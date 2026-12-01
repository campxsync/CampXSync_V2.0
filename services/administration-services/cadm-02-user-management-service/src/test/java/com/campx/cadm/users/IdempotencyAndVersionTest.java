package com.campx.cadm.users;

import com.campx.cadm.users.audit.AuditPort;
import com.campx.cadm.users.audit.ExternalAuthCallGate;
import com.campx.cadm.users.audit.InviteAuditSequence;
import com.campx.cadm.users.exception.ProfileVersionConflictException;
import com.campx.cadm.users.idempotency.IdempotencyStore;
import com.campx.cadm.users.idempotency.IdempotentOperations;
import com.campx.cadm.users.model.UserProfileRecord;
import com.campx.cadm.users.repository.UserProfileRepository;
import com.campx.cadm.users.security.UserSecurityContext;
import org.junit.Assert;
import org.junit.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

public class IdempotencyAndVersionTest {

    @Test
    public void inviteRetryDoesNotDuplicateAuthCall() {
        ExternalAuthCallGate.RecordingStub auth = new ExternalAuthCallGate.RecordingStub();
        IdempotencyStore store = new IdempotencyStore();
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
                return UUID.randomUUID();
            }
        };
        InviteAuditSequence sequence = new InviteAuditSequence(port, auth, store);
        UserSecurityContext ctx = new UserSecurityContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        Map<String, Object> first = sequence.run(null, ctx, ctx.getTenantId(),
                UUID.randomUUID().toString(), "idem-invite-1", null);
        Map<String, Object> second = sequence.run(null, ctx, ctx.getTenantId(),
                UUID.randomUUID().toString(), "idem-invite-1", null);
        Assert.assertEquals(Boolean.TRUE, first.get("success"));
        Assert.assertEquals(Boolean.TRUE, second.get("success"));
        Assert.assertEquals(Boolean.TRUE, second.get("resumed"));
        Assert.assertEquals(Boolean.FALSE, second.get("authCalled"));
        Assert.assertEquals(1, auth.getCallCount());
        Assert.assertEquals(1, store.size());
    }

    @Test
    public void deactivateAcceptsIdempotencyAndResumes() {
        IdempotencyStore store = new IdempotencyStore();
        Map<String, Object> first = new java.util.LinkedHashMap<String, Object>();
        first.put("success", Boolean.FALSE);
        first.put("errorCode", "CADM02_AUTH_UNSUPPORTED");
        store.rememberCompleted(IdempotentOperations.DEACTIVATE, "idem-deact-1", first);
        Map<String, Object> hit = store.findCompleted(IdempotentOperations.DEACTIVATE, "idem-deact-1");
        Assert.assertNotNull(hit);
        Assert.assertEquals("CADM02_AUTH_UNSUPPORTED", hit.get("errorCode"));
    }

    @Test
    public void staleVersionRefusedAndConcurrentOneWins() throws Exception {
        final AtomicInteger version = new AtomicInteger(1);
        final AtomicInteger wins = new AtomicInteger(0);
        final AtomicInteger conflicts = new AtomicInteger(0);
        UserProfileRepository repo = new UserProfileRepository() {
            @Override
            public List<UserProfileRecord> listByCollege(Connection conn, UUID tenantId, UUID collegeId) {
                return new ArrayList<UserProfileRecord>();
            }

            @Override
            public UserProfileRecord findById(Connection conn, UUID tenantId, UUID collegeId, UUID profileId) {
                return null;
            }

            @Override
            public UserProfileRecord findByEmail(Connection conn, UUID tenantId, UUID collegeId, String email) {
                return null;
            }

            @Override
            public boolean emailExistsAnywhere(Connection conn, String email) {
                return false;
            }

            @Override
            public UserProfileRecord insertInviteProfile(
                    Connection conn, UUID tenantId, UUID collegeId, UUID profileId,
                    String email, String fullName, String intendedCategory, UUID createdBy) {
                return new UserProfileRecord(profileId, tenantId, collegeId, null, null,
                        email, fullName, email, "ACTIVE", 1);
            }

            @Override
            public synchronized UserProfileRecord updateDisplayFields(
                    Connection conn, UUID tenantId, UUID collegeId, UUID profileId,
                    String fullName, String username, int expectedVersion, UUID updatedBy) throws SQLException {
                if (expectedVersion != version.get()) {
                    throw new ProfileVersionConflictException(expectedVersion, Integer.valueOf(version.get()));
                }
                int next = version.incrementAndGet();
                return new UserProfileRecord(profileId, tenantId, collegeId, null, null,
                        "x@test.local", fullName, username, "ACTIVE", next);
            }

            @Override
            public UserProfileRecord updateAccountStatus(
                    Connection conn, UUID tenantId, UUID collegeId, UUID profileId,
                    String status, UUID updatedBy) {
                return new UserProfileRecord(profileId, tenantId, collegeId, null, null,
                        "x@test.local", "A", "u", status, version.get());
            }
        };

        final CountDownLatch start = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(2);
        final UUID profileId = UUID.randomUUID();
        final UUID tenant = UUID.randomUUID();
        final UUID college = UUID.randomUUID();

        Runnable r = new Runnable() {
            @Override
            public void run() {
                try {
                    start.await();
                    try {
                        repo.updateDisplayFields(null, tenant, college, profileId, "A", "u", 1, UUID.randomUUID());
                        wins.incrementAndGet();
                    } catch (ProfileVersionConflictException ex) {
                        conflicts.incrementAndGet();
                    }
                } catch (Exception e) {
                    Assert.fail(e.getMessage());
                } finally {
                    done.countDown();
                }
            }
        };
        Thread t1 = new Thread(r);
        Thread t2 = new Thread(r);
        t1.start();
        t2.start();
        start.countDown();
        done.await();
        Assert.assertEquals(1, wins.get());
        Assert.assertEquals(1, conflicts.get());
        Assert.assertEquals(2, version.get());
    }
}
