package com.campx.cadm.resources.security;

import com.campx.cadm.resources.allowlist.FirstReleaseAllowlist;

import java.util.Locale;
import java.util.UUID;

/**
 * CADM-05 trusted college and campus scope from verified gateway identity only (US-003, US-025, US-026).
 */
public final class CollegeScopeGuard {
    private CollegeScopeGuard() {
    }

    public static final class Scope {
        public final UUID userId;
        public final UUID tenantId;
        public final UUID collegeId;
        public final String role;
        public final String roleCode;

        public Scope(UUID userId, UUID tenantId, UUID collegeId, String role, String roleCode) {
            this.userId = userId;
            this.tenantId = tenantId;
            this.collegeId = collegeId;
            this.role = role;
            this.roleCode = roleCode;
        }
    }

    public static final class ScopeException extends RuntimeException {
        private final String errorCode;

        public ScopeException(String errorCode, String message) {
            super(message);
            this.errorCode = errorCode;
        }

        public String getErrorCode() {
            return errorCode;
        }
    }

    public static boolean isInstitutionAdmin(String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase(Locale.ROOT);
        return "R03".equals(r) || "INSTITUTION_ADMIN".equals(r) || "INSTITUTE_ADMIN".equals(r);
    }

    public static boolean isAuditor(String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase(Locale.ROOT);
        return "R28".equals(r) || "AUDITOR".equals(r);
    }

    public static boolean isExplicitlyDeniedInV1(String role) {
        if (role == null) return true;
        String r = role.trim().toUpperCase(Locale.ROOT);
        return "R07".equals(r) || "DEAN".equals(r)
                || "R10".equals(r) || "FACULTY".equals(r)
                || "R24".equals(r) || "FACILITY_MANAGER".equals(r) || "FACILITIES_MANAGER".equals(r)
                || "R34".equals(r) || "DEPARTMENT_STAFF".equals(r)
                || "R35".equals(r) || "ACADEMIC_RECORDS_OFFICER".equals(r)
                || "R38".equals(r) || "PROVISIONING_OPERATOR".equals(r) || "IAM_OPERATOR".equals(r)
                || "R39".equals(r) || "FACULTY_ADVISOR".equals(r);
    }

    public static Scope resolve(
            String verifiedUserId,
            String verifiedTenantId,
            String verifiedCollegeId,
            String verifiedRole,
            String clientClaimedCollegeId) {
        if (verifiedUserId == null || verifiedUserId.trim().isEmpty()) {
            throw new ScopeException("CADM05_SCOPE_DENIED", "Verified identity is required.");
        }
        UUID userId;
        try {
            userId = UUID.fromString(verifiedUserId.trim());
        } catch (IllegalArgumentException e) {
            throw new ScopeException("CADM05_SCOPE_DENIED", "Verified user id is invalid.");
        }
        if (isInstitutionAdmin(verifiedRole)) {
            throw new ScopeException("CADM05_R03_REFUSED",
                    "No direct access on CADM-05 for Institution Admin.");
        }
        if (isAuditor(verifiedRole)) {
            throw new ScopeException("CADM05_R28_REFUSED",
                    "Auditor has no operational CADM-05 access; use shared audit.");
        }
        if (isExplicitlyDeniedInV1(verifiedRole)) {
            throw new ScopeException("CADM05_ROLE_NOT_ALLOWLISTED",
                    "This role is outside the V1 Campus Resources allowlist.");
        }
        if (FirstReleaseAllowlist.isAllowlistEmpty()) {
            throw new ScopeException("CADM05_ALLOWLIST_EMPTY",
                    "Campus Resources access is disabled until the V1 role allowlist is configured.");
        }
        if (!FirstReleaseAllowlist.isAllowed(verifiedRole)) {
            throw new ScopeException("CADM05_ROLE_NOT_ALLOWLISTED",
                    "Role is not enabled in the CADM-05 V1 allowlist.");
        }
        UUID tenant = parseUuid(verifiedTenantId, "tenant");
        UUID college = parseUuid(verifiedCollegeId, "college");
        if (tenant == null || college == null) {
            throw new ScopeException("CADM05_SCOPE_DENIED",
                    "Verified tenant and college scope are required.");
        }
        if (clientClaimedCollegeId != null && !clientClaimedCollegeId.trim().isEmpty()) {
            UUID claimed;
            try {
                claimed = UUID.fromString(clientClaimedCollegeId.trim());
            } catch (IllegalArgumentException e) {
                throw new ScopeException("CADM05_SCOPE_VIOLATION",
                        "Client-supplied college identifier is invalid.");
            }
            if (!college.equals(claimed)) {
                throw new ScopeException("CADM05_SCOPE_VIOLATION",
                        "Cross-college access is not permitted.");
            }
        }
        String roleCode = FirstReleaseAllowlist.normalizeRoleCode(verifiedRole);
        return new Scope(userId, tenant, college, verifiedRole.trim(), roleCode);
    }

    private static UUID parseUuid(String raw, String label) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new ScopeException("CADM05_SCOPE_DENIED", "Verified " + label + " id is invalid.");
        }
    }
}
