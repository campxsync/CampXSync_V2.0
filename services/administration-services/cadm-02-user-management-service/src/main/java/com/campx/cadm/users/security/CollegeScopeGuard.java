package com.campx.cadm.users.security;

import java.util.Locale;
import java.util.UUID;

/**
 * CADM-02 college scope: institute/college come only from verified identity headers,
 * never from body, query, or untrusted client headers the browser invents.
 */
public final class CollegeScopeGuard {
    private CollegeScopeGuard() {
    }

    public static final class Scope {
        public final UUID userId;
        public final UUID tenantId;
        public final UUID collegeId;
        public final String role;

        public Scope(UUID userId, UUID tenantId, UUID collegeId, String role) {
            this.userId = userId;
            this.tenantId = tenantId;
            this.collegeId = collegeId;
            this.role = role;
        }
    }

    public static boolean isInstitutionAdmin(String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase(Locale.ROOT);
        return "R03".equals(r) || "INSTITUTION_ADMIN".equals(r) || "INSTITUTE_ADMIN".equals(r);
    }

    /**
     * Resolve scope from gateway-verified identity only.
     * @param clientClaimedCollegeId value from query/body (must be ignored / refused if present and different)
     */
    public static Scope resolve(
            String verifiedUserId,
            String verifiedTenantId,
            String verifiedCollegeId,
            String verifiedRole,
            String clientClaimedCollegeId,
            boolean handoverCompleted) {
        if (verifiedUserId == null || verifiedUserId.trim().isEmpty()) {
            throw new ScopeException("CADM02_SCOPE_DENIED", "Verified identity is required.");
        }
        UUID userId;
        try {
            userId = UUID.fromString(verifiedUserId.trim());
        } catch (IllegalArgumentException e) {
            throw new ScopeException("CADM02_SCOPE_DENIED", "Verified user id is invalid.");
        }
        // US-015 / Step 0: R03 has no CADM-02 desk access (matrix "— after handover"; UI: no link).
        if (isInstitutionAdmin(verifiedRole)) {
            throw new ScopeException("CADM02_R03_REFUSED",
                    "Institution Admin cannot use college user administration.");
        }
        UUID tenant = parseUuid(verifiedTenantId, "tenant");
        UUID college = parseUuid(verifiedCollegeId, "college");
        if (college == null) {
            throw new ScopeException("CADM02_SCOPE_DENIED",
                    "College scope is missing from verified identity.");
        }
        if (clientClaimedCollegeId != null && !clientClaimedCollegeId.trim().isEmpty()) {
            UUID claimed;
            try {
                claimed = UUID.fromString(clientClaimedCollegeId.trim());
            } catch (IllegalArgumentException e) {
                throw new ScopeException("CADM02_SCOPE_VIOLATION",
                        "Client college claim is invalid and was ignored.");
            }
            if (!claimed.equals(college)) {
                throw new ScopeException("CADM02_SCOPE_VIOLATION",
                        "Client college claim does not match verified identity scope.");
            }
        }
        return new Scope(userId, tenant, college, verifiedRole == null ? "" : verifiedRole.trim());
    }

    private static UUID parseUuid(String raw, String label) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new ScopeException("CADM02_SCOPE_DENIED", "Verified " + label + " id is invalid.");
        }
    }

    public static final class ScopeException extends RuntimeException {
        private final String code;

        public ScopeException(String code, String message) {
            super(message);
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }
}
