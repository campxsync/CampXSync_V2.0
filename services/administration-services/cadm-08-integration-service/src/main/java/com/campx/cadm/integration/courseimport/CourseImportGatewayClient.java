package com.campx.cadm.integration.courseimport;

import com.campx.cadm.integration.util.SimpleJsonParser;
import com.campx.cadm.integration.util.SimpleJsonWriter;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Calls ACD-01 Course Management bulk paths <strong>through the API Gateway</strong>
 * using the end user's Bearer token (forwarded by Gateway to CADM-08).
 * Never uses a CADM-08 service identity.
 */
public class CourseImportGatewayClient {

    public static class DestinationResult {
        public final int status;
        public final String body;
        public final Map<String, Object> json;
        public final String retryAfter;

        DestinationResult(int status, String body, Map<String, Object> json, String retryAfter) {
            this.status = status;
            this.body = body;
            this.json = json;
            this.retryAfter = retryAfter;
        }
    }

    public static class DestinationException extends RuntimeException {
        private final String errorCode;
        private final int httpStatus;
        private final String retryAfter;

        public DestinationException(String errorCode, int httpStatus, String message, String retryAfter) {
            super(message);
            this.errorCode = errorCode;
            this.httpStatus = httpStatus;
            this.retryAfter = retryAfter;
        }

        public String getErrorCode() { return errorCode; }
        public int getHttpStatus() { return httpStatus; }
        public String getRetryAfter() { return retryAfter; }
    }

    private final String gatewayBase;
    private final int timeoutMs;
    private volatile boolean forceUnavailable;

    public CourseImportGatewayClient() {
        this(resolveGatewayBase(), 30_000);
    }

    public CourseImportGatewayClient(String gatewayBase, int timeoutMs) {
        this.gatewayBase = gatewayBase.endsWith("/")
                ? gatewayBase.substring(0, gatewayBase.length() - 1) : gatewayBase;
        this.timeoutMs = timeoutMs;
    }

    public void setForceUnavailable(boolean force) {
        this.forceUnavailable = force;
    }

    private static String resolveGatewayBase() {
        String env = System.getenv("CAMPX_GATEWAY_BASE");
        if (env != null && !env.trim().isEmpty()) return env.trim();
        return System.getProperty("campx.gateway.base", "http://127.0.0.1:8080");
    }

    public DestinationResult validate(String bearerToken, List<Map<String, Object>> rows, String idempotencyKey) {
        return post(CourseImportContract.VALIDATE_PATH, bearerToken, rows, idempotencyKey);
    }

    public DestinationResult commit(String bearerToken, List<Map<String, Object>> rows, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
            throw new DestinationException("CADM08_IDEMPOTENCY_REQUIRED", 400,
                    "Idempotency-Key is required for commit.", null);
        }
        return post(CourseImportContract.COMMIT_PATH, bearerToken, rows, idempotencyKey);
    }

    private DestinationResult post(
            String path, String bearerToken, List<Map<String, Object>> rows, String idempotencyKey) {
        if (forceUnavailable) {
            throw new DestinationException("CADM08_SOURCE_UNAVAILABLE", 503,
                    "source unavailable", null);
        }
        if (bearerToken == null || bearerToken.trim().isEmpty()) {
            throw new DestinationException("CADM08_USER_TOKEN_MISSING", 401,
                    "User session token was not available to call Course Management through the Gateway.", null);
        }
        HttpURLConnection conn = null;
        try {
            Map<String, Object> bodyMap = new LinkedHashMap<String, Object>();
            bodyMap.put("courses", rows);
            String payload = SimpleJsonWriter.toJson(bodyMap);
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);

            URL url = new URL(gatewayBase + path);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(Math.min(timeoutMs, 5000));
            conn.setReadTimeout(timeoutMs);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");
            String auth = bearerToken.trim();
            if (!auth.toLowerCase().startsWith("bearer ")) {
                auth = "Bearer " + auth;
            }
            conn.setRequestProperty("Authorization", auth);
            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                conn.setRequestProperty("Idempotency-Key", idempotencyKey.trim());
            }

            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            int code = conn.getResponseCode();
            String retryAfter = conn.getHeaderField("Retry-After");
            InputStream stream = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String body = readAll(stream);
            Map<String, Object> json = null;
            try {
                json = SimpleJsonParser.parseObject(body);
            } catch (Exception ignore) {
                json = new LinkedHashMap<String, Object>();
            }

            if (code == 429) {
                throw new DestinationException("CADM08_GATEWAY_RATE_LIMITED", 429,
                        "try again in " + (retryAfter == null ? "a few" : retryAfter) + " seconds",
                        retryAfter);
            }
            if (code == 403 || code == 401) {
                throw new DestinationException("CADM08_DESTINATION_NOT_PERMITTED", code,
                        "not permitted", null);
            }
            if (code == 409) {
                throw new DestinationException("CADM08_IDEMPOTENCY_CONFLICT", 409,
                        extractMessage(json, "Idempotency key conflict with a different body."),
                        null);
            }
            if (code >= 500 || code == 502 || code == 503 || code == 504) {
                throw new DestinationException("CADM08_SOURCE_UNAVAILABLE", 503,
                        "source unavailable", null);
            }
            if (code < 200 || code >= 300) {
                throw new DestinationException("CADM08_DESTINATION_ERROR", code,
                        extractMessage(json, "Course Management returned HTTP " + code),
                        null);
            }
            return new DestinationResult(code, body, json, retryAfter);
        } catch (DestinationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DestinationException("CADM08_SOURCE_UNAVAILABLE", 503,
                    "source unavailable", null);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String extractMessage(Map<String, Object> json, String fallback) {
        if (json == null) return fallback;
        Object m = json.get("message");
        if (m == null) m = json.get("error");
        if (m == null) return fallback;
        return String.valueOf(m);
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            bos.write(buf, 0, n);
        }
        return bos.toString("UTF-8");
    }
}
