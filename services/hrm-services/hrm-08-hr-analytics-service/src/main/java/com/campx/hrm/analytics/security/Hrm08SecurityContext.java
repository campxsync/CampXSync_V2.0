package com.campx.hrm.analytics.security;

import com.campx.hrm.analytics.util.ProblemJson;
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
 * Verified actor & tenant security context for HRM-08 (:8122).
 * Uses exclusively the 14 canonical hrm08.* permission rules (Blueprint V1.1.1 §5.5)
 * and ignores the 6 legacy hrm08.* rows.
 */
public final class Hrm08SecurityContext {

    public static final Set<String> HARD_DENIED_ROLES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "R02", "SYSTEM_ADMIN", "R25", "STUDENT", "R26", "PARENT", "R30", "GUEST",
            "R32", "APPLICANT", "R37", "EXTERNAL_VERIFIER", "R40", "CANDIDATE"
    )));

    private final UUID tenantId;
    private final UUID userId;
    private final UUID employeeId;
    private final UUID collegeId;
    private final UUID departmentId;
    private final String roleCode;
    private final String clientScope;
    private final String correlationId;

    public Hrm08SecurityContext(UUID tenantId, UUID userId, UUID employeeId, UUID collegeId,
                                UUID departmentId, String roleCode, String clientScope, String correlationId) {
        this.tenantId = tenantId;
        this.userId = userId;
        this.employeeId = employeeId;
        this.collegeId = collegeId;
        this.departmentId = departmentId;
        this.roleCode = roleCode;
        this.clientScope = clientScope == null ? "" : clientScope.trim().toUpperCase(Locale.ROOT);
        this.correlationId = correlationId;
    }

    public static Hrm08SecurityContext authenticate(HttpExchange exchange, byte[] bodyBytes) {
        Headers h = exchange.getRequestHeaders();
        String corrId = firstNonBlank(h.getFirst("X-Correlation-Id"), h.getFirst("X-Trace-Id"));
        if (corrId == null) corrId = UUID.randomUUID().toString();

        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        if (GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
            GatewayHmacVerifier verifier = new GatewayHmacVerifier();
            GatewayHmacVerifier.VerificationResult res = verifier.verify(exchange, method, path, bodyBytes);
            if (!res.isSuccess()) {
                throw new ProblemJson.ApiException(res.getStatus(), "HRM08_UNAUTHORIZED", "Unauthorized",
                        "Gateway signature verification failed.");
            }
        }

        String tenantRaw = h.getFirst(GatewayHmacProtocol.HEADER_TENANT_ID);
        String userRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ID);
        String roleRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ROLE);
        if (tenantRaw == null || tenantRaw.trim().isEmpty() || roleRaw == null || roleRaw.trim().isEmpty()) {
            throw new ProblemJson.ApiException(401, "HRM08_MISSING_CLAIMS", "Unauthorized",
                    "Missing verified tenant or role claim.");
        }

        String normalizedRole = normalizeRole(roleRaw);
        if (normalizedRole.isEmpty() || HARD_DENIED_ROLES.contains(normalizedRole)) {
            throw new ProblemJson.ApiException(403, "HRM08_FORBIDDEN_ROLE", "Forbidden",
                    "Role " + normalizedRole + " is denied access to HRM-08.");
        }
        if (userRaw == null || userRaw.trim().isEmpty()) {
            throw new ProblemJson.ApiException(401, "HRM08_MISSING_USER", "Unauthorized",
                    "Missing verified user claim.");
        }

        UUID tenantId = parseUuid(tenantRaw, "X-Tenant-Id");
        UUID userId = parseUuid(userRaw, "X-User-Id");
        UUID employeeId = parseOptionalUuid(h.getFirst("X-Employee-Id"), "X-Employee-Id");
        UUID collegeId = parseOptionalUuid(h.getFirst(GatewayHmacProtocol.HEADER_COLLEGE_ID), "X-College-Id");
        UUID departmentId = parseOptionalUuid(h.getFirst("X-Department-Id"), "X-Department-Id");
        String clientScope = firstNonBlank(h.getFirst("X-Client-Scope"), "");

        return new Hrm08SecurityContext(tenantId, userId, employeeId, collegeId, departmentId,
                normalizedRole, clientScope, corrId);
    }

    public static Hrm08SecurityContext forServiceScheduler(UUID tenantId, String correlationId) {
        return new Hrm08SecurityContext(tenantId, new UUID(0L, 8122L), null, null, null,
                "SERVICE_CLIENT", "SYNC_SCHEDULER", correlationId == null ? UUID.randomUUID().toString() : correlationId);
    }

    public static String normalizeRole(String raw) {
        if (raw == null) return "";
        String r = raw.trim().toUpperCase(Locale.ROOT);
        if ("R01".equals(r) || "SUPER_ADMIN".equals(r)) return "SUPER_ADMIN";
        if ("R02".equals(r) || "SYSTEM_ADMIN".equals(r)) return "SYSTEM_ADMIN";
        if ("R03".equals(r) || "INSTITUTION_ADMIN".equals(r)) return "INSTITUTION_ADMIN";
        if ("R04".equals(r) || "COLLEGE_ADMIN".equals(r) || "ACADEMIC_ADMIN".equals(r)) return "COLLEGE_ADMIN";
        if ("R05".equals(r) || "PRINCIPAL".equals(r)) return "PRINCIPAL";
        if ("R06".equals(r) || "VICE_PRINCIPAL".equals(r)) return "VICE_PRINCIPAL";
        if ("R07".equals(r) || "DEAN".equals(r)) return "DEAN";
        if ("R08".equals(r) || "HOD".equals(r)) return "HOD";
        if ("R10".equals(r) || "FACULTY".equals(r) || "TEACHER".equals(r)) return "FACULTY";
        if ("R17".equals(r) || "HR_MANAGER".equals(r)) return "HR_MANAGER";
        if ("R18".equals(r) || "HR_OFFICER".equals(r)) return "HR_OFFICER";
        if ("R27".equals(r) || "SERVICE_CLIENT".equals(r) || "API_CLIENT".equals(r)) return "SERVICE_CLIENT";
        if ("R28".equals(r) || "AUDITOR".equals(r)) return "AUDITOR";
        if ("R29".equals(r) || "REPORT_USER".equals(r) || "REPORTING_USER".equals(r) || "ANALYTICS_USER".equals(r)) return "REPORT_USER";
        if ("R31".equals(r) || "REGISTRAR".equals(r)) return "REGISTRAR";
        if ("R41".equals(r) || "IT_MANAGER".equals(r)) return "IT_MANAGER";
        return r;
    }

    public UUID getTenantId() { return tenantId; }
    public UUID getUserId() { return userId; }
    public UUID getEmployeeId() { return employeeId; }
    public UUID getCollegeId() { return collegeId; }
    public UUID getDepartmentId() { return departmentId; }
    public String getRoleCode() { return roleCode; }
    public String getClientScope() { return clientScope; }
    public String getCorrelationId() { return correlationId; }

    public boolean isHrManager() { return "HR_MANAGER".equals(roleCode); }
    public boolean isHrOfficer() { return "HR_OFFICER".equals(roleCode); }
    public boolean isHrStaff() { return isHrManager() || isHrOfficer(); }
    public boolean isPrincipal() { return "PRINCIPAL".equals(roleCode); }
    public boolean isInstitutionPrincipal() { return isPrincipal() && collegeId == null; }
    public boolean isSingleCollegePrincipal() { return isPrincipal() && collegeId != null; }
    public boolean isCollegeAdmin() { return "COLLEGE_ADMIN".equals(roleCode); }
    public boolean isHod() { return "HOD".equals(roleCode); }
    public boolean isReportUser() { return "REPORT_USER".equals(roleCode); }
    public boolean isAuditor() { return "AUDITOR".equals(roleCode); }
    public boolean isServiceClient() { return "SERVICE_CLIENT".equals(roleCode); }

    private static UUID parseUuid(String raw, String name) {
        try {
            return UUID.fromString(raw.trim());
        } catch (Exception e) {
            throw new ProblemJson.ApiException(400, "HRM08_INVALID_UUID", "Bad Request", "Invalid UUID for " + name);
        }
    }

    private static UUID parseOptionalUuid(String raw, String name) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (Exception e) {
            throw new ProblemJson.ApiException(400, "HRM08_INVALID_UUID", "Bad Request",
                    "Invalid UUID for " + name + " (fail-closed).");
        }
    }

    private static String firstNonBlank(String... vals) {
        for (String v : vals) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return null;
    }
}
