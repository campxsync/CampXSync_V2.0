package com.campx.cadm.auditcompliance.storage;

import com.campx.cadm.auditcompliance.util.SimpleJsonParser;
import com.campx.cadm.auditcompliance.util.SimpleJsonWriter;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-07 → STM-06 document-service client for evidence bytes (no local storage).
 */
public class DocumentStorageClient {

    public static final String DEFAULT_BASE_URL = "http://127.0.0.1:8098";

    private final String baseUrl;
    private final String hmacSecret;

    public DocumentStorageClient() {
        String configured = System.getProperty("campx.stm06.baseUrl", System.getenv("CAMPX_STM06_BASE_URL"));
        this.baseUrl = configured == null || configured.trim().isEmpty() ? DEFAULT_BASE_URL : configured.trim();
        this.hmacSecret = resolveHmacSecret();
    }

    public DocumentStorageClient(String baseUrl) {
        this.baseUrl = baseUrl;
        this.hmacSecret = resolveHmacSecret();
    }

    private static String resolveHmacSecret() {
        String secret = System.getProperty("campx.gateway.hmac.secret");
        if (secret == null || secret.trim().isEmpty()) {
            secret = System.getenv("CAMPX_GATEWAY_HMAC_SECRET");
        }
        if (secret == null || secret.trim().isEmpty()) {
            secret = System.getenv("CAMPX_INTERNAL_SECRET");
        }
        if (secret == null || secret.trim().isEmpty()) {
            secret = GatewayHmacSecurityConfig.getInternalSecret();
        }
        return secret;
    }

    public Map<String, Object> registerCadmEvidence(
            UUID tenantId,
            UUID collegeId,
            UUID userId,
            String role,
            String controlRef,
            String fileName,
            String mimeType,
            long sizeBytes,
            String contentBase64) throws Exception {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("module", "CADM07");
        body.put("classification", "CADM07");
        body.put("controlRef", controlRef);
        body.put("fileName", fileName);
        body.put("mimeType", mimeType);
        body.put("sizeBytes", Long.valueOf(sizeBytes));
        body.put("contentBase64", contentBase64);
        return postJson("/api/v1/documents/cadm07/evidence", body, tenantId, collegeId, userId, role, null);
    }

    public Map<String, Object> createSignedDownload(
            UUID tenantId,
            UUID collegeId,
            UUID userId,
            String role,
            UUID documentId) throws Exception {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("documentId", documentId.toString());
        return postJson("/api/v1/documents/cadm07/download-token", body, tenantId, collegeId, userId, role, null);
    }

    public Map<String, Object> createZipExport(
            UUID tenantId,
            UUID collegeId,
            UUID userId,
            String role,
            UUID trustedDepartmentId,
            List<String> documentIds) throws Exception {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("documentIds", documentIds);
        body.put("module", "CADM07");
        return postJson("/api/v1/documents/cadm07/export-zip", body, tenantId, collegeId, userId, role, trustedDepartmentId);
    }

    private Map<String, Object> postJson(
            String path,
            Map<String, Object> body,
            UUID tenantId,
            UUID collegeId,
            UUID userId,
            String role,
            UUID trustedDepartmentId) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(60000);
        conn.setRequestProperty("Content-Type", "application/json");
        String userIdStr = userId.toString();
        String tenantIdStr = tenantId.toString();
        conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, tenantIdStr);
        conn.setRequestProperty(GatewayHmacProtocol.HEADER_COLLEGE_ID, collegeId.toString());
        conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, userIdStr);
        conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, role == null ? "" : role);
        conn.setRequestProperty("X-Internal-Service", "cadm-07-audit-compliance-service");
        if (trustedDepartmentId != null) {
            conn.setRequestProperty("X-Trusted-Department-Id", trustedDepartmentId.toString());
        }
        byte[] payload = SimpleJsonWriter.toJson(body).getBytes(StandardCharsets.UTF_8);
        if (hmacSecret != null && !hmacSecret.trim().isEmpty()
                && GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
            String timestamp = Long.toString(System.currentTimeMillis() / 1000L);
            String bodySha = GatewayHmacProtocol.sha256Hex(payload);
            String canonical = GatewayHmacProtocol.buildCanonicalPayload(
                    timestamp, "POST", path, userIdStr, tenantIdStr, bodySha);
            String signature = GatewayHmacProtocol.calculateHmac(canonical, hmacSecret);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, timestamp);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE, signature);
        }
        try (OutputStream os = conn.getOutputStream()) {
            os.write(payload);
        }
        int status = conn.getResponseCode();
        InputStream in = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        String response = read(in);
        if (status >= 400) {
            String safeBody = response == null ? "" : response;
            if (safeBody.length() > 500) {
                safeBody = safeBody.substring(0, 500);
            }
            throw new IllegalStateException(
                    "CADM07_STORAGE_UNAVAILABLE:status=" + status + " body=" + safeBody);
        }
        if (response == null || response.trim().isEmpty()) {
            return new LinkedHashMap<String, Object>();
        }
        return SimpleJsonParser.parseObject(response);
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
