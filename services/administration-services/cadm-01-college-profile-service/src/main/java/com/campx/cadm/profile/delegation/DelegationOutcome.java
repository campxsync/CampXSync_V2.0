package com.campx.cadm.profile.delegation;

/**
 * CADM-01-US-006 delegation lookup outcomes.
 * Plain language: only DELEGATED_VALID would permit an edit; everything else refuses.
 * Until the IADM college-delegation contract exists, production wiring returns LOOKUP_UNAVAILABLE.
 */
public enum DelegationOutcome {
    DELEGATED_VALID,
    NOT_DELEGATED,
    AMBIGUOUS,
    EXPIRED,
    REVOKED,
    LOOKUP_UNAVAILABLE
}
