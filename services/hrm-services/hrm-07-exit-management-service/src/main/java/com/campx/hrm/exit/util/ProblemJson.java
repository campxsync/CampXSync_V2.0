package com.campx.hrm.exit.util;

import com.campx.hrm.exit.security.Hrm07SecurityMasker;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * RFC 7807 application/problem+json builder and typed domain exception (US-004).
 */
public final class ProblemJson {

    private ProblemJson() {}

    public static String build(int status, String code, String title, String detail, String instance, String correlationId) {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("type", "https://campxsync.edu/errors/" + (code == null ? "error" : code.toLowerCase()));
        body.put("title", title == null ? "Error" : title);
        body.put("status", Integer.valueOf(status));
        body.put("code", code == null ? "HRM07_ERROR" : code);
        body.put("detail", Hrm07SecurityMasker.maskSensitive(detail == null ? "" : detail));
        body.put("instance", instance == null ? "" : instance);
        body.put("correlationId", correlationId == null ? "" : correlationId);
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
