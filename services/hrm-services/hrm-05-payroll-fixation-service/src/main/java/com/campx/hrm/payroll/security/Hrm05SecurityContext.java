package com.campx.hrm.payroll.security;

import com.campx.hrm.payroll.util.ProblemJson;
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
 * Verified actor & tenant security context for HRM-05.
 * Enforces dual-secret GatewayHmacVerifier, zero-trust client headers, and role normalization.
 * R04 (COLLEGE_ADMIN) & R08 (HOD) are permitted ONLY on /my/* self-service (HRM05-OD-09) and denied 403 on all admin/HR/dept APIs.
 */
public final class Hrm05SecurityContext {

    public static final Set<String> HARD_DENIED_ROLES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "R02", "SYSTEM_ADMIN", "R25", "STUDENT", "R26", "PARENT",
            "R32", "APPLICANT", "R37", "EXTERNAL_VERIFIER", "R30", "GUEST"
    )));

    public static final Set<String> SELF_ONLY_ROLES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "COLLEGE_ADMIN", "HOD", "FACULTY", "DEAN", "PROGRAM_COORDINATOR",
            "REGISTRAR", "EMPLOYEE", "VICE_PRINCIPAL"
    )));

    private final UUID tenantId;
    private final UUID userId;
    private final UUID employeeId;
    private final UUID collegeId;
    private final String roleCode;
    private final String correlationId;

    public Hrm05SecurityContext(UUID tenantId, UUID userId, UUID employeeId, UUID collegeId,
                                String roleCode, String correlationId) {
        this.tenantId = tenantId;
        this.userId = userId;
        this.employeeId = employeeId;
        this.collegeId = collegeId;
        this.roleCode = roleCode;
        this.correlationId = correlationId;
    }

    public static Hrm05SecurityContext authenticate(HttpExchange exchange, byte[] bodyBytes) {
        Headers h = exchange.getRequestHeaders();
        String corrId = firstNonBlank(h.getFirst("X-Correlation-Id"), h.getFirst("X-Trace-Id"));
        if (corrId == null) corrId = UUID.randomUUID().toString();

        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        if (GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
            GatewayHmacVerifier verifier = new GatewayHmacVerifier();
            GatewayHmacVerifier.VerificationResult res = verifier.verify(exchange, method, path, bodyBytes);
            if (!res.isSuccess()) {
                throw new ProblemJson.ApiException(res.getStatus(), "HRM05_UNAUTHORIZED", "Unauthorized",
                        "Gateway signature verification failed.");
            }
        }

        String tenantRaw = h.getFirst(GatewayHmacProtocol.HEADER_TENANT_ID);
        String userRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ID);
        String roleRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ROLE);
        if (tenantRaw == null || tenantRaw.trim().isEmpty()
                || userRaw == null || userRaw.trim().isEmpty()
                || roleRaw == null || roleRaw.trim().isEmpty()) {
            throw new ProblemJson.ApiException(401, "HRM05_MISSING_CLAIMS", "Unauthorized",
                    "Missing verified tenant, user, or role claim.");
        }

        UUID tenantId = parseUuid(tenantRaw, "X-Tenant-Id");
        UUID userId = parseUuid(userRaw, "X-User-Id");
        UUID employeeId = parseOptionalUuid(h.getFirst("X-Employee-Id"));
        if (employeeId == null) employeeId = userId;
        UUID collegeId = parseOptionalUuid(h.getFirst(GatewayHmacProtocol.HEADER_COLLEGE_ID));
        String normalizedRole = normalizeRole(roleRaw);

        if (normalizedRole.isEmpty() || HARD_DENIED_ROLES.contains(normalizedRole)) {
            throw new ProblemJson.ApiException(403, "HRM05_FORBIDDEN_ROLE", "Forbidden",
                    "Role " + normalizedRole + " is denied access to HRM-05.");
        }

        return new Hrm05SecurityContext(tenantId, userId, employeeId, collegeId, normalizedRole, corrId);
    }

    public static String normalizeRole(String raw) {
        if (raw == null) return "";
        String r = raw.trim().toUpperCase(Locale.ROOT);
        if ("R17".equals(r) || "HR_MANAGER".equals(r)) return "HR_MANAGER";
        if ("R18".equals(r) || "HR_OFFICER".equals(r)) return "HR_OFFICER";
        if ("R05".equals(r) || "PRINCIPAL".equals(r)) return "PRINCIPAL";
        if ("R06".equals(r) || "VICE_PRINCIPAL".equals(r)) return "VICE_PRINCIPAL";
        if ("R04".equals(r) || "COLLEGE_ADMIN".equals(r) || "ACADEMIC_ADMIN".equals(r)) return "COLLEGE_ADMIN";
        if ("R08".equals(r) || "HOD".equals(r)) return "HOD";
        if ("R10".equals(r) || "FACULTY".equals(r) || "TEACHER".equals(r)) return "FACULTY";
        if ("R07".equals(r) || "DEAN".equals(r)) return "DEAN";
        if ("R09".equals(r) || "PROGRAM_COORDINATOR".equals(r) || "COORDINATOR".equals(r)) return "PROGRAM_COORDINATOR";
        if ("R31".equals(r) || "REGISTRAR".equals(r)) return "REGISTRAR";
        if ("R15".equals(r) || "FINANCE_MANAGER".equals(r)) return "FINANCE_MANAGER";
        if ("R16".equals(r) || "ACCOUNTANT".equals(r)) return "ACCOUNTANT";
        if ("R27".equals(r) || "SERVICE_CLIENT".equals(r)) return "SERVICE_CLIENT";
        if ("R28".equals(r) || "AUDITOR".equals(r)) return "AUDITOR";
        if ("R02".equals(r) || "SYSTEM_ADMIN".equals(r)) return "SYSTEM_ADMIN";
        if ("R25".equals(r) || "STUDENT".equals(r)) return "STUDENT";
        if ("R26".equals(r) || "PARENT".equals(r)) return "PARENT";
        return r;
    }

    public boolean isHrManager() { return "HR_MANAGER".equals(roleCode); }
    public boolean isHrOfficer() { return "HR_OFFICER".equals(roleCode); }
    public boolean isPrincipal() { return "PRINCIPAL".equals(roleCode); }
    public boolean isRegistrar() { return "REGISTRAR".equals(roleCode); }
    public boolean isAuditor() { return "AUDITOR".equals(roleCode); }
    public boolean isServiceClient() { return "SERVICE_CLIENT".equals(roleCode); }
    public boolean isFinanceHuman() { return "FINANCE_MANAGER".equals(roleCode) || "ACCOUNTANT".equals(roleCode); }
    public boolean isCollegeAdminOrHod() { return "COLLEGE_ADMIN".equals(roleCode) || "HOD".equals(roleCode); }

    public UUID getTenantId() { return tenantId; }
    public UUID getUserId() { return userId; }
    public UUID getEmployeeId() { return employeeId; }
    public UUID getCollegeId() { return collegeId; }
    public String getRoleCode() { return roleCode; }
    public String getCorrelationId() { return correlationId; }

    private static UUID parseUuid(String raw, String field) {
        try { return UUID.fromString(raw.trim()); }
        catch (IllegalArgumentException ex) {
            throw new ProblemJson.ApiException(400, "HRM05_INVALID_CLAIM", "Bad Request", "Invalid UUID for " + field);
        }
    }

    private static UUID parseOptionalUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try { return UUID.fromString(raw.trim()); } catch (IllegalArgumentException ex) { return null; }
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }
}
