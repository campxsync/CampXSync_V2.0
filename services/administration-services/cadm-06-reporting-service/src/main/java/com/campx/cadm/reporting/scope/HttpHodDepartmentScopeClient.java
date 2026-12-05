package com.campx.cadm.reporting.scope;

import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gateway-HMAC GET to ACD-01 {@code /api/v1/courses/hod-department-scope}.
 * Same service-to-service pattern as CADM-02 / CADM-04. Fail-closed on any error.
 * Never trusts a client-supplied department id.
 */
public final class HttpHodDepartmentScopeClient implements HodDepartmentScopeClient {

    public static final String SCOPE_PATH = "/api/v1/courses/hod-department-scope";
    public static final String ENV_BASE_URL = "CAMPX_ACD01_BASE_URL";
    public static final String DEFAULT_BASE_URL = "http://127.0.0.1:8083";

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(HttpHodDepartmentScopeClient.class);
    private static final Pattern UUID_IN_ARRAY = Pattern.compile(
            "\"([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\"");

    private final String baseUrl;
    private final String hmacSecret;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;

    public HttpHodDepartmentScopeClient() {
        this(resolveBaseUrl(),
                GatewayHmacSecurityConfig.isInternalAuthEnabled()
                        ? GatewayHmacSecurityConfig.getInternalSecret() : null,
                3000, 5000);
    }

    public HttpHodDepartmentScopeClient(String baseUrl, String hmacSecret,
                                        int connectTimeoutMs, int readTimeoutMs) {
        if (baseUrl == null || baseUrl.trim().isEmpty()) {
            throw new IllegalArgumentException("ACD-01 base URL is required");
        }
        String trimmed = baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        this.baseUrl = trimmed;
        this.hmacSecret = hmacSecret;
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
    }

    public static String resolveBaseUrl() {
        String env = System.getenv(ENV_BASE_URL);
        if (env != null && !env.trim().isEmpty()) {
            return env.trim();
        }
        String prop = System.getProperty("campx.course.service.url");
        if (prop != null && !prop.trim().isEmpty()) {
            return prop.trim();
        }
        return DEFAULT_BASE_URL;
    }

    @Override
    public List<UUID> listDepartmentIds(UUID tenantId, UUID collegeId, UUID userId, String role) {
        if (tenantId == null || collegeId == null || userId == null) {
            return Collections.emptyList();
        }
        HttpURLConnection conn = null;
        try {
            URL url = new URL(baseUrl + SCOPE_PATH);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestProperty("Accept", "application/json");

            String userIdStr = userId.toString();
            String roleHeader = role == null || role.trim().isEmpty() ? "HOD" : role.trim();
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, userIdStr);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, tenantId.toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_COLLEGE_ID, collegeId.toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, roleHeader);

            byte[] emptyBody = new byte[0];
            if (hmacSecret != null && !hmacSecret.trim().isEmpty()
                    && GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
                String timestamp = Long.toString(System.currentTimeMillis() / 1000L);
                String bodySha = GatewayHmacProtocol.sha256Hex(emptyBody);
                String canonical = GatewayHmacProtocol.buildCanonicalPayload(
                        timestamp, "GET", SCOPE_PATH, userIdStr, tenantId.toString(), bodySha);
                String signature = GatewayHmacProtocol.calculateHmac(canonical, hmacSecret);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, timestamp);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE, signature);
            }

            int status = conn.getResponseCode();
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = readFully(stream);
            if (status != 200) {
                logger.warn("ACD-01 HOD department scope fail-closed status={}", Integer.valueOf(status));
                return Collections.emptyList();
            }
            return parseDepartmentIds(body);
        } catch (Exception e) {
            logger.warn("ACD-01 HOD department scope unavailable (fail-closed): {}", e.getMessage());
            return Collections.emptyList();
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    public static List<UUID> parseDepartmentIds(String body) {
        if (body == null || body.trim().isEmpty()) {
            return Collections.emptyList();
        }
        int key = body.toLowerCase(Locale.ROOT).indexOf("\"departmentids\"");
        if (key < 0) {
            return Collections.emptyList();
        }
        int colon = body.indexOf(':', key);
        if (colon < 0) {
            return Collections.emptyList();
        }
        int startArr = body.indexOf('[', colon);
        int endArr = body.indexOf(']', startArr);
        if (startArr < 0 || endArr < 0 || endArr <= startArr) {
            return Collections.emptyList();
        }
        String arr = body.substring(startArr, endArr + 1);
        List<UUID> out = new ArrayList<UUID>();
        Matcher m = UUID_IN_ARRAY.matcher(arr);
        while (m.find()) {
            try {
                out.add(UUID.fromString(m.group(1)));
            } catch (IllegalArgumentException ignored) {
                // skip malformed
            }
        }
        return out;
    }

    private static String readFully(InputStream in) throws Exception {
        if (in == null) {
            return "";
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] data = new byte[1024];
        int n;
        while ((n = in.read(data)) != -1) {
            buffer.write(data, 0, n);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }
}
