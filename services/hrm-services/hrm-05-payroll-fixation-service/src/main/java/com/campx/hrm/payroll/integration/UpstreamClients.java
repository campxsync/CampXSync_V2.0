package com.campx.hrm.payroll.integration;

import com.campx.hrm.payroll.security.Hrm05SecurityContext;
import com.campx.hrm.payroll.security.SecurityMasker;
import com.campx.hrm.payroll.util.JsonUtil;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.security.GatewayHmacProtocol;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Read-only HTTP clients for HRM-01 (:8115), HRM-02 (:8116), HRM-03 (:8117), HRM-04 (:8118),
 * STM-06 (:8098), and COMM-01 notification stub.
 * Zero mutations to upstream HR services.
 */
public class UpstreamClients {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(UpstreamClients.class);

    private final String hrm01Base;
    private final String hrm02Base;
    private final String hrm03Base;
    private final String hrm04Base;
    private final String stm06Base;

    public UpstreamClients() {
        this.hrm01Base = envOr("CAMPX_HRM01_BASE_URL", "http://127.0.0.1:8115/api/v1/hrm/01");
        this.hrm02Base = envOr("CAMPX_HRM02_BASE_URL", "http://127.0.0.1:8116/api/v1/hrm/02");
        this.hrm03Base = envOr("CAMPX_HRM03_BASE_URL", "http://127.0.0.1:8117/api/v1/hrm/03");
        this.hrm04Base = envOr("CAMPX_HRM04_BASE_URL", "http://127.0.0.1:8118/api/v1/hrm/04");
        this.stm06Base = envOr("CAMPX_STM06_BASE_URL", "http://127.0.0.1:8098/api/v1/documents");
    }

    public Map<String, Object> fetchHrm01EmployeeContext(Hrm05SecurityContext ctx, String employeeId) {
        return getJsonOrNull(ctx, hrm01Base + "/employees/" + employeeId + "/context");
    }

    /**
     * Queries HRM-02 GET /integrations/payroll/lwp-impact?year=YYYY and returns raw response
     * (filtered to payPeriod in Hrm05DomainService without modifying HRM-02).
     */
    public Map<String, Object> fetchHrm02LwpImpact(Hrm05SecurityContext ctx, int year) {
        return getJsonOrNull(ctx, hrm02Base + "/integrations/payroll/lwp-impact?year=" + year);
    }

    public Map<String, Object> fetchHrm03PayrollFacts(Hrm05SecurityContext ctx, String fromDate, String toDate) {
        return getJsonOrNull(ctx, hrm03Base + "/integrations/payroll/facts?fromDate=" + fromDate + "&toDate=" + toDate);
    }

    public Map<String, Object> fetchHrm04PayrollRatings(Hrm05SecurityContext ctx, String cycleId) {
        String q = (cycleId != null && !cycleId.isEmpty()) ? ("?cycleId=" + cycleId) : "";
        return getJsonOrNull(ctx, hrm04Base + "/integrations/payroll/ratings" + q);
    }

    public boolean verifyStm06DocumentExists(Hrm05SecurityContext ctx, String documentRef) {
        if (documentRef == null || documentRef.trim().isEmpty()) return false;
        Map<String, Object> res = getJsonOrNull(ctx, stm06Base + "/" + documentRef.trim());
        return res != null;
    }

    /**
     * Redacted COMM-01 notification stub (US-058): zero salary figures or F4 identifiers.
     */
    public void emitNotification(Hrm05SecurityContext ctx, String templateCode, String entityRef, String status) {
        logger.info("COMM-01 stub notification [corr={}, template={}, entityRef={}, status={}, tenant={}]",
                ctx.getCorrelationId(), templateCode, SecurityMasker.mask(entityRef), status, ctx.getTenantId());
    }

    private Map<String, Object> getJsonOrNull(Hrm05SecurityContext ctx, String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(2500);
            conn.setReadTimeout(3500);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, ctx.getTenantId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, ctx.getUserId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, ctx.getRoleCode());
            conn.setRequestProperty("X-Correlation-Id", ctx.getCorrelationId());
            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                try (InputStream is = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[2048];
                    int n;
                    while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
                    return JsonUtil.parseObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
                }
            }
            return null;
        } catch (Exception ex) {
            logger.warn("Upstream GET {} unavailable [corr={}]: {}", urlStr, ctx.getCorrelationId(), SecurityMasker.mask(ex.getMessage()));
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String envOr(String key, String def) {
        String v = System.getProperty(key);
        if (v == null || v.trim().isEmpty()) v = System.getenv(key);
        return (v == null || v.trim().isEmpty()) ? def : v.trim();
    }
}
