package com.campx.hrm.performance.integration;

import com.campx.hrm.performance.security.Hrm04SecurityContext;
import com.campx.hrm.performance.util.JsonUtil;
import com.campx.logger.security.GatewayHmacProtocol;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Privacy-safe client for HRM-02 Leave Management (:8116).
 * Strictly strips leave types and medical/maternity reasons (HRM04-OD-12, US-029, US-061).
 */
public class Hrm02Client {

    private final String baseUrl;

    public Hrm02Client() {
        this.baseUrl = System.getProperty("campx.hrm02.url",
                System.getenv().getOrDefault("CAMPX_HRM02_URL", "http://localhost:8116/api/v1/hrm/02"));
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getPrivacySafeLeaveAggregate(Hrm04SecurityContext ctx, UUID employeeId) {
        Map<String, Object> safe = new LinkedHashMap<>();
        safe.put("employeeRef", employeeId.toString());
        safe.put("totalLeaveDays", 0);
        safe.put("sourceStatus", "UNAVAILABLE");
        try {
            URL url = new URL(baseUrl + "/integrations/employees/summary:batch");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(1500);
            conn.setReadTimeout(2500);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, ctx.getTenantId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, ctx.getUserId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, ctx.getRoleCode());
            String payload = JsonUtil.toJson(Collections.singletonMap("employeeIds", Collections.singletonList(employeeId.toString())));
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload.getBytes(StandardCharsets.UTF_8));
            }
            if (conn.getResponseCode() == 200) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[2048];
                int n;
                try (InputStream is = conn.getInputStream()) {
                    while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
                }
                Object parsed = JsonUtil.parse(new String(out.toByteArray(), StandardCharsets.UTF_8));
                if (parsed instanceof Map) {
                    Object itemsObj = ((Map<String, Object>) parsed).get("summaries");
                    if (itemsObj instanceof List && !((List<?>) itemsObj).isEmpty()) {
                        Map<String, Object> row = (Map<String, Object>) ((List<?>) itemsObj).get(0);
                        // Expose only numeric aggregate; never leaveType, leaveCode, or reason
                        Object days = row.getOrDefault("totalLeaveDays", row.getOrDefault("approvedDays", 0));
                        safe.put("totalLeaveDays", days);
                    }
                    safe.put("sourceStatus", "AVAILABLE");
                }
            }
        } catch (Exception ignored) {
        }
        return safe;
    }
}
