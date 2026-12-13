package com.campx.hrm.exit.security;

import com.campx.hrm.exit.util.ProblemJson;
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
 * Verified actor & tenant security context for HRM-07 (:8121).
 * Uses exclusively the 19 canonical hrm07.* keys and ignores the 7 legacy keys.
 * Supports IT_MANAGER (R41), REGISTRAR (R31), R06/R07 delegates (active-delegation guarded),
 * R04 (E1 readiness + own self-exit), R28 (read-only audit), R27 (service client), and
 * PUBLIC_VERIFY_LETTER strictly on GET /api/v1/hrm/07/public/verify-letter.
 */
public final class Hrm07SecurityContext {

    public static final Set<String> HARD_DENIED_ROLES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "R02", "SYSTEM_ADMIN", "R25", "STUDENT", "R26", "PARENT", "R30", "GUEST",
            "R32", "APPLICANT", "R37", "EXTERNAL_VERIFIER", "R40", "CANDIDATE"
    )));

    public static final Set<String> DELEGATE_ELIGIBLE_ROLES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "VICE_PRINCIPAL", "DEAN", "REGISTRAR"
    )));

    private final UUID tenantId;
    private final UUID userId;
    private final UUID employeeId;
    private final UUID collegeId;
    private final UUID departmentId;
    private final String roleCode;
    private final String correlationId;

    public Hrm07SecurityContext(UUID tenantId, UUID userId, UUID employeeId, UUID collegeId,
                                UUID departmentId, String roleCode, String correlationId) {
        this.tenantId = tenantId;
        this.userId = userId;
        this.employeeId = employeeId;
        this.collegeId = collegeId;
        this.departmentId = departmentId;
        this.roleCode = roleCode;
        this.correlationId = correlationId;
    }

    public static Hrm07SecurityContext authenticate(HttpExchange exchange, byte[] bodyBytes) {
        Headers h = exchange.getRequestHeaders();
        String corrId = firstNonBlank(h.getFirst("X-Correlation-Id"), h.getFirst("X-Trace-Id"));
        if (corrId == null) corrId = UUID.randomUUID().toString();

        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        boolean isPublicVerifyRoute = "GET".equalsIgnoreCase(method)
                && ("/api/v1/hrm/07/public/verify-letter".equals(path) || "/api/v1/hrm/07/public/verify-letter/".equals(path));

        if (GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
            GatewayHmacVerifier verifier = new GatewayHmacVerifier();
            GatewayHmacVerifier.VerificationResult res = verifier.verify(exchange, method, path, bodyBytes);
            if (!res.isSuccess()) {
                throw new ProblemJson.ApiException(res.getStatus(), "HRM07_UNAUTHORIZED", "Unauthorized",
                        "Gateway signature verification failed.");
            }
        }

        if (isPublicVerifyRoute) {
            String roleRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ROLE);
            if (roleRaw == null || roleRaw.trim().isEmpty() || "PUBLIC_VERIFY_LETTER".equalsIgnoreCase(roleRaw.trim())) {
                return new Hrm07SecurityContext(null, new UUID(0L, 0L), null, null, null, "PUBLIC_VERIFY_LETTER", corrId);
            }
        }

        String tenantRaw = h.getFirst(GatewayHmacProtocol.HEADER_TENANT_ID);
        String userRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ID);
        String roleRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ROLE);
        if (tenantRaw == null || tenantRaw.trim().isEmpty() || roleRaw == null || roleRaw.trim().isEmpty()) {
            throw new ProblemJson.ApiException(401, "HRM07_MISSING_CLAIMS", "Unauthorized",
                    "Missing verified tenant or role claim.");
        }

        String normalizedRole = normalizeRole(roleRaw);
        if ("PUBLIC_VERIFY_LETTER".equals(normalizedRole)) {
            throw new ProblemJson.ApiException(401, "HRM07_PUBLIC_ROUTE_ONLY", "Unauthorized",
                    "Unauthenticated access is permitted only on GET /api/v1/hrm/07/public/verify-letter.");
        }
        if (normalizedRole.isEmpty() || HARD_DENIED_ROLES.contains(normalizedRole)) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN_ROLE", "Forbidden",
                    "Role " + normalizedRole + " is denied access to HRM-07.");
        }
        if (userRaw == null || userRaw.trim().isEmpty()) {
            throw new ProblemJson.ApiException(401, "HRM07_MISSING_USER", "Unauthorized",
                    "Missing verified user claim.");
        }

        UUID tenantId = parseUuid(tenantRaw, "X-Tenant-Id");
        UUID userId = parseUuid(userRaw, "X-User-Id");
        UUID employeeId = parseOptionalUuid(h.getFirst("X-Employee-Id"));
        UUID collegeId = parseOptionalUuid(h.getFirst(GatewayHmacProtocol.HEADER_COLLEGE_ID));
        UUID departmentId = parseOptionalUuid(h.getFirst("X-Department-Id"));

        return new Hrm07SecurityContext(tenantId, userId, employeeId, collegeId, departmentId, normalizedRole, corrId);
    }

    public static String normalizeRole(String raw) {
        if (raw == null) return "";
        String r = raw.trim().toUpperCase(Locale.ROOT);
        if ("PUBLIC_VERIFY_LETTER".equals(r)) return "PUBLIC_VERIFY_LETTER";
        if ("R04".equals(r) || "COLLEGE_ADMIN".equals(r) || "ACADEMIC_ADMIN".equals(r)) return "COLLEGE_ADMIN";
        if ("R05".equals(r) || "PRINCIPAL".equals(r)) return "PRINCIPAL";
        if ("R06".equals(r) || "VICE_PRINCIPAL".equals(r)) return "VICE_PRINCIPAL";
        if ("R07".equals(r) || "DEAN".equals(r)) return "DEAN";
        if ("R08".equals(r) || "HOD".equals(r)) return "HOD";
        if ("R09".equals(r) || "PROGRAM_COORDINATOR".equals(r) || "COORDINATOR".equals(r)) return "PROGRAM_COORDINATOR";
        if ("R10".equals(r) || "FACULTY".equals(r) || "TEACHER".equals(r)) return "FACULTY";
        if ("R15".equals(r) || "FINANCE_MANAGER".equals(r)) return "FINANCE_MANAGER";
        if ("R16".equals(r) || "ACCOUNTANT".equals(r) || "FINANCE_OFFICER".equals(r)) return "ACCOUNTANT";
        if ("R17".equals(r) || "HR_MANAGER".equals(r)) return "HR_MANAGER";
        if ("R18".equals(r) || "HR_OFFICER".equals(r)) return "HR_OFFICER";
        if ("R21".equals(r) || "LIBRARIAN".equals(r)) return "LIBRARIAN";
        if ("R22".equals(r) || "HOSTEL_WARDEN".equals(r)) return "HOSTEL_WARDEN";
        if ("R24".equals(r) || "FACILITY_MANAGER".equals(r)) return "FACILITY_MANAGER";
        if ("R27".equals(r) || "SERVICE_CLIENT".equals(r) || "API_CLIENT".equals(r)) return "SERVICE_CLIENT";
        if ("R28".equals(r) || "AUDITOR".equals(r)) return "AUDITOR";
        if ("R31".equals(r) || "REGISTRAR".equals(r)) return "REGISTRAR";
        if ("R38".equals(r) || "IAM_OPERATOR".equals(r)) return "IAM_OPERATOR";
        if ("R40".equals(r) || "CANDIDATE".equals(r)) return "CANDIDATE";
        if ("R41".equals(r) || "IT_MANAGER".equals(r)) return "IT_MANAGER";
        if ("R02".equals(r) || "SYSTEM_ADMIN".equals(r)) return "SYSTEM_ADMIN";
        if ("R25".equals(r) || "STUDENT".equals(r)) return "STUDENT";
        if ("R26".equals(r) || "PARENT".equals(r)) return "PARENT";
        if ("R30".equals(r) || "GUEST".equals(r)) return "GUEST";
        if ("R32".equals(r) || "APPLICANT".equals(r)) return "APPLICANT";
        if ("R37".equals(r) || "EXTERNAL_VERIFIER".equals(r)) return "EXTERNAL_VERIFIER";
        return r;
    }

    public boolean isPublicVerifyLetter() { return "PUBLIC_VERIFY_LETTER".equals(roleCode); }
    public boolean isHrManager() { return "HR_MANAGER".equals(roleCode); }
    public boolean isHrOfficer() { return "HR_OFFICER".equals(roleCode); }
    public boolean isHr() { return isHrManager() || isHrOfficer(); }
    public boolean isPrincipal() { return "PRINCIPAL".equals(roleCode); }
    public boolean isDelegateEligibleRole() { return DELEGATE_ELIGIBLE_ROLES.contains(roleCode); }
    public boolean isRegistrar() { return "REGISTRAR".equals(roleCode); }
    public boolean isHod() { return "HOD".equals(roleCode); }
    public boolean isCollegeAdmin() { return "COLLEGE_ADMIN".equals(roleCode); }
    public boolean isAuditor() { return "AUDITOR".equals(roleCode); }
    public boolean isServiceClient() { return "SERVICE_CLIENT".equals(roleCode); }
    public boolean isItManager() { return "IT_MANAGER".equals(roleCode); }
    public boolean isFinanceManager() { return "FINANCE_MANAGER".equals(roleCode); }
    public boolean isIamOperator() { return "IAM_OPERATOR".equals(roleCode); }

    public UUID getTenantId() { return tenantId; }
    public UUID getUserId() { return userId; }
    public UUID getEmployeeId() { return employeeId; }
    public UUID getCollegeId() { return collegeId; }
    public UUID getDepartmentId() { return departmentId; }
    public String getRoleCode() { return roleCode; }
    public String getCorrelationId() { return correlationId; }

    private static UUID parseUuid(String raw, String field) {
        try { return UUID.fromString(raw.trim()); }
        catch (IllegalArgumentException ex) {
            throw new ProblemJson.ApiException(400, "HRM07_INVALID_CLAIM", "Bad Request", "Invalid UUID for " + field);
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
