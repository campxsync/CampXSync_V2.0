package com.campx.cadm.users.auth;

import com.campx.cadm.users.audit.ExternalAuthCallGate;

/**
 * Bridges {@link Cadm02SupabaseAuthAdapter} into the invite audit sequence gate.
 */
public final class AdapterBackedAuthGate implements ExternalAuthCallGate {

    private final Cadm02SupabaseAuthAdapter adapter;
    private volatile String pendingEmail;
    private volatile String pendingDisplayName;

    public AdapterBackedAuthGate(Cadm02SupabaseAuthAdapter adapter) {
        this.adapter = adapter == null ? new Cadm02SupabaseAuthAdapter() : adapter;
    }

    public void setPendingInvite(String email, String displayName) {
        this.pendingEmail = email;
        this.pendingDisplayName = displayName;
    }

    public Cadm02SupabaseAuthAdapter getAdapter() {
        return adapter;
    }

    @Override
    public Result invite(String idempotencyRef) {
        Cadm02SupabaseAuthAdapter.AuthResult r =
                adapter.invite(pendingEmail, pendingDisplayName, idempotencyRef);
        return new Result(r.success, r.code, r.detail);
    }
}
