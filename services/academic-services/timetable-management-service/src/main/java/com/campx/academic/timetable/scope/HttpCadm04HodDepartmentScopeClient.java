package com.campx.academic.timetable.scope;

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
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service-to-service GET to CADM-04 {@code /api/v1/cadm/04/hod-department-scope}.
 * Fail closed on any non-RESOLVED response.
 */
public final class HttpCadm04HodDepartmentScopeClient implements HodDepartmentScopeClient {

    public static final String SCOPE_PATH = "/api/v1/cadm/04/hod-department-scope";
    public static final String ENV_BASE_URL = "CAMPX_CADM04_BASE_URL";
    public static final String DEFAULT_BASE_URL = "http://127.0.0.1:8110";

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(HttpCadm04HodDepartmentScopeClient.class);
    private static final Pattern UUID_IN_ARRAY = Pattern.compile(
            "\"([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\"");
    private static final Pattern ERROR_CODE = Pattern.compile("\"errorCode\"\\s*:\\s*\"([^\"]+)\"");

    private final String baseUrl;
    private final String hmacSecret;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;

    public HttpCadm04HodDepartmentScopeClient() {
        this(resolveBaseUrl(),
                GatewayHmacSecurityConfig.isInternalAuthEnabled()
                        ? GatewayHmacSecurityConfig.getInternalSecret() : null,
                3000, 5000);
    }

    public HttpCadm04HodDepartmentScopeClient(String baseUrl, String hmacSecret,
                                              int connectTimeoutMs, int readTimeoutMs) {
        if (baseUrl == null || baseUrl.trim().isEmpty()) {
            throw new IllegalArgumentException("CADM-04 base URL is required");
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
        return System.getProperty("campx.cadm04.service.url", DEFAULT_BASE_URL);
    }

    @Override
    public UUID requireAuthorizedDepartment(UUID tenantId, UUID collegeId, UUID userId, String role) {
        if (tenantId == null || collegeId == null || userId == null) {
            throw new HodDepartmentScopeException("ACD_TIMETABLE_HOD_SCOPE_MISSING",
                    "Head of Department assignment could not be resolved. Access fails closed.");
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
                String code = extractErrorCode(body);
                if (code == null) {
                    code = status == 403 ? "ACD_TIMETABLE_HOD_SCOPE_DENIED" : "ACD_TIMETABLE_HOD_SCOPE_UNAVAILABLE";
                }
                logger.warn("CADM-04 HOD department scope fail-closed status={} code={}", status, code);
                throw new HodDepartmentScopeException(code, 403,
                        "Head of Department department scope denied. Timetable access fails closed.");
            }

            List<UUID> ids = parseDepartmentIds(body);
            if (ids.size() != 1) {
                throw new HodDepartmentScopeException(
                        ids.isEmpty() ? "ACD_TIMETABLE_HOD_SCOPE_MISSING" : "ACD_TIMETABLE_HOD_SCOPE_AMBIGUOUS",
                        "Head of Department assignment is not exactly one active department. Access fails closed.");
            }
            return ids.get(0);
        } catch (HodDepartmentScopeException ex) {
            throw ex;
        } catch (Exception e) {
            logger.warn("CADM-04 HOD department scope unavailable (fail-closed): {}", e.getMessage());
            throw new HodDepartmentScopeException("ACD_TIMETABLE_HOD_SCOPE_UNAVAILABLE", 403,
                    "Head of Department department scope service unavailable. Timetable access fails closed.");
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    static List<UUID> parseDepartmentIds(String json) {
        List<UUID> ids = new ArrayList<UUID>();
        if (json == null || json.trim().isEmpty()) {
            return ids;
        }
        int start = json.indexOf("\"departmentIds\"");
        if (start < 0) {
            return ids;
        }
        int bracket = json.indexOf('[', start);
        int end = json.indexOf(']', bracket);
        if (bracket < 0 || end < 0) {
            return ids;
        }
        Matcher m = UUID_IN_ARRAY.matcher(json.substring(bracket, end + 1));
        while (m.find()) {
            ids.add(UUID.fromString(m.group(1)));
        }
        return ids;
    }

    private static String extractErrorCode(String body) {
        if (body == null) {
            return null;
        }
        Matcher m = ERROR_CODE.matcher(body);
        return m.find() ? m.group(1) : null;
    }

    private static String readFully(InputStream in) throws Exception {
        if (in == null) {
            return "";
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[2048];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
