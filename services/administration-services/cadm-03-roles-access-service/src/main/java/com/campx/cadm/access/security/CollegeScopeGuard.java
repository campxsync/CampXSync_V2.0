package com.campx.cadm.access.security;

import com.campx.cadm.access.ceiling.CeilingReader;

import java.util.Locale;
import java.util.UUID;

/**
 * CADM-03 college scope from verified gateway identity only.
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

    public static boolean isHod(String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase(Locale.ROOT);
        return "R08".equals(r) || "HOD".equals(r) || "HEAD_OF_DEPARTMENT".equals(r);
    }

    public static boolean isAuditor(String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase(Locale.ROOT);
        return "R28".equals(r) || "AUDITOR".equals(r);
    }

    public static boolean isRegistrar(String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase(Locale.ROOT);
        return "R31".equals(r) || "REGISTRAR".equals(r);
    }

    public static boolean isCollegeAdmin(String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase(Locale.ROOT);
        return "R04".equals(r) || "COLLEGE_ADMIN".equals(r);
    }

    public static Scope resolve(
            String verifiedUserId,
            String verifiedTenantId,
            String verifiedCollegeId,
            String verifiedRole,
            String clientClaimedCollegeId) {
        if (verifiedUserId == null || verifiedUserId.trim().isEmpty()) {
            throw new ScopeException("CADM03_SCOPE_DENIED", "Verified identity is required.");
        }
        UUID userId;
        try {
            userId = UUID.fromString(verifiedUserId.trim());
        } catch (IllegalArgumentException e) {
            throw new ScopeException("CADM03_SCOPE_DENIED", "Verified user id is invalid.");
        }
        if (isInstitutionAdmin(verifiedRole)) {
            throw new ScopeException("CADM03_R03_REFUSED",
                    "Institution Admin uses IADM-03 governance, not CADM-03.");
        }
        if (isHod(verifiedRole)) {
            throw new ScopeException("CADM03_R08_REFUSED",
                    "Head of Department has no CADM-03 roles and access desk.");
        }
        if (isAuditor(verifiedRole)) {
            throw new ScopeException("CADM03_R28_REFUSED",
                    "Auditor access is read-only elsewhere; no CADM-03 desk.");
        }
        if (verifiedRole != null && CeilingReader.isPlatformDeskProhibited(verifiedRole)) {
            throw new ScopeException("CADM03_ROLE_REFUSED",
                    "This role cannot use college roles and access administration.");
        }
        UUID tenant = parseUuid(verifiedTenantId, "tenant");
        UUID college = parseUuid(verifiedCollegeId, "college");
        if (college == null) {
            throw new ScopeException("CADM03_SCOPE_DENIED",
                    "College scope is missing from verified identity.");
        }
        if (clientClaimedCollegeId != null && !clientClaimedCollegeId.trim().isEmpty()) {
            UUID claimed;
            try {
                claimed = UUID.fromString(clientClaimedCollegeId.trim());
            } catch (IllegalArgumentException e) {
                throw new ScopeException("CADM03_SCOPE_VIOLATION",
                        "Client college claim is invalid and was ignored.");
            }
            if (!claimed.equals(college)) {
                throw new ScopeException("CADM03_SCOPE_VIOLATION",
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
            throw new ScopeException("CADM03_SCOPE_DENIED", "Verified " + label + " id is invalid.");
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