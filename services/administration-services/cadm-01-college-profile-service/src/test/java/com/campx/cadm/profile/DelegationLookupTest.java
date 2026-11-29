package com.campx.cadm.profile;

import com.campx.cadm.profile.delegation.DelegationLookup;
import com.campx.cadm.profile.delegation.DelegationOutcome;
import com.campx.cadm.profile.delegation.DelegationResult;
import com.campx.cadm.profile.delegation.UnavailableDelegationLookup;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * CADM-01-US-006 delegation lookup (fail closed).
 * Production adapter is NOT connected — contract pending on IADM-02.
 */
public class DelegationLookupTest {

    private static final UUID TENANT = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID COLLEGE = UUID.fromString("a0000000-0000-0000-0000-000000000002");

    @Test
    public void productionDefaultAlwaysUnavailable() {
        DelegationLookup lookup = new UnavailableDelegationLookup();
        DelegationResult r = lookup.lookup(TENANT, COLLEGE, "displayName");
        assertEquals(DelegationOutcome.LOOKUP_UNAVAILABLE, r.getOutcome());
        assertFalse(r.permitsEdit());
        assertTrue(r.isContractPending());
        assertEquals("Unavailable / delegation not confirmed", r.settingStateLabel());
    }

    @Test
    public void stubCoversAllSixOutcomesPlusTimeoutAsUnavailable() {
        StubDelegationLookup stub = new StubDelegationLookup();

        stub.next = DelegationResult.unavailable("k");
        assertEquals(DelegationOutcome.LOOKUP_UNAVAILABLE, stub.lookup(TENANT, COLLEGE, "k").getOutcome());

        stub.next = new DelegationResult(DelegationOutcome.DELEGATED_VALID, "k", "ok", "COLLEGE", "v1", false);
        assertTrue(stub.lookup(TENANT, COLLEGE, "k").permitsEdit());
        assertEquals("College-managed", stub.lookup(TENANT, COLLEGE, "k").settingStateLabel());

        stub.next = new DelegationResult(DelegationOutcome.NOT_DELEGATED, "k", "not delegated", null, null, false);
        assertFalse(stub.lookup(TENANT, COLLEGE, "k").permitsEdit());

        stub.next = new DelegationResult(DelegationOutcome.AMBIGUOUS, "k", "ambiguous", null, null, false);
        assertFalse(stub.lookup(TENANT, COLLEGE, "k").permitsEdit());

        stub.next = new DelegationResult(DelegationOutcome.EXPIRED, "k", "expired", null, null, false);
        assertFalse(stub.lookup(TENANT, COLLEGE, "k").permitsEdit());

        stub.next = new DelegationResult(DelegationOutcome.REVOKED, "k", "revoked", null, null, false);
        assertFalse(stub.lookup(TENANT, COLLEGE, "k").permitsEdit());

        // Timed-out / error treated as LOOKUP_UNAVAILABLE (fail closed)
        stub.next = DelegationResult.unavailable("timeout");
        assertEquals(DelegationOutcome.LOOKUP_UNAVAILABLE, stub.lookup(TENANT, COLLEGE, "timeout").getOutcome());
        assertFalse(stub.lookup(TENANT, COLLEGE, "timeout").permitsEdit());
    }

    /** Test-only stub — never wired in production. */
    private static final class StubDelegationLookup implements DelegationLookup {
        private DelegationResult next = DelegationResult.unavailable("unset");

        @Override
        public DelegationResult lookup(UUID tenantId, UUID collegeId, String itemKey) {
            return next;
        }
    }
}
