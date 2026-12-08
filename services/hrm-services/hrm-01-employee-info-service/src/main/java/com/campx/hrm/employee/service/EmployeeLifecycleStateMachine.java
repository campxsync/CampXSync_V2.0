package com.campx.hrm.employee.service;

import com.campx.hrm.employee.security.Hrm01SecurityContext;
import com.campx.hrm.employee.util.ProblemJson;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 11-state Employee Lifecycle State Machine (HRM01-OD-03, US-040, US-041)
 * and T1-T4 Field Sensitivity Masking / Projection (HRM01-OD-05, US-018).
 */
public final class EmployeeLifecycleStateMachine {

    public static final Set<String> VALID_STATUSES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "DRAFT", "PENDING_VERIFICATION", "ACTIVE", "PROBATION", "ON_LEAVE",
            "SUSPENDED", "NOTICE_PERIOD", "EXITED", "RETIRED", "DECEASED", "ARCHIVED"
    )));

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = new HashMap<>();

    static {
        ALLOWED_TRANSITIONS.put("DRAFT", set("PENDING_VERIFICATION", "ACTIVE", "ARCHIVED"));
        ALLOWED_TRANSITIONS.put("PENDING_VERIFICATION", set("ACTIVE", "PROBATION", "DRAFT", "ARCHIVED"));
        ALLOWED_TRANSITIONS.put("ACTIVE", set("PROBATION", "ON_LEAVE", "SUSPENDED", "NOTICE_PERIOD", "EXITED", "RETIRED", "DECEASED"));
        ALLOWED_TRANSITIONS.put("PROBATION", set("ACTIVE", "ON_LEAVE", "SUSPENDED", "NOTICE_PERIOD", "EXITED", "DECEASED"));
        ALLOWED_TRANSITIONS.put("ON_LEAVE", set("ACTIVE", "PROBATION", "SUSPENDED", "NOTICE_PERIOD", "EXITED", "RETIRED", "DECEASED"));
        ALLOWED_TRANSITIONS.put("SUSPENDED", set("ACTIVE", "PROBATION", "EXITED", "ARCHIVED"));
        ALLOWED_TRANSITIONS.put("NOTICE_PERIOD", set("ACTIVE", "EXITED", "RETIRED", "DECEASED"));
        ALLOWED_TRANSITIONS.put("EXITED", set("ARCHIVED", "ACTIVE")); // ACTIVE only via rehire
        ALLOWED_TRANSITIONS.put("RETIRED", set("ARCHIVED"));
        ALLOWED_TRANSITIONS.put("DECEASED", set("ARCHIVED"));
        ALLOWED_TRANSITIONS.put("ARCHIVED", Collections.<String>emptySet());
    }

    private EmployeeLifecycleStateMachine() {}

    private static Set<String> set(String... vals) {
        return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(vals)));
    }

    public static void validateTransition(String fromStatus, String toStatus, String reason) {
        if (toStatus == null || !VALID_STATUSES.contains(toStatus)) {
            throw new ProblemJson.ApiException(422, "HRM01_INVALID_STATUS", "Unprocessable Entity",
                    "Invalid employment status: " + toStatus);
        }
        if (reason == null || reason.trim().isEmpty()) {
            throw new ProblemJson.ApiException(422, "HRM01_REASON_REQUIRED", "Unprocessable Entity",
                    "A mandatory reason is required for employment status transitions.");
        }
        if (fromStatus == null || !ALLOWED_TRANSITIONS.containsKey(fromStatus)) {
            throw new ProblemJson.ApiException(422, "HRM01_INVALID_TRANSITION", "Unprocessable Entity",
                    "Unknown source status: " + fromStatus);
        }
        if (!ALLOWED_TRANSITIONS.get(fromStatus).contains(toStatus)) {
            throw new ProblemJson.ApiException(422, "HRM01_ILLEGAL_TRANSITION", "Unprocessable Entity",
                    "Transition from " + fromStatus + " to " + toStatus + " is not permitted.");
        }
    }

    public static String maskIdentifier(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "****";
        String s = raw.trim();
        if (s.length() <= 4) return "****";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length() - 4; i++) sb.append('*');
        sb.append(s.substring(s.length() - 4));
        return sb.toString();
    }

    /**
     * Projects employee fields strictly according to T1-T4 sensitivity tiers and caller role/self scope (US-018, US-025).
     */
    public static Map<String, Object> projectProfile(Map<String, Object> full, Hrm01SecurityContext ctx, boolean isSelf) {
        Map<String, Object> out = new LinkedHashMap<>();
        // T1: Basic directory
        copyIfPresent(full, out, "id", "employeeNo", "displayName", "status", "collegeId", "departmentId", "departmentName");
        // T2: Operational institutional
        copyIfPresent(full, out, "employmentType", "staffCategory", "designationId", "designationName",
                "reportingManagerId", "officialEmail", "officialPhone", "dateOfJoining", "rowVersion");
        // T3: Restricted personal — HR Manager/Officer or Self only
        if (ctx.isHrWriter() || isSelf) {
            copyIfPresent(full, out, "firstName", "middleName", "lastName", "dateOfBirth", "gender",
                    "bloodGroup", "nationality", "maritalStatus", "personalEmail", "personalPhone",
                    "confirmationDate", "probationEndDate", "dateOfExit", "exitReason");
        }
        // T4: Never return raw government IDs in general profile; only masked identifier summaries for HR/Self
        if ((ctx.isHrWriter() || isSelf) && full.containsKey("identifiers")) {
            out.put("identifiers", full.get("identifiers"));
        }
        return out;
    }

    private static void copyIfPresent(Map<String, Object> src, Map<String, Object> dst, String... keys) {
        for (String k : keys) {
            if (src.containsKey(k)) {
                dst.put(k, src.get(k));
            }
        }
    }
}
