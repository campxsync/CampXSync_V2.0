package com.campx.cadm.users.idempotency;

/** Operation names accepted with an idempotency reference (US-013). */
public final class IdempotentOperations {
    public static final String INVITE_CREATE = "invite.create";
    public static final String PROFILE_EDIT = "profile.edit";
    public static final String DEACTIVATE = "account.deactivate";
    public static final String REACTIVATE = "account.reactivate";

    private IdempotentOperations() {
    }
}
