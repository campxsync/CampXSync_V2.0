package com.campx.academic.attendance.client;

import com.campx.academic.attendance.exception.AttendanceForbiddenException;
import com.campx.academic.attendance.exception.DependencyUnavailableException;
import com.campx.academic.attendance.security.UserSecurityContext;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * HTTP client for querying CADM-09 Timetable Management Service (/attendance-entries)
 * on behalf of the signed-in user (no service-account bypass; fail-closed on 401/403 or outage).
 */
public class TimetableEntriesClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final String baseUrl;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;

    public TimetableEntriesClient() {
        this(resolveBaseUrl(), 2000, 5000);
    }

    public TimetableEntriesClient(String baseUrl, int connectTimeoutMs, int readTimeoutMs) {
        this.baseUrl = baseUrl != null ? baseUrl.replaceAll("/+$", "") : "http://127.0.0.1:8087";
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
    }

    private static String resolveBaseUrl() {
        String prop = System.getProperty("campx.cadm09.url");
        if (prop != null && !prop.trim().isEmpty()) return prop.trim();
        String env = System.getenv("CAMPX_CADM09_URL");
        if (env != null && !env.trim().isEmpty()) return env.trim();
        return "http://127.0.0.1:8087";
    }

    public List<UUID> fetchEntryIdsBySubject(UserSecurityContext context, UUID subjectId, UUID sectionId) {
        if (subjectId == null) {
            return new ArrayList<>();
        }
        String path = "/api/v1/academics/timetables/attendance-entries";
        String query = "subjectId=" + subjectId + (sectionId != null ? "&sectionId=" + sectionId : "");
        try {
            URL url = new URL(baseUrl + path + "?" + query);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);

            String userId = context.getUserId().toString();
            String tenantId = context.getTenantId().toString();
            String role = context.getRole() != null ? context.getRole() : "FACULTY";
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ID, userId);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_TENANT_ID, tenantId);
            conn.setRequestProperty(GatewayHmacProtocol.HEADER_USER_ROLE, role);
            if (context.getCollegeId() != null) {
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_COLLEGE_ID, context.getCollegeId().toString());
            }

            if (GatewayHmacSecurityConfig.isInternalAuthEnabled()) {
                String secret = GatewayHmacSecurityConfig.getInternalSecret();
                if (secret == null || secret.trim().isEmpty()) {
                    throw new DependencyUnavailableException("Timetable service internal auth secret unavailable");
                }
                String ts = String.valueOf(Instant.now().getEpochSecond());
                String bodySha = GatewayHmacProtocol.sha256Hex(new byte[0]);
                String canonical = GatewayHmacProtocol.buildCanonicalPayload(ts, "GET", path, userId, tenantId, bodySha);
                String sig = GatewayHmacProtocol.calculateHmac(canonical, secret);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, ts);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE, sig);
            }

            int status = conn.getResponseCode();
            if (status == 401 || status == 403) {
                throw new AttendanceForbiddenException("Not permitted to read timetable entries for attendance report (HTTP " + status + ")");
            }
            if (status != 200) {
                throw new DependencyUnavailableException("Timetable service unavailable (HTTP " + status + ")");
            }

            String body = readStream(conn.getInputStream());
            JsonNode root = MAPPER.readTree(body);
            JsonNode entries = root.path("data").path("entries");
            List<UUID> ids = new ArrayList<>();
            if (entries.isArray()) {
                for (JsonNode item : entries) {
                    String idStr = item.path("id").asText(null);
                    if (idStr != null && !idStr.trim().isEmpty()) {
                        ids.add(UUID.fromString(idStr.trim()));
                    }
                }
            }
            return ids;
        } catch (AttendanceForbiddenException | DependencyUnavailableException e) {
            throw e;
        } catch (Exception e) {
            throw new DependencyUnavailableException("Timetable service unavailable: " + e.getMessage());
        }
    }

    private static String readStream(InputStream is) throws Exception {
        if (is == null) return "";
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            return sb.toString();
        }
    }
}
