package com.campx.hrm.leave.integration;

import com.campx.hrm.leave.security.Hrm02SecurityContext;
import com.campx.hrm.leave.util.JsonUtil;
import com.campx.hrm.leave.util.ProblemJson;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Governed HTTP client for HRM-01 (:8115) employee policy context.
 * Strictly projects only the 11 allowlisted policy attributes (HRM02-OPEN-03, HRM02-OPEN-16)
 * and discards all T4 government IDs and unrelated PII.
 */
public class Hrm01Client {

    public static final Set<String> ALLOWLISTED_POLICY_ATTRS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "employeeId", "employeeNo", "status", "employmentType", "designationId",
            "departmentId", "collegeId", "campusId", "dateOfJoining", "probationEndDate", "gender"
    )));

    private final String baseUrl;

    public Hrm01Client() {
        String env = System.getenv("HRM01_BASE_URL");
        String prop = System.getProperty("hrm01.baseUrl");
        String chosen = (prop != null && !prop.trim().isEmpty()) ? prop.trim()
                : (env != null && !env.trim().isEmpty() ? env.trim() : "http://localhost:8115/api/v1/hrm/01");
        this.baseUrl = chosen.endsWith("/") ? chosen.substring(0, chosen.length() - 1) : chosen;
    }

    public Hrm01Client(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    public Map<String, Object> fetchEmployeePolicyContext(Hrm02SecurityContext ctx, UUID employeeId) {
        String fullPath = "/api/v1/hrm/01/employees/" + employeeId + "/context";
        String targetUrl = baseUrl + "/employees/" + employeeId + "/context";
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(targetUrl).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, ctx.getTenantId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, ctx.getUserId().toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, ctx.getRoleCode());
            if (ctx.getCollegeId() != null) {
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_COLLEGE_ID, ctx.getCollegeId().toString());
            }
            if (ctx.getDepartmentId() != null) {
                conn.setRequestProperty("X-Department-Id", ctx.getDepartmentId().toString());
            }
            conn.setRequestProperty("X-Correlation-Id", ctx.getCorrelationId());

            if (GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
                String ts = String.valueOf(System.currentTimeMillis());
                String secret = GatewayHmacSecurityConfig.getInternalSecret();
                String payload = GatewayHmacProtocol.buildCanonicalPayload(
                        ts, "GET", fullPath,
                        ctx.getUserId().toString(), ctx.getTenantId().toString(),
                        GatewayHmacProtocol.sha256Hex(new byte[0])
                );
                String sig = GatewayHmacProtocol.calculateHmac(payload, secret);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, ts);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE, sig);
            }

            int status = conn.getResponseCode();
            if (status == 404) {
                throw new ProblemJson.ApiException(404, "HRM02_EMPLOYEE_NOT_FOUND", "Not Found",
                        "Employee not found in HRM-01.");
            }
            if (status == 403) {
                throw new ProblemJson.ApiException(403, "HRM02_HRM01_FORBIDDEN", "Forbidden",
                        "Caller not authorized to read employee context from HRM-01.");
            }
            if (status >= 500 || status < 200) {
                throw new ProblemJson.ApiException(503, "HRM02_HRM01_UNAVAILABLE", "Service Unavailable",
                        "HRM-01 returned status " + status);
            }

            byte[] bytes = readAll(conn.getInputStream());
            Map<String, Object> raw = JsonUtil.parseObject(new String(bytes, StandardCharsets.UTF_8));
            return projectAllowlisted(raw);
        } catch (ProblemJson.ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ProblemJson.ApiException(503, "HRM02_HRM01_UNAVAILABLE", "Service Unavailable",
                    "HRM-01 employee master service is unavailable.");
        }
    }

    /**
     * Strips all unallowlisted fields (T4 identifiers, personal contacts, medical/DOB) and projects only the 11 policy attributes.
     */
    public static Map<String, Object> projectAllowlisted(Map<String, Object> raw) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (raw == null) return out;
        Object idVal = raw.containsKey("employeeId") ? raw.get("employeeId") : raw.get("id");
        if (idVal != null) out.put("employeeId", String.valueOf(idVal));
        for (String key : ALLOWLISTED_POLICY_ATTRS) {
            if ("employeeId".equals(key)) continue;
            if (raw.containsKey(key) && raw.get(key) != null) {
                out.put(key, raw.get(key));
            }
        }
        return out;
    }

    private static byte[] readAll(InputStream is) throws IOException {
        if (is == null) return new byte[0];
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int r;
        while ((r = is.read(buf)) != -1) bos.write(buf, 0, r);
        return bos.toByteArray();
    }
}
