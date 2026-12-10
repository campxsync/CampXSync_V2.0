package com.campx.hrm.performance.security;

import com.campx.hrm.performance.util.ProblemJson;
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
 * Verified actor & tenant security context for HRM-04.
 * Fails closed if Gateway HMAC verification fails, required claims are absent,
 * or caller is R04 College Admin (D-RBAC-M12, HRM04-OD-11) or Student/Parent/Applicant/External (US-010, US-017).
 */
public final class Hrm04SecurityContext {

    public static final Set<String> DENIED_ROLES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "R04", "COLLEGE_ADMIN", "ACADEMIC_ADMIN",
            "R25", "STUDENT", "R26", "PARENT", "R32", "APPLICANT", "R37", "EXTERNAL_VERIFIER",
            "GUEST", "R30", "R02", "SYSTEM_ADMIN"
    )));

    public static final Set<String> EMPLOYEE_LINKED_ROLES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "FACULTY", "HR_MANAGER", "HR_OFFICER", "PRINCIPAL", "HOD", "DEAN",
            "PROGRAM_COORDINATOR", "REGISTRAR", "AUDITOR"
    )));

    private final UUID tenantId;
    private final UUID userId;
    private final UUID collegeId;
    private final UUID departmentId;
    private final String roleCode;
    private final String correlationId;

    public Hrm04SecurityContext(UUID tenantId, UUID userId, UUID collegeId, UUID departmentId,
                                String roleCode, String correlationId) {
        this.tenantId = tenantId;
        this.userId = userId;
        this.collegeId = collegeId;
        this.departmentId = departmentId;
        this.roleCode = roleCode;
        this.correlationId = correlationId;
    }

    public static Hrm04SecurityContext authenticate(HttpExchange exchange, byte[] bodyBytes) {
        Headers h = exchange.getRequestHeaders();
        String corrId = firstNonBlank(h.getFirst("X-Correlation-Id"), h.getFirst("X-Trace-Id"));
        if (corrId == null) corrId = UUID.randomUUID().toString();

        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        if (GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
            GatewayHmacVerifier verifier = new GatewayHmacVerifier();
            GatewayHmacVerifier.VerificationResult res = verifier.verify(exchange, method, path, bodyBytes);
            if (!res.isSuccess()) {
                throw new ProblemJson.ApiException(res.getStatus(), "HRM04_UNAUTHORIZED", "Unauthorized",
                        "Gateway signature verification failed: " + res.getMessage());
            }
        }

        String tenantRaw = h.getFirst(GatewayHmacProtocol.HEADER_TENANT_ID);
        String userRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ID);
        String roleRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ROLE);
        if (tenantRaw == null || tenantRaw.trim().isEmpty()
                || userRaw == null || userRaw.trim().isEmpty()
                || roleRaw == null || roleRaw.trim().isEmpty()) {
            throw new ProblemJson.ApiException(401, "HRM04_MISSING_CLAIMS", "Unauthorized",
                    "Missing verified tenant, user, or role claim.");
        }

        UUID tenantId = parseUuid(tenantRaw, "X-Tenant-Id");
        UUID userId = parseUuid(userRaw, "X-User-Id");
        UUID collegeId = parseOptionalUuid(h.getFirst(GatewayHmacProtocol.HEADER_COLLEGE_ID));
        UUID departmentId = parseOptionalUuid(h.getFirst("X-Department-Id"));
        String normalizedRole = normalizeRole(roleRaw);

        if (normalizedRole.isEmpty() || DENIED_ROLES.contains(normalizedRole)) {
            throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN_ROLE", "Forbidden",
                    "Role " + normalizedRole + " is denied access to HRM-04.");
        }

        return new Hrm04SecurityContext(tenantId, userId, collegeId, departmentId, normalizedRole, corrId);
    }

    public static String normalizeRole(String raw) {
        if (raw == null) return "";
        String r = raw.trim().toUpperCase(Locale.ROOT);
        if ("R17".equals(r) || "HR_MANAGER".equals(r)) return "HR_MANAGER";
        if ("R18".equals(r) || "HR_OFFICER".equals(r)) return "HR_OFFICER";
        if ("R05".equals(r) || "PRINCIPAL".equals(r)) return "PRINCIPAL";
        if ("R08".equals(r) || "HOD".equals(r)) return "HOD";
        if ("R10".equals(r) || "FACULTY".equals(r) || "TEACHER".equals(r)) return "FACULTY";
        if ("R07".equals(r) || "DEAN".equals(r)) return "DEAN";
        if ("R09".equals(r) || "PROGRAM_COORDINATOR".equals(r) || "COORDINATOR".equals(r)) return "PROGRAM_COORDINATOR";
        if ("R31".equals(r) || "REGISTRAR".equals(r)) return "REGISTRAR";
        if ("R28".equals(r) || "AUDITOR".equals(r)) return "AUDITOR";
        if ("R04".equals(r) || "COLLEGE_ADMIN".equals(r) || "ACADEMIC_ADMIN".equals(r)) return "COLLEGE_ADMIN";
        if ("R02".equals(r) || "SYSTEM_ADMIN".equals(r)) return "SYSTEM_ADMIN";
        if ("R25".equals(r) || "STUDENT".equals(r)) return "STUDENT";
        if ("R26".equals(r) || "PARENT".equals(r)) return "PARENT";
        if ("R32".equals(r) || "APPLICANT".equals(r)) return "APPLICANT";
        if ("R37".equals(r) || "EXTERNAL_VERIFIER".equals(r)) return "EXTERNAL_VERIFIER";
        return r;
    }

    private static UUID parseUuid(String raw, String field) {
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new ProblemJson.ApiException(400, "HRM04_INVALID_CLAIM", "Bad Request", "Invalid UUID for " + field);
        }
    }

    private static UUID parseOptionalUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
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
}
