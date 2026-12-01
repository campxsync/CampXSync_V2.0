package com.campx.cadm.users.audit;

import com.campx.cadm.users.security.UserSecurityContext;

import java.sql.Connection;
import java.util.UUID;

public interface AuditPort {
    UUID writeIntent(Connection conn, UserSecurityContext ctx, UUID tenantId,
                     String entityId, String idempotencyRef, String fieldNamesCsv) throws Exception;

    UUID writeOutcome(Connection conn, UserSecurityContext ctx, UUID tenantId,
                      String entityId, String idempotencyRef, String fieldNamesCsv,
                      String outcome) throws Exception;
}
