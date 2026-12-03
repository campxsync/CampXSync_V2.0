package com.campx.cadm.directory;

import com.campx.cadm.directory.adapter.HodScopeAdapter;
import com.campx.cadm.directory.adapter.HrmSourceAdapter;
import com.campx.cadm.directory.adapter.StudentSourceAdapter;
import com.campx.cadm.directory.audit.DurableAuditWriter;
import com.campx.cadm.directory.config.DatabaseConnectionManager;
import com.campx.cadm.directory.security.Cadm04RateLimiter;
import com.campx.cadm.directory.security.Cadm04SafeErrors;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.cadm.directory.service.Cadm04DomainService;
import org.junit.After;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm04AuditAndPrivacyTest {

    @After
    public void cleanup() {
        DurableAuditWriter.resetFaults();
    }

    @Test
    public void scrubsPiiAndSecretsFromLogsAndErrors() {
        String raw = "Failed for user john.doe@college.edu phone +91 9876543210 password=supersecret";
        String scrubbed = Cadm04SafeErrors.scrubForLog(raw);
        assertFalse(scrubbed.contains("john.doe@college.edu"));
        assertFalse(scrubbed.contains("9876543210"));
        assertFalse(scrubbed.contains("supersecret"));
        assertTrue(Cadm04SafeErrors.looksUnsafeForClient("SQLException: password=abc"));
    }

    @Test
    public void rateLimiterBlocksRepeatedEnumeration() {
        Cadm04RateLimiter limiter = new Cadm04RateLimiter(3, 60_000L);
        UUID college = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        assertTrue(limiter.tryAcquire(college, user));
        assertTrue(limiter.tryAcquire(college, user));
        assertTrue(limiter.tryAcquire(college, user));
        assertFalse(limiter.tryAcquire(college, user));
    }

    @Test
    public void detailViewBlocksFailClosedWhenAuditUnavailable() {
        DurableAuditWriter.setAuditUnavailableFault(true);
        CollegeScopeGuard.Scope scope = new CollegeScopeGuard.Scope(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "COLLEGE_ADMIN", "R04");
        Cadm04DomainService svc = new Cadm04DomainService(
                new DatabaseConnectionManager(),
                new StudentSourceAdapter(),
                new HrmSourceAdapter(false),
                new HodScopeAdapter()) {
            @Override
            public void auditAction(CollegeScopeGuard.Scope s, String action, String entityRef, String outcome, String note) {
                throw new DurableAuditWriter.AuditUnavailableException("CADM04_AUDIT_UNAVAILABLE");
            }
        };
        try {
            svc.getStudentDetail(scope, UUID.randomUUID());
            fail("Expected detail view to block when audit is unavailable");
        } catch (DurableAuditWriter.AuditUnavailableException ex) {
            assertEquals("CADM04_AUDIT_UNAVAILABLE", ex.getMessage());
        }
    }
}
