package com.campx.hrm.attendance.util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * RFC 7807 application/problem+json builder. Never leaks stack traces, secrets, regularization notes, or PII.
 */
public final class ProblemJson {

    private ProblemJson() {}

    public static String build(int status, String code, String title, String detail, String instance, String correlationId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "https://campxsync.edu/errors/" + code.toLowerCase().replace('_', '-'));
        body.put("title", title);
        body.put("status", status);
        body.put("code", code);
        body.put("detail", detail);
        if (instance != null) body.put("instance", instance);
        if (correlationId != null) body.put("correlationId", correlationId);
        return JsonUtil.toJson(body);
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
