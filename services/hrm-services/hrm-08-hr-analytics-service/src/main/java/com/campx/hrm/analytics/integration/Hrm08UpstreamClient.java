package com.campx.hrm.analytics.integration;

import com.campx.hrm.analytics.security.Hrm08SecurityContext;
import com.campx.hrm.analytics.security.Hrm08SecurityMasker;
import com.campx.hrm.analytics.util.JsonUtil;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Signed read-only R27 REST client from HRM-08 (:8122) to upstream HRM services
 * (HRM-01..HRM-07, optional HRM-09) and Shared Document Service STM-06 (:8098).
 *
 * Enforces Blueprint V1.1.1 §9:
 *  - Outbound SERVICE_CLIENT (R27) identity + canonical 6-field Gateway HMAC signing
 *  - Strictly read-only consumption from HRM-01..07/09 (ZERO direct SQL against upstream tables)
 *  - Graceful degradation (reachable=false -> sourceStatus=UNAVAILABLE) when HRM-09 or any upstream is offline
 *  - STM-06 export artifact upload & short-lived signed download token (zero binaries in HRM-08 DB)
 */
public class Hrm08UpstreamClient {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm08UpstreamClient.class);

    private final String hrm01BaseUrl;
    private final String hrm02BaseUrl;
    private final String hrm03BaseUrl;
    private final String hrm04BaseUrl;
    private final String hrm05BaseUrl;
    private final String hrm06BaseUrl;
    private final String hrm07BaseUrl;
    private final String hrm09BaseUrl;
    private final String stm06BaseUrl;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;

    public Hrm08UpstreamClient() {
        this(
                envOrProp("HRM01_BASE_URL", "http://localhost:8115"),
                envOrProp("HRM02_BASE_URL", "http://localhost:8116"),
                envOrProp("HRM03_BASE_URL", "http://localhost:8117"),
                envOrProp("HRM04_BASE_URL", "http://localhost:8118"),
                envOrProp("HRM05_BASE_URL", "http://localhost:8119"),
                envOrProp("HRM06_BASE_URL", "http://localhost:8120"),
                envOrProp("HRM07_BASE_URL", "http://localhost:8121"),
                envOrProp("HRM09_BASE_URL", "http://localhost:8123"),
                envOrProp("STM06_BASE_URL", "http://localhost:8098"),
                2000,
                4000
        );
    }

    public Hrm08UpstreamClient(String hrm01BaseUrl, String hrm02BaseUrl, String hrm03BaseUrl,
                               String hrm04BaseUrl, String hrm05BaseUrl, String hrm06BaseUrl,
                               String hrm07BaseUrl, String hrm09BaseUrl, String stm06BaseUrl,
                               int connectTimeoutMs, int readTimeoutMs) {
        this.hrm01BaseUrl = trimSlash(hrm01BaseUrl);
        this.hrm02BaseUrl = trimSlash(hrm02BaseUrl);
        this.hrm03BaseUrl = trimSlash(hrm03BaseUrl);
        this.hrm04BaseUrl = trimSlash(hrm04BaseUrl);
        this.hrm05BaseUrl = trimSlash(hrm05BaseUrl);
        this.hrm06BaseUrl = trimSlash(hrm06BaseUrl);
        this.hrm07BaseUrl = trimSlash(hrm07BaseUrl);
        this.hrm09BaseUrl = trimSlash(hrm09BaseUrl);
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

        public String toSourceStatus() {
            if (isSuccess()) return "SUCCESS";
            if (reachable && statusCode >= 500) return "DEGRADED";
            return "UNAVAILABLE";
        }
    }

    // --- US-011: HRM-01, HRM-02, HRM-03 ---
    public CallResult fetchHrm01Workforce(Hrm08SecurityContext r27Ctx, LocalDate asOfDate) {
        String qs = asOfDate != null ? "?asOfDate=" + asOfDate : "";
        return getJson(hrm01BaseUrl, "/api/v1/hrm/01/analytics/workforce", qs, r27Ctx);
    }

    public CallResult fetchHrm02LeaveSummary(Hrm08SecurityContext r27Ctx, String periodKey) {
        String qs = periodKey != null ? "?periodKey=" + periodKey : "";
        return getJson(hrm02BaseUrl, "/api/v1/hrm/02/balances", qs, r27Ctx);
    }

    public CallResult fetchHrm03AttendanceProjections(Hrm08SecurityContext r27Ctx, String periodKey) {
        String qs = periodKey != null ? "?periodKey=" + periodKey : "";
        return getJson(hrm03BaseUrl, "/api/v1/hrm/03/integrations/analytics/projections", qs, r27Ctx);
    }

    // --- US-012: HRM-04 (zero comment text), HRM-05 (anonymized comp bands + live PF/ESI/PT) ---
    public CallResult fetchHrm04AppraisalSummary(Hrm08SecurityContext r27Ctx, String periodKey) {
        String qs = periodKey != null ? "?periodKey=" + periodKey : "";
        return getJson(hrm04BaseUrl, "/api/v1/hrm/04/integrations/analytics/summary", qs, r27Ctx);
    }

    public CallResult fetchHrm05CompensationBands(Hrm08SecurityContext r27Ctx, String periodKey) {
        String qs = periodKey != null ? "?periodKey=" + periodKey : "";
        return getJson(hrm05BaseUrl, "/api/v1/hrm/05/integrations/analytics/compensation-summary", qs, r27Ctx);
    }

    public CallResult fetchHrm05LivePfEsiPtRoster(Hrm08SecurityContext r27Ctx, LocalDate asOfDate) {
        String qs = asOfDate != null ? "?asOfDate=" + asOfDate : "";
        return getJson(hrm05BaseUrl, "/api/v1/hrm/05/integrations/analytics/statutory-pf-esi-pt", qs, r27Ctx);
    }

    // --- US-013: HRM-06, HRM-07, optional HRM-09 ---
    public CallResult fetchHrm06RecruitmentFunnel(Hrm08SecurityContext r27Ctx, String periodKey) {
        String qs = periodKey != null ? "?periodKey=" + periodKey : "";
        return getJson(hrm06BaseUrl, "/api/v1/hrm/06/integrations/analytics/recruitment-funnel", qs, r27Ctx);
    }

    public CallResult fetchHrm07AttritionSummary(Hrm08SecurityContext r27Ctx, String periodKey) {
        String qs = periodKey != null ? "?periodKey=" + periodKey : "";
        return getJson(hrm07BaseUrl, "/api/v1/hrm/07/integrations/analytics/attrition-summary", qs, r27Ctx);
    }

    public CallResult fetchHrm09TrainingSummary(Hrm08SecurityContext r27Ctx, String periodKey) {
        String qs = periodKey != null ? "?periodKey=" + periodKey : "";
        return getJson(hrm09BaseUrl, "/api/v1/hrm/09/integrations/analytics/training-summary", qs, r27Ctx);
    }

    // --- US-026: STM-06 Export Artifact Upload & Signed Download Token ---
    public CallResult uploadExportArtifactToStm06(Hrm08SecurityContext r27Ctx, UUID exportId, String templateCode,
                                                  String sensitivityTier, String outputFormat, int ttlDays,
                                                  String contentBase64, String sha256Hex, String idempotencyKey) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("exportId", exportId.toString());
        payload.put("templateCode", templateCode);
        payload.put("sensitivityTier", sensitivityTier);
        payload.put("outputFormat", outputFormat);
        payload.put("retentionPolicyCode", "A4".equalsIgnoreCase(sensitivityTier) ? "HRM08_A4_SHORT_TTL" : "HRM08_STANDARD_TTL");
        payload.put("ttlDays", Integer.valueOf(ttlDays));
        payload.put("encryptedAtRest", Boolean.TRUE);
        payload.put("sha256", sha256Hex);
        payload.put("contentBase64", contentBase64);
        return postJson(stm06BaseUrl, "/api/v1/documents/hrm08/exports", r27Ctx, payload, idempotencyKey);
    }

    public CallResult requestStm06DownloadToken(Hrm08SecurityContext r27Ctx, UUID documentId) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("documentId", documentId.toString());
        payload.put("ttlSeconds", Integer.valueOf(300));
        return postJson(stm06BaseUrl, "/api/v1/documents/hrm08/download-token", r27Ctx, payload, null);
    }

    private CallResult getJson(String baseUrl, String path, String queryString, Hrm08SecurityContext ctx) {
        return send("GET", baseUrl, path, queryString, ctx, new byte[0], null);
    }

    private CallResult postJson(String baseUrl, String path, Hrm08SecurityContext ctx,
                                Map<String, Object> payload, String idempotencyKey) {
        byte[] bodyBytes = JsonUtil.toJson(payload).getBytes(StandardCharsets.UTF_8);
        return send("POST", baseUrl, path, "", ctx, bodyBytes, idempotencyKey);
    }

    private static final int MAX_RESPONSE_BYTES = 4 * 1024 * 1024; // 4 MB cap

    private CallResult send(String method, String baseUrl, String path, String queryString,
                            Hrm08SecurityContext ctx, byte[] bodyBytes, String idempotencyKey) {
        HttpURLConnection conn = null;
        try {
            String secret = envOrProp("CAMPX_GATEWAY_HMAC_SECRET", envOrProp("GATEWAY_HMAC_SECRET", ""));
            if (GatewayHmacSecurityConfig.isInternalAuthEnabled() && (secret == null || secret.trim().isEmpty())) {
                return new CallResult(false, 0, new LinkedHashMap<String, Object>(),
                        "Refusing unsigned outbound SERVICE_CLIENT call: Gateway HMAC secret missing.");
            }
            URL url = new URL(baseUrl + path + (queryString == null ? "" : queryString));
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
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
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, "SERVICE_CLIENT");
            if (ctx.getClientScope() != null && !ctx.getClientScope().isEmpty()) {
                conn.setRequestProperty("X-Client-Scope", ctx.getClientScope());
            }
            if (ctx.getCorrelationId() != null) {
                conn.setRequestProperty("X-Correlation-Id", ctx.getCorrelationId());
            }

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
            return new CallResult(true, status, parsed, status >= 400 ? Hrm08SecurityMasker.maskForLog(respText) : null);
        } catch (Exception ex) {
            String masked = Hrm08SecurityMasker.maskForLog(ex.getMessage());
            logger.warn("HRM-08 upstream call {} {} unavailable: {}", method, path, masked);
            return new CallResult(false, 0, new LinkedHashMap<String, Object>(), masked);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readFully(InputStream is) {
        if (is == null) return "";
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > MAX_RESPONSE_BYTES) break;
                bos.write(buf, 0, n);
            }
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
