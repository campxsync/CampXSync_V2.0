package com.campx.cadm.users.audit;

import com.campx.cadm.users.idempotency.IdempotencyStore;
import com.campx.cadm.users.idempotency.IdempotentOperations;
import com.campx.cadm.users.security.UserSecurityContext;

import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-02-US-012 DEFAULT mutation sequence (invite/create path):
 * verify (caller) → durable audit intent → profile write (service tx) → Auth call →
 * durable audit outcome → success only if outcome confirmed.
 * If intent cannot be confirmed, Auth is never called.
 * US-013: same idempotencyRef resumes without duplicate Auth/audit when prior success cached.
 */
public final class InviteAuditSequence {

    /** Field names only — never personal values in audit payloads. */
    public static final String FIELD_NAMES = "fullName,email,accountCategory,status";

    private final AuditPort audit;
    private final ExternalAuthCallGate authGate;
    private final IdempotencyStore idempotencyStore;

    public InviteAuditSequence() {
        this(new SharedAuditPort(), new ExternalAuthCallGate.RecordingStub(), new IdempotencyStore());
    }

    public InviteAuditSequence(AuditPort audit, ExternalAuthCallGate authGate) {
        this(audit, authGate, new IdempotencyStore());
    }

    public InviteAuditSequence(AuditPort audit, ExternalAuthCallGate authGate, IdempotencyStore idempotencyStore) {
        this.audit = audit == null ? new SharedAuditPort() : audit;
        this.authGate = authGate == null ? new ExternalAuthCallGate.RecordingStub() : authGate;
        this.idempotencyStore = idempotencyStore == null ? new IdempotencyStore() : idempotencyStore;
    }

    public IdempotencyStore getIdempotencyStore() {
        return idempotencyStore;
    }

    public Map<String, Object> run(
            Connection conn,
            UserSecurityContext ctx,
            UUID tenantId,
            String profileEntityRef,
            String idempotencyRef,
            ProfileWriteStep profileWrite) {

        Map<String, Object> prior = idempotencyStore.findCompleted(
                IdempotentOperations.INVITE_CREATE, idempotencyRef);
        if (prior != null && Boolean.TRUE.equals(prior.get("success"))) {
            Map<String, Object> resumed = new LinkedHashMap<String, Object>(prior);
            resumed.put("resumed", Boolean.TRUE);
            resumed.put("authCalled", Boolean.FALSE);
            resumed.put("detail", "Idempotent retry resumed prior confirmed invite outcome.");
            return resumed;
        }

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("success", Boolean.FALSE);
        out.put("authCalled", Boolean.FALSE);
        out.put("resumed", Boolean.FALSE);
        out.put("idempotencyRef", idempotencyRef);

        UUID intentId;
        try {
            intentId = audit.writeIntent(
                    conn, ctx, tenantId, profileEntityRef, idempotencyRef, FIELD_NAMES);
            if (intentId == null) {
                out.put("errorCode", "CADM02_AUDIT_UNAVAILABLE");
                out.put("detail", "Audit intent could not be confirmed; no external call was made.");
                return out;
            }
        } catch (DurableAuditWriter.AuditUnavailableException ex) {
            out.put("errorCode", "CADM02_AUDIT_UNAVAILABLE");
            out.put("detail", "Audit intent could not be confirmed; no external call was made.");
            return out;
        } catch (Exception ex) {
            out.put("errorCode", "CADM02_AUDIT_UNAVAILABLE");
            out.put("detail", "Audit intent could not be confirmed; no external call was made.");
            return out;
        }

        out.put("intentAuditId", intentId.toString());

        try {
            if (profileWrite != null) {
                profileWrite.execute(conn);
            }
        } catch (Exception ex) {
            out.put("errorCode", "CADM02_PROFILE_WRITE_FAILED");
            out.put("detail", "Profile write failed before authentication call.");
            return out;
        }

        ExternalAuthCallGate.Result authResult = authGate.invite(idempotencyRef);
        out.put("authCalled", Boolean.TRUE);
        out.put("authCode", authResult.code);

        String outcome = authResult.success ? "SUCCESS" : "FAILED";
        try {
            UUID outcomeId = audit.writeOutcome(
                    conn, ctx, tenantId, profileEntityRef, idempotencyRef, FIELD_NAMES, outcome);
            if (outcomeId == null) {
                out.put("errorCode", "CADM02_AUDIT_OUTCOME_UNCONFIRMED");
                out.put("detail", "The result could not be confirmed");
                return out;
            }
            out.put("outcomeAuditId", outcomeId.toString());
        } catch (DurableAuditWriter.AuditUnavailableException ex) {
            out.put("errorCode", "CADM02_AUDIT_UNAVAILABLE");
            out.put("detail", "The result could not be confirmed");
            return out;
        } catch (DurableAuditWriter.AuditUnconfirmedException ex) {
            out.put("errorCode", "CADM02_AUDIT_OUTCOME_UNCONFIRMED");
            out.put("detail", "The result could not be confirmed");
            return out;
        } catch (Exception ex) {
            out.put("errorCode", "CADM02_AUDIT_OUTCOME_UNCONFIRMED");
            out.put("detail", "The result could not be confirmed");
            return out;
        }

        if (!authResult.success) {
            out.put("errorCode", "CADM02_AUTH_FAILED");
            out.put("detail", "Authoritative authentication step failed.");
            return out;
        }

        out.put("success", Boolean.TRUE);
        out.put("detail", "Invite sequence completed with durable audit confirmation.");
        idempotencyStore.rememberCompleted(IdempotentOperations.INVITE_CREATE, idempotencyRef, out);
        return out;
    }

    public interface ProfileWriteStep {
        void execute(Connection conn) throws Exception;
    }
}
