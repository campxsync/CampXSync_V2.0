package com.campx.hrm.performance.integration;

import com.campx.hrm.performance.security.Hrm04SecurityContext;
import com.campx.hrm.performance.util.JsonUtil;
import com.campx.logger.security.GatewayHmacProtocol;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Privacy-safe client for HRM-03 Attendance Management (:8117).
 * Consumes agreed numeric attendance aggregates only (HRM04-OD-12, US-029, US-061).
 */
public class Hrm03Client {

    private final String baseUrl;

    public Hrm03Client() {
        this.baseUrl = System.getProperty("campx.hrm03.url",
                System.getenv().getOrDefault("CAMPX_HRM03_URL", "http://localhost:8117/api/v1/hrm/03"));
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getPrivacySafeAttendanceAggregate(Hrm04SecurityContext ctx, UUID employeeId) {
        Map<String, Object> safe = new LinkedHashMap<>();
        safe.put("employeeRef", employeeId.toString());
        safe.put("presentDays", 0);
        safe.put("absentDays", 0);
        safe.put("sourceStatus", "UNAVAILABLE");
        try {
            LocalDate now = LocalDate.now();
            URL url = new URL(baseUrl + "/summaries/monthly?year=" + now.getYear() + "&month=" + now.getMonthValue() + "&employeeId=" + employeeId);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(1500);
            conn.setReadTimeout(2500);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, ctx.getTenantId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, ctx.getUserId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, ctx.getRoleCode());
            if (conn.getResponseCode() == 200) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[2048];
                int n;
                try (InputStream is = conn.getInputStream()) {
                    while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
                }
                Object parsed = JsonUtil.parse(new String(out.toByteArray(), StandardCharsets.UTF_8));
                if (parsed instanceof Map) {
                    Object listObj = ((Map<String, Object>) parsed).get("summaries");
                    if (listObj instanceof List && !((List<?>) listObj).isEmpty()) {
                        Map<String, Object> row = (Map<String, Object>) ((List<?>) listObj).get(0);
                        safe.put("presentDays", row.getOrDefault("presentDays", 0));
                        safe.put("absentDays", row.getOrDefault("absentDays", 0));
                    }
                    safe.put("sourceStatus", "AVAILABLE");
                }
            }
        } catch (Exception ignored) {
        }
        return safe;
    }
}
