package com.campx.cadm.directory.adapter;

import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Fail-closed read adapter to Student Module (student-service, STU-01, :8093).
 * Never reads stu.* tables directly; always passes verified collegeId and status=ACTIVE.
 */
public class StudentSourceAdapter {

    private final String baseUrl;
    private final int timeoutMs;

    public StudentSourceAdapter() {
        this(resolveBaseUrl(), 4000);
    }

    public StudentSourceAdapter(String baseUrl, int timeoutMs) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.timeoutMs = timeoutMs;
    }

    private static String resolveBaseUrl() {
        String env = System.getenv("CAMPX_STUDENT_SERVICE_URL");
        if (env != null && !env.trim().isEmpty()) return env.trim();
        return System.getProperty("campx.student.service.url", "http://127.0.0.1:8093");
    }

    public String searchActiveStudentsRaw(
            CollegeScopeGuard.Scope scope,
            String search,
            String cursor,
            int limit) {
        try {
            StringBuilder path = new StringBuilder("/api/v1/students?status=ACTIVE");
            path.append("&collegeId=").append(URLEncoder.encode(scope.collegeId.toString(), "UTF-8"));
            path.append("&limit=").append(limit);
            if (search != null && !search.trim().isEmpty()) {
                path.append("&search=").append(URLEncoder.encode(search.trim(), "UTF-8"));
            }
            if (cursor != null && !cursor.trim().isEmpty()) {
                path.append("&cursor=").append(URLEncoder.encode(cursor.trim(), "UTF-8"));
            }
            return getSigned(path.toString(), "/api/v1/students", scope);
        } catch (SourceAdapterException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new SourceAdapterException("CADM04_SOURCE_UNAVAILABLE", 503,
                    "Student Module is currently unavailable. No fabricated data is shown.");
        }
    }

    public String getStudentDetailRaw(CollegeScopeGuard.Scope scope, UUID studentId) {
        if (studentId == null) {
            throw new SourceAdapterException("CADM04_BAD_REQUEST", 400, "Student identifier is required.");
        }
        String path = "/api/v1/students/" + studentId;
        return getSigned(path, path, scope);
    }

    protected String getSigned(String fullPathWithQuery, String signPath, CollegeScopeGuard.Scope scope) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(baseUrl + fullPathWithQuery);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);

            String ts = String.valueOf(System.currentTimeMillis() / 1000L);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, scope.userId.toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, scope.tenantId.toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_COLLEGE_ID, scope.collegeId.toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, scope.role);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, ts);
            if (GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
                String secret = GatewayHmacSecurityConfig.getInternalSecret();
                String bodyHash = GatewayHmacProtocol.sha256Hex(new byte[0]);
                String payload = GatewayHmacProtocol.buildCanonicalPayload(
                        ts, "GET", signPath, scope.userId.toString(), scope.tenantId.toString(), bodyHash);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE,
                        GatewayHmacProtocol.calculateHmac(payload, secret));
            }

            int code = conn.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String body = readAll(stream);
            if (code == 404) {
                throw new SourceAdapterException("CADM04_STUDENT_NOT_FOUND", 404,
                        "Student record was not found in Student Module.");
            }
            if (code == 429) {
                throw new SourceAdapterException("CADM04_RATE_LIMITED", 429,
                        "Student Module rate limit reached. Please retry shortly.");
            }
            if (code < 200 || code >= 300) {
                throw new SourceAdapterException("CADM04_SOURCE_UNAVAILABLE", 503,
                        "Student Module returned status " + code + ". Failing closed.");
            }
            return body;
        } catch (SourceAdapterException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new SourceAdapterException("CADM04_SOURCE_UNAVAILABLE", 503,
                    "Student Module is unavailable. Failing closed.");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
