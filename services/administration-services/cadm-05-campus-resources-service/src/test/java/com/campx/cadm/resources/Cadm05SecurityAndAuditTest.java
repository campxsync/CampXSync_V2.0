package com.campx.cadm.resources;

import com.campx.cadm.resources.adapter.IadmCampusSourceAdapter;
import com.campx.cadm.resources.adapter.RoomSourceAdapter;
import com.campx.cadm.resources.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.resources.controller.Cadm05Controller;
import com.campx.cadm.resources.security.Cadm05RateLimiter;
import com.campx.cadm.resources.security.Cadm05SafeErrors;
import com.campx.cadm.resources.security.CollegeScopeGuard;
import com.campx.cadm.resources.security.GatewayHmacVerifier;
import com.campx.cadm.resources.server.Cadm05Server;
import com.campx.cadm.resources.service.Cadm05DomainService;
import com.sun.net.httpserver.HttpExchange;
import org.junit.After;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class Cadm05SecurityAndAuditTest {

    private static final String USER_ID = UUID.randomUUID().toString();
    private static final String TENANT_ID = UUID.randomUUID().toString();
    private static final String COLLEGE_ID = UUID.randomUUID().toString();

    @After
    public void cleanup() {
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
    }

    @Test
    public void controllerEnforcesReadOnlyRateLimitAndNoPerReadAudit() throws Exception {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        final List<String> auditedActions = new ArrayList<String>();

        IadmCampusSourceAdapter stubCampus = new IadmCampusSourceAdapter("http://127.0.0.1:19999", 500) {
            @Override
            public String listCampusesRaw(CollegeScopeGuard.Scope scope, String status, String search, int limit, int offset) {
                return "{\"campuses\":[{\"id\":\"11111111-1111-1111-1111-111111111111\",\"collegeId\":\"" + scope.collegeId + "\",\"code\":\"MAIN\",\"name\":\"Main Campus\",\"isPrimary\":true,\"status\":\"ACTIVE\",\"updatedAt\":\"2026-12-04T00:00:00Z\"}]}";
            }
        };

        Cadm05DomainService stubService = new Cadm05DomainService(null, stubCampus, new RoomSourceAdapter()) {
            @Override
            public void requireDbPermission(CollegeScopeGuard.Scope scope, String permissionCode) {
            }

            @Override
            public void auditDenialOrWriteAttempt(UUID userId, UUID tenantId, UUID collegeId, String action, String entityRef, String summaryNote) {
                auditedActions.add(action + ":" + summaryNote);
            }
        };

        GatewayHmacVerifier stubAuth = new GatewayHmacVerifier() {
            @Override
            public VerificationResult verify(HttpExchange exchange, String method, String path, byte[] bodyBytes) {
                return VerificationResult.success(USER_ID, TENANT_ID, "R04", COLLEGE_ID);
            }
        };

        int port = 18111;
        Cadm05Controller controller = new Cadm05Controller(stubService, stubAuth, new Cadm05RateLimiter(4, 60_000L));
        Cadm05Server server = new Cadm05Server(controller, port);
        server.start();
        try {
            // 1. Ordinary read succeeds and creates ZERO audit events (US-032)
            HttpResult ok = request("GET", "http://127.0.0.1:" + port + "/api/v1/cadm/05/campuses");
            assertEquals(200, ok.status);
            assertEquals(0, auditedActions.size());

            // 2. Write attempt (POST) refused with 405 + audited (US-005, US-027)
            HttpResult post = request("POST", "http://127.0.0.1:" + port + "/api/v1/cadm/05/campuses");
            assertEquals(405, post.status);
            assertTrue(post.body.contains("CADM05_READ_ONLY_V1"));
            assertTrue(auditedActions.size() == 1 && auditedActions.get(0).startsWith("CADM05_WRITE_REFUSED:"));

            // 3. Export / bulk / checklist refused (US-028)
            assertEquals(403, request("GET", "http://127.0.0.1:" + port + "/api/v1/cadm/05/campuses/export").status);
            assertEquals(403, request("GET", "http://127.0.0.1:" + port + "/api/v1/cadm/05/bulk").status);
            assertEquals(403, request("GET", "http://127.0.0.1:" + port + "/api/v1/cadm/05/checklist").status);

            // 4. Client departmentId rejected (US-015)
            assertEquals(400, request("GET", "http://127.0.0.1:" + port + "/api/v1/cadm/05/campuses?departmentId=dept-1").status);

            // 5. Decommissioned view HELD (US-020)
            assertEquals(403, request("GET", "http://127.0.0.1:" + port + "/api/v1/cadm/05/decommissioned").status);

            // 6. Rate limiter triggers 429 on burst (limit=3, 1 read already consumed -> 2 more succeed, 4th gets 429)
            assertEquals(200, request("GET", "http://127.0.0.1:" + port + "/api/v1/cadm/05/campuses").status);
            assertEquals(200, request("GET", "http://127.0.0.1:" + port + "/api/v1/cadm/05/campuses").status);
            HttpResult limited = request("GET", "http://127.0.0.1:" + port + "/api/v1/cadm/05/campuses");
            assertEquals(429, limited.status);
            assertTrue(limited.body.contains("CADM05_RATE_LIMITED"));

            // 7. Safe error sanitization (US-008)
            String sanitized = Cadm05SafeErrors.sanitize("Failed with secret=my-secret-value and token=abc123");
            assertFalse(sanitized.contains("my-secret-value"));
            assertFalse(sanitized.contains("abc123"));
            assertTrue(sanitized.contains("[REDACTED]"));
        } finally {
            server.stop();
        }
    }

    private static class HttpResult {
        final int status;
        final String body;
        HttpResult(int status, String body) { this.status = status; this.body = body; }
    }

    private static HttpResult request(String method, String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod(method);
        if ("POST".equals(method)) {
            conn.setDoOutput(true);
            conn.getOutputStream().write("{}".getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (in != null) {
            byte[] buf = new byte[1024];
            int n;
            while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
        }
        conn.disconnect();
        return new HttpResult(code, new String(out.toByteArray(), StandardCharsets.UTF_8));
    }
}
