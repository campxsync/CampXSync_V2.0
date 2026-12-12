package com.campx.hrm.recruitment.security;

import com.campx.hrm.recruitment.util.ProblemJson;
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
 * Verified actor & tenant security context for HRM-06 (:8120).
 * Supports PUBLIC_CAREERS (posting-only), CANDIDATE (R40 ratified per P0.1 Option A; R30 GUEST denied),
 * EXTERNAL_PANELIST (round-scoped), Campus Task Owners (R21/R24/R38), R04 (R2 readiness only),
 * R08 (HOD dept-scoped), R10 (assigned rounds), R05/R06/R31 (approvers), R17/R18 (HR), R28 (Auditor), R27 (Service).
 */
public final class Hrm06SecurityContext {

    public static final Set<String> HARD_DENIED_ROLES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "R02", "SYSTEM_ADMIN", "R25", "STUDENT", "R26", "PARENT", "R30", "GUEST", "R32", "APPLICANT", "R37", "EXTERNAL_VERIFIER"
    )));

    private final UUID tenantId;
    private final UUID userId;
    private final UUID employeeId;
    private final UUID collegeId;
    private final UUID departmentId;
    private final UUID interviewRoundId;
    private final String roleCode;
    private final String correlationId;

    public Hrm06SecurityContext(UUID tenantId, UUID userId, UUID employeeId, UUID collegeId,
                                UUID departmentId, UUID interviewRoundId, String roleCode, String correlationId) {
        this.tenantId = tenantId;
        this.userId = userId;
        this.employeeId = employeeId;
        this.collegeId = collegeId;
        this.departmentId = departmentId;
        this.interviewRoundId = interviewRoundId;
        this.roleCode = roleCode;
        this.correlationId = correlationId;
    }

    public static Hrm06SecurityContext authenticate(HttpExchange exchange, byte[] bodyBytes) {
        Headers h = exchange.getRequestHeaders();
        String corrId = firstNonBlank(h.getFirst("X-Correlation-Id"), h.getFirst("X-Trace-Id"));
        if (corrId == null) corrId = UUID.randomUUID().toString();

        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        if (GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
            GatewayHmacVerifier verifier = new GatewayHmacVerifier();
            GatewayHmacVerifier.VerificationResult res = verifier.verify(exchange, method, path, bodyBytes);
            if (!res.isSuccess()) {
                throw new ProblemJson.ApiException(res.getStatus(), "HRM06_UNAUTHORIZED", "Unauthorized",
                        "Gateway signature verification failed.");
            }
        }

        String tenantRaw = h.getFirst(GatewayHmacProtocol.HEADER_TENANT_ID);
        String userRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ID);
        String roleRaw = h.getFirst(GatewayHmacProtocol.HEADER_USER_ROLE);
        if (tenantRaw == null || tenantRaw.trim().isEmpty() || roleRaw == null || roleRaw.trim().isEmpty()) {
            throw new ProblemJson.ApiException(401, "HRM06_MISSING_CLAIMS", "Unauthorized",
                    "Missing verified tenant or role claim.");
        }

        String normalizedRole = normalizeRole(roleRaw);
        if (normalizedRole.isEmpty() || HARD_DENIED_ROLES.contains(normalizedRole)) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN_ROLE", "Forbidden",
                    "Role " + normalizedRole + " is denied access to HRM-06.");
        }

        UUID tenantId = parseUuid(tenantRaw, "X-Tenant-Id");
        UUID userId;
        if ("PUBLIC_CAREERS".equals(normalizedRole)) {
            userId = parseOptionalUuid(userRaw);
            if (userId == null) userId = new UUID(0L, 0L);
        } else {
            if (userRaw == null || userRaw.trim().isEmpty()) {
                throw new ProblemJson.ApiException(401, "HRM06_MISSING_USER", "Unauthorized", "Missing verified user claim.");
            }
            userId = parseUuid(userRaw, "X-User-Id");
        }

        UUID employeeId = parseOptionalUuid(h.getFirst("X-Employee-Id"));
        UUID collegeId = parseOptionalUuid(h.getFirst(GatewayHmacProtocol.HEADER_COLLEGE_ID));
        UUID departmentId = parseOptionalUuid(h.getFirst("X-Department-Id"));
        UUID roundId = parseOptionalUuid(h.getFirst("X-Interview-Round-Id"));

        return new Hrm06SecurityContext(tenantId, userId, employeeId, collegeId, departmentId, roundId, normalizedRole, corrId);
    }

    public static String normalizeRole(String raw) {
        if (raw == null) return "";
        String r = raw.trim().toUpperCase(Locale.ROOT);
        if ("PUBLIC_CAREERS".equals(r)) return "PUBLIC_CAREERS";
        if ("EXTERNAL_PANELIST".equals(r)) return "EXTERNAL_PANELIST";
        if ("R40".equals(r) || "CANDIDATE".equals(r)) return "CANDIDATE";
        if ("R30".equals(r) || "GUEST".equals(r)) return "GUEST";
        if ("R17".equals(r) || "HR_MANAGER".equals(r)) return "HR_MANAGER";
        if ("R18".equals(r) || "HR_OFFICER".equals(r)) return "HR_OFFICER";
        if ("R05".equals(r) || "PRINCIPAL".equals(r)) return "PRINCIPAL";
        if ("R06".equals(r) || "VICE_PRINCIPAL".equals(r)) return "VICE_PRINCIPAL";
        if ("R31".equals(r) || "REGISTRAR".equals(r)) return "REGISTRAR";
        if ("R08".equals(r) || "HOD".equals(r)) return "HOD";
        if ("R10".equals(r) || "FACULTY".equals(r) || "TEACHER".equals(r)) return "FACULTY";
        if ("R04".equals(r) || "COLLEGE_ADMIN".equals(r) || "ACADEMIC_ADMIN".equals(r)) return "COLLEGE_ADMIN";
        if ("R28".equals(r) || "AUDITOR".equals(r)) return "AUDITOR";
        if ("R27".equals(r) || "SERVICE_CLIENT".equals(r)) return "SERVICE_CLIENT";
        if ("R21".equals(r) || "LIBRARIAN".equals(r)) return "LIBRARIAN";
        if ("R24".equals(r) || "FACILITY_MANAGER".equals(r)) return "FACILITY_MANAGER";
        if ("R38".equals(r) || "IAM_OPERATOR".equals(r)) return "IAM_OPERATOR";
        if ("R07".equals(r) || "DEAN".equals(r)) return "DEAN";
        if ("R09".equals(r) || "PROGRAM_COORDINATOR".equals(r) || "COORDINATOR".equals(r)) return "PROGRAM_COORDINATOR";
        if ("R02".equals(r) || "SYSTEM_ADMIN".equals(r)) return "SYSTEM_ADMIN";
        if ("R25".equals(r) || "STUDENT".equals(r)) return "STUDENT";
        if ("R26".equals(r) || "PARENT".equals(r)) return "PARENT";
        return r;
    }

    public boolean isPublicCareers() { return "PUBLIC_CAREERS".equals(roleCode); }
    public boolean isCandidate() { return "CANDIDATE".equals(roleCode); }
    public boolean isHrManager() { return "HR_MANAGER".equals(roleCode); }
    public boolean isHrOfficer() { return "HR_OFFICER".equals(roleCode); }
    public boolean isHr() { return isHrManager() || isHrOfficer(); }
    public boolean isPrincipal() { return "PRINCIPAL".equals(roleCode); }
    public boolean isFallbackApprover() { return "VICE_PRINCIPAL".equals(roleCode) || "REGISTRAR".equals(roleCode); }
    public boolean isHod() { return "HOD".equals(roleCode); }
    public boolean isFaculty() { return "FACULTY".equals(roleCode); }
    public boolean isExternalPanelist() { return "EXTERNAL_PANELIST".equals(roleCode); }
    public boolean isCollegeAdmin() { return "COLLEGE_ADMIN".equals(roleCode); }
    public boolean isAuditor() { return "AUDITOR".equals(roleCode); }
    public boolean isServiceClient() { return "SERVICE_CLIENT".equals(roleCode); }
    public boolean isCampusTaskOwner() {
        return "LIBRARIAN".equals(roleCode) || "FACILITY_MANAGER".equals(roleCode) || "IAM_OPERATOR".equals(roleCode);
    }

    public String getTaskOwnerGroup() {
        if ("LIBRARIAN".equals(roleCode)) return "LIBRARY";
        if ("FACILITY_MANAGER".equals(roleCode)) return "FACILITIES";
        if ("IAM_OPERATOR".equals(roleCode)) return "IT";
        if (isHr()) return "HR";
        return null;
    }

    public UUID getTenantId() { return tenantId; }
    public UUID getUserId() { return userId; }
    public UUID getEmployeeId() { return employeeId; }
    public UUID getCollegeId() { return collegeId; }
    public UUID getDepartmentId() { return departmentId; }
    public UUID getInterviewRoundId() { return interviewRoundId; }
    public String getRoleCode() { return roleCode; }
    public String getCorrelationId() { return correlationId; }

    private static UUID parseUuid(String raw, String field) {
        try { return UUID.fromString(raw.trim()); }
        catch (IllegalArgumentException ex) {
            throw new ProblemJson.ApiException(400, "HRM06_INVALID_CLAIM", "Bad Request", "Invalid UUID for " + field);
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
