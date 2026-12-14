package com.campx.hrm.analytics.util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * RFC 7807 application/problem+json serializer & domain API exception (US-004).
 * Explicitly distinguishes D_RBAC_M12_VIOLATION (salary/appraisal drill-downs)
 * from TIER_VIOLATION (dept attrition/exit-reasons/out-of-tier access).
 */
public final class ProblemJson {

    private ProblemJson() {}

    public static String serialize(int status, String code, String title, String detail, String instance, String correlationId) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("type", "https://campxsync.dev/problems/hrm08/" + (code == null ? "error" : code.toLowerCase()));
        m.put("title", title == null ? "Error" : title);
        m.put("status", Integer.valueOf(status));
        m.put("code", code == null ? "HRM08_ERROR" : code);
        m.put("detail", detail == null ? "" : detail);
        if (instance != null) m.put("instance", instance);
        if (correlationId != null) m.put("correlationId", correlationId);
        return JsonUtil.toJson(m);
    }

    public static ApiException rbacM12Violation(String detail) {
        return new ApiException(403, "D_RBAC_M12_VIOLATION", "Forbidden (D-RBAC-M12)", detail);
    }

    public static ApiException tierViolation(String detail) {
        return new ApiException(403, "TIER_VIOLATION", "Forbidden (Sensitivity Tier)", detail);
    }

    public static ApiException sodViolation(String detail) {
        return new ApiException(403, "SOD_VIOLATION", "Forbidden (Segregation of Duties)", detail);
    }

    public static ApiException differencingViolation(String detail) {
        return new ApiException(403, "DIFFERENCING_GUARD_TRIGGERED", "Forbidden (Differencing Guard)", detail);
    }

    public static final class ApiException extends RuntimeException {
        private final int status;
        private final String code;
        private final String title;

        public ApiException(int status, String code, String title, String detail) {
            super(detail);
            this.status = status;
            this.code = code;
            this.title = title;
        }

        public int getStatus() { return status; }
        public String getCode() { return code; }
        public String getTitle() { return title; }
    }
}
