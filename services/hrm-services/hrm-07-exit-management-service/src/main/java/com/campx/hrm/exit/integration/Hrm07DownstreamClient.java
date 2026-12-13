package com.campx.hrm.exit.integration;

import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.security.Hrm07SecurityMasker;
import com.campx.hrm.exit.util.JsonUtil;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Signed internal REST client from HRM-07 (:8121) to HRM-01 (:8115), HRM-02 (:8116),
 * HRM-03 (:8117), HRM-05 (:8119), and STM-06 (:8098).
 *
 * Uses the canonical 6-field GatewayHmacProtocol.buildCanonicalPayload(timestamp, method, path, userId, tenantId, bodySha256).
 * ZERO direct SQL writes to any downstream service's tables (US-042).
 */
public class Hrm07DownstreamClient {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm07DownstreamClient.class);

    private final String hrm01BaseUrl;
    private final String hrm02BaseUrl;
    private final String hrm03BaseUrl;
    private final String hrm05BaseUrl;
    private final String stm06BaseUrl;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;

    public Hrm07DownstreamClient() {
        this(
                envOrProp("HRM01_BASE_URL", "http://localhost:8115"),
                envOrProp("HRM02_BASE_URL", "http://localhost:8116"),
                envOrProp("HRM03_BASE_URL", "http://localhost:8117"),
                envOrProp("HRM05_BASE_URL", "http://localhost:8119"),
                envOrProp("STM06_BASE_URL", "http://localhost:8098"),
                2500,
                5000
        );
    }

    public Hrm07DownstreamClient(String hrm01BaseUrl, String hrm02BaseUrl, String hrm03BaseUrl,
                                 String hrm05BaseUrl, String stm06BaseUrl, int connectTimeoutMs, int readTimeoutMs) {
        this.hrm01BaseUrl = trimSlash(hrm01BaseUrl);
        this.hrm02BaseUrl = trimSlash(hrm02BaseUrl);
        this.hrm03BaseUrl = trimSlash(hrm03BaseUrl);
        this.hrm05BaseUrl = trimSlash(hrm05BaseUrl);
        this.stm06BaseUrl = trimSlash(stm06BaseUrl);
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
    }

    public static final class CallResult {
        public final boolean reachable;
        public final int statusCode;
        public final Map<String, Object> body;
        public final String error;

        public CallResult(boolean reachable, int statusCode, Map<String, Object> body, String error) {
            this.reachable = reachable;
            this.statusCode = statusCode;
            this.body = body;
            this.error = error;
        }

        public boolean isSuccess() {
            return reachable && statusCode >= 200 && statusCode < 300;
        }
    }

    /**
     * HRM-01 Option A status handoff: NOTICE_PERIOD, ACTIVE (revert), EXITED, RETIRED, DECEASED.
     */
    public CallResult notifyHrm01StatusHandoff(Hrm07SecurityContext ctx, UUID employeeId, UUID caseId,
                                               String targetStatus, String exitReason, String expectedExitDate,
                                               String idempotencyKey) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("employeeId", employeeId.toString());
        payload.put("caseId", caseId.toString());
        payload.put("targetStatus", targetStatus);
        if (exitReason != null) payload.put("exitReason", exitReason);
        if (expectedExitDate != null) payload.put("expectedExitDate", expectedExitDate);
        return postJson(hrm01BaseUrl, "/api/v1/hrm/01/integrations/hrm07/status-handoff", ctx, payload, idempotencyKey);
    }

    /**
     * US-009: Query HRM-01 upcoming retirements & contract expiries.
     */
    public CallResult getHrm01UpcomingSeparations(Hrm07SecurityContext ctx, int days) {
        return getJson(hrm01BaseUrl, "/api/v1/hrm/01/integrations/hrm07/upcoming-separations", "?days=" + days, ctx);
    }

    /**
     * HRM-05 provisional exit / salary-hold / hold-cancellation.
     */
    public CallResult notifyHrm05ProvisionalExit(Hrm07SecurityContext ctx, UUID employeeId, UUID caseId,
                                                 String action, String approvedLwd, String reason,
                                                 String idempotencyKey) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("employeeId", employeeId.toString());
        payload.put("caseId", caseId.toString());
        payload.put("action", action);
        if (approvedLwd != null) payload.put("approvedLwd", approvedLwd);
        if (reason != null) payload.put("reason", reason);
        return postJson(hrm05BaseUrl, "/api/v1/hrm/05/integrations/hrm07/provisional-exit", ctx, payload, idempotencyKey);
    }

    /**
     * US-027/028: HRM-05 final raw FnF intake (zero gratuity math in HRM-07).
     */
    public CallResult notifyHrm05FinalFnf(Hrm07SecurityContext ctx, Map<String, Object> fnfPayload, String idempotencyKey) {
        return postJson(hrm05BaseUrl, "/api/v1/hrm/05/integrations/hrm07/final-fnf-intake", ctx, fnfPayload, idempotencyKey);
    }

    /**
     * US-028: HRM-05 post-closure supplementary late-dues addendum.
     */
    public CallResult notifyHrm05PostClosureAddendum(Hrm07SecurityContext ctx, Map<String, Object> addendumPayload, String idempotencyKey) {
        return postJson(hrm05BaseUrl, "/api/v1/hrm/05/integrations/hrm07/post-closure-addendum", ctx, addendumPayload, idempotencyKey);
    }

    /**
     * US-029: STM-06 thin additive upload/token hooks.
     */
    public CallResult requestStm06DownloadToken(Hrm07SecurityContext ctx, UUID documentId) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("documentId", documentId.toString());
        return postJson(stm06BaseUrl, "/api/v1/documents/hrm07/download-token", ctx, payload, null);
    }

    /**
     * Read-only leave/attendance lookups (graceful when downstream is offline in isolated tests).
     */
    public CallResult fetchHrm02LeaveBalance(Hrm07SecurityContext ctx, UUID employeeId) {
        return getJson(hrm02BaseUrl, "/api/v1/hrm/02/employees/" + employeeId + "/balances", "", ctx);
    }

    public CallResult fetchHrm03AttendanceSummary(Hrm07SecurityContext ctx, UUID employeeId, String fromDate, String toDate) {
        return getJson(hrm03BaseUrl, "/api/v1/hrm/03/employees/" + employeeId + "/attendance-summary",
                "?from=" + fromDate + "&to=" + toDate, ctx);
    }

    private CallResult getJson(String baseUrl, String path, String queryString, Hrm07SecurityContext ctx) {
        return send("GET", baseUrl, path, queryString, ctx, new byte[0], null);
    }

    private CallResult postJson(String baseUrl, String path, Hrm07SecurityContext ctx,
                                Map<String, Object> payload, String idempotencyKey) {
        byte[] bodyBytes = JsonUtil.toJson(payload).getBytes(StandardCharsets.UTF_8);
        return send("POST", baseUrl, path, "", ctx, bodyBytes, idempotencyKey);
    }

    private CallResult send(String method, String baseUrl, String path, String queryString,
                            Hrm07SecurityContext ctx, byte[] bodyBytes, String idempotencyKey) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(baseUrl + path + (queryString == null ? "" : queryString));
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod(method);
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestProperty("Accept", "application/json");
            if (bodyBytes.length > 0) {
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            }
            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                conn.setRequestProperty("Idempotency-Key", idempotencyKey.trim());
            }

            String tenantId = ctx.getTenantId() != null ? ctx.getTenantId().toString() : "";
            String userId = ctx.getUserId() != null ? ctx.getUserId().toString() : "";
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, tenantId);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, userId);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, ctx.getRoleCode());
            if (ctx.getCollegeId() != null) {
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_COLLEGE_ID, ctx.getCollegeId().toString());
            }
            if (ctx.getDepartmentId() != null) {
                conn.setRequestProperty("X-Department-Id", ctx.getDepartmentId().toString());
            }
            if (ctx.getCorrelationId() != null) {
                conn.setRequestProperty("X-Correlation-Id", ctx.getCorrelationId());
            }

            String secret = envOrProp("CAMPX_GATEWAY_HMAC_SECRET", envOrProp("GATEWAY_HMAC_SECRET", ""));
            if (secret != null && !secret.trim().isEmpty()) {
                String ts = String.valueOf(System.currentTimeMillis() / 1000L);
                String bodySha = GatewayHmacProtocol.sha256Hex(bodyBytes);
                String canonical = GatewayHmacProtocol.buildCanonicalPayload(ts, method, path, userId, tenantId, bodySha);
                String sig = GatewayHmacProtocol.calculateHmac(secret, canonical);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, ts);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE, sig);
            }

            if (bodyBytes.length > 0) {
                conn.setDoOutput(true);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bodyBytes);
                }
            }

            int status = conn.getResponseCode();
            InputStream is = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String respText = readFully(is);
            Map<String, Object> parsed = respText.trim().startsWith("{")
                    ? JsonUtil.parseObject(respText)
                    : new LinkedHashMap<String, Object>();
            return new CallResult(true, status, parsed, status >= 400 ? Hrm07SecurityMasker.maskSensitive(respText) : null);
        } catch (Exception ex) {
            logger.warn("HRM-07 downstream call {} {} unavailable: {}", method, path, Hrm07SecurityMasker.maskSensitive(ex.getMessage()));
            return new CallResult(false, 0, new LinkedHashMap<String, Object>(), ex.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readFully(InputStream is) {
        if (is == null) return "";
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String envOrProp(String key, String fallback) {
        String p = System.getProperty(key);
        if (p != null && !p.trim().isEmpty()) return p.trim();
        String e = System.getenv(key);
        if (e != null && !e.trim().isEmpty()) return e.trim();
        return fallback;
    }

    private static String trimSlash(String url) {
        return url != null && url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
