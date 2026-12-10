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
import java.util.Map;
import java.util.UUID;

/**
 * HTTP client for HRM-01 Employee Information Service (:8115) (US-047).
 * Fails safely if HRM-01 is unavailable; never invents employee context.
 */
public class Hrm01Client {

    private final String baseUrl;

    public Hrm01Client() {
        this(firstNonBlank(System.getProperty("HRM01_BASE_URL"), System.getenv("HRM01_BASE_URL"), "http://localhost:8115"));
    }

    public Hrm01Client(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public EmployeeContext getEmployeeContext(Hrm03SecurityContext ctx, UUID employeeId) {
        String path = "/api/v1/hrm/01/employees/" + employeeId + "/context";
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl + path).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(2500);
            conn.setReadTimeout(3500);
            applyHmacHeaders(conn, "GET", path, ctx, new byte[0]);
            int status = conn.getResponseCode();
            if (status == 404) return null;
            if (status < 200 || status >= 300) {
                throw new Hrm01UnavailableException("HRM-01 returned status " + status);
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            Map<String, Object> map = JsonUtil.parseObject(sb.toString());
            return new EmployeeContext(
                    employeeId,
                    JsonUtil.str(map, "employeeNo"),
                    JsonUtil.str(map, "status"),
                    parseUuid(JsonUtil.str(map, "collegeId")),
                    parseUuid(JsonUtil.str(map, "departmentId")),
                    JsonUtil.str(map, "employmentType")
            );
        } catch (Hrm01UnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new Hrm01UnavailableException("HRM-01 unavailable: " + ex.getMessage());
        }
    }

    private static void applyHmacHeaders(HttpURLConnection conn, String method, String path, Hrm03SecurityContext ctx, byte[] body) {
        conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, ctx.getTenantId().toString());
        conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, ctx.getUserId().toString());
        conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, ctx.getRoleCode());
        if (ctx.getCollegeId() != null) conn.setRequestProperty(GatewayHmacProtocol.HEADER_COLLEGE_ID, ctx.getCollegeId().toString());
        if (ctx.getDepartmentId() != null) conn.setRequestProperty("X-Department-Id", ctx.getDepartmentId().toString());
        conn.setRequestProperty("X-Correlation-Id", ctx.getCorrelationId());
        if (GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
            String ts = String.valueOf(System.currentTimeMillis() / 1000L);
            String sha = GatewayHmacProtocol.sha256Hex(body);
            String canonical = GatewayHmacProtocol.buildCanonicalPayload(ts, method, path,
                    ctx.getUserId().toString(), ctx.getTenantId().toString(), sha);
            String sig = GatewayHmacProtocol.calculateHmac(canonical, GatewayHmacSecurityConfig.getInternalSecret());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, ts);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE, sig);
        }
    }

    private static UUID parseUuid(String s) {
        if (s == null || s.isEmpty()) return null;
        try { return UUID.fromString(s); } catch (Exception e) { return null; }
    }

    private static String firstNonBlank(String a, String b, String def) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return def;
    }

    public static final class EmployeeContext {
        public final UUID employeeId;
        public final String employeeNo;
        public final String status;
        public final UUID collegeId;
        public final UUID departmentId;
        public final String employmentType;

        public EmployeeContext(UUID employeeId, String employeeNo, String status, UUID collegeId, UUID departmentId, String employmentType) {
            this.employeeId = employeeId;
            this.employeeNo = employeeNo;
            this.status = status;
            this.collegeId = collegeId;
            this.departmentId = departmentId;
            this.employmentType = employmentType;
        }

        public boolean isActive() {
            return "ACTIVE".equalsIgnoreCase(status) || "PROBATION".equalsIgnoreCase(status);
        }
    }

    public static final class Hrm01UnavailableException extends RuntimeException {
        public Hrm01UnavailableException(String message) { super(message); }
    }
}
