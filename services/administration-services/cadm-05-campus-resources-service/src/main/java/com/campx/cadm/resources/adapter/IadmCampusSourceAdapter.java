package com.campx.cadm.resources.adapter;

import com.campx.cadm.resources.security.CollegeScopeGuard;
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
 * Fail-closed read adapter to IADM-01 (:8099) — owning service for core.campuses (D-2).
 * Never queries core.campuses directly from CADM-05.
 */
public class IadmCampusSourceAdapter {

    private final String baseUrl;
    private final int timeoutMs;

    public IadmCampusSourceAdapter() {
        this(resolveBaseUrl(), 4000);
    }

    public IadmCampusSourceAdapter(String baseUrl, int timeoutMs) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.timeoutMs = timeoutMs;
    }

    private static String resolveBaseUrl() {
        String env = System.getenv("CAMPX_IADM01_SERVICE_URL");
        if (env != null && !env.trim().isEmpty()) return env.trim();
        return System.getProperty("campx.iadm01.service.url", "http://127.0.0.1:8099");
    }

    public String listCampusesRaw(
            CollegeScopeGuard.Scope scope,
            String status,
            String search,
            int limit,
            int offset) {
        try {
            StringBuilder path = new StringBuilder("/api/v1/iadm/01/campuses?collegeId=");
            path.append(URLEncoder.encode(scope.collegeId.toString(), "UTF-8"));
            path.append("&status=").append(URLEncoder.encode(status == null ? "ACTIVE" : status, "UTF-8"));
            path.append("&limit=").append(limit);
            path.append("&offset=").append(offset);
            if (search != null && !search.trim().isEmpty()) {
                path.append("&search=").append(URLEncoder.encode(search.trim(), "UTF-8"));
            }
            return getSigned(path.toString(), "/api/v1/iadm/01/campuses", scope);
        } catch (SourceAdapterException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new SourceAdapterException("CADM05_SOURCE_UNAVAILABLE", 503,
                    "Campus owning service (IADM-01) is currently unavailable. No database bypass or fabricated data is shown.");
        }
    }

    public String getCampusDetailRaw(CollegeScopeGuard.Scope scope, UUID campusId) {
        if (campusId == null) {
            throw new SourceAdapterException("CADM05_BAD_REQUEST", 400, "Campus identifier is required.");
        }
        try {
            String signPath = "/api/v1/iadm/01/campuses/" + campusId;
            String fullPath = signPath + "?collegeId=" + URLEncoder.encode(scope.collegeId.toString(), "UTF-8");
            return getSigned(fullPath, signPath, scope);
        } catch (SourceAdapterException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new SourceAdapterException("CADM05_SOURCE_UNAVAILABLE", 503,
                    "Campus owning service (IADM-01) is currently unavailable.");
        }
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
                throw new SourceAdapterException("CADM05_CAMPUS_NOT_FOUND", 404,
                        "Campus was not found in your college scope.");
            }
            if (code == 403 || code == 401) {
                throw new SourceAdapterException("CADM05_SOURCE_DENIED", code,
                        "Campus owning service denied access to this resource.");
            }
            if (code < 200 || code >= 300) {
                throw new SourceAdapterException("CADM05_SOURCE_UNAVAILABLE", 503,
                        "Campus owning service (IADM-01) is currently unavailable.");
            }
            return body;
        } catch (SourceAdapterException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new SourceAdapterException("CADM05_SOURCE_UNAVAILABLE", 503,
                    "Campus owning service (IADM-01) is currently unavailable.");
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "{}";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
