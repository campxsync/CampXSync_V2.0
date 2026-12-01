package com.campx.cadm.users.audit;

import com.campx.cadm.users.idempotency.IdempotencyStore;
import com.campx.cadm.users.idempotency.IdempotentOperations;
import com.campx.cadm.users.security.UserSecurityContext;

import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * US-012 / US-022 display-field edit sequence (no Auth call):
 * durable audit intent → profile write → durable audit outcome →
 * success only if outcome confirmed.
 */
public final class DisplayEditAuditSequence {

    /** Field names only — never personal values in audit payloads. */
    public static final String FIELD_NAMES = "fullName,username";

    private final AuditPort audit;
    private final IdempotencyStore idempotencyStore;

    public DisplayEditAuditSequence() {
        this(new SharedAuditPort(), new IdempotencyStore());
    }

    public DisplayEditAuditSequence(AuditPort audit, IdempotencyStore idempotencyStore) {
        this.audit = audit == null ? new SharedAuditPort() : audit;
        this.idempotencyStore = idempotencyStore == null ? new IdempotencyStore() : idempotencyStore;
    }

    public Map<String, Object> run(
            Connection conn,
            UserSecurityContext ctx,
            UUID tenantId,
            String profileEntityRef,
            String idempotencyRef,
            WriteStep writeStep) {

        Map<String, Object> prior = idempotencyStore.findCompleted(
                IdempotentOperations.PROFILE_EDIT, idempotencyRef);
        if (prior != null && Boolean.TRUE.equals(prior.get("success"))) {
            Map<String, Object> resumed = new LinkedHashMap<String, Object>(prior);
            resumed.put("resumed", Boolean.TRUE);
            resumed.put("detail", "Idempotent retry resumed prior confirmed profile-edit outcome.");
            return resumed;
        }

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("success", Boolean.FALSE);
        out.put("resumed", Boolean.FALSE);
        out.put("idempotencyRef", idempotencyRef);

        UUID intentId;
        try {
            intentId = audit.writeIntent(
                    conn, ctx, tenantId, profileEntityRef, idempotencyRef, FIELD_NAMES);
            if (intentId == null) {
                out.put("errorCode", "CADM02_AUDIT_UNAVAILABLE");
                out.put("detail", "Audit intent could not be confirmed; no profile write was made.");
                return out;
            }
        } catch (DurableAuditWriter.AuditUnavailableException ex) {
            out.put("errorCode", "CADM02_AUDIT_UNAVAILABLE");
            out.put("detail", "Audit intent could not be confirmed; no profile write was made.");
            return out;
        } catch (Exception ex) {
            out.put("errorCode", "CADM02_AUDIT_UNAVAILABLE");
            out.put("detail", "Audit intent could not be confirmed; no profile write was made.");
            return out;
        }

        out.put("intentAuditId", intentId.toString());

        String writeOutcome = "SUCCESS";
        try {
            if (writeStep != null) {
                writeStep.execute(conn);
            }
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            out.put("errorCode", "CADM02_PROFILE_WRITE_FAILED");
            out.put("detail", "Profile write failed; stored values were left unchanged.");
            writeOutcome = "FAILED";
            try {
                UUID outcomeId = audit.writeOutcome(
                        conn, ctx, tenantId, profileEntityRef, idempotencyRef, FIELD_NAMES, writeOutcome);
                if (outcomeId != null) {
                    out.put("outcomeAuditId", outcomeId.toString());
                }
            } catch (Exception ignored) {
                /* keep write failure as primary */
            }
            return out;
        }

        try {
            UUID outcomeId = audit.writeOutcome(
                    conn, ctx, tenantId, profileEntityRef, idempotencyRef, FIELD_NAMES, writeOutcome);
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

        out.put("success", Boolean.TRUE);
        out.put("detail", "Display fields updated; durable audit outcome confirmed.");
        idempotencyStore.rememberCompleted(IdempotentOperations.PROFILE_EDIT, idempotencyRef, out);
        return out;
    }

    public interface WriteStep {
        void execute(Connection conn) throws Exception;
    }
}
