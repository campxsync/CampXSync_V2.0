package com.campx.cadm.profile.delegation;

/**
 * Result of one CADM-01 delegation lookup for a setting or profile field.
 */
public final class DelegationResult {
    private final DelegationOutcome outcome;
    private final String itemKey;
    private final String reason;
    private final String scope;
    private final String version;
    private final boolean contractPending;

    public DelegationResult(DelegationOutcome outcome, String itemKey, String reason,
                            String scope, String version, boolean contractPending) {
        this.outcome = outcome;
        this.itemKey = itemKey;
        this.reason = reason;
        this.scope = scope;
        this.version = version;
        this.contractPending = contractPending;
    }

    public static DelegationResult unavailable(String itemKey) {
        return new DelegationResult(
                DelegationOutcome.LOOKUP_UNAVAILABLE,
                itemKey,
                "IADM college-delegation contract not connected (contract pending)",
                null,
                null,
                true);
    }

    public boolean permitsEdit() {
        return outcome == DelegationOutcome.DELEGATED_VALID;
    }

    public DelegationOutcome getOutcome() { return outcome; }
    public String getItemKey() { return itemKey; }
    public String getReason() { return reason; }
    public String getScope() { return scope; }
    public String getVersion() { return version; }
    public boolean isContractPending() { return contractPending; }

    public String settingStateLabel() {
        if (outcome == DelegationOutcome.DELEGATED_VALID) {
            return "College-managed";
        }
        if (outcome == DelegationOutcome.LOOKUP_UNAVAILABLE
                || outcome == DelegationOutcome.NOT_DELEGATED
                || outcome == DelegationOutcome.AMBIGUOUS
                || outcome == DelegationOutcome.EXPIRED
                || outcome == DelegationOutcome.REVOKED) {
            return "Unavailable / delegation not confirmed";
        }
        return "Unavailable / delegation not confirmed";
    }
}
