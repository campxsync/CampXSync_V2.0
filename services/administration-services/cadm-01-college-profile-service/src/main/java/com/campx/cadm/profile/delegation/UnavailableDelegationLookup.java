package com.campx.cadm.profile.delegation;

import java.util.UUID;

/**
 * Production default until IADM college-delegation contract exists.
 * Always returns LOOKUP_UNAVAILABLE — never fakes a delegated result.
 */
public final class UnavailableDelegationLookup implements DelegationLookup {
    @Override
    public DelegationResult lookup(UUID tenantId, UUID collegeId, String itemKey) {
        return DelegationResult.unavailable(itemKey);
    }
}
