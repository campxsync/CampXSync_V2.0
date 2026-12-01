package com.campx.cadm.users.security;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * Authoritative IADM-01 handover signal for CADM-02 (US-011).
 * Operational status is never inferred from account existence or invitations.
 */
public final class HandoverGate {
    public static final String COMPLETED = "COMPLETED";
    public static final String ERROR_CODE = "CADM02_HANDOVER_REQUIRED";

    public static final String IS_COMPLETED_SQL =
            "SELECT 1 FROM plat.college_cadm_handovers "
                    + "WHERE tenant_id = ? AND college_id = ? AND status = 'COMPLETED' "
                    + "AND deleted_at IS NULL LIMIT 1";

    private HandoverGate() {
    }

    public static boolean isCompleted(Connection conn, UUID tenantId, UUID collegeId) throws SQLException {
        if (tenantId == null || collegeId == null) {
            return false;
        }
        try (PreparedStatement ps = conn.prepareStatement(IS_COMPLETED_SQL)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, collegeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public static void requireCompleted(Connection conn, UUID tenantId, UUID collegeId) throws SQLException {
        if (!isCompleted(conn, tenantId, collegeId)) {
            throw new HandoverException(ERROR_CODE,
                    "College user administration is available only after the first College Admin handover is completed.");
        }
    }

    public static final class HandoverException extends RuntimeException {
        private final String code;

        public HandoverException(String code, String message) {
            super(message);
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }
}
