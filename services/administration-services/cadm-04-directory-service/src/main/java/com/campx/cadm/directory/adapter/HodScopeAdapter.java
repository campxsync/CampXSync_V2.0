package com.campx.cadm.directory.adapter;

import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reuses CADM-02 D-02 HOD department-scope endpoint on Course Management (:8083) and fails closed.
 */
public class HodScopeAdapter {

    private static final String PATH = "/api/v1/courses/hod-department-scope";
    private static final Pattern DEPT_ARRAY = Pattern.compile("\"departmentIds\"\\s*:\\s*\\[([^\\]]*)\\]");
    private static final Pattern UUID_PATTERN = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private final String baseUrl;
    private final int timeoutMs;

    public HodScopeAdapter() {
        this(resolveBaseUrl(), 3000);
    }

    public HodScopeAdapter(String baseUrl, int timeoutMs) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.timeoutMs = timeoutMs;
    }

    private static String resolveBaseUrl() {
        String env = System.getenv("CAMPX_COURSE_SERVICE_URL");
        if (env != null && !env.trim().isEmpty()) return env.trim();
        return System.getProperty("campx.course.service.url", "http://127.0.0.1:8083");
    }

    public List<UUID> resolveHodDepartments(CollegeScopeGuard.Scope scope) {
        String body = fetchRaw(scope);
        List<UUID> ids = parseDepartmentIds(body);
        if (ids.isEmpty()) {
            throw new SourceAdapterException("CADM04_HOD_SCOPE_UNRESOLVED", 403,
                    "Head of Department scope could not be resolved. Directory access fails closed.");
        }
        return ids;
    }

    protected String fetchRaw(CollegeScopeGuard.Scope scope) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(baseUrl + PATH);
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
                        ts, "GET", PATH, scope.userId.toString(), scope.tenantId.toString(), bodyHash);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE,
                        GatewayHmacProtocol.calculateHmac(payload, secret));
            }
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new SourceAdapterException("CADM04_HOD_SCOPE_UNRESOLVED", 403,
                        "Department scope service unavailable or denied. Directory access fails closed.");
            }
            return readAll(conn.getInputStream());
        } catch (SourceAdapterException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new SourceAdapterException("CADM04_HOD_SCOPE_UNRESOLVED", 403,
                    "Department scope service unavailable. Directory access fails closed.");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static List<UUID> parseDepartmentIds(String json) {
        if (json == null || json.trim().isEmpty()) return Collections.emptyList();
        Matcher arr = DEPT_ARRAY.matcher(json);
        if (!arr.find()) return Collections.emptyList();
        Matcher m = UUID_PATTERN.matcher(arr.group(1));
        List<UUID> ids = new ArrayList<UUID>();
        while (m.find()) {
            ids.add(UUID.fromString(m.group()));
        }
        return Collections.unmodifiableList(ids);
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[2048];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
