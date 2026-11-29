package com.campx.cadm.profile.delegation;

import java.util.UUID;

/**
 * CADM-01-US-006 internal component that asks IADM for effective college-level delegation.
 * Plain language: production wiring has NO adapter until the owner delivers the IADM-02 contract.
 */
public interface DelegationLookup {
    DelegationResult lookup(UUID tenantId, UUID collegeId, String itemKey);
}
