package com.campx.cadm.users.audit;

import com.campx.cadm.users.security.UserSecurityContext;

import java.sql.Connection;
import java.util.UUID;

/** Production port → {@link DurableAuditWriter} / {@code audit.log_event}. */
public final class SharedAuditPort implements AuditPort {
    @Override
    public UUID writeIntent(Connection conn, UserSecurityContext ctx, UUID tenantId,
                            String entityId, String idempotencyRef, String fieldNamesCsv) throws Exception {
        return DurableAuditWriter.writeIntent(conn, ctx, tenantId, entityId, idempotencyRef, fieldNamesCsv);
    }

    @Override
    public UUID writeOutcome(Connection conn, UserSecurityContext ctx, UUID tenantId,
                             String entityId, String idempotencyRef, String fieldNamesCsv,
                             String outcome) throws Exception {
        return DurableAuditWriter.writeOutcome(conn, ctx, tenantId, entityId, idempotencyRef, fieldNamesCsv, outcome);
    }
}
