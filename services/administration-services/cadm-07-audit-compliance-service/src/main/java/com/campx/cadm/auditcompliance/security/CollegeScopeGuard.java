package com.campx.cadm.auditcompliance.security;

import com.campx.cadm.auditcompliance.allowlist.FirstReleaseAllowlist;

import java.util.Locale;
import java.util.UUID;

/**
 * Trusted college and actor scope from verified gateway identity only.
 * Never trusts client-supplied college, tenant, or department identifiers.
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

    public static boolean isExplicitlyDeniedInV1(String role) {
        if (role == null || role.trim().isEmpty()) return true;
        String r = role.trim().toUpperCase(Locale.ROOT);
        return "R01".equals(r) || "SUPER_ADMIN".equals(r) || "PLATFORM_ADMIN".equals(r)
                || "R02".equals(r) || "SYSTEM_ADMIN".equals(r)
                || "R03".equals(r) || "INSTITUTION_ADMIN".equals(r) || "INSTITUTE_ADMIN".equals(r)
                || "R07".equals(r) || "DEAN".equals(r)
                || "R24".equals(r) || "FACILITY_MANAGER".equals(r) || "FACILITIES_MANAGER".equals(r)
                || "R28".equals(r) || "AUDITOR".equals(r)
                || "R34".equals(r) || "DEPARTMENT_STAFF".equals(r)
                || "R35".equals(r) || "ACADEMIC_RECORDS_OFFICER".equals(r)
                || "R36".equals(r) || "DOCUMENT_VERIFIER".equals(r)
                || "R37".equals(r) || "EXTERNAL_VERIFICATION_AGENCY".equals(r)
                || "R38".equals(r) || "PROVISIONING_OPERATOR".equals(r) || "IAM_OPERATOR".equals(r)
                || "R39".equals(r) || "FACULTY_ADVISOR".equals(r);
    }

    public static Scope resolve(
            String verifiedUserId,
            String verifiedTenantId,
            String verifiedCollegeId,
            String verifiedRole,
            String clientClaimedCollegeId,
            String clientClaimedTenantId) {
        if (verifiedUserId == null || verifiedUserId.trim().isEmpty()) {
            throw new ScopeException("CADM07_SCOPE_DENIED", "Verified identity is required.");
        }
        UUID userId;
        try {
            userId = UUID.fromString(verifiedUserId.trim());
        } catch (IllegalArgumentException e) {
            throw new ScopeException("CADM07_SCOPE_DENIED", "Verified user id is invalid.");
        }
        if (isExplicitlyDeniedInV1(verifiedRole)) {
            throw new ScopeException("CADM07_ROLE_NOT_ALLOWLISTED",
                    "This role is not eligible for CADM-07 College Audit & Compliance.");
        }
        if (FirstReleaseAllowlist.isAllowlistEmpty()) {
            throw new ScopeException("CADM07_ALLOWLIST_EMPTY",
                    "Audit & Compliance is disabled until the V1 role allowlist is configured.");
        }
        if (!FirstReleaseAllowlist.isAllowed(verifiedRole)) {
            throw new ScopeException("CADM07_ROLE_NOT_ALLOWLISTED",
                    "Role is not enabled in the CADM-07 V1 allowlist.");
        }
        UUID tenant = parseUuid(verifiedTenantId);
        UUID college = parseUuid(verifiedCollegeId);
        if (tenant == null || college == null) {
            throw new ScopeException("CADM07_SCOPE_DENIED",
                    "Verified tenant and college scope are required.");
        }
        if (clientClaimedTenantId != null && !clientClaimedTenantId.trim().isEmpty()) {
            UUID claimedTenant = parseUuid(clientClaimedTenantId);
            if (claimedTenant == null || !tenant.equals(claimedTenant)) {
                throw new ScopeException("CADM07_SCOPE_VIOLATION",
                        "Cross-tenant access is not permitted.");
            }
        }
        if (clientClaimedCollegeId != null && !clientClaimedCollegeId.trim().isEmpty()) {
            UUID claimedCollege = parseUuid(clientClaimedCollegeId);
            if (claimedCollege == null || !college.equals(claimedCollege)) {
                throw new ScopeException("CADM07_SCOPE_VIOLATION",
                        "Cross-college access is not permitted.");
            }
        }
        String roleCode = FirstReleaseAllowlist.normalizeRoleCode(verifiedRole);
        return new Scope(userId, tenant, college, verifiedRole.trim(), roleCode);
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}