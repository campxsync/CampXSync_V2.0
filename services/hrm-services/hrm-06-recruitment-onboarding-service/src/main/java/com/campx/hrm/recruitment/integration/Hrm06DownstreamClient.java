package com.campx.hrm.recruitment.integration;

import com.campx.hrm.recruitment.security.Hrm06SecurityContext;
import com.campx.hrm.recruitment.security.SecurityMasker;
import com.campx.hrm.recruitment.util.JsonUtil;
import com.campx.hrm.recruitment.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.security.GatewayHmacProtocol;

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
 * Synchronous idempotent REST client for HRM-01 (:8115), HRM-05 (:8119), STM-06 (:8098),
 * and redacted COMM-01 notification stub (HRM06-OD-04, OD-12, OD-13, G1-5).
 * Never writes directly to HRM-01 or HRM-05 database tables (US-041).
 */
public class Hrm06DownstreamClient {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm06DownstreamClient.class);

    private final String hrm01BaseUrl;
    private final String hrm05BaseUrl;
    private final String stm06BaseUrl;
    private final String internalSecret;

    public Hrm06DownstreamClient() {
        this.hrm01BaseUrl = envOr("CAMPX_HRM01_URL", "http://localhost:8115/api/v1/hrm/01");
        this.hrm05BaseUrl = envOr("CAMPX_HRM05_URL", "http://localhost:8119/api/v1/hrm/05");
        this.stm06BaseUrl = envOr("CAMPX_STM06_URL", "http://localhost:8098/api/v1/documents");
        this.internalSecret = envOr("CAMPX_INTERNAL_SECRET", "campx-dev-internal-hmac-secret-2026");
    }

    public Hrm06DownstreamClient(String hrm01BaseUrl, String hrm05BaseUrl, String stm06BaseUrl, String internalSecret) {
        this.hrm01BaseUrl = hrm01BaseUrl;
        this.hrm05BaseUrl = hrm05BaseUrl;
        this.stm06BaseUrl = stm06BaseUrl;
        this.internalSecret = internalSecret;
    }

    /**
     * Maps HRM-06 employment types to HRM-01 employmentType (G1-5: REGULAR -> PERMANENT).
     */
    public static String mapEmploymentTypeForHrm01(String hrm06Type) {
        if (hrm06Type == null) return "PERMANENT";
        String t = hrm06Type.trim().toUpperCase();
        if ("REGULAR".equals(t)) return "PERMANENT";
        return t;
    }

    public Map<String, Object> handoffToHrm01(Hrm06SecurityContext ctx, Map<String, Object> payload,
                                              UUID existingEmployeeId, String idempotencyKey) {
        if (existingEmployeeId != null) {
            // Internal applicant / re-hire -> UPDATE_EXISTING_MASTER (OD-13)
            String path = "/employees/" + existingEmployeeId;
            return postJson(hrm01BaseUrl + path, "PATCH", "/api/v1/hrm/01" + path, ctx, payload, idempotencyKey);
        }
        String path = "/onboarding-handoff";
        return postJson(hrm01BaseUrl + path, "POST", "/api/v1/hrm/01" + path, ctx, payload, idempotencyKey);
    }

    public Map<String, Object> handoffToHrm05(Hrm06SecurityContext ctx, Map<String, Object> payload, String idempotencyKey) {
        String path = "/integrations/onboarding-intake";
        return postJson(hrm05BaseUrl + path, "POST", "/api/v1/hrm/05" + path, ctx, payload, idempotencyKey);
    }

    public Map<String, Object> uploadToStm06(Hrm06SecurityContext ctx, Map<String, Object> payload) {
        String path = "/hrm06/upload";
        return postJson(stm06BaseUrl + path, "POST", "/api/v1/documents" + path, ctx, payload, null);
    }

    /**
     * Redacted COMM-01 notification stub (US-040: zero PII, Gov IDs, or offer CTC in notification logs/payloads).
     */
    public Map<String, Object> dispatchRedactedNotification(Hrm06SecurityContext ctx, String templateCode, String recipientRef, String summary) {
        String safeSummary = SecurityMasker.mask(summary);
        logger.info("COMM-01 stub dispatch template={} recipientRef={} corr={} summary={}",
                templateCode, recipientRef, ctx.getCorrelationId(), safeSummary);
        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("dispatched", Boolean.TRUE);
        res.put("channel", "COMM-01-STUB");
        res.put("templateCode", templateCode);
        res.put("recipientRef", recipientRef);
        res.put("correlationId", ctx.getCorrelationId());
        return res;
    }

    private Map<String, Object> postJson(String fullUrl, String method, String signedPath, Hrm06SecurityContext ctx,
                                         Map<String, Object> payload, String idempotencyKey) {
        HttpURLConnection conn = null;
        try {
            byte[] bodyBytes = JsonUtil.toJson(payload).getBytes(StandardCharsets.UTF_8);
            URL url = new URL(fullUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("PATCH".equals(method) ? "PUT" : method);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(10000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, ctx.getTenantId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, ctx.getUserId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, ctx.getRoleCode());
            if (ctx.getCollegeId() != null) {
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_COLLEGE_ID, ctx.getCollegeId().toString());
            }
            conn.setRequestProperty("X-Correlation-Id", ctx.getCorrelationId());
            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                conn.setRequestProperty("Idempotency-Key", idempotencyKey.trim());
            }
            String ts = String.valueOf(System.currentTimeMillis());
            String httpVerb = "PATCH".equals(method) ? "PUT" : method;
            String canonical = ts + "\n" + httpVerb + "\n" + signedPath + "\n"
                    + ctx.getUserId().toString() + "\n" + ctx.getRoleCode() + "\n"
                    + ctx.getTenantId().toString() + "\n" + (ctx.getCollegeId() != null ? ctx.getCollegeId().toString() : "")
                    + "\n" + SecurityMasker.sha256Hex(new String(bodyBytes, StandardCharsets.UTF_8));
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(internalSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] sigBytes = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder sigSb = new StringBuilder();
            for (int i = 0; i < sigBytes.length; i++) {
                sigSb.append(String.format("%02x", Integer.valueOf(sigBytes[i] & 0xff)));
            }
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, ts);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE, sigSb.toString());

            try (OutputStream os = conn.getOutputStream()) {
                os.write(bodyBytes);
            }
            int status = conn.getResponseCode();
            InputStream is = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String resp = readAll(is);
            if (status >= 400) {
                throw new ProblemJson.ApiException(502, "HRM06_DOWNSTREAM_FAILED", "Bad Gateway",
                        "Downstream call to " + signedPath + " failed with HTTP " + status);
            }
            return JsonUtil.parseObject(resp);
        } catch (ProblemJson.ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ProblemJson.ApiException(503, "HRM06_DOWNSTREAM_UNAVAILABLE", "Service Unavailable",
                    "Downstream service unavailable for " + signedPath);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "{}";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String envOr(String key, String def) {
        String v = System.getProperty(key);
        if (v == null || v.trim().isEmpty()) v = System.getenv(key);
        return (v == null || v.trim().isEmpty()) ? def : v.trim();
    }
}
