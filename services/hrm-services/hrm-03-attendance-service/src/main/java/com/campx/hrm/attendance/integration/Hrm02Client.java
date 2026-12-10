package com.campx.hrm.attendance.integration;

import com.campx.hrm.attendance.security.Hrm03SecurityContext;
import com.campx.hrm.attendance.util.JsonUtil;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Read-only HTTP client for HRM-02 Leave Management Service (:8116) and Academic Calendar holidays (US-025, US-042, US-043).
 * Never mutates HRM-02 state. Returns unavailable=true when HRM-02 cannot be reached.
 */
public class Hrm02Client {

    private final String hrm02BaseUrl;

    public Hrm02Client() {
        this(firstNonBlank(System.getProperty("HRM02_BASE_URL"), System.getenv("HRM02_BASE_URL"), "http://localhost:8116"));
    }

    public Hrm02Client(String hrm02BaseUrl) {
        this.hrm02BaseUrl = hrm02BaseUrl;
    }

    public LeaveOutcomesResult fetchLeaveOutcomes(Hrm03SecurityContext ctx, LocalDate fromDate, LocalDate toDate) {
        String path = "/api/v1/hrm/02/integrations/attendance/leave-outcomes";
        String query = "?fromDate=" + fromDate + "&toDate=" + toDate;
        try {
            Map<String, Object> res = getJson(ctx, hrm02BaseUrl, path, query);
            List<Map<String, Object>> items = JsonUtil.mapList(res, "items");
            return new LeaveOutcomesResult(true, items);
        } catch (Exception ex) {
            return new LeaveOutcomesResult(false, Collections.emptyList());
        }
    }

    public Set<LocalDate> fetchHolidayDates(Hrm03SecurityContext ctx, int year) {
        String path = "/api/v1/hrm/02/holidays";
        String query = "?year=" + year;
        try {
            Map<String, Object> res = getJson(ctx, hrm02BaseUrl, path, query);
            Set<LocalDate> dates = new HashSet<>();
            for (Map<String, Object> item : JsonUtil.mapList(res, "items")) {
                Boolean active = JsonUtil.bool(item, "isActive");
                if (active != null && !active) continue;
                String d = JsonUtil.str(item, "holidayDate");
                if (d != null && !d.isEmpty()) dates.add(LocalDate.parse(d));
            }
            return dates;
        } catch (Exception ex) {
            return Collections.emptySet();
        }
    }

    private static Map<String, Object> getJson(Hrm03SecurityContext ctx, String base, String path, String query) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(base + path + query).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(2500);
        conn.setReadTimeout(3500);
        conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, ctx.getTenantId().toString());
        conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, ctx.getUserId().toString());
        conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, ctx.getRoleCode());
        conn.setRequestProperty("X-Correlation-Id", ctx.getCorrelationId());
        if (GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
            String ts = String.valueOf(System.currentTimeMillis() / 1000L);
            String sha = GatewayHmacProtocol.sha256Hex(new byte[0]);
            String canonical = GatewayHmacProtocol.buildCanonicalPayload(ts, "GET", path,
                    ctx.getUserId().toString(), ctx.getTenantId().toString(), sha);
            String sig = GatewayHmacProtocol.calculateHmac(canonical, GatewayHmacSecurityConfig.getInternalSecret());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, ts);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE, sig);
        }
        int status = conn.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new IllegalStateException("HTTP " + status);
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        }
        return JsonUtil.parseObject(sb.toString());
    }

    private static String firstNonBlank(String a, String b, String def) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return def;
    }

    public static final class LeaveOutcomesResult {
        public final boolean available;
        public final List<Map<String, Object>> items;
        public LeaveOutcomesResult(boolean available, List<Map<String, Object>> items) {
            this.available = available;
            this.items = items;
        }
    }
}
