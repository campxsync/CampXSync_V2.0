package com.campx.hrm.performance.integration;

import com.campx.hrm.performance.security.Hrm04SecurityContext;
import com.campx.hrm.performance.util.JsonUtil;
import com.campx.logger.security.GatewayHmacProtocol;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only client for HRM-01 Employee Information Service (:8115).
 * Never duplicates employee master tables (US-021, US-043).
 */
public class Hrm01Client {

    private final String baseUrl;

    public Hrm01Client() {
        this.baseUrl = System.getProperty("campx.hrm01.url",
                System.getenv().getOrDefault("CAMPX_HRM01_URL", "http://localhost:8115/api/v1/hrm/01"));
    }

    public Hrm01Client(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getEmployeeContext(Hrm04SecurityContext ctx, UUID employeeId) {
        try {
            URL url = new URL(baseUrl + "/employees/" + employeeId + "/context");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(1500);
            conn.setReadTimeout(2500);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, ctx.getTenantId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, ctx.getUserId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, ctx.getRoleCode());
            conn.setRequestProperty("X-Correlation-Id", ctx.getCorrelationId());
            if (conn.getResponseCode() == 200) {
                String body = readStream(conn.getInputStream());
                Object parsed = JsonUtil.parse(body);
                if (parsed instanceof Map) return (Map<String, Object>) parsed;
            }
        } catch (Exception ignored) {
        }
        return Collections.emptyMap();
    }

    private static String readStream(InputStream is) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[2048];
        int n;
        while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
