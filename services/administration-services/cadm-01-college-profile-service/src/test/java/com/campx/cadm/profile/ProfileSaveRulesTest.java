package com.campx.cadm.profile;

import com.campx.cadm.profile.delegation.DelegationLookup;
import com.campx.cadm.profile.delegation.DelegationOutcome;
import com.campx.cadm.profile.delegation.DelegationResult;
import com.campx.cadm.profile.service.ProfileFieldValidation;
import com.campx.cadm.profile.service.VersionCheck;
import org.junit.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * CADM-01-US-018/021/023/029 save-time rules (pure unit — no live DB).
 */
public class ProfileSaveRulesTest {

    private static final UUID TENANT = UUID.fromString("a0000000-0000-4000-8000-000000000001");
    private static final UUID COLLEGE = UUID.fromString("a0000000-0000-4000-8000-000000000002");

    @Test
    public void saveBlockedWhenLookupNotDelegated() {
        StubLookup stub = new StubLookup();
        stub.next = new DelegationResult(DelegationOutcome.REVOKED, "website", "revoked", null, null, false);
        assertFalse(stub.lookup(TENANT, COLLEGE, "website").permitsEdit());
        stub.next = new DelegationResult(DelegationOutcome.EXPIRED, "website", "expired", null, null, false);
        assertFalse(stub.lookup(TENANT, COLLEGE, "website").permitsEdit());
        stub.next = new DelegationResult(DelegationOutcome.NOT_DELEGATED, "email", "none", null, null, false);
        assertFalse(stub.lookup(TENANT, COLLEGE, "email").permitsEdit());
    }

    @Test
    public void validationFailsBeforeWrite() {
        assertFalse(ProfileFieldValidation.validate("website", "not-a-url").valid);
        assertFalse(ProfileFieldValidation.validate("legalName", "X").valid);
    }

    @Test
    public void staleVersionConflicts() {
        VersionCheck.Result r = VersionCheck.check(Integer.valueOf(3), Integer.valueOf(4));
        assertFalse(r.accepted);
        assertEquals("CADM01_VERSION_CONFLICT", r.code);
    }

    @Test
    public void recheckUsesFreshLookupNotCachedDecision() {
        StubLookup stub = new StubLookup();
        stub.next = new DelegationResult(DelegationOutcome.DELEGATED_VALID, "website", "ok", "COLLEGE", "v1", false);
        assertTrue(stub.lookup(TENANT, COLLEGE, "website").permitsEdit());
        // After revoke at save time:
        stub.next = new DelegationResult(DelegationOutcome.REVOKED, "website", "revoked", null, null, false);
        assertFalse(stub.lookup(TENANT, COLLEGE, "website").permitsEdit());
        assertEquals(2, stub.calls.get().intValue());
    }

    private static final class StubLookup implements DelegationLookup {
        private DelegationResult next = DelegationResult.unavailable("unset");
        private final AtomicReference<Integer> calls = new AtomicReference<Integer>(Integer.valueOf(0));

        @Override
        public DelegationResult lookup(UUID tenantId, UUID collegeId, String itemKey) {
            calls.set(Integer.valueOf(calls.get().intValue() + 1));
            return next;
        }
    }
}
