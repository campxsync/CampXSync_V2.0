package com.campx.cadm.profile.delegation;

import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

/**
 * CADM-01-US-006 live adapter — gateway-HMAC call to IADM-02 delegation lookup.
 * Plain language: ask IADM once per request whether this college may change this item.
 * Never caches a decision beyond the current request. Any unknown outcome or error refuses.
 */
public final class HttpIadm02DelegationLookup implements DelegationLookup {

    public static final String LOOKUP_PATH = "/api/v1/iadm/02/consumer/delegation-lookup";

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(HttpIadm02DelegationLookup.class);

    private final String baseUrl;
    private final String hmacSecret;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private final String actorUserId;
    private final String actorRole;

    public HttpIadm02DelegationLookup(String baseUrl) {
        this(baseUrl, GatewayHmacSecurityConfig.isInternalAuthEnabled()
                ? GatewayHmacSecurityConfig.getInternalSecret() : null, 3000, 5000, null, null);
    }

    public HttpIadm02DelegationLookup(String baseUrl, String hmacSecret,
                                      int connectTimeoutMs, int readTimeoutMs,
                                      String actorUserId, String actorRole) {
        if (baseUrl == null || baseUrl.trim().isEmpty()) {
            throw new IllegalArgumentException("IADM-02 base URL is required");
        }
        String trimmed = baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        this.baseUrl = trimmed;
        this.hmacSecret = hmacSecret;
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
        this.actorUserId = actorUserId;
        this.actorRole = actorRole;
    }

    /**
     * Request-scoped copy that carries the verified actor for HMAC identity headers.
     * Still no decision cache.
     */
    public HttpIadm02DelegationLookup forActor(UUID userId, String role) {
        return new HttpIadm02DelegationLookup(baseUrl, hmacSecret, connectTimeoutMs, readTimeoutMs,
                userId == null ? null : userId.toString(), role);
    }

    @Override
    public DelegationResult lookup(UUID tenantId, UUID collegeId, String itemKey) {
        String key = itemKey == null ? "" : itemKey.trim();
        if (tenantId == null || collegeId == null || key.isEmpty()) {
            return DelegationResult.unavailable(key.isEmpty() ? "unknown" : key);
        }
        HttpURLConnection conn = null;
        try {
            String encodedKey = URLEncoder.encode(key, "UTF-8");
            String pathWithQuery = LOOKUP_PATH + "?itemKey=" + encodedKey;
            URL url = new URL(baseUrl + pathWithQuery);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestProperty("Accept", "application/json");

            String userId = actorUserId == null || actorUserId.trim().isEmpty()
                    ? "00000000-0000-0000-0000-000000000001" : actorUserId.trim();
            String role = actorRole == null || actorRole.trim().isEmpty() ? "COLLEGE_ADMIN" : actorRole.trim();
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, userId);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, tenantId.toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_COLLEGE_ID, collegeId.toString());
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, role);

            byte[] emptyBody = new byte[0];
            if (hmacSecret != null && !hmacSecret.trim().isEmpty()
                    && GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
                String timestamp = Long.toString(System.currentTimeMillis() / 1000L);
                String bodySha = GatewayHmacProtocol.sha256Hex(emptyBody);
                String canonical = GatewayHmacProtocol.buildCanonicalPayload(
                        timestamp, "GET", LOOKUP_PATH, userId, tenantId.toString(), bodySha);
                String signature = GatewayHmacProtocol.calculateHmac(canonical, hmacSecret);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, timestamp);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE, signature);
            }

            int status = conn.getResponseCode();
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = readFully(stream);
            if (status != 200) {
                logger.warn("IADM-02 delegation lookup fail-closed status={} itemKey={}", status, key);
                return DelegationResult.unavailable(key);
            }
            return parseOutcome(key, body);
        } catch (Exception e) {
            logger.warn("IADM-02 delegation lookup unavailable (fail-closed): {}", e.getMessage());
            return DelegationResult.unavailable(key);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    public static DelegationResult parseOutcome(String itemKey, String body) {
        if (body == null || body.trim().isEmpty()) {
            return DelegationResult.unavailable(itemKey);
        }
        String outcome = extractJsonString(body, "outcome");
        if (outcome == null) {
            return DelegationResult.unavailable(itemKey);
        }
        String reason = extractJsonString(body, "reason");
        String scope = extractJsonString(body, "scope");
        String version = extractJsonString(body, "version");
        if (version == null) {
            version = "not supplied";
        }
        String normalized = outcome.trim().toUpperCase(Locale.ROOT);
        if ("DELEGATED_VALID".equals(normalized)) {
            return new DelegationResult(DelegationOutcome.DELEGATED_VALID, itemKey,
                    reason == null ? "Delegation is active and valid" : reason, scope, version, false);
        }
        if ("NOT_DELEGATED".equals(normalized)) {
            return new DelegationResult(DelegationOutcome.NOT_DELEGATED, itemKey,
                    reason == null ? "No delegation has been granted" : reason, scope, version, false);
        }
        if ("AMBIGUOUS".equals(normalized)) {
            return new DelegationResult(DelegationOutcome.AMBIGUOUS, itemKey,
                    reason == null ? "Ambiguous delegation" : reason, scope, version, false);
        }
        if ("EXPIRED".equals(normalized)) {
            return new DelegationResult(DelegationOutcome.EXPIRED, itemKey,
                    reason == null ? "Delegation validity has ended" : reason, scope, version, false);
        }
        if ("REVOKED".equals(normalized)) {
            return new DelegationResult(DelegationOutcome.REVOKED, itemKey,
                    reason == null ? "Delegation was revoked" : reason, scope, version, false);
        }
        if ("LOOKUP_UNAVAILABLE".equals(normalized)) {
            return new DelegationResult(DelegationOutcome.LOOKUP_UNAVAILABLE, itemKey,
                    reason == null ? "Lookup unavailable" : reason, scope, version, false);
        }
        // Any other outcome → refuse
        return DelegationResult.unavailable(itemKey);
    }

    private static String extractJsonString(String json, String field) {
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
        if (start >= json.length()) {
            return null;
        }
        if (json.charAt(start) == 'n') {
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
