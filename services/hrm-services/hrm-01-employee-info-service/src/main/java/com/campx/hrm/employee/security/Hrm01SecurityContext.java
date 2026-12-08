package com.campx.hrm.employee.security;

import com.campx.hrm.employee.util.ProblemJson;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;
import com.campx.logger.security.GatewayHmacVerifier;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Verified actor & tenant security context for HRM-01.
 * Fails closed if Gateway HMAC verification fails or required claims are absent (US-009, US-017).
 */
public final class Hrm01SecurityContext {

    public static final Set<String> DENIED_ROLES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "R25", "STUDENT", "R26", "PARENT", "R32", "APPLICANT", "R37", "EXTERNAL_VERIFIER", "GUEST", "R30"
    )));

    private final UUID tenantId;
    private final UUID userId;
    private final UUID collegeId;
    private final UUID departmentId;
    private final String roleCode;
    private final String correlationId;

    public Hrm01SecurityContext(UUID tenantId, UUID userId, UUID collegeId, UUID departmentId,
                                String roleCode, String correlationId) {
        this.tenantId = tenantId;
        this.userId = userId;
        this.collegeId = collegeId;
        this.departmentId = departmentId;
        this.roleCode = roleCode;
        this.correlationId = correlationId;
    }

    public static Hrm01SecurityContext authenticate(HttpExchange exchange, byte[] bodyBytes) {
        Headers h = exchange.getRequestHeaders();
        String corrId = firstNonBlank(h.getFirst("X-Correlation-Id"), h.getFirst("X-Trace-Id"));
        if (corrId == null) corrId = UUID.randomUUID().toString();

        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        if (GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
            GatewayHmacVerifier verifier = new GatewayHmacVerifier();
            GatewayHmacVerifier.VerificationResult res = verifier.verify(exchange, method, path, bodyBytes);
            if (!res.isSuccess()) {
                throw new ProblemJson.ApiException(res.getStatus(), "HRM01_UNAUTHORIZED", "Unauthorized",
                        "Gateway signature verification failed: " + res.getMessage());
            }
        }

        String tenantRaw = h.getFirst(GatewayHmacProtocol.HEADER_TENANT_ID);
        String userRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ID);
        String roleRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ROLE);
        if (tenantRaw == null || tenantRaw.trim().isEmpty()
                || userRaw == null || userRaw.trim().isEmpty()
                || roleRaw == null || roleRaw.trim().isEmpty()) {
            throw new ProblemJson.ApiException(401, "HRM01_MISSING_CLAIMS", "Unauthorized",
                    "Missing verified tenant, user, or role claim.");
        }

        UUID tenantId = parseUuid(tenantRaw, "X-Tenant-Id");
        UUID userId = parseUuid(userRaw, "X-User-Id");
        UUID collegeId = parseOptionalUuid(h.getFirst(GatewayHmacProtocol.HEADER_COLLEGE_ID));
        UUID departmentId = parseOptionalUuid(h.getFirst("X-Department-Id"));
        String normalizedRole = normalizeRole(roleRaw);

        if (DENIED_ROLES.contains(normalizedRole)) {
            throw new ProblemJson.ApiException(403, "HRM01_FORBIDDEN_ROLE", "Forbidden",
                    "Role " + normalizedRole + " is not permitted to access HRM-01.");
        }

        return new Hrm01SecurityContext(tenantId, userId, collegeId, departmentId, normalizedRole, corrId);
    }

    public static String normalizeRole(String raw) {
        if (raw == null) return "";
        String r = raw.trim().toUpperCase(Locale.ROOT);
        if ("R17".equals(r) || "HR_MANAGER".equals(r)) return "HR_MANAGER";
        if ("R18".equals(r) || "HR_OFFICER".equals(r)) return "HR_OFFICER";
        if ("R05".equals(r) || "PRINCIPAL".equals(r)) return "PRINCIPAL";
        if ("R06".equals(r) || "VICE_PRINCIPAL".equals(r)) return "VICE_PRINCIPAL";
        if ("R08".equals(r) || "HOD".equals(r)) return "HOD";
        if ("R04".equals(r) || "COLLEGE_ADMIN".equals(r)) return "COLLEGE_ADMIN";
        if ("R10".equals(r) || "FACULTY".equals(r) || "TEACHER".equals(r)) return "FACULTY";
        if ("R28".equals(r) || "AUDITOR".equals(r)) return "AUDITOR";
        if ("R01".equals(r) || "SUPER_ADMIN".equals(r) || "PLATFORM_ADMIN".equals(r)) return "SUPER_ADMIN";
        if ("R03".equals(r) || "INSTITUTION_ADMIN".equals(r)) return "INSTITUTION_ADMIN";
        if ("R27".equals(r) || "API_CLIENT".equals(r)) return "API_CLIENT";
        return r;
    }

    private static UUID parseUuid(String raw, String field) {
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new ProblemJson.ApiException(401, "HRM01_INVALID_CLAIM", "Unauthorized", "Invalid UUID for " + field);
        }
    }

    private static UUID parseOptionalUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try { return UUID.fromString(raw.trim()); } catch (IllegalArgumentException e) { return null; }
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }

    public UUID getTenantId() { return tenantId; }
    public UUID getUserId() { return userId; }
    public UUID getCollegeId() { return collegeId; }
    public UUID getDepartmentId() { return departmentId; }
    public String getRoleCode() { return roleCode; }
    public String getCorrelationId() { return correlationId; }

    public boolean isHrManager() { return "HR_MANAGER".equals(roleCode); }
    public boolean isHrOfficer() { return "HR_OFFICER".equals(roleCode); }
    public boolean isHrWriter() { return isHrManager() || isHrOfficer(); }
    public boolean isPrincipal() { return "PRINCIPAL".equals(roleCode) || "VICE_PRINCIPAL".equals(roleCode); }
    public boolean isHod() { return "HOD".equals(roleCode); }
    public boolean isCollegeAdmin() { return "COLLEGE_ADMIN".equals(roleCode); }
    public boolean isAuditor() { return "AUDITOR".equals(roleCode); }
    public boolean isFacultyOrSelf() { return "FACULTY".equals(roleCode); }
    public boolean isPlatformAdmin() { return "SUPER_ADMIN".equals(roleCode) || "INSTITUTION_ADMIN".equals(roleCode); }
}
