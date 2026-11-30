package com.campx.cadm.profile.delegation;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Gateway-HMAC client for IADM-02 effective-college-config (US-007 / US-037).
 * College/institute only from verified identity headers. No decision cache.
 */
public final class HttpIadm02EffectiveConfigClient implements EffectiveConfigClient {

    public static final String CONFIG_PATH = "/api/v1/iadm/02/consumer/effective-college-config";

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(HttpIadm02EffectiveConfigClient.class);

    private final String baseUrl;
    private final String hmacSecret;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;

    public HttpIadm02EffectiveConfigClient(String baseUrl) {
        this(baseUrl, GatewayHmacSecurityConfig.isInternalAuthEnabled()
                ? GatewayHmacSecurityConfig.getInternalSecret() : null, 3000, 8000);
    }

    public HttpIadm02EffectiveConfigClient(String baseUrl, String hmacSecret,
                                           int connectTimeoutMs, int readTimeoutMs) {
        String trimmed = baseUrl == null ? "http://127.0.0.1:8100" : baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        this.baseUrl = trimmed;
        this.hmacSecret = hmacSecret;
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
    }

    public static EffectiveConfigClient createDefault() {
        if ("true".equalsIgnoreCase(String.valueOf(System.getenv("CAMPX_CADM01_FORCE_UNAVAILABLE_LOOKUP")))) {
            return new EffectiveConfigClient.Unavailable();
        }
        String base = System.getenv("CAMPX_IADM02_BASE_URL");
        if (base == null || base.trim().isEmpty()) {
            base = "http://127.0.0.1:8100";
        }
        return new HttpIadm02EffectiveConfigClient(base);
    }

    @Override
    public Map<String, Object> readEffectiveConfig(UUID tenantId, UUID collegeId, UUID userId, String role) {
        Map<String, Object> unavailable = unavailable("IADM-02 effective-college-config unavailable");
        if (tenantId == null || collegeId == null) {
            return unavailable("Verified institute and college identity are required");
        }
        HttpURLConnection conn = null;
        try {
            URL url = new URL(baseUrl + CONFIG_PATH);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestProperty("Accept", "application/json");

            String uid = userId == null ? "00000000-0000-0000-0000-000000000001" : userId.toString();
            String r = role == null || role.trim().isEmpty() ? "COLLEGE_ADMIN" : role.trim();
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, uid);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, tenantId.toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_COLLEGE_ID, collegeId.toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, r);

            byte[] emptyBody = new byte[0];
            if (hmacSecret != null && !hmacSecret.trim().isEmpty()
                    && GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
                String timestamp = Long.toString(System.currentTimeMillis() / 1000L);
                String bodySha = GatewayHmacProtocol.sha256Hex(emptyBody);
                String canonical = GatewayHmacProtocol.buildCanonicalPayload(
                        timestamp, "GET", CONFIG_PATH, uid, tenantId.toString(), bodySha);
                String signature = GatewayHmacProtocol.calculateHmac(canonical, hmacSecret);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, timestamp);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE, signature);
            }

            int status = conn.getResponseCode();
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = readFully(stream);
            if (status != 200) {
                logger.warn("IADM-02 effective-college-config refused status={} — fail closed / compose locally",
                        Integer.valueOf(status));
                Map<String, Object> out = unavailable("IADM-02 effective-college-config HTTP " + status);
                out.put("httpStatus", Integer.valueOf(status));
                return out;
            }
            return parse(body);
        } catch (Exception e) {
            logger.warn("IADM-02 effective-college-config unavailable: {}", e.getMessage());
            return unavailable;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> parse(String body) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("available", Boolean.TRUE);
        out.put("reason", "ok");
        out.put("settings", parseObjectArray(body, "settings"));
        out.put("profileFields", parseObjectArray(body, "profileFields"));
        return out;
    }

    /**
     * Minimal array-of-objects extractor for IADM JSON (no external JSON lib).
     */
    static List<Map<String, Object>> parseObjectArray(String json, String field) {
        if (json == null) {
            return Collections.emptyList();
        }
        String needle = "\"" + field + "\"";
        int idx = json.indexOf(needle);
        if (idx < 0) {
            return Collections.emptyList();
        }
        int bracket = json.indexOf('[', idx);
        if (bracket < 0) {
            return Collections.emptyList();
        }
        int depth = 0;
        int end = -1;
        for (int i = bracket; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
                if (depth == 0) {
                    end = i;
                    break;
                }
            }
        }
        if (end < 0) {
            return Collections.emptyList();
        }
        String arrayBody = json.substring(bracket + 1, end);
        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        int pos = 0;
        while (pos < arrayBody.length()) {
            int objStart = arrayBody.indexOf('{', pos);
            if (objStart < 0) {
                break;
            }
            int objDepth = 0;
            int objEnd = -1;
            for (int i = objStart; i < arrayBody.length(); i++) {
                char c = arrayBody.charAt(i);
                if (c == '{') {
                    objDepth++;
                } else if (c == '}') {
                    objDepth--;
                    if (objDepth == 0) {
                        objEnd = i;
                        break;
                    }
                }
            }
            if (objEnd < 0) {
                break;
            }
            String obj = arrayBody.substring(objStart, objEnd + 1);
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            putIfPresent(row, obj, "itemKey");
            putIfPresent(row, obj, "key");
            putIfPresent(row, obj, "state");
            putIfPresent(row, obj, "value");
            putIfPresent(row, obj, "sourceAuthority");
            putIfPresent(row, obj, "scope");
            putIfPresent(row, obj, "version");
            putIfPresent(row, obj, "kind");
            putIfPresent(row, obj, "label");
            putIfPresent(row, obj, "delegationOutcome");
            rows.add(row);
            pos = objEnd + 1;
        }
        return rows;
    }

    private static void putIfPresent(Map<String, Object> row, String obj, String field) {
        String v = extractString(obj, field);
        if (v != null) {
            row.put(field, v);
        }
    }

    private static String extractString(String json, String field) {
        String needle = "\"" + field + "\"";
        int idx = json.indexOf(needle);
        if (idx < 0) {
            return null;
        }
        int colon = json.indexOf(':', idx + needle.length());
        if (colon < 0) {
            return null;
        }
        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        if (start >= json.length() || json.charAt(start) == 'n') {
            return null;
        }
        if (json.charAt(start) != '"') {
            int end = start;
            while (end < json.length() && ",}]".indexOf(json.charAt(end)) < 0) {
                end++;
            }
            return json.substring(start, end).trim();
        }
        start++;
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) {
                sb.append(json.charAt(i + 1));
                i++;
                continue;
            }
            if (c == '"') {
                break;
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static Map<String, Object> unavailable(String reason) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("available", Boolean.FALSE);
        out.put("reason", reason);
        out.put("settings", Collections.<Map<String, Object>>emptyList());
        out.put("profileFields", Collections.<Map<String, Object>>emptyList());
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
